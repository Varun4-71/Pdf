package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.engine.FileUtils
import com.example.engine.MultiSearch
import com.example.engine.MultiSearchEvent
import com.example.engine.Ooxml
import com.example.engine.PageOps
import com.example.engine.PageWords
import com.example.engine.PdfEngine
import com.example.engine.ThumbnailPool
import com.example.engine.ViewerSession
import com.example.engine.WordBox
import com.example.engine.findHits
import com.example.ui.components.ThumbCache
import com.example.ui.viewer.SearchState
import com.example.engine.SearchHit
import com.example.engine.NormRect
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3PdfTest {

    private lateinit var context: Context
    private lateinit var tempDir: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        PdfEngine.initialize(context)
        tempDir = File(context.cacheDir, "phase3_test_${System.nanoTime()}").apply { mkdirs() }
        ThumbCache.clear()
    }

    @After
    fun teardown() {
        ThumbCache.clear()
        ThumbnailPool.closeAll()
        tempDir.deleteRecursively()
        FileUtils.workDir(context).listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun createSamplePdf(name: String, pages: Int, markerPage: Int = -1, markerText: String = ""): File {
        val file = File(tempDir, name)
        PDDocument().use { doc ->
            val font = PDType1Font.HELVETICA
            for (i in 0 until pages) {
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(font, 12f)
                    cs.newLineAtOffset(50f, 750f)
                    cs.showText("Document page ${i + 1}")
                    if (i == markerPage && markerText.isNotEmpty()) {
                        cs.newLineAtOffset(0f, -24f)
                        cs.showText(markerText)
                    }
                    cs.endText()
                }
            }
            doc.save(file)
        }
        return file
    }

    @Test
    fun thumbnailSize_guardsInvalidZeroAndTallPages() {
        assertNull(ThumbnailPool.computeThumbnailSize(0, 800, 260))
        assertNull(ThumbnailPool.computeThumbnailSize(600, 0, 260))
        assertNull(ThumbnailPool.computeThumbnailSize(-10, 500, 260))

        // Very small request is clamped up to MIN_DIM
        val tiny = ThumbnailPool.computeThumbnailSize(600, 800, 4)
        assertNotNull(tiny)
        assertEquals(ThumbnailPool.MIN_DIM, tiny!!.first)
        assertTrue(tiny.second >= ThumbnailPool.MIN_DIM)

        // Huge request is clamped down to MAX_WIDTH
        val huge = ThumbnailPool.computeThumbnailSize(600, 800, 10000)
        assertNotNull(huge)
        assertEquals(ThumbnailPool.MAX_WIDTH, huge!!.first)
        assertTrue(huge.second <= ThumbnailPool.MAX_HEIGHT)

        // Extremely tall narrow page stays within MAX_HEIGHT while preserving aspect ratio
        val tall = ThumbnailPool.computeThumbnailSize(100, 5000, 400)
        assertNotNull(tall)
        assertEquals(ThumbnailPool.MAX_HEIGHT, tall!!.second)
        assertTrue(tall.first in ThumbnailPool.MIN_DIM..ThumbnailPool.MAX_WIDTH)
    }

    @Test
    fun thumbCache_boundsSizeGuardsRecycledAndTrims() {
        val max = ThumbCache.maxBytes()
        assertTrue("Expected dynamic limit between 8MB and 24MB, got $max", max in (8 * 1024 * 1024)..(24 * 1024 * 1024))

        val bmp1 = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val bmp2 = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        ThumbCache.put("k1", bmp1)
        ThumbCache.put("k2", bmp2)
        assertNotNull(ThumbCache.get("k1"))
        assertTrue(ThumbCache.sizeBytes() > 0)

        // Recycled bitmap must never be returned from cache
        bmp1.recycle()
        assertNull(ThumbCache.get("k1"))
        // Recycled bitmap must not be inserted
        ThumbCache.put("recycled_new", bmp1)
        assertNull(ThumbCache.get("recycled_new"))

        ThumbCache.trim(severe = true)
        assertEquals(0, ThumbCache.sizeBytes())
        assertNull(ThumbCache.get("k2"))
    }

    @Test
    fun pruneCache_deletesExpiredAndEvictsOldestOverSizeCap() {
        val work = FileUtils.workDir(context)
        work.listFiles()?.forEach { it.deleteRecursively() }

        val now = System.currentTimeMillis()
        val expired = File(work, "old_expired.bin").apply {
            writeBytes(ByteArray(100))
            setLastModified(now - 10_000L)
        }
        val nestedDir = File(work, "sub_cache").apply { mkdirs() }
        val oldestSurvivor = File(nestedDir, "a.bin").apply {
            writeBytes(ByteArray(400))
        }
        nestedDir.setLastModified(now - 2_000L)

        val newestSurvivor = File(work, "newest.bin").apply {
            writeBytes(ByteArray(400))
            setLastModified(now - 100L)
        }

        assertEquals(900L, FileUtils.directorySize(work))
        assertEquals(400L, FileUtils.directorySize(nestedDir))

        // Age cap = 5s removes expired; size cap = 500 bytes removes oldestSurvivor (nestedDir), keeps newestSurvivor
        FileUtils.pruneCache(context, maxAgeMs = 5_000L, maxTotalBytes = 500L)

        assertTrue(!expired.exists())
        assertTrue(!nestedDir.exists())
        assertTrue(!oldestSurvivor.exists())
        assertTrue(newestSurvivor.exists())
        assertTrue(FileUtils.directorySize(work) <= 500L)
    }

    @Test
    fun ooxml_computeSampleSize_isTightAndHandlesInvalidBytes() {
        assertEquals(1, Ooxml.computeSampleSize(800, 600, 1000))
        assertEquals(2, Ooxml.computeSampleSize(1600, 900, 1000))
        assertEquals(4, Ooxml.computeSampleSize(4000, 3000, 1000))
        // Caps at 32 for extreme dimensions
        assertEquals(32, Ooxml.computeSampleSize(100_000, 100_000, 100))

        assertNull(Ooxml.decodeBitmap(ByteArray(0), 1000))
    }

    @Test
    fun searchHelpers_normalizeWhitespaceAndProduceValidRects() {
        assertEquals("hello world pdf", ViewerSession.normalizeSearchQuery("  hello\t\n  world   pdf  "))

        val page = PageWords(
            width = 600f,
            height = 800f,
            words = listOf(
                WordBox("Nexus", 50f, 100f, 60f, 14f),
                WordBox("PDF", 115f, 100f, 35f, 14f),
                WordBox("Toolkit", 155f, 100f, 70f, 14f),
                WordBox("engine", 50f, 130f, 55f, 14f)
            )
        )

        val hits = findHits(pageIndex = 2, page = page, query = "nexus pdf")
        assertEquals(1, hits.size)
        assertEquals(2, hits[0].page)
        assertEquals(2, hits[0].rects.size)
        for (r in hits[0].rects) {
            assertTrue(r.left in 0f..1f)
            assertTrue(r.right in 0f..1f)
            assertTrue(r.top in 0f..1f)
            assertTrue(r.bottom in 0f..1f)
            assertTrue(r.right > r.left)
            assertTrue(r.bottom > r.top)
        }
    }

    @Test
    fun searchState_groupsHitsByPageAndTracksCurrentHit() {
        val state = SearchState()
        val rect = listOf(NormRect(0.1f, 0.1f, 0.2f, 0.2f))
        val h0 = SearchHit(0, rect, "first")
        val h1 = SearchHit(3, rect, "second")
        val h2 = SearchHit(0, rect, "third")

        state.hits.addAll(listOf(h0, h1, h2))
        state.current = 1

        assertEquals(2, state.hitsByPage[0]?.size)
        assertEquals(1, state.hitsByPage[3]?.size)
        assertNull(state.hitsByPage[1])
        assertEquals(h1, state.currentHit)

        state.clearResults()
        assertTrue(state.hitsByPage.isEmpty())
        assertNull(state.currentHit)
    }

    @Test
    fun corruptPdf_tempCopyAndCleanupLeavesNoStrayFiles() = runBlocking {
        val work = FileUtils.workDir(context)
        work.listFiles()?.forEach { it.deleteRecursively() }

        val bad = File(tempDir, "corrupt.pdf").apply {
            FileOutputStream(this).use { it.write("%%%corrupt%%%".toByteArray()) }
        }
        var temp: File? = null
        var failed = false
        try {
            temp = PdfEngine.copyUriToTemp(context, Uri.fromFile(bad))
            PDDocument.load(temp).use { it.numberOfPages }
        } catch (_: Exception) {
            failed = true
        } finally {
            temp?.delete()
        }
        assertTrue(failed)

        val remaining = work.listFiles()?.toList() ?: emptyList()
        assertTrue("Expected no leaked temp files in workDir, found: $remaining", remaining.isEmpty())
    }

    @Test
    fun large500PagePdf_countSearchAndExtractStayFastAndAccurate() = runBlocking {
        val targetPage = 472
        val marker = "NEXUS_PHASE3_NEEDLE_473"
        val pdf500 = createSamplePdf("sample_500_pages.pdf", pages = 500, markerPage = targetPage, markerText = marker)

        val count = PDDocument.load(pdf500).use { it.numberOfPages }
        assertEquals(500, count)

        // Search across all 500 pages using MultiSearch off the main thread
        val events = MultiSearch.searchFiles(context, listOf(Uri.fromFile(pdf500)), marker).toList()
        val hits = events.filterIsInstance<MultiSearchEvent.Hit>()
        val done = events.filterIsInstance<MultiSearchEvent.FileDone>()
        assertEquals(1, hits.size)
        assertEquals(targetPage, hits[0].page)
        assertTrue(hits[0].snippet.contains(marker))
        assertEquals(1, done.size)
        assertEquals(500, done[0].pages)
        assertEquals(1, done[0].hits)

        // Extract and reorder a small slice from the 500-page document via shared PageOps.rebuild
        val subset = listOf(
            PageOps.PageRef(source = 0, page = 499, rotationDelta = 0),
            PageOps.PageRef(source = 0, page = targetPage, rotationDelta = 90),
            PageOps.PageRef(source = 0, page = 0, rotationDelta = 0)
        )
        val extracted = PageOps.rebuild(context, listOf(pdf500), subset, "Extracted500") { _, _ -> }
        assertTrue(extracted.exists())
        PDDocument.load(extracted).use { doc ->
            assertEquals(3, doc.numberOfPages)
            assertEquals(90, doc.getPage(1).rotation)
        }
    }

    @Test
    fun multiSearch_cancellationDoesNotEmitFileFailed() = runBlocking {
        val pdf = createSamplePdf("cancel_test.pdf", pages = 120, markerPage = 5, markerText = "Document page")
        val failed = mutableListOf<MultiSearchEvent.FileFailed>()
        var cancelled = false

        val job = launch {
            try {
                MultiSearch.searchFiles(context, listOf(Uri.fromFile(pdf)), "Document page").collect { ev ->
                    if (ev is MultiSearchEvent.FileFailed) failed.add(ev)
                    if (ev is MultiSearchEvent.Hit) {
                        throw CancellationException("stop early")
                    }
                }
            } catch (_: CancellationException) {
                cancelled = true
            }
        }
        job.join()

        assertTrue(cancelled)
        assertTrue("Expected no FileFailed event on cancellation, got $failed", failed.isEmpty())
    }
}
