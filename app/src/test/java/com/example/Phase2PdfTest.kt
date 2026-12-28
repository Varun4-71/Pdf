package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.batch.BatchManager
import com.example.batch.BatchOperation
import com.example.batch.BatchOptions
import com.example.batch.JobStatus
import com.example.engine.DocxToPdf
import com.example.engine.OoxmlPackage
import com.example.engine.OutputFile
import com.example.engine.PageOps
import com.example.engine.PdfEngine
import com.example.engine.PptxToPdf
import com.example.engine.ViewerSession
import com.example.engine.XlsxToPdf
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase2PdfTest {

    private lateinit var context: Context
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PdfEngine.initialize(context)
        tempDir = File(context.cacheDir, "phase2_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        BatchManager.testProcessor = null
        BatchManager.cancel()
        BatchManager.clear()
        tempDir.deleteRecursively()
    }

    private fun createSimplePdf(name: String, pageSize: PDRectangle = PDRectangle.LETTER): File {
        val file = File(tempDir, name)
        PDDocument().use { doc ->
            val page = PDPage(pageSize)
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 12f)
                cs.newLineAtOffset(72f, 700f)
                cs.showText("Phase 2 test page content")
                cs.endText()
            }
            doc.save(file)
        }
        return file
    }

    private fun createZip(name: String, entries: Map<String, String>): File {
        val file = File(tempDir, name)
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            for ((path, content) in entries) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return file
    }

    // --------------------------------------------------------- Item 9: File size calculation

    @Test
    fun getFileSize_returnsAccurateSizeAndHandlesMissingFile() {
        val realFile = File(tempDir, "bytes.bin")
        val payload = ByteArray(12_345) { it.toByte() }
        realFile.writeBytes(payload)

        val actual = PdfEngine.getFileSize(context, Uri.fromFile(realFile))
        assertEquals(12_345L, actual)

        val missing = File(tempDir, "does_not_exist.pdf")
        assertEquals(0L, PdfEngine.getFileSize(context, Uri.fromFile(missing)))
    }

    // --------------------------------------------------------- Item 10: Excel numeric precision

    @Test
    fun xlsx_generalAndNumericFormatting_preservesLongPrecision() {
        val styles = XlsxToPdf.Styles()
        val generalXf = XlsxToPdf.Xf(numFmtId = 0, fontId = 0, fillId = 0)

        assertEquals(
            "1234567890123456",
            XlsxToPdf.formatNumeric("1234567890123456", generalXf, styles, false)
        )
        assertEquals(
            "98765.4321098765",
            XlsxToPdf.general("98765.432109876500")
        )
    }

    // --------------------------------------------------------- Item 11: Excel currency, 1904 dates, cols > AN

    @Test
    fun xlsx_currencySymbols_1904Dates_andColumnsBeyondAN() {
        val styles = XlsxToPdf.Styles()
        styles.numFmts[164] = "[\$₹-4009]#,##0.00"
        styles.numFmts[165] = "€#,##0.00"
        styles.numFmts[166] = "£#,##0.00"
        styles.numFmts[167] = "#,##0.00 \"CHF\""

        assertEquals("₹1,234.56", XlsxToPdf.formatNumeric("1234.56", XlsxToPdf.Xf(164, 0, 0), styles))
        assertEquals("€99.50", XlsxToPdf.formatNumeric("99.5", XlsxToPdf.Xf(165, 0, 0), styles))
        assertEquals("£42.00", XlsxToPdf.formatNumeric("42", XlsxToPdf.Xf(166, 0, 0), styles))
        assertEquals("10.00 CHF", XlsxToPdf.formatNumeric("10", XlsxToPdf.Xf(167, 0, 0), styles))

        // 1900 vs 1904 date system: serial 0 is 1899-12-30 (1900) vs 1904-01-01 (1904)
        val date1900 = XlsxToPdf.formatDate(45000.0, 14, null, date1904 = false)
        val date1904 = XlsxToPdf.formatDate(45000.0, 14, null, date1904 = true)
        assertTrue("1904 date system must shift by ~4 years ($date1900 vs $date1904)", date1900 != date1904)
        assertTrue("Expected 2023 in 1900 system, got $date1900", date1900.endsWith("2023"))
        assertTrue("Expected 2027 in 1904 system, got $date1904", date1904.endsWith("2027"))

        // Real .xlsx ZIP with date1904="1" and cell in column AZ (index 51, beyond AN=39)
        val xlsx = createZip(
            "wide_1904.xlsx",
            mapOf(
                "xl/workbook.xml" to """
                    <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                      <workbookPr date1904="1"/>
                      <sheets>
                        <sheet name="Wide" sheetId="1" r:id="rId1"/>
                      </sheets>
                    </workbook>
                """.trimIndent(),
                "xl/_rels/workbook.xml.rels" to """
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
                    </Relationships>
                """.trimIndent(),
                "xl/styles.xml" to """
                    <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <numFmts count="0"/>
                      <fonts count="1"><font><b/><i/><u/><color rgb="FFFF0000"/></font></fonts>
                      <fills count="1"><fill><patternFill patternType="none"/></fill></fills>
                      <cellXfs count="1"><xf numFmtId="0" fontId="0" fillId="0"><alignment wrapText="1"/></xf></cellXfs>
                    </styleSheet>
                """.trimIndent(),
                "xl/worksheets/sheet1.xml" to """
                    <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <sheetData>
                        <row r="1">
                          <c r="AZ1" t="inlineStr" s="0"><is><t>Far Column AZ</t></is></c>
                        </row>
                      </sheetData>
                    </worksheet>
                """.trimIndent()
            )
        )
        OoxmlPackage(xlsx).use { pkg ->
            val info = XlsxToPdf.parseWorkbookInfo(pkg)
            assertTrue("Expected date1904=true", info.date1904)
            val parsedStyles = XlsxToPdf.parseStyles(pkg)
            assertTrue(parsedStyles.fonts[0]?.italic == true)
            assertTrue(parsedStyles.fonts[0]?.underline == true)
            assertTrue(parsedStyles.xfs[0].wrapText)
            val sheet = XlsxToPdf.parseSheet(pkg, "xl/worksheets/sheet1.xml", "Wide", emptyList(), parsedStyles, info.date1904)
            val azCell = sheet.rows.first().cells.firstOrNull { it.col == 51 }
            assertEquals("Far Column AZ", azCell?.text)
            assertFalse(sheet.colsTruncated)
        }
    }

    // --------------------------------------------------------- Item 12: Word parsing

    @Test
    fun docx_parsesStyleNumbering_tableImages_equations_firstLine_andWarnings() {
        val docx = createZip(
            "phase2.docx",
            mapOf(
                "word/styles.xml" to """
                    <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                      <w:style w:type="paragraph" w:styleId="ListBulletCustom">
                        <w:pPr>
                          <w:numPr><w:ilvl w:val="0"/><w:numId w:val="7"/></w:numPr>
                        </w:pPr>
                      </w:style>
                    </w:styles>
                """.trimIndent(),
                "word/_rels/document.xml.rels" to """
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rIdImg" Target="media/sample.png"/>
                    </Relationships>
                """.trimIndent(),
                "word/document.xml" to """
                    <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                                xmlns:m="http://schemas.openxmlformats.org/officeDocument/2006/math"
                                xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                                xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                                xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                      <w:body>
                        <w:p>
                          <w:pPr><w:pStyle w:val="ListBulletCustom"/></w:pPr>
                          <w:r><w:t>Bullet item via style</w:t></w:r>
                        </w:p>
                        <w:p>
                          <w:pPr><w:ind w:firstLine="720"/></w:pPr>
                          <w:r><w:t>Indented paragraph</w:t></w:r>
                        </w:p>
                        <w:p>
                          <m:oMath>
                            <m:f>
                              <m:num><m:r><m:t>a</m:t></m:r></m:num>
                              <m:den><m:r><m:t>b</m:t></m:r></m:den>
                            </m:f>
                          </m:oMath>
                        </w:p>
                        <w:p>
                          <w:object/>
                        </w:p>
                        <w:tbl>
                          <w:tblGrid><w:gridCol w:w="5000"/></w:tblGrid>
                          <w:tr>
                            <w:tc>
                              <w:p>
                                <w:r>
                                  <w:drawing>
                                    <wp:extent cx="914400" cy="914400"/>
                                    <a:blip r:embed="rIdImg"/>
                                  </w:drawing>
                                </w:r>
                              </w:p>
                            </w:tc>
                          </w:tr>
                        </w:tbl>
                      </w:body>
                    </w:document>
                """.trimIndent()
            )
        )
        val summary = DocxToPdf.parseForTest(docx)
        assertTrue("Expected style-based numbering to be inherited", summary.hasStyleNumbering)
        assertEquals(1, summary.tableImageCount)
        assertTrue("Expected equation text (a)/(b), got ${summary.equationTexts}", summary.equationTexts.any { it.contains("(a)/(b)") })
        assertTrue("Expected firstLine indent = 36pt, got ${summary.firstLineIndents}", summary.firstLineIndents.any { it == 36f })
        assertTrue("Expected unsupported warning for OLE object", summary.warnings.any { it.contains("OLE", ignoreCase = true) })
    }

    // --------------------------------------------------------- Item 13: PowerPoint parsing

    @Test
    fun pptx_parsesPictureBg_connectorArrows_mergedRowSpan_andCtrTitle() {
        val pptx = createZip(
            "phase2.pptx",
            mapOf(
                "ppt/slides/_rels/slide1.xml.rels" to """
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rIdBg" Target="../media/bg.png"/>
                    </Relationships>
                """.trimIndent(),
                "ppt/slides/slide1.xml" to """
                    <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                           xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                           xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                      <p:cSld>
                        <p:bg>
                          <p:bgPr>
                            <a:blipFill><a:blip r:embed="rIdBg"/></a:blipFill>
                          </p:bgPr>
                        </p:bg>
                        <p:spTree>
                          <p:sp>
                            <p:nvSpPr><p:nvPr><p:ph type="ctrTitle"/></p:nvPr></p:nvSpPr>
                            <p:txBody><a:p><a:r><a:t>Centered Title</a:t></a:r></a:p></p:txBody>
                          </p:sp>
                          <p:cxnSp>
                            <p:spPr>
                              <a:xfrm flipH="1"><a:off x="0" y="0"/><a:ext cx="1270000" cy="635000"/></a:xfrm>
                              <a:ln w="19050">
                                <a:solidFill><a:srgbClr val="0000FF"/></a:solidFill>
                                <a:tailEnd type="triangle"/>
                              </a:ln>
                            </p:spPr>
                          </p:cxnSp>
                          <p:graphicFrame>
                            <p:xfrm><a:off x="0" y="0"/><a:ext cx="2000000" cy="600000"/></p:xfrm>
                            <a:graphic>
                              <a:graphicData>
                                <a:tbl>
                                  <a:tblGrid><a:gridCol w="1000000"/><a:gridCol w="1000000"/></a:tblGrid>
                                  <a:tr h="300000">
                                    <a:tc rowSpan="2"><a:txBody><a:p><a:r><a:t>Span</a:t></a:r></a:p></a:txBody></a:tc>
                                    <a:tc><a:txBody><a:p><a:r><a:t>R1C2</a:t></a:r></a:p></a:txBody></a:tc>
                                  </a:tr>
                                  <a:tr h="300000">
                                    <a:tc vMerge="1"><a:txBody><a:p/></a:txBody></a:tc>
                                    <a:tc><a:txBody><a:p><a:r><a:t>R2C2</a:t></a:r></a:p></a:txBody></a:tc>
                                  </a:tr>
                                </a:tbl>
                              </a:graphicData>
                            </a:graphic>
                          </p:graphicFrame>
                        </p:spTree>
                      </p:cSld>
                    </p:sld>
                """.trimIndent()
            )
        )
        val summary = PptxToPdf.parseFirstSlideForTest(pptx)
        assertTrue("Expected picture background rIdBg", summary.hasPictureBackground)
        assertEquals(1, summary.connectorCount)
        assertEquals(1, summary.connectorsWithArrows)
        assertEquals(2, summary.mergedRowSpanCount)
        assertTrue("Expected ctrTitle placeholder", summary.ctrTitleFound)
    }

    // --------------------------------------------------------- Item 14: Crop then Resize

    @Test
    fun cropThenResize_prependsClipPathToKeepCroppedContentHidden() = runBlocking {
        val src = createSimplePdf("crop_src.pdf", PDRectangle(0f, 0f, 400f, 600f))
        val cropped = PageOps.cropPages(context, src, listOf(0), 0.1f, 0.1f, 0.1f, 0.1f)
        val resized = PageOps.resizePages(context, cropped, listOf(0), 595f, 842f)

        PDDocument.load(resized).use { doc ->
            val page = doc.getPage(0)
            assertEquals(595f, page.mediaBox.width, 0.5f)
            assertEquals(842f, page.mediaBox.height, 0.5f)
            assertEquals(595f, page.cropBox.width, 0.5f)
            assertEquals(842f, page.cropBox.height, 0.5f)
            assertFalse("Stale TrimBox should be cleared", page.cosObject.containsKey(COSName.TRIM_BOX))

            val streams = page.contentStreams.asSequence().toList()
            assertTrue("Expected prepended content stream", streams.isNotEmpty())
            val firstStream = streams.first().createInputStream().use { it.readBytes().toString(Charsets.ISO_8859_1) }
            assertTrue("Expected clipping operator 'W' in prepended stream: $firstStream", Regex("\\bW\\b").containsMatchIn(firstStream))
            assertTrue("Expected cropped rect coords (40 60 320 480) in stream: $firstStream", firstStream.contains("40 60 320 480 re"))
        }
    }

    // --------------------------------------------------------- Item 15: Secure temp deletion

    @Test
    fun secureDelete_wipesAndRemovesDecryptedTempFile() {
        val sensitive = File(tempDir, "view_dec_secret.pdf")
        sensitive.writeText("TOP SECRET DECRYPTED CONTENT")
        assertTrue(sensitive.exists())

        ViewerSession.secureDelete(sensitive, wipe = true)
        assertFalse("Decrypted temp file must be removed", sensitive.exists())
    }

    // --------------------------------------------------------- Item 16: Batch cancellation & stale run guard

    @Test
    fun batchManager_cancelAndRestart_preventsStaleRunOverwrite() = runBlocking {
        val startedFirst = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        BatchManager.testProcessor = { _, _, _, job, _ ->
            if (job.name.startsWith("old_")) {
                startedFirst.countDown()
                // Simulate slow blocking work that ignores cancellation briefly
                releaseFirst.await(2, TimeUnit.SECONDS)
                listOf(OutputFile(File(tempDir, "old_out.pdf"), "old_out.pdf"))
            } else if (job.name == "fail_file.pdf") {
                throw IllegalStateException("Simulated corrupt file")
            } else {
                delay(20)
                listOf(OutputFile(File(tempDir, "new_out.pdf"), "new_out.pdf"))
            }
        }

        BatchManager.start(
            context,
            BatchOperation.CONVERT,
            BatchOptions(),
            listOf(Uri.parse("content://test/old") to "old_1.pdf")
        )
        assertTrue(startedFirst.await(2, TimeUnit.SECONDS))

        BatchManager.cancel()
        assertFalse(BatchManager.state.value.running)
        assertEquals(JobStatus.CANCELLED, BatchManager.state.value.jobs.first().status)

        // Start a fresh batch while the old blocking call is still unwinding
        BatchManager.start(
            context,
            BatchOperation.ROTATE,
            BatchOptions(),
            listOf(
                Uri.parse("content://test/good") to "good_file.pdf",
                Uri.parse("content://test/fail") to "fail_file.pdf"
            )
        )
        releaseFirst.countDown()

        val deadline = System.currentTimeMillis() + 3000L
        while (BatchManager.state.value.running && System.currentTimeMillis() < deadline) {
            delay(25)
        }
        val finalState = BatchManager.state.value
        assertFalse(finalState.running)
        assertTrue(finalState.finished)
        assertEquals(BatchOperation.ROTATE, finalState.operation)
        assertEquals(2, finalState.jobs.size)
        assertEquals(JobStatus.DONE, finalState.jobs[0].status)
        assertEquals(JobStatus.FAILED, finalState.jobs[1].status)
        assertEquals("Simulated corrupt file", finalState.jobs[1].error)
        assertEquals(1, finalState.doneCount)
        assertEquals(1, finalState.failedCount)
    }

    // --------------------------------------------------------- Item 17: PDF editing restrictions

    @Test
    fun editRestrictions_blocksModifyAndAssembleOnRestrictedPdf() {
        val restrictedFile = File(tempDir, "restricted.pdf")
        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle.LETTER))
            val ap = AccessPermission().apply {
                setCanModify(false)
                setCanAssembleDocument(false)
                setCanModifyAnnotations(false)
                setCanExtractContent(false)
            }
            val policy = StandardProtectionPolicy("owner123", "", ap)
            policy.encryptionKeyLength = 128
            doc.protect(policy)
            doc.save(restrictedFile)
        }

        PDDocument.load(restrictedFile, "").use { loaded ->
            var modifyBlocked = false
            try {
                PdfEngine.checkModifyPermission(loaded, "edit metadata on this PDF")
            } catch (e: SecurityException) {
                modifyBlocked = e.message?.contains("restricted", ignoreCase = true) == true
            }
            assertTrue("Expected modify permission to be blocked with clear message", modifyBlocked)

            var assembleBlocked = false
            try {
                PdfEngine.checkAssemblePermission(loaded, "reorder pages")
            } catch (e: SecurityException) {
                assembleBlocked = e.message?.contains("restricted", ignoreCase = true) == true
            }
            assertTrue("Expected assemble permission to be blocked with clear message", assembleBlocked)
        }
    }
}
