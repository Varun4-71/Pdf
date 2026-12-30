package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.example.engine.BackgroundSpec
import com.example.engine.ConvertRouter
import com.example.engine.HeaderFooterSpec
import com.example.engine.ImageInput
import com.example.engine.ImagePdfOptions
import com.example.engine.OutputFile
import com.example.engine.PageOps
import com.example.engine.PdfCreators
import com.example.engine.PdfEngine
import com.example.engine.WatermarkSpec
import com.example.model.FileKind
import com.example.model.OperationKind
import com.example.model.PageSizePreset
import com.example.model.ProcessState
import com.example.ui.components.OutputMetadataFormatter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5DTest {

    private lateinit var context: Context
    private lateinit var samplePdf: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PdfEngine.initialize(context)
        samplePdf = createSamplePdf("nexus_5d_sample.pdf", 4)
    }

    private fun createSamplePdf(name: String, pages: Int): File {
        val file = File(context.cacheDir, name)
        PDDocument().use { doc ->
            doc.documentInformation.title = "Nexus Phase 5D Test"
            doc.documentInformation.author = "QA"
            for (i in 1..pages) {
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 12f)
                    cs.newLineAtOffset(72f, 720f)
                    cs.showText("Hello Nexus Page $i")
                    cs.endText()
                }
            }
            doc.save(file)
        }
        return file
    }

    private fun assertMonotonicProgress(recorded: List<Float>, label: String) {
        assertTrue("$label should emit at least one progress event", recorded.isNotEmpty())
        var prev = -1f
        for (value in recorded) {
            assertTrue("$label emitted non-finite progress: $value", value.isFinite())
            assertTrue("$label progress out of [0,1]: $value", value in 0f..1f)
            assertTrue("$label progress decreased from $prev to $value", value >= prev)
            prev = value
        }
        assertEquals("$label should finish at 1.0f", 1f, recorded.last(), 0.001f)
    }

    private fun readText(file: File): String = PDDocument.load(file).use { doc ->
        PDFTextStripper().getText(doc)
    }

    private fun pdfBoxPageCount(file: File): Int = PDDocument.load(file).use { it.numberOfPages }

    @Test
    fun processState_distinguishesDeterminateAndIndeterminateSafely() {
        val indet = ProcessState.Processing.indeterminate("Starting", OperationKind.CONVERT)
        assertTrue(indet.isIndeterminate)
        assertNull(indet.clampedProgress)
        assertEquals(OperationKind.CONVERT, indet.kind)

        val nanState = ProcessState.Processing.determinate(Float.NaN, "Working", OperationKind.COMPRESS)
        assertTrue(nanState.isIndeterminate)
        assertNull(nanState.clampedProgress)

        val infState = ProcessState.Processing.determinate(Float.POSITIVE_INFINITY, "Working", OperationKind.MERGE)
        assertTrue(infState.isIndeterminate)
        assertNull(infState.clampedProgress)

        val clampedLow = ProcessState.Processing.determinate(-0.5f, "Working", OperationKind.SPLIT)
        assertFalse(clampedLow.isIndeterminate)
        assertEquals(0f, clampedLow.clampedProgress!!, 0.001f)

        val clampedHigh = ProcessState.Processing.determinate(1.75f, "Done", OperationKind.BATCH)
        assertFalse(clampedHigh.isIndeterminate)
        assertEquals(1f, clampedHigh.clampedProgress!!, 0.001f)
    }

    @Test
    fun operationKind_coversAllNineWorkflowsWithLabels() {
        val kinds = OperationKind.values().toSet()
        assertEquals(9, kinds.size)
        val expected = setOf(
            OperationKind.CONVERT,
            OperationKind.COMPRESS,
            OperationKind.MERGE,
            OperationKind.SPLIT,
            OperationKind.ORGANIZE,
            OperationKind.PAGE_OPS,
            OperationKind.IMAGE_TO_PDF,
            OperationKind.PDF_TO_IMAGES,
            OperationKind.BATCH
        )
        assertEquals(expected, kinds)
        for (kind in kinds) {
            assertTrue("Label blank for $kind", kind.label.isNotBlank())
        }
    }

    @Test
    fun convertRouter_reportsHonestDeterminateCapability() {
        assertTrue(ConvertRouter.supportsDeterminateProgress(FileKind.IMAGE))
        assertTrue(ConvertRouter.supportsDeterminateProgress(FileKind.TEXT))
        assertFalse(ConvertRouter.supportsDeterminateProgress(FileKind.WORD))
        assertFalse(ConvertRouter.supportsDeterminateProgress(FileKind.EXCEL))
        assertFalse(ConvertRouter.supportsDeterminateProgress(FileKind.POWERPOINT))
        assertFalse(ConvertRouter.supportsDeterminateProgress(FileKind.PDF))
        assertFalse(ConvertRouter.supportsDeterminateProgress(FileKind.UNSUPPORTED))
    }

    @Test
    fun outputMetadataFormatter_handlesEdgeCasesSafely() {
        assertEquals("0 B", OutputMetadataFormatter.formatBytes(-50L))
        assertEquals("512 B", OutputMetadataFormatter.formatBytes(512L))
        assertEquals("1.5 KB", OutputMetadataFormatter.formatBytes(1536L))
        assertEquals("250 KB", OutputMetadataFormatter.formatBytes(250L * 1024L))
        assertEquals("1.50 MB", OutputMetadataFormatter.formatBytes(1572864L))
        assertEquals("2.00 GB", OutputMetadataFormatter.formatBytes(2L * 1024L * 1024L * 1024L))

        assertEquals("document.pdf", OutputMetadataFormatter.safeFileName(null, null))
        assertEquals("document.pdf", OutputMetadataFormatter.safeFileName("   ", null))
        assertEquals("sample.pdf", OutputMetadataFormatter.safeFileName("", File("/tmp/sample.pdf")))
        assertEquals("Final.pdf", OutputMetadataFormatter.safeFileName(" Final.pdf ", File("/tmp/sample.pdf")))

        assertEquals("1 file", OutputMetadataFormatter.fileCountLabel(1))
        assertEquals("4 files", OutputMetadataFormatter.fileCountLabel(4))
        assertEquals("0 files", OutputMetadataFormatter.fileCountLabel(-2))

        assertNull(OutputMetadataFormatter.pageCountLabel(null))
        assertNull(OutputMetadataFormatter.pageCountLabel(0))
        assertEquals("1 page", OutputMetadataFormatter.pageCountLabel(1))
        assertEquals("7 pages", OutputMetadataFormatter.pageCountLabel(7))

        val missing = File(context.cacheDir, "does_not_exist_5d.pdf")
        assertEquals(
            "3 pages",
            OutputMetadataFormatter.summaryForSingle(missing, isImageCollection = false, imageFiles = emptyList(), pageCount = 3)
        )
        assertEquals(
            "Ready",
            OutputMetadataFormatter.summaryForSingle(null, isImageCollection = false, imageFiles = emptyList(), pageCount = null)
        )

        val multiSummary = OutputMetadataFormatter.summaryForMultiple(
            listOf(OutputFile(samplePdf, "a.pdf"), OutputFile(missing, "b.pdf"))
        )
        assertTrue(multiSummary.startsWith("2 files"))
        assertTrue(multiSummary.contains("·"))
    }

    @Test
    fun pageOps_cropResizeRotate_emitMonotonicProgressAndPreserveContent() = runBlocking {
        // Crop
        val cropProgress = mutableListOf<Float>()
        val cropped = PageOps.cropPages(
            context, samplePdf, listOf(0, 1), 0.1f, 0.1f, 0.1f, 0.1f
        ) { p, _ -> cropProgress.add(p) }
        assertMonotonicProgress(cropProgress, "cropPages")
        PDDocument.load(cropped).use { doc ->
            assertEquals(4, doc.numberOfPages)
            assertTrue(doc.getPage(0).cropBox.width < doc.getPage(0).mediaBox.width)
            assertTrue(doc.getPage(2).cropBox.width == doc.getPage(2).mediaBox.width)
        }
        assertTrue(readText(cropped).contains("Hello Nexus Page 1"))

        // Resize
        val resizeProgress = mutableListOf<Float>()
        val resized = PageOps.resizePages(
            context, samplePdf, listOf(0, 1, 2, 3), PDRectangle.LETTER.width, PDRectangle.LETTER.height
        ) { p, _ -> resizeProgress.add(p) }
        assertMonotonicProgress(resizeProgress, "resizePages")
        PDDocument.load(resized).use { doc ->
            assertEquals(4, doc.numberOfPages)
            assertEquals(PDRectangle.LETTER.width, doc.getPage(0).mediaBox.width, 1.5f)
            assertEquals(PDRectangle.LETTER.height, doc.getPage(0).mediaBox.height, 1.5f)
        }

        // Rotate
        val rotateProgress = mutableListOf<Float>()
        val rotated = PageOps.rotatePages(
            context, samplePdf, listOf(0, 2), 90
        ) { p, _ -> rotateProgress.add(p) }
        assertMonotonicProgress(rotateProgress, "rotatePages")
        PDDocument.load(rotated).use { doc ->
            assertEquals(90, doc.getPage(0).rotation)
            assertEquals(0, doc.getPage(1).rotation)
            assertEquals(90, doc.getPage(2).rotation)
        }
    }

    @Test
    fun pageOps_layersTransitionsDeleteRebuildSplit_emitMonotonicProgressAndValidOutput() = runBlocking {
        // Watermark
        val wmProgress = mutableListOf<Float>()
        val watermarked = PageOps.addWatermark(
            context, samplePdf, listOf(0, 1), WatermarkSpec(text = "CONFIDENTIAL", opacity = 0.25f)
        ) { p, _ -> wmProgress.add(p) }
        assertMonotonicProgress(wmProgress, "addWatermark")
        assertTrue(readText(watermarked).contains("Hello Nexus Page 1"))

        // Header/Footer
        val hfProgress = mutableListOf<Float>()
        val stamped = PageOps.addHeaderFooter(
            context, samplePdf, listOf(0, 1, 2, 3), HeaderFooterSpec(footerCenter = "Page {page} of {total}"), "sample"
        ) { p, _ -> hfProgress.add(p) }
        assertMonotonicProgress(hfProgress, "addHeaderFooter")
        val stampedText = readText(stamped)
        assertTrue(stampedText.contains("Hello Nexus Page 1"))
        assertTrue(stampedText.contains("Page 1 of 4"))

        // Background
        val bgProgress = mutableListOf<Float>()
        val backgrounded = PageOps.addBackground(
            context, samplePdf, listOf(0), BackgroundSpec(colorRgb = 0xEEF6EE, opacity = 0.8f)
        ) { p, _ -> bgProgress.add(p) }
        assertMonotonicProgress(bgProgress, "addBackground")
        assertEquals(4, pdfBoxPageCount(backgrounded))

        // Transitions
        val trProgress = mutableListOf<Float>()
        val slides = PageOps.setTransitions(
            context, samplePdf, listOf(0, 1), "Fade", 1.0f, 5.0f
        ) { p, _ -> trProgress.add(p) }
        assertMonotonicProgress(trProgress, "setTransitions")
        PDDocument.load(slides).use { doc ->
            assertNotNull(doc.getPage(0).cosObject.getDictionaryObject("Trans"))
        }

        // Extract
        val extProgress = mutableListOf<Float>()
        val extracted = PageOps.extractPages(
            context, samplePdf, listOf(0, 2), onProgress = { p, _ -> extProgress.add(p) }
        )
        assertMonotonicProgress(extProgress, "extractPages")
        assertEquals(2, pdfBoxPageCount(extracted))
        val extractedText = readText(extracted)
        assertTrue(extractedText.contains("Hello Nexus Page 1"))
        assertTrue(extractedText.contains("Hello Nexus Page 3"))
        assertFalse(extractedText.contains("Hello Nexus Page 2"))

        // Delete
        val delProgress = mutableListOf<Float>()
        val trimmed = PageOps.deletePages(
            context, samplePdf, listOf(1, 3)
        ) { p, _ -> delProgress.add(p) }
        assertMonotonicProgress(delProgress, "deletePages")
        assertEquals(2, pdfBoxPageCount(trimmed))
        val trimmedText = readText(trimmed)
        assertTrue(trimmedText.contains("Hello Nexus Page 1"))
        assertTrue(trimmedText.contains("Hello Nexus Page 3"))
        assertFalse(trimmedText.contains("Hello Nexus Page 2"))

        // Rebuild (Organize)
        val rebuildProgress = mutableListOf<Float>()
        val rebuilt = PageOps.rebuild(
            context,
            listOf(samplePdf),
            listOf(PageOps.PageRef(0, 2, 90), PageOps.PageRef(0, 0, 0)),
            "Organized"
        ) { p, _ -> rebuildProgress.add(p) }
        assertMonotonicProgress(rebuildProgress, "rebuild")
        PDDocument.load(rebuilt).use { doc ->
            assertEquals(2, doc.numberOfPages)
            assertEquals(90, doc.getPage(0).rotation)
        }

        // Split
        val splitProgress = mutableListOf<Float>()
        val parts = PageOps.splitPages(
            context, samplePdf, listOf(listOf(0, 1), listOf(2, 3)), "sample"
        ) { p, _ -> splitProgress.add(p) }
        assertMonotonicProgress(splitProgress, "splitPages")
        assertEquals(2, parts.size)
        assertEquals(2, pdfBoxPageCount(parts[0].file))
        assertEquals(2, pdfBoxPageCount(parts[1].file))
    }

    @Test
    fun imagesToPdf_emitsMonotonicProgressAndValidPdf() = runBlocking {
        val imgFiles = (1..2).map { idx ->
            val f = File(context.cacheDir, "nexus_5d_img_$idx.png")
            val bmp = Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(if (idx == 1) Color.GREEN else Color.BLUE)
            f.outputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
            bmp.recycle()
            f
        }
        val inputs = imgFiles.map { ImageInput(Uri.fromFile(it)) }
        val imgProgress = mutableListOf<Float>()
        val outPdf = PdfCreators.imagesToPdf(
            context = context,
            images = inputs,
            options = ImagePdfOptions(pageSize = PageSizePreset.A4),
            baseName = "phase5d_images"
        ) { p, _ -> imgProgress.add(p) }
        assertMonotonicProgress(imgProgress, "imagesToPdf")
        assertTrue(outPdf.exists() && outPdf.length() > 0L)
        PDDocument.load(outPdf).use { doc ->
            assertEquals(2, doc.numberOfPages)
            assertEquals(PageSizePreset.A4.widthPt.toFloat(), doc.getPage(0).mediaBox.width, 1.5f)
            assertEquals(PageSizePreset.A4.heightPt.toFloat(), doc.getPage(0).mediaBox.height, 1.5f)
        }
    }
}
