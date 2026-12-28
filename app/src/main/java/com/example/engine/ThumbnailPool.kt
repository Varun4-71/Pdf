package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.util.LinkedHashMap

/**
 * Shared, thread-safe renderer session for a single PDF document so scrolling thumbnail grids
 * open the file once instead of reopening PdfRenderer for every page.
 */
class ThumbnailSession internal constructor(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    private val ownedTempFile: File? = null
) : Closeable {

    val pageCount: Int = renderer.pageCount
    private val mutex = Mutex()
    @Volatile
    private var closed = false

    suspend fun renderPage(pageIndex: Int, targetWidth: Int = 260): Bitmap? = withContext(Dispatchers.IO) {
        if (closed || pageIndex !in 0 until pageCount) return@withContext null
        mutex.withLock {
            if (closed || pageIndex !in 0 until pageCount) return@withLock null
            try {
                renderer.openPage(pageIndex).use { page ->
                    val dims = ThumbnailPool.computeThumbnailSize(page.width, page.height, targetWidth)
                        ?: return@withLock null
                    val bitmap = Bitmap.createBitmap(dims.first, dims.second, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(AndroidColor.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        try {
            renderer.close()
        } catch (_: Exception) {
            // already closed
        }
        try {
            pfd.close()
        } catch (_: Exception) {
            // already closed
        }
        ownedTempFile?.let { temp ->
            try {
                if (temp.exists()) temp.delete()
            } catch (_: Exception) {
                // best effort cleanup
            }
        }
    }

    companion object {
        /** Opens a single reusable [ThumbnailSession] for a content or file [Uri]. */
        suspend fun open(context: Context, uri: Uri): ThumbnailSession? = withContext(Dispatchers.IO) {
            var pfd: ParcelFileDescriptor? = null
            var tempFile: File? = null
            try {
                pfd = try {
                    context.contentResolver.openFileDescriptor(uri, "r")
                } catch (_: Exception) {
                    null
                }
                if (pfd != null) {
                    val renderer = PdfRenderer(pfd)
                    return@withContext ThumbnailSession(pfd, renderer, null)
                }
                // Fallback for non-seekable streams (e.g., some cloud providers)
                tempFile = PdfEngine.copyUriToTemp(context, uri)
                val localPfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
                pfd = localPfd
                val renderer = PdfRenderer(localPfd)
                ThumbnailSession(localPfd, renderer, tempFile)
            } catch (_: Exception) {
                try {
                    pfd?.close()
                } catch (_: Exception) {
                    // ignore
                }
                try {
                    tempFile?.delete()
                } catch (_: Exception) {
                    // ignore
                }
                null
            }
        }

        /** Opens a single reusable [ThumbnailSession] for a local [File]. */
        fun openFile(file: File): ThumbnailSession? {
            if (!file.exists()) return null
            var pfd: ParcelFileDescriptor? = null
            return try {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                ThumbnailSession(pfd, renderer, null)
            } catch (_: Exception) {
                try {
                    pfd?.close()
                } catch (_: Exception) {
                    // ignore
                }
                null
            }
        }
    }
}

/**
 * Small bounded LRU pool of open [ThumbnailSession] handles keyed by local file path + stamp.
 * Prevents reopening PdfRenderer on every visible cell in [com.example.ui.components.PdfThumbnail].
 */
object ThumbnailPool {

    internal const val MIN_DIM = 32
    internal const val MAX_WIDTH = 1600
    internal const val MAX_HEIGHT = 2400
    private const val MAX_OPEN_FILES = 4

    private data class PoolEntry(val stamp: String, val session: ThumbnailSession)

    private val lock = Any()
    private val entries = object : LinkedHashMap<String, PoolEntry>(MAX_OPEN_FILES + 1, 0.75f, true) {}

    /** Computes safe, aspect-preserving thumbnail dimensions, or null for invalid pages. */
    internal fun computeThumbnailSize(pageWidth: Int, pageHeight: Int, targetWidth: Int): Pair<Int, Int>? {
        if (pageWidth <= 0 || pageHeight <= 0) return null
        val w = targetWidth.coerceIn(MIN_DIM, MAX_WIDTH)
        val scale = w.toFloat() / pageWidth.toFloat()
        val rawH = (pageHeight * scale).toInt()
        val h = rawH.coerceIn(MIN_DIM, MAX_HEIGHT)
        return if (rawH > MAX_HEIGHT) {
            val cappedW = (pageWidth.toFloat() * (MAX_HEIGHT.toFloat() / pageHeight.toFloat()))
                .toInt()
                .coerceIn(MIN_DIM, MAX_WIDTH)
            Pair(cappedW, MAX_HEIGHT)
        } else {
            Pair(w, h)
        }
    }

    suspend fun render(file: File, pageIndex: Int, targetWidth: Int = 260): Bitmap? {
        if (!file.exists()) return null
        val path = file.absolutePath
        val stamp = "${file.length()}_${file.lastModified()}"
        val session = obtain(path, stamp, file) ?: return null
        return session.renderPage(pageIndex, targetWidth)
    }

    private fun obtain(path: String, stamp: String, file: File): ThumbnailSession? {
        val toClose = ArrayList<ThumbnailSession>()
        val result: ThumbnailSession?
        synchronized(lock) {
            val existing = entries[path]
            if (existing != null && existing.stamp == stamp) {
                return existing.session
            }
            if (existing != null) {
                entries.remove(path)
                toClose.add(existing.session)
            }
            val created = ThumbnailSession.openFile(file)
            if (created != null) {
                entries[path] = PoolEntry(stamp, created)
                while (entries.size > MAX_OPEN_FILES) {
                    val eldest = entries.entries.iterator()
                    if (!eldest.hasNext()) break
                    val victim = eldest.next()
                    eldest.remove()
                    toClose.add(victim.value.session)
                }
            }
            result = created
        }
        for (old in toClose) old.close()
        return result
    }

    fun closeFile(file: File) {
        val victim = synchronized(lock) { entries.remove(file.absolutePath) }
        victim?.session?.close()
    }

    fun closeAll() {
        val victims = synchronized(lock) {
            val list = entries.values.map { it.session }
            entries.clear()
            list
        }
        for (session in victims) session.close()
    }
}
