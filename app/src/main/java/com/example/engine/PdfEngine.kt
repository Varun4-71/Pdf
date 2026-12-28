package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.example.model.CompressionLevel
import com.example.model.PageItem
import com.example.model.PageNumberFormat
import com.example.model.PageNumberPosition
import com.example.model.PdfMetadata
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.util.Matrix as PdfMatrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.text.DecimalFormat
import java.util.Collections
import java.util.IdentityHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class CompressionResult(
    val file: File,
    val originalBytes: Long,
    val compressedBytes: Long,
    val imagesFound: Int,
    val imagesOptimized: Int,
    val keptOriginal: Boolean
) {
    val savedBytes: Long get() = (originalBytes - compressedBytes).coerceAtLeast(0L)
    val savedPercent: Int
        get() = if (originalBytes > 0 && compressedBytes < originalBytes) {
            (((originalBytes - compressedBytes).toDouble() / originalBytes.toDouble()) * 100.0).roundToInt()
        } else {
            0
        }
}

data class ImageConversionFailure(
    val position: Int, // 1-based position in selection
    val name: String,
    val reason: String
)

data class ImagesToPdfResult(
    val file: File,
    val pageCount: Int,
    val totalRequested: Int,
    val skippedImages: List<ImageConversionFailure>
)

object PdfEngine {

    private var isInitialized = false

    fun initialize(context: Context) {
        if (!isInitialized) {
            try {
                PDFBoxResourceLoader.init(context.applicationContext)
                isInitialized = true
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun getOutputDir(context: Context): File {
        val dir = File(context.cacheDir, "pdf_toolkit")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getFileName(context: Context, uri: Uri): String {
        var result = "document.pdf"
        if (uri.scheme == "content") {
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index != -1) {
                            result = cursor.getString(index)
                        }
                    }
                }
            } catch (e: Exception) {
                // Fallback
            }
        }
        if (result.isEmpty()) {
            result = uri.lastPathSegment ?: "document.pdf"
        }
        return result
    }

    fun getFileSize(context: Context, uri: Uri): Long {
        var size: Long = 0L
        try {
            if (uri.scheme == "file") {
                val path = uri.path
                if (path != null) {
                    val f = File(path)
                    if (f.exists() && f.isFile) return f.length().coerceAtLeast(0L)
                }
            }
            if (uri.scheme == "content") {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (index != -1 && !cursor.isNull(index)) {
                            val reported = cursor.getLong(index)
                            if (reported > 0L) size = reported
                        }
                    }
                }
            }
            if (size <= 0L) {
                try {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        val stat = pfd.statSize
                        if (stat >= 0L) size = stat
                    }
                } catch (_: Exception) {
                    // Provider may not expose a file descriptor; fall back to stream counting.
                }
            }
            if (size <= 0L) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    val maxCountBytes = 512L * 1024L * 1024L
                    while (total < maxCountBytes) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                    }
                    size = total
                }
            }
        } catch (_: Exception) {
            return 0L
        }
        return size.coerceAtLeast(0L)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt().coerceIn(0, units.size - 1)
        return DecimalFormat("#,##0.#").format(bytes / Math.pow(1024.0, digitGroups.toDouble())) + " " + units[digitGroups]
    }

    private const val MAX_IMAGE_RENDER_DIM = 4000f
    private const val MAX_IMAGES_TO_PDF_DIM = 2048
    private const val MIN_COMPRESS_IMAGE_DIM = 64

    internal fun loadPdfSafely(file: File, password: String = ""): PDDocument {
        if (!file.exists() || file.length() <= 0L) {
            throw IllegalArgumentException("The selected file is empty or could not be read.")
        }
        return try {
            PDDocument.load(file, password, MemoryUsageSetting.setupMixed(24L * 1024L * 1024L))
        } catch (e: InvalidPasswordException) {
            throw IllegalStateException("This PDF is password-protected and cannot be opened without its password.", e)
        } catch (e: IOException) {
            throw IllegalStateException("This file is damaged, invalid, or not a supported PDF.", e)
        } catch (e: IllegalArgumentException) {
            throw IllegalStateException("This file is not a valid PDF document.", e)
        }
    }

    internal fun checkModifyPermission(doc: PDDocument, action: String = "edit this PDF") {
        if (doc.isEncrypted) {
            val perm = doc.currentAccessPermission
            if (perm != null && !perm.canModify()) {
                throw SecurityException(
                    "Editing is restricted on this PDF. The document's security permissions do not allow you to $action."
                )
            }
        }
    }

    internal fun checkAssemblePermission(doc: PDDocument, action: String = "rearrange or extract pages from this PDF") {
        if (doc.isEncrypted) {
            val perm = doc.currentAccessPermission
            if (perm != null && !perm.canAssembleDocument() && !perm.canModify()) {
                throw SecurityException(
                    "Page assembly is restricted on this PDF. The document's security permissions do not allow you to $action."
                )
            }
        }
    }

    internal fun checkExtractPermission(doc: PDDocument, action: String = "extract content from this PDF") {
        if (doc.isEncrypted) {
            val perm = doc.currentAccessPermission
            if (perm != null && !perm.canExtractContent()) {
                throw SecurityException(
                    "Content extraction is restricted on this PDF. The document's security permissions do not allow you to $action."
                )
            }
        }
    }

    suspend fun copyUriToTemp(context: Context, uri: Uri, prefix: String = "input"): File = withContext(Dispatchers.IO) {
        val tempFile = File.createTempFile(prefix, ".pdf", getOutputDir(context))
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Could not open the selected file.")
            stream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (tempFile.length() <= 0L) {
                throw IllegalArgumentException("The selected file is empty or unreadable.")
            }
            tempFile
        } catch (t: Throwable) {
            if (tempFile.exists()) tempFile.delete()
            throw t
        }
    }

    suspend fun getPageCount(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        var count = 0
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    count = renderer.pageCount
                }
            }
        } catch (e: Exception) {
            // fallback via PDFBox
            try {
                val temp = copyUriToTemp(context, uri)
                PDDocument.load(temp).use { doc ->
                    count = doc.numberOfPages
                }
                temp.delete()
            } catch (ex: Exception) {
                ex.printStackTrace()
            }
        }
        count
    }

    suspend fun renderPageThumbnail(
        context: Context,
        uri: Uri,
        pageIndex: Int,
        targetWidth: Int = 300
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex in 0 until renderer.pageCount) {
                        renderer.openPage(pageIndex).use { page ->
                            val scale = targetWidth.toFloat() / page.width.toFloat()
                            val targetHeight = (page.height * scale).toInt().coerceAtLeast(50)
                            val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(AndroidColor.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            return@withContext bitmap
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        null
    }

    suspend fun renderPageThumbnailFromFile(
        file: File,
        pageIndex: Int,
        targetWidth: Int = 300
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex in 0 until renderer.pageCount) {
                        renderer.openPage(pageIndex).use { page ->
                            val scale = targetWidth.toFloat() / page.width.toFloat()
                            val targetHeight = (page.height * scale).toInt().coerceAtLeast(50)
                            val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(AndroidColor.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            return@withContext bitmap
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        null
    }

    // 1. MERGE PDFs
    suspend fun mergePdfs(
        context: Context,
        inputUris: List<Uri>,
        onProgress: (Float, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        initialize(context)
        onProgress(0.1f, "Preparing PDF documents...")
        val outputFile = File(getOutputDir(context), "Merged_${System.currentTimeMillis()}.pdf")
        val merger = PDFMergerUtility()
        merger.destinationFileName = outputFile.absolutePath

        val tempFiles = mutableListOf<File>()
        try {
            inputUris.forEachIndexed { index, uri ->
                val progress = 0.1f + (index.toFloat() / inputUris.size) * 0.7f
                onProgress(progress, "Adding document ${index + 1} of ${inputUris.size}...")
                val tempFile = copyUriToTemp(context, uri, "merge_src_$index")
                tempFiles.add(tempFile)
                merger.addSource(tempFile)
            }
            onProgress(0.85f, "Merging all pages into unified document...")
            merger.mergeDocuments(null)
            onProgress(1.0f, "Merge complete!")
        } finally {
            tempFiles.forEach { it.delete() }
        }
        outputFile
    }

    // 2. SPLIT PDF
    suspend fun splitPdf(
        context: Context,
        inputUri: Uri,
        pageRangeString: String,
        onProgress: (Float, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        initialize(context)
        onProgress(0.1f, "Reading document structure...")
        val tempSource = copyUriToTemp(context, inputUri, "split_src")
        val outputFile = File(getOutputDir(context), "Split_${System.currentTimeMillis()}.pdf")

        try {
            loadPdfSafely(tempSource).use { sourceDoc ->
                val totalPages = sourceDoc.numberOfPages
                val selectedIndices = PageRanges.parse(pageRangeString, totalPages, allowBlank = false)
                if (selectedIndices.isEmpty()) {
                    throw IllegalArgumentException("No valid pages specified for extraction.")
                }

                PDDocument().use { newDoc ->
                    selectedIndices.forEachIndexed { i, pageIdx ->
                        val progress = 0.2f + (i.toFloat() / selectedIndices.size) * 0.7f
                        onProgress(progress, "Extracting page ${pageIdx + 1}...")
                        PageOps.copyPage(newDoc, sourceDoc, pageIdx)
                    }

                    onProgress(0.95f, "Writing split document...")
                    newDoc.save(outputFile)
                }
                onProgress(1.0f, "Split finished!")
            }
        } catch (t: Throwable) {
            if (outputFile.exists()) outputFile.delete()
            throw t
        } finally {
            tempSource.delete()
        }
        outputFile
    }

    // 3. COMPRESS PDF (optimizes embedded images while preserving text, vectors, and links)
    suspend fun compressPdf(
        context: Context,
        inputUri: Uri,
        level: CompressionLevel,
        onProgress: (Float, String) -> Unit
    ): File = compressPdfWithStats(context, inputUri, level, onProgress).file

    suspend fun compressPdfWithStats(
        context: Context,
        inputUri: Uri,
        level: CompressionLevel,
        onProgress: (Float, String) -> Unit
    ): CompressionResult = withContext(Dispatchers.IO) {
        initialize(context)
        onProgress(0.05f, "Loading document...")
        val tempSource = copyUriToTemp(context, inputUri, "compress_src")
        val originalBytes = tempSource.length()
        val outputFile = File(getOutputDir(context), "Compressed_${System.currentTimeMillis()}.pdf")

        var imagesFound = 0
        var imagesOptimized = 0

        try {
            loadPdfSafely(tempSource).use { doc ->
                checkModifyPermission(doc, "compress this PDF")
                val pageCount = doc.numberOfPages
                if (pageCount <= 0) {
                    throw IllegalStateException("This PDF has no pages.")
                }

                val visitedObjects: MutableSet<COSBase> = Collections.newSetFromMap(IdentityHashMap())

                fun streamLengthBytes(img: PDImageXObject): Long {
                    val declared = img.cosObject.length
                    if (declared > 0L) return declared
                    return try {
                        img.cosObject.createRawInputStream().use { raw ->
                            val buf = ByteArray(8192)
                            var total = 0L
                            while (true) {
                                val read = raw.read(buf)
                                if (read <= 0) break
                                total += read
                            }
                            total
                        }
                    } catch (e: Exception) {
                        0L
                    }
                }

                fun optimizeResources(resources: PDResources?, maxTargetPx: Int) {
                    if (resources == null) return
                    val names = resources.xObjectNames?.toList() ?: return
                    for (name in names) {
                        val xObj = try {
                            resources.getXObject(name)
                        } catch (e: Exception) {
                            continue
                        } ?: continue

                        val cos = xObj.cosObject
                        if (!visitedObjects.add(cos)) continue

                        when (xObj) {
                            is PDFormXObject -> {
                                optimizeResources(xObj.resources, maxTargetPx)
                            }
                            is PDImageXObject -> {
                                imagesFound++
                                // Preserve stencils, masks, and soft-masked alpha images unchanged
                                val hasAlphaOrMask = xObj.isStencil ||
                                    xObj.cosObject.containsKey(COSName.SMASK) ||
                                    xObj.cosObject.containsKey(COSName.MASK)
                                if (hasAlphaOrMask) continue
                                if (xObj.width < MIN_COMPRESS_IMAGE_DIM || xObj.height < MIN_COMPRESS_IMAGE_DIM) continue

                                val origLen = streamLengthBytes(xObj)
                                var decoded: Bitmap? = null
                                var scaled: Bitmap? = null
                                try {
                                    decoded = xObj.image ?: continue
                                    val srcMax = max(decoded.width, decoded.height)
                                    val bitmapToEncode = if (srcMax > maxTargetPx && maxTargetPx > 0) {
                                        val ratio = maxTargetPx.toFloat() / srcMax.toFloat()
                                        val newW = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
                                        val newH = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
                                        scaled = Bitmap.createScaledBitmap(decoded, newW, newH, true)
                                        scaled
                                    } else {
                                        decoded
                                    }

                                    // Composite onto white if bitmap has alpha channel so JPEG never turns transparent pixels black
                                    val encodeBitmap = if (bitmapToEncode.hasAlpha()) {
                                        val flat = Bitmap.createBitmap(
                                            bitmapToEncode.width,
                                            bitmapToEncode.height,
                                            Bitmap.Config.ARGB_8888
                                        )
                                        flat.eraseColor(AndroidColor.WHITE)
                                        Canvas(flat).drawBitmap(bitmapToEncode, 0f, 0f, null)
                                        flat
                                    } else {
                                        bitmapToEncode
                                    }

                                    val jpegBytes = try {
                                        val baos = ByteArrayOutputStream()
                                        val ok = encodeBitmap.compress(Bitmap.CompressFormat.JPEG, level.quality, baos)
                                        if (!ok) continue
                                        baos.toByteArray()
                                    } finally {
                                        if (encodeBitmap !== bitmapToEncode) encodeBitmap.recycle()
                                    }

                                    // Only replace when strictly smaller than the original encoded image stream
                                    if (origLen <= 0L || jpegBytes.size.toLong() < origLen) {
                                        val replacement = JPEGFactory.createFromStream(doc, ByteArrayInputStream(jpegBytes))
                                        resources.put(name, replacement)
                                        imagesOptimized++
                                    }
                                } catch (e: OutOfMemoryError) {
                                    // Skip oversized image rather than crashing the entire compression job
                                } catch (e: Exception) {
                                    // Skip exotic/unsupported image encodings while preserving original image intact
                                } finally {
                                    if (scaled != null && scaled !== decoded) scaled.recycle()
                                    decoded?.recycle()
                                }
                            }
                        }
                    }
                }

                for (i in 0 until pageCount) {
                    val progress = 0.1f + (i.toFloat() / pageCount) * 0.8f
                    onProgress(progress, "Optimizing images on page ${i + 1} of $pageCount...")
                    val page = doc.getPage(i)
                    val geo = PageOps.geometry(page)
                    val maxInches = (max(geo.w, geo.h) / 72f).coerceAtLeast(1f)
                    val maxTargetPx = (maxInches * level.targetDpi).roundToInt().coerceIn(400, 3200)
                    optimizeResources(page.resources, maxTargetPx)
                }

                onProgress(0.92f, "Saving document...")
                doc.save(outputFile)
            }

            val candidateSize = outputFile.length()
            val keptOriginal = candidateSize >= originalBytes && originalBytes > 0L
            if (keptOriginal) {
                FileInputStream(tempSource).use { input ->
                    FileOutputStream(outputFile).use { output ->
                        input.copyTo(output)
                    }
                }
            }
            val finalSize = outputFile.length()
            onProgress(1.0f, if (keptOriginal) "Already optimized" else "Compression complete!")
            CompressionResult(
                file = outputFile,
                originalBytes = originalBytes,
                compressedBytes = finalSize,
                imagesFound = imagesFound,
                imagesOptimized = imagesOptimized,
                keptOriginal = keptOriginal
            )
        } catch (t: Throwable) {
            if (outputFile.exists()) outputFile.delete()
            throw t
        } finally {
            tempSource.delete()
        }
    }

    // 4. READ & WRITE METADATA
    suspend fun readMetadata(context: Context, inputUri: Uri): PdfMetadata = withContext(Dispatchers.IO) {
        initialize(context)
        val tempSource = copyUriToTemp(context, inputUri, "meta_read")
        try {
            val sizeFormatted = formatFileSize(tempSource.length())
            loadPdfSafely(tempSource).use { doc ->
                val info: PDDocumentInformation? = doc.documentInformation
                PdfMetadata(
                    title = info?.title.orEmpty(),
                    author = info?.author.orEmpty(),
                    subject = info?.subject.orEmpty(),
                    keywords = info?.keywords.orEmpty(),
                    creator = info?.creator.orEmpty(),
                    producer = info?.producer.orEmpty(),
                    pageCount = doc.numberOfPages,
                    fileSizeFormatted = sizeFormatted
                )
            }
        } finally {
            tempSource.delete()
        }
    }

    suspend fun writeMetadata(
        context: Context,
        inputUri: Uri,
        metadata: PdfMetadata,
        onProgress: (Float, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        initialize(context)
        onProgress(0.2f, "Opening document...")
        val tempSource = copyUriToTemp(context, inputUri, "meta_write")
        val outputFile = File(getOutputDir(context), "Updated_Meta_${System.currentTimeMillis()}.pdf")

        try {
            loadPdfSafely(tempSource).use { doc ->
                checkModifyPermission(doc, "edit metadata on this PDF")
                onProgress(0.5f, "Updating document properties...")
                val info = doc.documentInformation ?: PDDocumentInformation()
                info.title = metadata.title
                info.author = metadata.author
                info.subject = metadata.subject
                info.keywords = metadata.keywords
                info.creator = metadata.creator
                doc.documentInformation = info

                onProgress(0.85f, "Writing changes...")
                doc.save(outputFile)
                onProgress(1.0f, "Metadata updated successfully!")
            }
        } catch (t: Throwable) {
            if (outputFile.exists()) outputFile.delete()
            throw t
        } finally {
            tempSource.delete()
        }
        outputFile
    }

    // 5. CONVERT IMAGES TO PDF (EXIF orientation aware + explicit error reporting)
    internal fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
            else -> return bitmap
        }
        return try {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        } catch (e: OutOfMemoryError) {
            bitmap
        }
    }

    private fun readExifOrientation(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun decodeBitmapEfficiently(context: Context, uri: Uri, maxDim: Int): Pair<Bitmap?, String?> {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return null to "Could not open image file."
            stream.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        } catch (e: Exception) {
            return null to (e.localizedMessage ?: "Unreadable image stream.")
        }

        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            return null to "Unsupported or damaged image format."
        }

        var sampleSize = 1
        val maxSrcDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
        while (maxSrcDim / sampleSize > maxDim) {
            sampleSize *= 2
        }

        // Retry with coarser downsampling if memory is tight
        var attempts = 0
        while (attempts < 4) {
            try {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = if (attempts >= 1) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
                }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
                if (decoded != null) return decoded to null
                return null to "Could not decode image data."
            } catch (e: OutOfMemoryError) {
                sampleSize *= 2
                attempts++
            } catch (e: Exception) {
                return null to (e.localizedMessage ?: "Failed to decode image.")
            }
        }
        return null to "Image is too large to decode into memory."
    }

    suspend fun convertImagesToPdf(
        context: Context,
        imageUris: List<Uri>,
        pageFit: String, // "A4", "FitImage", "Letter"
        onProgress: (Float, String) -> Unit
    ): File = convertImagesToPdfWithStats(context, imageUris, pageFit, onProgress).file

    suspend fun convertImagesToPdfWithStats(
        context: Context,
        imageUris: List<Uri>,
        pageFit: String, // "A4", "FitImage", "Letter"
        onProgress: (Float, String) -> Unit
    ): ImagesToPdfResult = withContext(Dispatchers.IO) {
        if (imageUris.isEmpty()) {
            throw IllegalArgumentException("Select at least one image.")
        }
        onProgress(0.05f, "Preparing images for conversion...")
        val outputFile = File(getOutputDir(context), "Images_${System.currentTimeMillis()}.pdf")
        var pdfDoc: PdfDocument? = null
        val standardWidth = if (pageFit == "Letter") 612 else 595
        val standardHeight = if (pageFit == "Letter") 792 else 842
        val drawPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        var writtenPages = 0
        val skipped = ArrayList<ImageConversionFailure>()

        try {
            imageUris.forEachIndexed { index, uri ->
                val progress = 0.05f + (index.toFloat() / imageUris.size) * 0.85f
                onProgress(progress, "Processing image ${index + 1} of ${imageUris.size}...")
                val displayName = getFileName(context, uri)
                val orientation = readExifOrientation(context, uri)
                val (rawBitmap, failureReason) = decodeBitmapEfficiently(context, uri, MAX_IMAGES_TO_PDF_DIM)
                if (rawBitmap == null) {
                    skipped.add(
                        ImageConversionFailure(
                            position = index + 1,
                            name = displayName,
                            reason = failureReason ?: "Unreadable or unsupported image."
                        )
                    )
                    return@forEachIndexed
                }

                val bitmap = applyExifOrientation(rawBitmap, orientation)
                try {
                    val bw = bitmap.width.coerceAtLeast(1)
                    val bh = bitmap.height.coerceAtLeast(1)
                    val (pageW, pageH) = if (pageFit == "FitImage") {
                        Pair(bw, bh)
                    } else {
                        if (bw > bh) Pair(standardHeight, standardWidth)
                        else Pair(standardWidth, standardHeight)
                    }

                    val doc = pdfDoc ?: PdfDocument().also { pdfDoc = it }
                    writtenPages++
                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, writtenPages).create()
                    val page = doc.startPage(pageInfo)
                    val canvas = page.canvas
                    canvas.drawColor(AndroidColor.WHITE)

                    val scale = minOf(
                        pageW.toFloat() / bw.toFloat(),
                        pageH.toFloat() / bh.toFloat()
                    )
                    val scaledW = bw * scale
                    val scaledH = bh * scale
                    val left = (pageW - scaledW) / 2f
                    val top = (pageH - scaledH) / 2f

                    val destRect = Rect(
                        left.roundToInt(),
                        top.roundToInt(),
                        (left + scaledW).roundToInt(),
                        (top + scaledH).roundToInt()
                    )
                    canvas.drawBitmap(bitmap, null, destRect, drawPaint)
                    doc.finishPage(page)
                } finally {
                    bitmap.recycle()
                }
            }

            val finalDoc = pdfDoc
            if (writtenPages == 0 || finalDoc == null) {
                val summary = skipped.take(3).joinToString("; ") { "${it.name} (${it.reason})" }
                throw IllegalStateException("None of the selected images could be read. $summary")
            }

            onProgress(0.95f, "Generating PDF document...")
            FileOutputStream(outputFile).use { out ->
                finalDoc.writeTo(out)
            }
        } catch (t: Throwable) {
            if (outputFile.exists()) outputFile.delete()
            throw t
        } finally {
            pdfDoc?.close()
        }
        onProgress(1.0f, "PDF conversion complete!")
        ImagesToPdfResult(
            file = outputFile,
            pageCount = writtenPages,
            totalRequested = imageUris.size,
            skippedImages = skipped
        )
    }

    // 6. CONVERT PDF TO IMAGES (supports selected pages, safe filenames, and OOM guards)
    suspend fun convertPdfToImages(
        context: Context,
        inputUri: Uri,
        format: String, // "PNG" or "JPG"
        dpiFactor: Float = 2.0f,
        onProgress: (Float, String) -> Unit
    ): List<File> = convertPdfToImages(
        context = context,
        inputUri = inputUri,
        format = format,
        dpiFactor = dpiFactor,
        baseName = "Page",
        selectedPageIndices = null,
        onProgress = onProgress
    )

    suspend fun convertPdfToImages(
        context: Context,
        inputUri: Uri,
        format: String, // "PNG" or "JPG"
        dpiFactor: Float = 2.083f, // 150 DPI / 72 pt
        baseName: String = "Page",
        selectedPageIndices: List<Int>? = null,
        onProgress: (Float, String) -> Unit
    ): List<File> = withContext(Dispatchers.IO) {
        val outDir = File(getOutputDir(context), "pdf_images_${System.currentTimeMillis()}").apply { mkdirs() }
        val outputImages = mutableListOf<File>()
        val safeBase = FileUtils.safeName(FileUtils.baseNameOf(baseName)).take(48)
        val isPng = format.uppercase() == "PNG"
        val ext = if (isPng) "png" else "jpg"
        val compressFormat = if (isPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val quality = if (isPng) 100 else 92

        try {
            val pfd = context.contentResolver.openFileDescriptor(inputUri, "r")
                ?: throw IllegalStateException("Could not open PDF file.")
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val pageCount = renderer.pageCount
                    if (pageCount <= 0) {
                        throw IllegalStateException("This PDF has no pages.")
                    }
                    val indices = selectedPageIndices?.distinct() ?: (0 until pageCount).toList()
                    if (indices.isEmpty()) {
                        throw IllegalArgumentException("Select at least one page to export.")
                    }
                    val invalid = indices.firstOrNull { it !in 0 until pageCount }
                    if (invalid != null) {
                        throw IllegalArgumentException("Page ${invalid + 1} is outside this document (1-$pageCount).")
                    }
                    val digits = pageCount.toString().length.coerceAtLeast(2)

                    indices.forEachIndexed { pos, pageIdx ->
                        val progress = 0.08f + (pos.toFloat() / indices.size) * 0.87f
                        onProgress(progress, "Rendering page ${pageIdx + 1} (${pos + 1} of ${indices.size})...")

                        renderer.openPage(pageIdx).use { page ->
                            val rawW = (page.width.coerceAtLeast(1) * dpiFactor).roundToInt().coerceAtLeast(1)
                            val rawH = (page.height.coerceAtLeast(1) * dpiFactor).roundToInt().coerceAtLeast(1)
                            val cap = minOf(1f, MAX_IMAGE_RENDER_DIM / max(rawW, rawH).toFloat())
                            val targetW = (rawW * cap).roundToInt().coerceAtLeast(1)
                            val targetH = (rawH * cap).roundToInt().coerceAtLeast(1)

                            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            try {
                                bitmap.eraseColor(AndroidColor.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                val numStr = (pageIdx + 1).toString().padStart(digits, '0')
                                val imgFile = File(outDir, "${safeBase}_page_${numStr}.$ext")
                                val saved = FileOutputStream(imgFile).use { out ->
                                    bitmap.compress(compressFormat, quality, out)
                                }
                                if (!saved || imgFile.length() <= 0L) {
                                    throw IllegalStateException("Failed to save image for page ${pageIdx + 1}.")
                                }
                                outputImages.add(imgFile)
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            outDir.deleteRecursively()
            throw t
        }

        onProgress(1.0f, "Exported ${outputImages.size} ${if (outputImages.size == 1) "image" else "images"}!")
        outputImages
    }

    /** Packages multiple exported files into a single ZIP archive in cache. */
    suspend fun zipFiles(
        context: Context,
        files: List<File>,
        zipBaseName: String
    ): File = withContext(Dispatchers.IO) {
        if (files.isEmpty()) {
            throw IllegalArgumentException("No files available to archive.")
        }
        val zipFile = FileUtils.newFile(context, FileUtils.baseNameOf(zipBaseName), "zip")
        try {
            val usedNames = HashSet<String>()
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                val buffer = ByteArray(8192)
                for (file in files) {
                    if (!file.exists()) continue
                    var entryName = file.name
                    if (!usedNames.add(entryName)) {
                        val base = FileUtils.baseNameOf(entryName)
                        val ext = FileUtils.extensionOf(entryName)
                        var c = 2
                        while (!usedNames.add(if (ext.isNotEmpty()) "${base}_$c.$ext" else "${base}_$c")) {
                            c++
                        }
                        entryName = if (ext.isNotEmpty()) "${base}_$c.$ext" else "${base}_$c"
                    }
                    zos.putNextEntry(ZipEntry(entryName))
                    FileInputStream(file).use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            zos.write(buffer, 0, read)
                        }
                    }
                    zos.closeEntry()
                }
            }
        } catch (t: Throwable) {
            if (zipFile.exists()) zipFile.delete()
            throw t
        }
        zipFile
    }

    // 7. ORGANIZE / REORDER PAGES (uses shared PageOps.copyPage)
    suspend fun organizePages(
        context: Context,
        inputUri: Uri,
        pageItems: List<PageItem>,
        onProgress: (Float, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        initialize(context)
        onProgress(0.1f, "Loading pages...")
        val tempSource = copyUriToTemp(context, inputUri, "organize_src")
        val outputFile = File(getOutputDir(context), "Organized_${System.currentTimeMillis()}.pdf")

        try {
            loadPdfSafely(tempSource).use { sourceDoc ->
                val selected = pageItems.filter { it.isSelected }
                if (selected.isEmpty()) {
                    throw IllegalArgumentException("At least one page must remain in the document.")
                }

                PDDocument().use { newDoc ->
                    selected.forEachIndexed { index, item ->
                        val progress = 0.2f + (index.toFloat() / selected.size) * 0.7f
                        onProgress(progress, "Reordering page ${index + 1} of ${selected.size}...")
                        PageOps.copyPage(newDoc, sourceDoc, item.pageIndex, item.rotationDegrees)
                    }

                    onProgress(0.95f, "Saving organized document...")
                    newDoc.save(outputFile)
                }
                onProgress(1.0f, "Document reorganized successfully!")
            }
        } catch (t: Throwable) {
            if (outputFile.exists()) outputFile.delete()
            throw t
        } finally {
            tempSource.delete()
        }
        outputFile
    }

    // 8. ADD PAGE NUMBERS (vector PDF text overlay — preserves searchable text, links & vectors, handles rotation)
    suspend fun addPageNumbers(
        context: Context,
        inputUri: Uri,
        format: PageNumberFormat,
        position: PageNumberPosition,
        startFromPage: Int = 1,
        fontSizePt: Float = 11f,
        onProgress: (Float, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        initialize(context)
        onProgress(0.08f, "Loading document...")
        val tempSource = copyUriToTemp(context, inputUri, "num_src")
        val outputFile = File(getOutputDir(context), "Numbered_${System.currentTimeMillis()}.pdf")

        try {
            loadPdfSafely(tempSource).use { doc ->
                checkModifyPermission(doc, "add page numbers to this PDF")
                val totalPages = doc.numberOfPages
                if (totalPages <= 0) {
                    throw IllegalStateException("This PDF has no pages.")
                }
                if (startFromPage !in 1..totalPages) {
                    throw IllegalArgumentException(
                        "Start page ($startFromPage) must be between 1 and $totalPages."
                    )
                }

                val font = PDType1Font.HELVETICA
                val safeFontSize = fontSizePt.coerceIn(6f, 72f)
                val numberedTotal = totalPages - (startFromPage - 1)
                val margin = 24f

                for (i in 0 until totalPages) {
                    val progress = 0.1f + (i.toFloat() / totalPages) * 0.85f
                    onProgress(progress, "Numbering page ${i + 1} of $totalPages...")

                    val pageNumDisplay = (i + 1) - (startFromPage - 1)
                    if (pageNumDisplay < 1) continue

                    val text = format.template
                        .replace("{n}", pageNumDisplay.toString())
                        .replace("{total}", numberedTotal.toString())

                    val page = doc.getPage(i)
                    val geo = PageOps.geometry(page)
                    val textWidth = font.getStringWidth(text) / 1000f * safeFontSize

                    val x = when (position) {
                        PageNumberPosition.TOP_LEFT, PageNumberPosition.BOTTOM_LEFT -> margin
                        PageNumberPosition.TOP_CENTER, PageNumberPosition.BOTTOM_CENTER -> (geo.w - textWidth) / 2f
                        PageNumberPosition.TOP_RIGHT, PageNumberPosition.BOTTOM_RIGHT -> geo.w - margin - textWidth
                    }
                    val y = when (position) {
                        PageNumberPosition.TOP_LEFT, PageNumberPosition.TOP_CENTER, PageNumberPosition.TOP_RIGHT ->
                            geo.h - margin - safeFontSize * 0.8f
                        PageNumberPosition.BOTTOM_LEFT, PageNumberPosition.BOTTOM_CENTER, PageNumberPosition.BOTTOM_RIGHT ->
                            margin
                    }

                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        cs.saveGraphicsState()
                        cs.transform(PdfMatrix(geo.a, geo.b, geo.c, geo.d, geo.e, geo.f))
                        cs.beginText()
                        cs.setFont(font, safeFontSize)
                        cs.setNonStrokingColor(0.28f, 0.28f, 0.28f)
                        cs.newLineAtOffset(x, y)
                        cs.showText(text)
                        cs.endText()
                        cs.restoreGraphicsState()
                    }
                }

                onProgress(0.96f, "Saving numbered document...")
                doc.save(outputFile)
                onProgress(1.0f, "Page numbers added!")
            }
        } catch (t: Throwable) {
            if (outputFile.exists()) outputFile.delete()
            throw t
        } finally {
            tempSource.delete()
        }
        outputFile
    }

    suspend fun saveFileToDestination(context: Context, sourceFile: File, destinationUri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(destinationUri)?.use { out ->
            sourceFile.inputStream().use { input ->
                input.copyTo(out)
            }
        }
    }
}
