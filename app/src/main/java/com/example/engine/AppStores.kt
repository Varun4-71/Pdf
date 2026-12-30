package com.example.engine

import android.content.Context
import android.net.Uri
import java.security.MessageDigest

data class RecentFile(
    val uri: String,
    val name: String,
    val openedAt: Long,
    val sizeBytes: Long = -1L,
    val pageCount: Int = 0,
    val lastPage: Int = 0
)

/** The last few documents opened in the viewer. Excluded from Android backup for privacy. */
object RecentFiles {
    private const val PREFS = "pdfkit_recent"
    private const val KEY = "items"
    private const val MAX_ITEMS = 12

    fun list(context: Context): List<RecentFile> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: ""
        val out = ArrayList<RecentFile>()
        for (line in raw.split('\n')) {
            if (line.isBlank()) continue
            val parts = line.split('\t')
            if (parts.size >= 3) {
                out.add(
                    RecentFile(
                        uri = parts[0],
                        name = parts[1],
                        openedAt = parts[2].toLongOrNull() ?: 0L,
                        sizeBytes = parts.getOrNull(3)?.toLongOrNull() ?: -1L,
                        pageCount = parts.getOrNull(4)?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                        lastPage = parts.getOrNull(5)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    )
                )
            }
        }
        return out
    }

    fun add(
        context: Context,
        uri: Uri,
        name: String,
        sizeBytes: Long = -1L,
        pageCount: Int = 0,
        lastPage: Int = 0
    ) {
        val cleanName = sanitize(name)
        val key = sanitize(uri.toString())
        val existingList = list(context)
        val previous = existingList.firstOrNull { it.uri == key }
        val resolvedSize = if (sizeBytes > 0L) sizeBytes else (previous?.sizeBytes ?: -1L)
        val resolvedPages = if (pageCount > 0) pageCount else (previous?.pageCount ?: 0)
        val resolvedLastPage = if (lastPage > 0) lastPage else (previous?.lastPage ?: 0)
        val items = ArrayList<RecentFile>()
        items.add(
            RecentFile(
                uri = key,
                name = cleanName,
                openedAt = System.currentTimeMillis(),
                sizeBytes = resolvedSize,
                pageCount = resolvedPages,
                lastPage = resolvedLastPage
            )
        )
        for (existing in existingList) {
            if (existing.uri != key) items.add(existing)
        }
        save(context, items.take(MAX_ITEMS))
    }

    fun updateMeta(
        context: Context,
        uri: String,
        sizeBytes: Long? = null,
        pageCount: Int? = null,
        lastPage: Int? = null
    ) {
        val cleanKey = sanitize(uri)
        val current = list(context)
        var changed = false
        val updated = current.map { item ->
            if (item.uri != cleanKey) {
                item
            } else {
                val newSize = sizeBytes ?: item.sizeBytes
                val newPages = pageCount?.coerceAtLeast(0) ?: item.pageCount
                val newLast = lastPage?.coerceAtLeast(0) ?: item.lastPage
                if (newSize != item.sizeBytes || newPages != item.pageCount || newLast != item.lastPage) {
                    changed = true
                    item.copy(sizeBytes = newSize, pageCount = newPages, lastPage = newLast)
                } else {
                    item
                }
            }
        }
        if (changed) save(context, updated)
    }

    fun remove(context: Context, uri: String) {
        save(context, list(context).filter { it.uri != uri })
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun sanitize(raw: String): String =
        raw.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ')

    private fun save(context: Context, items: List<RecentFile>) {
        val sb = StringBuilder()
        for (item in items) {
            sb.append(item.uri).append('\t')
                .append(item.name).append('\t')
                .append(item.openedAt).append('\t')
                .append(item.sizeBytes).append('\t')
                .append(item.pageCount).append('\t')
                .append(item.lastPage).append('\n')
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, sb.toString()).apply()
    }
}

/** Tracks recently launched tools in most-recently-used order. Excluded from Android backup by allowlist. */
object RecentToolsStore {
    private const val PREFS = "pdfkit_recent_tools"
    private const val KEY = "routes"
    private const val MAX_ITEMS = 6

    fun list(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: ""
        if (raw.isBlank()) return emptyList()
        val seen = LinkedHashSet<String>()
        for (part in raw.split('\n')) {
            val route = part.trim()
            if (route.isNotEmpty()) seen.add(route)
            if (seen.size >= MAX_ITEMS) break
        }
        return seen.toList()
    }

    fun record(context: Context, route: String) {
        val clean = route.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ').trim()
        if (clean.isEmpty()) return
        val updated = ArrayList<String>(MAX_ITEMS)
        updated.add(clean)
        for (existing in list(context)) {
            if (existing != clean && updated.size < MAX_ITEMS) {
                updated.add(existing)
            }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, updated.joinToString("\n"))
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}

/** User bookmarks (page numbers) remembered per document. Excluded from Android backup for privacy. */
object BookmarkStore {
    private const val PREFS = "pdfkit_bookmarks"

    internal fun keyFor(docKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(docKey.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder("b2_")
        for (i in 0 until 16) {
            val v = digest[i].toInt() and 0xFF
            sb.append("0123456789abcdef"[v ushr 4])
            sb.append("0123456789abcdef"[v and 0x0F])
        }
        return sb.toString()
    }

    private fun legacyKeyFor(docKey: String): String = "b_" + Integer.toHexString(docKey.hashCode())

    fun get(context: Context, docKey: String): List<Int> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(keyFor(docKey), null)
            ?: prefs.getString(legacyKeyFor(docKey), "")
            ?: ""
        val pages = ArrayList<Int>()
        for (part in raw.split(',')) {
            val n = part.trim().toIntOrNull()
            if (n != null && n >= 0) pages.add(n)
        }
        pages.sort()
        return pages
    }

    /** Returns true when the page is now bookmarked. */
    fun toggle(context: Context, docKey: String, page: Int): Boolean {
        val pages = ArrayList(get(context, docKey))
        val nowOn: Boolean
        if (pages.contains(page)) {
            pages.remove(page)
            nowOn = false
        } else {
            pages.add(page)
            nowOn = true
        }
        pages.sort()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(keyFor(docKey), pages.joinToString(","))
            .remove(legacyKeyFor(docKey))
            .apply()
        return nowOn
    }

    fun remove(context: Context, docKey: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(keyFor(docKey))
            .remove(legacyKeyFor(docKey))
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}

/** Saved reading state for a single PDF document. Excluded from Android backup by allowlist. */
data class ReadingPosition(
    val page: Int,
    val scrollOffset: Int = 0,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val zoom: Float = 1f,
    val viewMode: String = "CONTINUOUS",
    val rotation: Int = 0,
    val updatedAt: Long = 0L
)

/** Per-document reading position persistence keyed by SHA-256 hash. Excluded from backup by allowlist. */
object ReadingPositionStore {
    private const val PREFS = "pdfkit_reading_pos"
    private val VALID_MODES = setOf("CONTINUOUS", "SINGLE", "TWO_PAGE")

    internal fun keyFor(docKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(docKey.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder("r2_")
        for (i in 0 until 16) {
            val v = digest[i].toInt() and 0xFF
            sb.append("0123456789abcdef"[v ushr 4])
            sb.append("0123456789abcdef"[v and 0x0F])
        }
        return sb.toString()
    }

    private fun normalizeRotation(deg: Int): Int {
        val m = ((deg % 360) + 360) % 360
        return when {
            m == 90 || m == 180 || m == 270 -> m
            else -> 0
        }
    }

    fun save(context: Context, docKey: String, position: ReadingPosition) {
        if (docKey.isBlank()) return
        val safePage = position.page.coerceAtLeast(0)
        val safeOffset = position.scrollOffset.coerceAtLeast(0)
        val safeZoom = if (position.zoom.isFinite()) position.zoom.coerceIn(1f, 4f) else 1f
        val safePanX = if (position.panX.isFinite()) position.panX.coerceAtLeast(0f) else 0f
        val safePanY = if (position.panY.isFinite()) position.panY.coerceAtLeast(0f) else 0f
        val safeMode = if (position.viewMode in VALID_MODES) position.viewMode else "CONTINUOUS"
        val safeRot = normalizeRotation(position.rotation)
        val ts = if (position.updatedAt > 0L) position.updatedAt else System.currentTimeMillis()
        val encoded = "$safePage\t$safeOffset\t$safePanX\t$safePanY\t$safeZoom\t$safeMode\t$safeRot\t$ts"
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(keyFor(docKey), encoded)
            .apply()
    }

    fun get(context: Context, docKey: String, pageCount: Int = Int.MAX_VALUE): ReadingPosition? {
        if (docKey.isBlank()) return null
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(keyFor(docKey), null) ?: return null
        val parts = raw.split('\t')
        if (parts.size < 7) return null
        val parsedPage = parts[0].toIntOrNull() ?: return null
        val maxPage = if (pageCount > 0 && pageCount != Int.MAX_VALUE) pageCount - 1 else Int.MAX_VALUE
        val safePage = parsedPage.coerceIn(0, maxPage)
        val pageChanged = safePage != parsedPage
        val safeOffset = if (pageChanged) 0 else (parts[1].toIntOrNull()?.coerceAtLeast(0) ?: 0)
        val rawPanX = parts[2].toFloatOrNull() ?: 0f
        val rawPanY = parts[3].toFloatOrNull() ?: 0f
        val rawZoom = parts[4].toFloatOrNull() ?: 1f
        val safeZoom = if (rawZoom.isFinite()) rawZoom.coerceIn(1f, 4f) else 1f
        val safePanX = if (rawPanX.isFinite() && !pageChanged) rawPanX.coerceAtLeast(0f) else 0f
        val safePanY = if (rawPanY.isFinite() && !pageChanged) rawPanY.coerceAtLeast(0f) else 0f
        val safeMode = if (parts[5] in VALID_MODES) parts[5] else "CONTINUOUS"
        val safeRot = normalizeRotation(parts[6].toIntOrNull() ?: 0)
        val ts = parts.getOrNull(7)?.toLongOrNull() ?: 0L
        return ReadingPosition(
            page = safePage,
            scrollOffset = safeOffset,
            panX = safePanX,
            panY = safePanY,
            zoom = safeZoom,
            viewMode = safeMode,
            rotation = safeRot,
            updatedAt = ts
        )
    }

    fun remove(context: Context, docKey: String) {
        if (docKey.isBlank()) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(keyFor(docKey)).apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}

/** Hand-over between "open this PDF" actions (home, other apps, search results) and the viewer. */
object ViewerLaunch {
    var uri: Uri? = null
    var startPage: Int = 0
    var query: String? = null
    var explicitPage: Boolean = false

    fun open(
        target: Uri,
        page: Int = 0,
        searchFor: String? = null,
        explicit: Boolean = (page > 0 || !searchFor.isNullOrBlank())
    ) {
        uri = target
        startPage = page
        query = searchFor
        explicitPage = explicit
    }
}
