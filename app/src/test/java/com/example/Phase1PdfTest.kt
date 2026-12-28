package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.engine.PageOps
import com.example.engine.PageRanges
import com.example.engine.PdfEngine
import com.example.model.CompressionLevel
import com.example.model.PageItem
import com.example.model.PageNumberFormat
import com.example.model.PageNumberPosition
import com.example.model.PdfMetadata
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase1PdfTest {

    private lateinit var context: Context
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PdfEngine.initialize(context)
        tempDir = File(context.cacheDir, "phase1_tests_${System.nanoTime()}").apply { mkdirs() }
    }

    // -------------------------------------------------------------------------
    // Helpers: create real PDFs on disk using PDFBox
    // -------------------------------------------------------------------------

    private fun createTextPdf(
        name: String,
        pages: List<Triple<String, PDRectangle, Int>>
    ): File {
        val file = File(tempDir, name)
        PDDocument().use { doc ->
            for ((text, rect, rotation) in pages) {
                val page = PDPage(rect)
                page.rotation = rotation
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 14f)
                    cs.newLineAtOffset(50f, rect.height - 80f)
                    cs.showText(text)
                    cs.endText()
                }
            }
            doc.save(file)
        }
        return file
    }

    /** Builds a PDF whose MediaBox & Resources live on the parent /Pages node (inherited). */
    private fun createInheritedResourcesPdf(name: String): File {
        val file = File(tempDir, name)
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle(420f, 595f))
            doc.addPage(page)

            // Attach font resource to parent /Pages dictionary and remove it from the leaf page
            val parentDict = page.cosObject.getDictionaryObject(COSName.PARENT) as COSDictionary
            val inheritedResources = PDResources()
            inheritedResources.put(COSName.getPDFName("F1"), PDType1Font.HELVETICA)
            parentDict.setItem(COSName.RESOURCES, inheritedResources.cosObject)
            parentDict.setItem(COSName.MEDIA_BOX, PDRectangle(420f, 595f).cosArray)

            page.cosObject.removeItem(COSName.RESOURCES)
            page.cosObject.removeItem(COSName.MEDIA_BOX)

            // Write raw content stream referencing inherited font /F1
            val stream = doc.document.createCOSStream()
            stream.createOutputStream().use { out ->
                out.write("BT /F1 16 Tf 40 500 Td (Inherited Resource Page) Tj ET".toByteArray(Charsets.US_ASCII))
            }
            page.cosObject.setItem(COSName.CONTENTS, stream)

            doc.save(file)
        }
        return file
    }

    private fun extractPageText(file: File, page1Based: Int): String {
        PDDocument.load(file).use { doc ->
            val stripper = PDFTextStripper().apply {
                startPage = page1Based
                endPage = page1Based
            }
            return stripper.getText(doc)
        }
    }

    private fun assertThrowsMessage(expectedFragment: String, block: () -> Unit) {
        try {
            block()
            fail("Expected exception containing '$expectedFragment', but no exception was thrown.")
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            assertTrue(
                "Expected error containing '$expectedFragment', got: '$msg'",
                msg.contains(expectedFragment, ignoreCase = true)
            )
        }
    }

    // -------------------------------------------------------------------------
    // 6. Split PDF Validation (PageRanges)
    // -------------------------------------------------------------------------

    @Test
    fun pageRanges_validInputs() {
        assertEquals(listOf(0, 1, 2, 4), PageRanges.parse("1-3, 5", 10, allowBlank = false))
        assertEquals(listOf(0, 2, 1), PageRanges.parse("1, 3, 2, 1", 5, allowBlank = false))
        assertEquals(listOf(7, 8, 9), PageRanges.parse("8-", 10, allowBlank = false))
        assertEquals(listOf(0, 9), PageRanges.parse("first, last", 10, allowBlank = false))
        assertEquals(listOf(0, 1, 2), PageRanges.parse("", 3, allowBlank = true))
        assertEquals("1-3, 5", PageRanges.describe(listOf(4, 0, 2, 1)))
    }

    @Test
    fun pageRanges_rejectsInvalidMalformedReversedAndOutOfRange() {
        assertThrowsMessage("not a valid page") { PageRanges.parse("1, abc, 9", 10, allowBlank = false) }
        assertThrowsMessage("not a valid page") { PageRanges.parse("abc", 10, allowBlank = false) }
        assertThrowsMessage("Enter at least one") { PageRanges.parse("   ", 10, allowBlank = false) }
        assertThrowsMessage("empty entry") { PageRanges.parse("1,,3", 10, allowBlank = false) }
        assertThrowsMessage("reversed") { PageRanges.parse("5-2", 10, allowBlank = false) }
        assertThrowsMessage("start at 1") { PageRanges.parse("0", 10, allowBlank = false) }
        assertThrowsMessage("not a valid page range") { PageRanges.parse("-2", 10, allowBlank = false) }
        assertThrowsMessage("outside this document") { PageRanges.parse("1-99", 10, allowBlank = false) }
        assertThrowsMessage("outside this document") { PageRanges.parse("99", 10, allowBlank = false) }
        assertThrowsMessage("not a valid page range") { PageRanges.parse("1-2-3", 10, allowBlank = false) }
        assertThrowsMessage("no pages") { PageRanges.parse("1", 0, allowBlank = false) }
    }

    // -------------------------------------------------------------------------
    // 5. Shared PDF Page Copying (dimensions, cropBox, rotation, inherited resources)
    // -------------------------------------------------------------------------

    @Test
    fun copyPage_preservesDimensionsCropBoxRotationAndInheritedResources() {
        val mixedSrc = createTextPdf(
            "mixed_src.pdf",
            listOf(
                Triple("Page One Portrait", PDRectangle.A4, 0),
                Triple("Page Two Rotated 90", PDRectangle.LETTER, 90),
                Triple("Page Three Rotated 270", PDRectangle(500f, 700f), 270)
            )
        )
        // Set explicit CropBox on page 2 to verify preservation
        PDDocument.load(mixedSrc).use { d ->
            d.getPage(1).cropBox = PDRectangle(20f, 30f, 550f, 700f)
            d.save(mixedSrc)
        }

        val copiedFile = File(tempDir, "copied_mixed.pdf")
        PDDocument.load(mixedSrc).use { src ->
            PDDocument().use { dst ->
                PageOps.copyPage(dst, src, 2) // 270°
                PageOps.copyPage(dst, src, 1, rotationDelta = 90) // 90 + 90 = 180°
                dst.save(copiedFile)
            }
        }

        PDDocument.load(copiedFile).use { out ->
            assertEquals(2, out.numberOfPages)
            val p0 = out.getPage(0)
            assertEquals(500f, p0.mediaBox.width, 0.5f)
            assertEquals(700f, p0.mediaBox.height, 0.5f)
            assertEquals(270, p0.rotation)

            val p1 = out.getPage(1)
            assertEquals(PDRectangle.LETTER.width, p1.mediaBox.width, 0.5f)
            assertEquals(20f, p1.cropBox.lowerLeftX, 0.5f)
            assertEquals(30f, p1.cropBox.lowerLeftY, 0.5f)
            assertEquals(550f, p1.cropBox.width, 0.5f)
            assertEquals(700f, p1.cropBox.height, 0.5f)
            assertEquals(180, p1.rotation)
        }
        // PDFTextStripper splits text drawn sideways on 90°/270° rotated pages across lines
        val cp1 = extractPageText(copiedFile, 1).replace(Regex("[\\r\\n]+"), "")
        val cp2 = extractPageText(copiedFile, 2).replace(Regex("[\\r\\n]+"), "")
        assertTrue("Expected 'Page Three Rotated 270', got: <$cp1>", cp1.contains("Page Three Rotated 270"))
        assertTrue("Expected 'Page Two Rotated 90', got: <$cp2>", cp2.contains("Page Two Rotated 90"))

        // Verify inherited /MediaBox and /Resources are copied intact (no blank pages)
        val inheritedSrc = createInheritedResourcesPdf("inherited.pdf")
        val inheritedOut = File(tempDir, "inherited_out.pdf")
        PDDocument.load(inheritedSrc).use { src ->
            PDDocument().use { dst ->
                PageOps.copyPage(dst, src, 0)
                dst.save(inheritedOut)
            }
        }
        PDDocument.load(inheritedOut).use { out ->
            assertEquals(1, out.numberOfPages)
            assertEquals(420f, out.getPage(0).mediaBox.width, 0.5f)
            assertEquals(595f, out.getPage(0).mediaBox.height, 0.5f)
            assertTrue(out.getPage(0).resources != null)
        }
        assertTrue(extractPageText(inheritedOut, 1).contains("Inherited Resource Page"))
    }

    @Test
    fun splitAndOrganize_useSharedCopyAndRejectBadRanges() = runBlocking {
        val src = createTextPdf(
            "split_src.pdf",
            listOf(
                Triple("Alpha Content", PDRectangle.A4, 0),
                Triple("Beta Content", PDRectangle.LETTER, 90),
                Triple("Gamma Content", PDRectangle.A4, 0)
            )
        )

        val splitFile = PdfEngine.splitPdf(context, Uri.fromFile(src), "3, 1") { _, _ -> }
        PDDocument.load(splitFile).use { assertEquals(2, it.numberOfPages) }
        assertTrue(extractPageText(splitFile, 1).contains("Gamma Content"))
        assertTrue(extractPageText(splitFile, 2).contains("Alpha Content"))

        try {
            PdfEngine.splitPdf(context, Uri.fromFile(src), "1, abc, 9") { _, _ -> }
            fail("Expected splitPdf to reject malformed range")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("not a valid page", ignoreCase = true))
        }

        val items = listOf(
            PageItem(pageIndex = 1, originalPageNumber = 2, rotationDegrees = 90, isSelected = true),
            PageItem(pageIndex = 0, originalPageNumber = 1, rotationDegrees = 0, isSelected = false), // deleted
            PageItem(pageIndex = 2, originalPageNumber = 3, rotationDegrees = 0, isSelected = true)
        )
        val organized = PdfEngine.organizePages(context, Uri.fromFile(src), items) { _, _ -> }
        PDDocument.load(organized).use { doc ->
            assertEquals(2, doc.numberOfPages)
            assertEquals(180, doc.getPage(0).rotation) // 90 original + 90 delta
        }
        assertTrue(extractPageText(organized, 1).contains("Beta Content"))
        assertTrue(extractPageText(organized, 2).contains("Gamma Content"))
    }

    // -------------------------------------------------------------------------
    // 2. PDF Page Numbers (vector overlay, exact font size, searchable text, rotated page)
    // -------------------------------------------------------------------------

    @Test
    fun addPageNumbers_preservesSearchableTextAndUsesExactFontSize() = runBlocking {
        val src = createTextPdf(
            "num_src.pdf",
            listOf(
                Triple("Cover Sheet Title", PDRectangle.A4, 0),
                Triple("Body Page Rotated", PDRectangle.A4, 90),
                Triple("Final Summary Page", PDRectangle.A4, 0)
            )
        )

        val out = PdfEngine.addPageNumbers(
            context = context,
            inputUri = Uri.fromFile(src),
            format = PageNumberFormat.PAGE_N_OF_TOTAL,
            position = PageNumberPosition.BOTTOM_CENTER,
            startFromPage = 2,
            fontSizePt = 11f,
            onProgress = { _, _ -> }
        )

        val p1 = extractPageText(out, 1)
        val p2 = extractPageText(out, 2)
        val p3 = extractPageText(out, 3)

        // Original text stays searchable (not rasterized)
        assertTrue(p1.contains("Cover Sheet Title"))
        assertFalse("Cover page must be skipped", p1.contains("Page 1 of 2"))

        // Original unrotated text on the 90°-rotated page stays searchable (stripped across lines by PDFTextStripper)
        val p2Normalized = p2.replace(Regex("[\\r\\n]+"), "")
        assertTrue("Expected 'Body Page Rotated' on p2, got: <$p2Normalized>", p2Normalized.contains("Body Page Rotated"))
        // The stamped page number itself MUST be upright on a single horizontal line!
        assertTrue("Page 2 should be numbered upright as 'Page 1 of 2', got: <$p2>", p2.contains("Page 1 of 2"))

        assertTrue("Expected 'Final Summary Page' on p3, got: <$p3>", p3.contains("Final Summary Page"))
        assertTrue("Page 3 should be numbered as 2 of 2, got: <$p3>", p3.contains("Page 2 of 2"))

        // Verify content stream uses exact 11pt font size (not 1.5x = 16.5pt)
        PDDocument.load(out).use { doc ->
            val rawStreams = doc.getPage(1).contentStreams.asSequence().joinToString("\n") {
                it.createInputStream().use { stream -> stream.readBytes().toString(Charsets.ISO_8859_1) }
            }
            assertTrue("Expected '11 Tf' in overlay content stream", rawStreams.contains("11 Tf"))
            assertFalse("Oversized 16.5 Tf bug must not be present", rawStreams.contains("16.5 Tf"))
        }

        // Invalid startFromPage rejected
        try {
            PdfEngine.addPageNumbers(
                context = context,
                inputUri = Uri.fromFile(src),
                format = PageNumberFormat.ONLY_N,
                position = PageNumberPosition.BOTTOM_CENTER,
                startFromPage = 9,
                onProgress = { _, _ -> }
            )
            fail("Expected invalid startFromPage to throw")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("between 1 and 3", ignoreCase = true))
        }
    }

    // -------------------------------------------------------------------------
    // 3. PDF Compression (never rasterizes text, never inflates size)
    // -------------------------------------------------------------------------

    @Test
    fun compressPdf_textOnlyKeepsOriginalAndPreservesSearchableText() = runBlocking {
        val src = createTextPdf(
            "text_only.pdf",
            listOf(Triple("Keep This Vector Text Searchable", PDRectangle.A4, 0))
        )
        val origSize = src.length()

        val result = PdfEngine.compressPdfWithStats(
            context = context,
            inputUri = Uri.fromFile(src),
            level = CompressionLevel.STRONG,
            onProgress = { _, _ -> }
        )

        assertEquals(0, result.imagesFound)
        assertTrue("Text-only PDF must not be inflated", result.compressedBytes <= origSize)
        assertTrue("Text-only PDF should report keptOriginal when size cannot shrink", result.keptOriginal)
        assertEquals(0, result.savedPercent)
        assertTrue(extractPageText(result.file, 1).contains("Keep This Vector Text Searchable"))
    }

    @Test
    fun compressPdf_optimizesEmbeddedImageWithoutDestroyingText() = runBlocking {
        val src = File(tempDir, "with_large_image.pdf")
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)

            // Build a 1600x1600 noisy ARGB bitmap embedded losslessly (huge FlateDecode stream)
            val bmp = Bitmap.createBitmap(1200, 1200, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(1200 * 1200)
            for (y in 0 until 1200) {
                val base = y * 1200
                for (x in 0 until 1200) {
                    val r = (x * 3 + y * 5) and 0xFF
                    val g = (x * 7 + y * 2) and 0xFF
                    val b = (x * 11 + y * 13) and 0xFF
                    pixels[base + x] = Color.rgb(r, g, b)
                }
            }
            bmp.setPixels(pixels, 0, 1200, 0, 0, 1200, 1200)

            val imgXObj = LosslessFactory.createFromImage(doc, bmp)
            bmp.recycle()

            PDPageContentStream(doc, page).use { cs ->
                cs.drawImage(imgXObj, 50f, 350f, 400f, 400f)
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 14f)
                cs.newLineAtOffset(50f, 200f)
                cs.showText("Embedded Image Caption Preserved")
                cs.endText()
            }
            doc.save(src)
        }

        val result = PdfEngine.compressPdfWithStats(
            context = context,
            inputUri = Uri.fromFile(src),
            level = CompressionLevel.STANDARD,
            onProgress = { _, _ -> }
        )

        assertEquals(1, result.imagesFound)
        assertTrue(
            "Compressed output must never exceed original size (${result.compressedBytes} vs ${result.originalBytes})",
            result.compressedBytes <= result.originalBytes
        )
        assertTrue(extractPageText(result.file, 1).contains("Embedded Image Caption Preserved"))
    }

    // -------------------------------------------------------------------------
    // 4. PDF Metadata (valid round-trip, password-protected, damaged, empty)
    // -------------------------------------------------------------------------

    @Test
    fun metadata_roundTripAndSafeErrorHandling() = runBlocking {
        val valid = createTextPdf("meta_valid.pdf", listOf(Triple("Meta Test", PDRectangle.A4, 0)))
        val updated = PdfEngine.writeMetadata(
            context = context,
            inputUri = Uri.fromFile(valid),
            metadata = PdfMetadata(
                title = "Phase 1 Report",
                author = "QA Engineer",
                subject = "Reliability",
                keywords = "pdf, test",
                creator = "PDF Toolkit"
            ),
            onProgress = { _, _ -> }
        )
        val readBack = PdfEngine.readMetadata(context, Uri.fromFile(updated))
        assertEquals("Phase 1 Report", readBack.title)
        assertEquals("QA Engineer", readBack.author)
        assertEquals("Reliability", readBack.subject)
        assertEquals("pdf, test", readBack.keywords)
        assertEquals(1, readBack.pageCount)

        // Password-protected PDF
        val locked = File(tempDir, "meta_locked.pdf")
        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle.A4))
            val policy = StandardProtectionPolicy("owner", "secret", AccessPermission())
            policy.encryptionKeyLength = 128
            doc.protect(policy)
            doc.save(locked)
        }
        try {
            PdfEngine.readMetadata(context, Uri.fromFile(locked))
            fail("Expected password-protected PDF error")
        } catch (e: Exception) {
            assertTrue(e.message.orEmpty().contains("password", ignoreCase = true))
        }

        // Corrupt / non-PDF bytes
        val corrupt = File(tempDir, "meta_corrupt.pdf")
        FileOutputStream(corrupt).use { it.write("this is not a pdf file".toByteArray()) }
        try {
            PdfEngine.readMetadata(context, Uri.fromFile(corrupt))
            fail("Expected corrupt PDF error")
        } catch (e: Exception) {
            assertTrue(
                e.message.orEmpty().contains("damaged", ignoreCase = true) ||
                    e.message.orEmpty().contains("invalid", ignoreCase = true)
            )
        }

        // Empty file
        val empty = File(tempDir, "meta_empty.pdf").apply { createNewFile() }
        try {
            PdfEngine.readMetadata(context, Uri.fromFile(empty))
            fail("Expected empty PDF error")
        } catch (e: Exception) {
            assertTrue(e.message.orEmpty().contains("empty", ignoreCase = true))
        }
    }

    // -------------------------------------------------------------------------
    // 7. Images to PDF (EXIF orientation transform & skipped unreadable reporting)
    // -------------------------------------------------------------------------

    @Test
    fun imagesToPdf_exifOrientationHelperRotatesDimensionsForAllOrientations() {
        val quarterTurns = listOf(
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_TRANSVERSE
        )
        for (orientation in quarterTurns) {
            val landscape = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
            val result = PdfEngine.applyExifOrientation(landscape, orientation)
            assertEquals("Orientation $orientation should swap width", 40, result.width)
            assertEquals("Orientation $orientation should swap height", 80, result.height)
            result.recycle()
        }

        val sameDims = listOf(
            ExifInterface.ORIENTATION_NORMAL,
            ExifInterface.ORIENTATION_ROTATE_180,
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL,
            ExifInterface.ORIENTATION_FLIP_VERTICAL
        )
        for (orientation in sameDims) {
            val landscape = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
            val result = PdfEngine.applyExifOrientation(landscape, orientation)
            assertEquals("Orientation $orientation should keep width", 80, result.width)
            assertEquals("Orientation $orientation should keep height", 40, result.height)
            result.recycle()
        }
    }

    @Test
    fun imagesToPdf_rejectsEmptyAndAllInvalidInputsClearly() = runBlocking {
        try {
            PdfEngine.convertImagesToPdfWithStats(
                context = context,
                imageUris = emptyList(),
                pageFit = "A4",
                onProgress = { _, _ -> }
            )
            fail("Expected error when no images are selected")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("at least one image", ignoreCase = true))
        }

        val missingFile = File(tempDir, "missing_photo.jpg")

        // Unreadable/missing image URI triggers real openInputStream failure even under Robolectric
        try {
            PdfEngine.convertImagesToPdfWithStats(
                context = context,
                imageUris = listOf(Uri.fromFile(missingFile)),
                pageFit = "A4",
                onProgress = { _, _ -> }
            )
            fail("Expected error when all images are unreadable")
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            assertTrue("Expected clear error message, got: $msg", msg.contains("None of the selected images", ignoreCase = true))
            assertTrue("Expected failed filename in error, got: $msg", msg.contains("missing_photo.jpg", ignoreCase = true))
        }
    }

    // -------------------------------------------------------------------------
    // 1. PDF to Images ZIP packaging
    // -------------------------------------------------------------------------

    @Test
    fun zipFiles_createsValidArchiveWithUniqueEntries() = runBlocking {
        val f1 = File(tempDir, "Report_page_01.png").apply { writeBytes("png-one".toByteArray()) }
        val f2 = File(tempDir, "Report_page_02.png").apply { writeBytes("png-two".toByteArray()) }
        val dupDir = File(tempDir, "dup").apply { mkdirs() }
        val f3 = File(dupDir, "Report_page_01.png").apply { writeBytes("png-dup".toByteArray()) }

        val zip = PdfEngine.zipFiles(context, listOf(f1, f2, f3), "Report_images")
        assertTrue(zip.exists() && zip.length() > 0L)

        val entries = mutableMapOf<String, String>()
        ZipInputStream(zip.inputStream()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
            }
        }
        assertEquals(3, entries.size)
        assertEquals("png-one", entries["Report_page_01.png"])
        assertEquals("png-two", entries["Report_page_02.png"])
        assertEquals("png-dup", entries["Report_page_01_2.png"])
    }
}
