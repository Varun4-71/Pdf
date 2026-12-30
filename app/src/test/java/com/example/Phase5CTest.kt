package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.engine.ReadingPosition
import com.example.engine.ReadingPositionStore
import com.example.engine.ToolSessionStore
import com.example.model.CompressionLevel
import com.example.model.FileKind
import com.example.model.GraphBlock
import com.example.model.GraphEntry
import com.example.model.GraphType
import com.example.model.HeadingBlock
import com.example.model.PageItem
import com.example.model.PageNumberFormat
import com.example.model.PageNumberPosition
import com.example.model.PdfMetadata
import com.example.model.ScanFilter
import com.example.model.SelectedFile
import com.example.model.SourceItem
import com.example.model.TableBlock
import com.example.model.TextBlock
import com.example.ui.viewer.ViewMode
import com.example.ui.viewer.ViewerState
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
class Phase5CTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("pdfkit_reading_pos", Context.MODE_PRIVATE).edit().clear().commit()
        ToolSessionStore.clear(context)
    }

    @Test
    fun readingPositionStore_roundTripsClampsAndHandlesCorruptEntries() {
        val uri = "content://docs/manual.pdf"
        val saved = ReadingPosition(
            page = 14,
            scrollOffset = 382,
            panX = 120.5f,
            panY = 44.25f,
            zoom = 2.2f,
            viewMode = ViewMode.CONTINUOUS.name,
            rotation = 90
        )
        ReadingPositionStore.save(context, uri, saved)

        val restored = ReadingPositionStore.get(context, uri)
        assertNotNull(restored)
        assertEquals(14, restored!!.page)
        assertEquals(382, restored.scrollOffset)
        assertEquals(120.5f, restored.panX, 0.01f)
        assertEquals(44.25f, restored.panY, 0.01f)
        assertEquals(2.2f, restored.zoom, 0.01f)
        assertEquals(ViewMode.CONTINUOUS.name, restored.viewMode)
        assertEquals(90, restored.rotation)

        // When a document shrinks (e.g., replaced file with fewer pages), caller clamps page cleanly
        val clampedPage = restored.page.coerceIn(0, (5 - 1).coerceAtLeast(0))
        assertEquals(4, clampedPage)

        // Corrupt / NaN payload fails safely to null or sanitized defaults
        ReadingPositionStore.save(
            context,
            "content://docs/nan.pdf",
            ReadingPosition(page = -3, scrollOffset = -10, panX = Float.NaN, panY = Float.POSITIVE_INFINITY, zoom = 99f, viewMode = "INVALID", rotation = 45)
        )
        val sanitized = ReadingPositionStore.get(context, "content://docs/nan.pdf")
        assertNotNull(sanitized)
        assertEquals(0, sanitized!!.page)
        assertEquals(0, sanitized.scrollOffset)
        assertEquals(0f, sanitized.panX, 0.001f)
        assertEquals(0f, sanitized.panY, 0.001f)
        assertTrue(sanitized.zoom in 1f..4f)
        assertEquals(ViewMode.CONTINUOUS.name, sanitized.viewMode)
        assertEquals(0, sanitized.rotation)

        assertNull(ReadingPositionStore.get(context, "content://docs/missing.pdf"))
    }

    @Test
    fun backupRules_excludeReadingPositionAndToolSessionPrefs() {
        val backupXml = File("src/main/res/xml/backup_rules.xml").readText()
        val extractionXml = File("src/main/res/xml/data_extraction_rules.xml").readText()
        assertFalse(backupXml.contains("pdfkit_reading_pos"))
        assertFalse(extractionXml.contains("pdfkit_reading_pos"))
        assertFalse(backupXml.contains("pdfkit_tool_sessions"))
        assertFalse(extractionXml.contains("pdfkit_tool_sessions"))
    }

    @Test
    fun viewerState_pulsePageIndicatorIncrementsMonotonically() {
        val state = ViewerState(startPage = 0)
        assertEquals(0, state.scrollPulse)
        state.pulsePageIndicator()
        state.pulsePageIndicator()
        assertEquals(2, state.scrollPulse)
    }

    @Test
    fun toolSessionStore_hasZeroBitmapFieldsAcrossAllSessionClasses() {
        val classesToCheck = listOf(
            ToolSessionStore::class.java,
            ToolSessionStore.PageToolsSession::class.java,
            ToolSessionStore.PageScopeSession::class.java,
            ToolSessionStore.CropToolSession::class.java,
            ToolSessionStore.ResizeToolSession::class.java,
            ToolSessionStore.SplitSubToolSession::class.java,
            ToolSessionStore.ExtractToolSession::class.java,
            ToolSessionStore.ReplaceToolSession::class.java,
            ToolSessionStore.BackgroundToolSession::class.java,
            ToolSessionStore.WatermarkToolSession::class.java,
            ToolSessionStore.HeaderFooterToolSession::class.java,
            ToolSessionStore.TransitionsToolSession::class.java,
            ToolSessionStore.PageOrganizerSession::class.java,
            ToolSessionStore.OrganizeSession::class.java,
            ToolSessionStore.MergeSession::class.java,
            ToolSessionStore.SplitSession::class.java,
            ToolSessionStore.CompressSession::class.java,
            ToolSessionStore.MetadataSession::class.java,
            ToolSessionStore.PageNumbersSession::class.java,
            ToolSessionStore.ImagesToPdfSession::class.java,
            ToolSessionStore.PdfToImagesSession::class.java,
            ToolSessionStore.CreateFromFilesSession::class.java,
            ToolSessionStore.BlankDocumentSession::class.java,
            ToolSessionStore.TextPdfSession::class.java,
            ToolSessionStore.ScanSession::class.java,
            ToolSessionStore.BatchSession::class.java,
            ToolSessionStore.MultiSearchSession::class.java
        )
        for (cls in classesToCheck) {
            for (field in cls.declaredFields) {
                assertFalse(
                    "Found forbidden Bitmap field ${cls.simpleName}.${field.name}",
                    Bitmap::class.java.isAssignableFrom(field.type)
                )
            }
        }
    }

    @Test
    fun toolSessionStore_fullJsonRoundTripPreservesAll16ToolsAnd9PageSubTools() {
        val sampleUri = Uri.parse("content://docs/sample.pdf")
        val sampleImg = Uri.parse("content://media/photo1.jpg")

        // PageTools: all 9 sub-tools populated simultaneously
        ToolSessionStore.pageTools.apply {
            toolIndex = 6
            picked = SelectedFile(sampleUri, "sample.pdf", 4096L, 12)
            localPath = "/tmp/tool.pdf"
            pageCount = 12
            crop.left = 10f; crop.top = 5f; crop.right = 8f; crop.bottom = 12f
            crop.pageScope.all = false; crop.pageScope.text = "1-3"
            resize.sizeIndex = 2; resize.customW = "150"; resize.customH = "200"
            resize.pageScope.all = false; resize.pageScope.text = "2"
            split.mode = 1; split.every = "3"; split.ranges = "1-2, 3-5"
            extract.mode = 1; extract.text = "4, 6"
            replace.otherPath = "/tmp/other.pdf"; replace.otherName = "other.pdf"; replace.otherPages = 4
            replace.target = "2-3"; replace.source = "1-2"
            background.mode = 1; background.colorIndex = 3; background.opacity = 70f; background.imagePath = "/tmp/bg.png"
            watermark.mode = 0; watermark.text = "DRAFT"; watermark.fontSize = 72f; watermark.tiled = true; watermark.opacity = 45f
            headerFooter.headerLeft = "ACME"; headerFooter.footerRight = "{page}/{total}"; headerFooter.skipFirst = true; headerFooter.startNumber = "2"
            transitions.styleIndex = 4; transitions.duration = 1.5f; transitions.auto = true; transitions.autoSeconds = 10f
        }

        // PageOrganizer
        ToolSessionStore.pageOrganizer.apply {
            docName = "deck.pdf"
            sources.add(ToolSessionStore.OrgSourceRecord("/tmp/deck.pdf", "deck.pdf"))
            pages.add(ToolSessionStore.OrgPageRecord(uid = 7, source = 0, page = 0, rotation = 90))
            pages.add(ToolSessionStore.OrgPageRecord(uid = 8, source = 0, page = 1, rotation = 0))
            selected.add(7)
            history.add(listOf(ToolSessionStore.OrgPageRecord(uid = 7, source = 0, page = 0, rotation = 0)))
            nextUid = 9
            notice = "Moved"
        }

        // Organize
        ToolSessionStore.organize.apply {
            selectedFile = SelectedFile(sampleUri, "sample.pdf", 1024L, 2)
            pageItems.add(PageItem(pageIndex = 1, originalPageNumber = 2, rotationDegrees = 180, isSelected = true))
            pageItems.add(PageItem(pageIndex = 0, originalPageNumber = 1, rotationDegrees = 0, isSelected = false))
        }

        // Merge, Split, Compress, Metadata, PageNumbers
        ToolSessionStore.merge.selectedFiles.add(SelectedFile(sampleUri, "a.pdf", 500L, 3))
        ToolSessionStore.split.apply { selectedFile = SelectedFile(sampleUri, "s.pdf", 800L, 10); pageRangeText = "2-4, 8" }
        ToolSessionStore.compress.apply { selectedFile = SelectedFile(sampleUri, "c.pdf", 900L, 5); selectedLevel = CompressionLevel.STRONG }
        ToolSessionStore.metadata.apply {
            selectedFile = SelectedFile(sampleUri, "m.pdf", 300L, 2)
            metadata = PdfMetadata(title = "Spec", author = "Alice", subject = "Design", keywords = "pdf,nexus", creator = "Nexus", producer = "PDFBox", pageCount = 2, fileSizeFormatted = "300 B")
        }
        ToolSessionStore.pageNumbers.apply {
            selectedFile = SelectedFile(sampleUri, "n.pdf", 600L, 4)
            selectedFormat = PageNumberFormat.N_SLASH_TOTAL
            selectedPosition = PageNumberPosition.TOP_RIGHT
            startFromPage = 2
        }

        // ImagesToPdf, PdfToImages, CreateFromFiles
        ToolSessionStore.imagesToPdf.apply { imageUris.add(sampleImg); selectedPageFit = "FitImage" }
        ToolSessionStore.pdfToImages.apply {
            selectedFile = SelectedFile(sampleUri, "img.pdf", 700L, 3)
            selectedFormat = "JPG"; selectedDpi = "High"; pageRangeText = "1-2"
            extractedImagePaths.add("/tmp/page_1.jpg")
        }
        ToolSessionStore.createFromFiles.apply {
            items.add(SourceItem(sampleUri, "notes.docx", FileKind.WORD, 1200L))
            combine = false; imageSize = 2; notice = "1 skipped"
        }

        // BlankDocument with all 4 DocBlock types
        ToolSessionStore.blankDocument.apply {
            docTitle = "Q4 Plan"; sizeIndex = 1; landscape = true; templateIndex = 2; marginPt = 52f; pageSettingsExpanded = true
            blocks.clear()
            blocks.add(HeadingBlock(id = "h1", text = "Overview", level = 2, isExpanded = false))
            blocks.add(TextBlock(id = "t1", text = "Summary body", isExpanded = true))
            blocks.add(TableBlock(id = "tb1", title = "KPIs", headers = listOf("Metric", "Q4"), rows = listOf(listOf("Users", "42")), hasHeaderRow = true))
            blocks.add(GraphBlock(id = "g1", title = "Trend", type = GraphType.LINE, entries = listOf(GraphEntry("p1", "Jan", "10"), GraphEntry("p2", "Feb", "20"))))
        }

        // TextPdf, Scan, Batch, MultiSearch
        ToolSessionStore.textPdf.apply {
            text = "Hello PDF"; fontIndex = 2; sizePt = 16f; sizeIndex = 1; landscape = true; margin = 40f; clipImageUri = sampleImg; notice = "Clip ready"
        }
        ToolSessionStore.scan.apply {
            pages.add(ToolSessionStore.ScanPageRecord(id = 3, uri = sampleImg, rotation = 270, filter = ScanFilter.BLACK_WHITE))
            nextId = 4; filterIndex = 3; sizeIndex = 1; qualityIndex = 2
        }
        ToolSessionStore.batch.apply {
            opIndex = 2; files.add(sampleUri to "b1.pdf"); levelIndex = 0; wmText = "COPY"; wmOpacity = 55f; hfIndex = 3; hfCustom = "Footer"; rotateIndex = 1; pngImages = 1
        }
        ToolSessionStore.multiSearch.apply {
            query = "invoice"; searched = "invoice"
            files.add(ToolSessionStore.MultiSearchFileSession(sampleUri, "inv.pdf").apply {
                status = "1 match in 2 pages"
                hits.add(ToolSessionStore.MultiSearchHitRecord(page = 1, snippet = "...invoice #42..."))
            })
        }

        // Simulate process death & restore
        val snapshot = ToolSessionStore.toJson()
        ToolSessionStore.clear(context)
        ToolSessionStore.fromJson(snapshot, fileExists = { true })

        // Verify PageTools sub-tools survived independently
        val pt = ToolSessionStore.pageTools
        assertEquals(6, pt.toolIndex)
        assertEquals("sample.pdf", pt.picked?.name)
        assertEquals(10f, pt.crop.left, 0.01f)
        assertEquals("1-3", pt.crop.pageScope.text)
        assertEquals("150", pt.resize.customW)
        assertEquals("1-2, 3-5", pt.split.ranges)
        assertEquals("4, 6", pt.extract.text)
        assertEquals("other.pdf", pt.replace.otherName)
        assertEquals("/tmp/bg.png", pt.background.imagePath)
        assertEquals("DRAFT", pt.watermark.text)
        assertTrue(pt.watermark.tiled)
        assertEquals("ACME", pt.headerFooter.headerLeft)
        assertTrue(pt.headerFooter.skipFirst)
        assertEquals(4, pt.transitions.styleIndex)
        assertTrue(pt.transitions.auto)

        // Verify remaining screens
        assertEquals("deck.pdf", ToolSessionStore.pageOrganizer.docName)
        assertEquals(2, ToolSessionStore.pageOrganizer.pages.size)
        assertEquals(1, ToolSessionStore.pageOrganizer.history.size)
        assertEquals(180, ToolSessionStore.organize.pageItems[0].rotationDegrees)
        assertEquals(1, ToolSessionStore.merge.selectedFiles.size)
        assertEquals("2-4, 8", ToolSessionStore.split.pageRangeText)
        assertEquals(CompressionLevel.STRONG, ToolSessionStore.compress.selectedLevel)
        assertEquals("Alice", ToolSessionStore.metadata.metadata.author)
        assertEquals(PageNumberFormat.N_SLASH_TOTAL, ToolSessionStore.pageNumbers.selectedFormat)
        assertEquals("FitImage", ToolSessionStore.imagesToPdf.selectedPageFit)
        assertEquals("JPG", ToolSessionStore.pdfToImages.selectedFormat)
        assertEquals(listOf("/tmp/page_1.jpg"), ToolSessionStore.pdfToImages.extractedImagePaths.toList())
        assertEquals(FileKind.WORD, ToolSessionStore.createFromFiles.items[0].kind)
        assertFalse(ToolSessionStore.createFromFiles.combine)

        val bd = ToolSessionStore.blankDocument
        assertEquals("Q4 Plan", bd.docTitle)
        assertEquals(4, bd.blocks.size)
        assertEquals("Overview", (bd.blocks[0] as HeadingBlock).text)
        assertEquals("Summary body", (bd.blocks[1] as TextBlock).text)
        assertEquals("KPIs", (bd.blocks[2] as TableBlock).title)
        assertEquals(GraphType.LINE, (bd.blocks[3] as GraphBlock).type)

        assertEquals("Hello PDF", ToolSessionStore.textPdf.text)
        assertEquals(ScanFilter.BLACK_WHITE, ToolSessionStore.scan.pages[0].filter)
        assertEquals("COPY", ToolSessionStore.batch.wmText)
        assertEquals("...invoice #42...", ToolSessionStore.multiSearch.files[0].hits[0].snippet)
    }

    @Test
    fun toolSessionStore_prunesMissingCachedFilesGracefullyOnRestore() {
        ToolSessionStore.pageTools.apply {
            picked = SelectedFile(Uri.parse("content://docs/gone.pdf"), "gone.pdf", 10L, 1)
            localPath = "/tmp/deleted.pdf"
            pageCount = 1
            replace.otherPath = "/tmp/deleted_other.pdf"
            replace.otherName = "deleted_other.pdf"
            replace.otherPages = 3
            background.imagePath = "/tmp/deleted_bg.png"
            watermark.imagePath = "/tmp/deleted_wm.png"
        }
        ToolSessionStore.pageOrganizer.apply {
            sources.add(ToolSessionStore.OrgSourceRecord("/tmp/deleted_org.pdf", "deleted_org.pdf"))
            pages.add(ToolSessionStore.OrgPageRecord(1, 0, 0, 0))
            docName = "deleted_org.pdf"
        }
        ToolSessionStore.pdfToImages.extractedImagePaths.add("/tmp/deleted_page.png")
        ToolSessionStore.scan.pages.add(
            ToolSessionStore.ScanPageRecord(1, Uri.parse("file:///tmp/deleted_scan.jpg"), 0, ScanFilter.ORIGINAL)
        )

        val snapshot = ToolSessionStore.toJson()
        ToolSessionStore.clear(context)
        ToolSessionStore.fromJson(snapshot, fileExists = { false })

        assertNull(ToolSessionStore.pageTools.localPath)
        assertNull(ToolSessionStore.pageTools.picked)
        assertEquals(0, ToolSessionStore.pageTools.pageCount)
        assertNull(ToolSessionStore.pageTools.replace.otherPath)
        assertNull(ToolSessionStore.pageTools.background.imagePath)
        assertNull(ToolSessionStore.pageTools.watermark.imagePath)
        assertTrue(ToolSessionStore.pageOrganizer.sources.isEmpty())
        assertTrue(ToolSessionStore.pageOrganizer.pages.isEmpty())
        assertTrue(ToolSessionStore.pdfToImages.extractedImagePaths.isEmpty())
        assertTrue(ToolSessionStore.scan.pages.isEmpty())
    }
}
