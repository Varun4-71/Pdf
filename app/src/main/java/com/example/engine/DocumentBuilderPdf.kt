package com.example.engine

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.model.BlankTemplate
import com.example.model.CustomDocumentOptions
import com.example.model.CustomDocumentResult
import com.example.model.DocBlock
import com.example.model.GraphBlock
import com.example.model.GraphType
import com.example.model.HeadingBlock
import com.example.model.TableBlock
import com.example.model.TextBlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Shared crisp chart palette used by both the live Compose preview and vector PDF output. */
object ChartPalette {
    val argb: IntArray = intArrayOf(
        Color.rgb(37, 99, 235),   // Royal Cobalt
        Color.rgb(79, 70, 229),   // Indigo
        Color.rgb(13, 148, 136),  // Teal
        Color.rgb(5, 150, 105),   // Emerald
        Color.rgb(217, 119, 6),   // Amber
        Color.rgb(220, 38, 38),   // Red
        Color.rgb(124, 58, 237),  // Violet
        Color.rgb(71, 85, 105)    // Slate
    )

    fun colorAt(index: Int): Int = argb[index % argb.size]
}

/**
 * Vector PDF builder for custom user-authored documents containing titles, headings,
 * paragraphs, wrapped/paginated tables, and Bar/Line/Pie charts.
 */
object DocumentBuilderPdf {

    private val inkPrimary = Color.rgb(15, 23, 42)
    private val inkSecondary = Color.rgb(51, 65, 85)
    private val inkMuted = Color.rgb(100, 116, 139)
    private val borderColor = Color.rgb(203, 213, 225)
    private val gridColor = Color.rgb(226, 232, 240)
    private val headerBg = Color.rgb(239, 246, 255)
    private val zebraBg = Color.rgb(248, 250, 252)
    private val accentBlue = Color.rgb(37, 99, 235)
    private val lineFillBlue = Color.argb(38, 37, 99, 235)

    suspend fun create(
        context: Context,
        options: CustomDocumentOptions,
        blocks: List<DocBlock>,
        baseName: String = "Document",
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): CustomDocumentResult = withContext(Dispatchers.IO) {
        onProgress(0f, "Preparing document")
        val safeBase = baseName
            .trim()
            .replace(Regex("[^A-Za-z0-9 _-]"), "")
            .replace(Regex("\\s+"), "_")
            .take(48)
            .ifBlank { "Document" }
        val out = FileUtils.newFile(context, safeBase, "pdf")
        val pageW = if (options.landscape) options.pageSize.heightPt else options.pageSize.widthPt
        val pageH = if (options.landscape) options.pageSize.widthPt else options.pageSize.heightPt
        val margin = options.marginPt.coerceIn(24f, min(pageW, pageH) * 0.2f)
        val contentW = (pageW - margin * 2f).coerceAtLeast(100f)
        val bottomLimit = pageH - margin - 18f

        val pdf = PdfDocument()
        var pageIndex = 0
        var currentPage: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = margin

        fun finishCurrentPage() {
            currentPage?.let { p ->
                val c = p.canvas
                val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = inkMuted
                    textSize = 8.5f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                }
                c.drawText("Page $pageIndex", pageW / 2f, pageH - margin * 0.45f, footerPaint)
                pdf.finishPage(p)
                currentPage = null
                canvas = null
            }
        }

        fun startNewPage(): Canvas {
            finishCurrentPage()
            pageIndex++
            val p = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageIndex).create())
            currentPage = p
            val c = p.canvas
            c.drawColor(Color.WHITE)
            drawTemplate(c, pageW, pageH, options.template)
            canvas = c
            y = margin
            return c
        }

        fun ensureSpace(needed: Float): Canvas {
            val c = canvas ?: return startNewPage()
            return if (y + needed > bottomLimit && y > margin + 2f) {
                startNewPage()
            } else {
                c
            }
        }

        try {
            var c = startNewPage()

            // Optional document title header
            val docTitle = options.title.trim()
            if (docTitle.isNotEmpty()) {
                val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = inkPrimary
                    textSize = 22f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val layout = buildLayout(docTitle, titlePaint, contentW.toInt())
                c = ensureSpace(layout.height + 18f)
                c.save()
                c.translate(margin, y)
                layout.draw(c)
                c.restore()
                y += layout.height + 8f
                val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentBlue
                    strokeWidth = 2.2f
                }
                c.drawLine(margin, y, margin + min(72f, contentW), y, rulePaint)
                val faintRule = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = gridColor
                    strokeWidth = 0.8f
                }
                c.drawLine(margin + min(72f, contentW), y, margin + contentW, y, faintRule)
                y += 18f
            }

            val totalBlocks = (blocks.size + 1).coerceAtLeast(1)
            blocks.forEachIndexed { blockIdx, block ->
                onProgress(blockIdx.toFloat() / totalBlocks, "Rendering block ${blockIdx + 1} of ${blocks.size}")
                when (block) {
                    is HeadingBlock -> {
                        val txt = block.text.trim()
                        if (txt.isEmpty()) return@forEachIndexed
                        val isH1 = block.level == 1
                        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = if (isH1) inkPrimary else inkSecondary
                            textSize = if (isH1) 15.5f else 12.5f
                            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                        }
                        val layout = buildLayout(txt, paint, contentW.toInt())
                        if (y > margin + 2f) y += if (isH1) 10f else 6f
                        c = ensureSpace(layout.height + 24f)
                        c.save()
                        c.translate(margin, y)
                        layout.draw(c)
                        c.restore()
                        y += layout.height + (if (isH1) 6f else 4f)
                    }

                    is TextBlock -> {
                        val txt = block.text.trimEnd()
                        if (txt.isBlank()) return@forEachIndexed
                        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = inkSecondary
                            textSize = 11f
                            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                        }
                        val layout = buildLayout(txt, paint, contentW.toInt())
                        var lineIdx = 0
                        while (lineIdx < layout.lineCount) {
                            val topOfLine = layout.getLineTop(lineIdx)
                            val avail = (bottomLimit - y).coerceAtLeast(0f)
                            val lineH = (layout.getLineBottom(lineIdx) - topOfLine).toFloat()
                            if (avail < lineH && y > margin + 2f) {
                                c = startNewPage()
                            }
                            val remaining = bottomLimit - y
                            var endLine = lineIdx
                            while (endLine < layout.lineCount &&
                                layout.getLineBottom(endLine) - topOfLine <= remaining
                            ) {
                                endLine++
                            }
                            if (endLine == lineIdx) endLine = lineIdx + 1
                            val sliceH = (layout.getLineBottom(endLine - 1) - topOfLine).toFloat()
                            c = canvas ?: startNewPage()
                            c.save()
                            c.clipRect(margin, y, margin + contentW, y + sliceH + 2f)
                            c.translate(margin, y - topOfLine)
                            layout.draw(c)
                            c.restore()
                            y += sliceH
                            lineIdx = endLine
                        }
                        y += 12f
                    }

                    is TableBlock -> {
                        val cols = block.columnCount
                        if (cols <= 0) return@forEachIndexed
                        val colW = contentW / cols
                        val padX = 7f
                        val padY = 6f
                        val textAvailW = (colW - padX * 2f).toInt().coerceAtLeast(18)

                        val titleText = block.title.trim()
                        if (titleText.isNotEmpty()) {
                            val tPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = inkPrimary
                                textSize = 11.5f
                                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                            }
                            val tLayout = buildLayout(titleText, tPaint, contentW.toInt())
                            c = ensureSpace(tLayout.height + 44f)
                            c.save()
                            c.translate(margin, y)
                            tLayout.draw(c)
                            c.restore()
                            y += tLayout.height + 6f
                        }

                        val headerTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = inkPrimary
                            textSize = 9.5f
                            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                        }
                        val bodyTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = inkSecondary
                            textSize = 9.5f
                            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                        }
                        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
                        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.STROKE
                            color = borderColor
                            strokeWidth = 0.7f
                        }

                        fun drawTableRow(
                            cells: List<String>,
                            isHeader: Boolean,
                            zebra: Boolean
                        ) {
                            val layouts = (0 until cols).map { colIdx ->
                                val raw = cells.getOrNull(colIdx).orEmpty()
                                buildLayout(
                                    raw,
                                    if (isHeader) headerTextPaint else bodyTextPaint,
                                    textAvailW
                                )
                            }
                            val maxTextH = layouts.maxOfOrNull { it.height.toFloat() } ?: 12f
                            val maxRowH = (bottomLimit - margin).coerceAtLeast(36f)
                            val rowH = max(24f, maxTextH + padY * 2f).coerceAtMost(maxRowH)

                            if (y + rowH > bottomLimit && y > margin + 2f) {
                                c = startNewPage()
                                if (!isHeader && block.hasHeaderRow) {
                                    drawTableRow(block.headers, isHeader = true, zebra = false)
                                }
                            }
                            val targetCanvas = canvas ?: startNewPage()

                            // Background fill
                            if (isHeader || zebra) {
                                fillPaint.color = if (isHeader) headerBg else zebraBg
                                targetCanvas.drawRect(margin, y, margin + contentW, y + rowH, fillPaint)
                            }
                            // Border box
                            targetCanvas.drawRect(margin, y, margin + contentW, y + rowH, strokePaint)

                            // Vertical lines & cell text clipped strictly inside the cell bounds
                            for (colIdx in 0 until cols) {
                                val cellX = margin + colIdx * colW
                                if (colIdx > 0) {
                                    targetCanvas.drawLine(cellX, y, cellX, y + rowH, strokePaint)
                                }
                                val cellLayout = layouts[colIdx]
                                val textY = if (cellLayout.height + padY * 2f > rowH) {
                                    y + padY
                                } else {
                                    y + (rowH - cellLayout.height) / 2f
                                }
                                targetCanvas.save()
                                targetCanvas.clipRect(cellX + 1f, y + 1f, cellX + colW - 1f, y + rowH - 1f)
                                targetCanvas.translate(cellX + padX, textY)
                                cellLayout.draw(targetCanvas)
                                targetCanvas.restore()
                            }
                            y += rowH
                        }

                        if (block.hasHeaderRow) {
                            drawTableRow(block.headers, isHeader = true, zebra = false)
                        }
                        block.rows.forEachIndexed { rowIdx, row ->
                            drawTableRow(row, isHeader = false, zebra = rowIdx % 2 == 1)
                        }
                        y += 14f
                    }

                    is GraphBlock -> {
                        val chartCardH = (if (block.type == GraphType.PIE) 215f else 225f)
                            .coerceAtMost(bottomLimit - margin - 8f)
                        if (y > margin + 2f) y += 4f
                        c = ensureSpace(chartCardH + 8f)
                        drawGraphCard(c, margin, y, contentW, chartCardH, block)
                        y += chartCardH + 14f
                    }
                }
            }

            onProgress(blocks.size.toFloat() / totalBlocks, "Saving PDF")
            finishCurrentPage()
            FileOutputStream(out).use { pdf.writeTo(it) }
            onProgress(1f, "Done")
        } catch (t: Throwable) {
            if (out.exists()) out.delete()
            throw t
        } finally {
            pdf.close()
        }

        CustomDocumentResult(file = out, pageCount = pageIndex.coerceAtLeast(1))
    }

    private fun buildLayout(text: String, paint: TextPaint, widthPx: Int): StaticLayout {
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, widthPx.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.15f)
            .setIncludePad(false)
            .build()
    }

    private fun drawGraphCard(
        c: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        block: GraphBlock
    ) {
        val cardRect = RectF(left, top, left + width, top + height)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = 0.85f
        }
        c.drawRoundRect(cardRect, 10f, 10f, bgPaint)
        c.drawRoundRect(cardRect, 10f, 10f, borderPaint)

        val pad = 16f
        var chartTop = top + pad
        val title = block.title.trim()
        if (title.isNotEmpty()) {
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkPrimary
                textSize = 12f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            c.drawText(title, left + pad, chartTop + 10f, titlePaint)
            chartTop += 22f
        }

        val plotLeft = left + pad
        val plotRight = left + width - pad
        val plotBottom = top + height - pad
        val plotW = (plotRight - plotLeft).coerceAtLeast(60f)
        val plotH = (plotBottom - chartTop).coerceAtLeast(60f)

        val entries = block.entries
        if (entries.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkMuted
                textSize = 10f
                textAlign = Paint.Align.CENTER
            }
            c.drawText("No data points", left + width / 2f, chartTop + plotH / 2f, emptyPaint)
            return
        }

        when (block.type) {
            GraphType.BAR -> drawBarChart(c, plotLeft, chartTop, plotW, plotH, entries)
            GraphType.LINE -> drawLineChart(c, plotLeft, chartTop, plotW, plotH, entries)
            GraphType.PIE -> drawPieChart(c, plotLeft, chartTop, plotW, plotH, entries)
        }
    }

    private fun drawBarChart(
        c: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        entries: List<com.example.model.GraphEntry>
    ) {
        val maxVal = niceMax(entries.maxOfOrNull { it.numericValue } ?: 0f)
        val yLabelW = 34f
        val xLabelH = 26f
        val valLabelH = 14f
        val axisLeft = left + yLabelW
        val axisTop = top + valLabelH
        val axisBottom = top + height - xLabelH
        val chartW = (width - yLabelW).coerceAtLeast(30f)
        val chartH = (axisBottom - axisTop).coerceAtLeast(30f)

        drawYGrid(c, axisLeft, axisTop, chartW, chartH, maxVal)

        val count = entries.size
        val slotW = chartW / count
        val barW = (slotW * 0.56f).coerceIn(6f, 46f)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 8f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 8f
            textAlign = Paint.Align.CENTER
        }

        val maxLabels = (chartW / 38f).toInt().coerceAtLeast(2)
        val labelStep = ceil(count.toFloat() / maxLabels).toInt().coerceAtLeast(1)
        val showValueLabels = slotW >= 22f

        entries.forEachIndexed { idx, entry ->
            val v = entry.numericValue
            val ratio = (v / maxVal).coerceIn(0f, 1f)
            val barH = chartH * ratio
            val cx = axisLeft + slotW * idx + slotW / 2f
            val bx = cx - barW / 2f
            val by = axisBottom - barH
            barPaint.color = ChartPalette.colorAt(idx)
            val r = min(4f, barW / 2f)
            val barRect = RectF(bx, by, bx + barW, axisBottom)
            if (barH > 0.5f) {
                val path = Path().apply {
                    addRoundRect(
                        barRect,
                        floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f),
                        Path.Direction.CW
                    )
                }
                c.drawPath(path, barPaint)
            }
            if (showValueLabels || idx % labelStep == 0) {
                c.drawText(formatNumber(v), cx, by - 4f, valPaint)
            }
            if (idx % labelStep == 0) {
                c.drawText(truncateLabel(entry.label, slotW * labelStep), cx, axisBottom + 14f, lblPaint)
            }
        }
    }

    private fun drawLineChart(
        c: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        entries: List<com.example.model.GraphEntry>
    ) {
        val maxVal = niceMax(entries.maxOfOrNull { it.numericValue } ?: 0f)
        val yLabelW = 34f
        val xLabelH = 26f
        val valLabelH = 14f
        val axisLeft = left + yLabelW
        val axisTop = top + valLabelH
        val axisBottom = top + height - xLabelH
        val chartW = (width - yLabelW).coerceAtLeast(30f)
        val chartH = (axisBottom - axisTop).coerceAtLeast(30f)

        drawYGrid(c, axisLeft, axisTop, chartW, chartH, maxVal)

        val count = entries.size
        val stepX = if (count <= 1) 0f else chartW / (count - 1)
        val points = entries.mapIndexed { idx, entry ->
            val px = if (count == 1) axisLeft + chartW / 2f else axisLeft + idx * stepX
            val ratio = (entry.numericValue / maxVal).coerceIn(0f, 1f)
            val py = axisBottom - chartH * ratio
            Pair(px, py)
        }

        if (points.size >= 2) {
            val fillPath = Path().apply {
                moveTo(points.first().first, axisBottom)
                points.forEach { (px, py) -> lineTo(px, py) }
                lineTo(points.last().first, axisBottom)
                close()
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = lineFillBlue
                style = Paint.Style.FILL
            }
            c.drawPath(fillPath, fillPaint)

            val linePath = Path().apply {
                moveTo(points.first().first, points.first().second)
                for (i in 1 until points.size) lineTo(points[i].first, points[i].second)
            }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentBlue
                style = Paint.Style.STROKE
                strokeWidth = 2.2f
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            c.drawPath(linePath, linePaint)
        }

        val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentBlue }
        val dotRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 8f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 8f
            textAlign = Paint.Align.CENTER
        }
        val slotW = if (count <= 1) chartW else chartW / count
        val maxLabels = (chartW / 38f).toInt().coerceAtLeast(2)
        val labelStep = ceil(count.toFloat() / maxLabels).toInt().coerceAtLeast(1)
        val showValueLabels = slotW >= 24f
        points.forEachIndexed { idx, (px, py) ->
            c.drawCircle(px, py, 4.5f, dotRing)
            c.drawCircle(px, py, 3.0f, dotFill)
            if (showValueLabels || idx % labelStep == 0 || idx == points.lastIndex) {
                c.drawText(formatNumber(entries[idx].numericValue), px, py - 8f, valPaint)
            }
            if (idx % labelStep == 0 || idx == points.lastIndex) {
                c.drawText(truncateLabel(entries[idx].label, slotW * labelStep), px, axisBottom + 14f, lblPaint)
            }
        }
    }

    private fun drawPieChart(
        c: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        entries: List<com.example.model.GraphEntry>
    ) {
        val total = entries.sumOf { it.numericValue.toDouble() }.toFloat()
        val pieDiameter = min(height - 8f, width * 0.44f).coerceAtLeast(60f)
        val cx = left + pieDiameter / 2f + 12f
        val cy = top + height / 2f
        val radius = pieDiameter / 2f
        val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        if (total <= 0f) {
            val emptyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = gridColor }
            c.drawOval(oval, emptyFill)
        } else {
            val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val sepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
            }
            var startAngle = -90f
            entries.forEachIndexed { idx, entry ->
                val v = entry.numericValue
                if (v <= 0f) return@forEachIndexed
                val sweep = (v / total) * 360f
                slicePaint.color = ChartPalette.colorAt(idx)
                c.drawArc(oval, startAngle, sweep, true, slicePaint)
                if (entries.count { it.numericValue > 0f } > 1) {
                    c.drawArc(oval, startAngle, sweep, true, sepPaint)
                }
                startAngle += sweep
            }
        }

        val legendLeft = cx + radius + 24f
        val legendW = (left + width - legendLeft).coerceAtLeast(60f)
        val rowH = 17f
        val maxRows = ((height - 8f) / rowH).toInt().coerceAtLeast(1)
        val hasOverflow = entries.size > maxRows
        val shown = if (hasOverflow && maxRows > 1) entries.take(maxRows - 1) else entries.take(maxRows)
        val overflowCount = entries.size - shown.size
        val displayRows = shown.size + (if (overflowCount > 0 && maxRows > 1) 1 else 0)
        val totalLegendH = displayRows * rowH
        var ly = top + ((height - totalLegendH) / 2f).coerceAtLeast(4f)

        val swatchPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = 9f
        }
        val pctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 8.5f
            textAlign = Paint.Align.RIGHT
        }

        shown.forEachIndexed { idx, entry ->
            swatchPaint.color = ChartPalette.colorAt(idx)
            val rect = RectF(legendLeft, ly + 3f, legendLeft + 8f, ly + 11f)
            c.drawRoundRect(rect, 2f, 2f, swatchPaint)
            val pct = if (total > 0f) kotlin.math.round(entry.numericValue / total * 100f).toInt() else 0
            val stat = "${formatNumber(entry.numericValue)} ($pct%)"
            val statW = pctPaint.measureText(stat)
            val availLabelW = (legendW - 14f - statW - 6f).coerceAtLeast(24f)
            val maxChars = (availLabelW / 4.8f).toInt().coerceAtLeast(3)
            val lbl = entry.label.ifBlank { "Item ${idx + 1}" }.let {
                if (it.length > maxChars) it.take(maxChars - 1) + "…" else it
            }
            c.drawText(lbl, legendLeft + 14f, ly + 10.5f, labelPaint)
            c.drawText(stat, left + width, ly + 10.5f, pctPaint)
            ly += rowH
        }
        if (overflowCount > 0 && maxRows > 1) {
            c.drawText("+$overflowCount more", legendLeft + 14f, ly + 10.5f, pctPaint.apply { textAlign = Paint.Align.LEFT })
        }
    }

    private fun drawYGrid(
        c: Canvas,
        axisLeft: Float,
        axisTop: Float,
        chartW: Float,
        chartH: Float,
        maxVal: Float
    ) {
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gridColor
            strokeWidth = 0.7f
        }
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            strokeWidth = 1f
        }
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 7.5f
            textAlign = Paint.Align.RIGHT
        }
        val steps = 4
        for (i in 0..steps) {
            val frac = i.toFloat() / steps
            val gy = axisTop + chartH * (1f - frac)
            c.drawLine(axisLeft, gy, axisLeft + chartW, gy, if (i == 0) basePaint else gridPaint)
            val tickVal = maxVal * frac
            c.drawText(formatNumber(tickVal), axisLeft - 5f, gy + 2.5f, tickPaint)
        }
    }

    private fun niceMax(rawMax: Float): Float {
        if (rawMax <= 0f) return 10f
        val padded = rawMax * 1.1f
        return when {
            padded <= 10f -> ceil(padded)
            padded <= 50f -> (ceil(padded / 5f) * 5f)
            padded <= 100f -> (ceil(padded / 10f) * 10f)
            else -> (ceil(padded / 25f) * 25f)
        }
    }

    private fun formatNumber(value: Float): String {
        if (!value.isFinite()) return "0"
        val absVal = kotlin.math.abs(value)
        return when {
            absVal >= 1_000_000f -> String.format(Locale.US, "%.1fM", value / 1_000_000f)
            absVal >= 10_000f -> String.format(Locale.US, "%.1fK", value / 1_000f)
            absVal < 1_000_000f && kotlin.math.abs(value - value.toLong()) < 0.01f -> value.toLong().toString()
            else -> String.format(Locale.US, "%.1f", value)
        }
    }

    private fun truncateLabel(label: String, slotWidth: Float): String {
        val clean = label.trim().ifEmpty { "-" }
        val maxChars = (slotWidth / 4.6f).toInt().coerceAtLeast(3)
        return if (clean.length > maxChars) clean.take(maxChars - 1) + "…" else clean
    }

    private fun drawTemplate(c: Canvas, w: Int, h: Int, template: BlankTemplate) {
        if (template == BlankTemplate.PLAIN) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(218, 224, 234)
            strokeWidth = 0.55f
        }
        when (template) {
            BlankTemplate.PLAIN -> Unit
            BlankTemplate.LINED -> {
                var y = 68f
                while (y < h - 36f) {
                    c.drawLine(36f, y, w - 36f, y, paint)
                    y += 24f
                }
            }
            BlankTemplate.GRID -> {
                var x = 20f
                while (x < w) {
                    c.drawLine(x, 0f, x, h.toFloat(), paint)
                    x += 20f
                }
                var y = 20f
                while (y < h) {
                    c.drawLine(0f, y, w.toFloat(), y, paint)
                    y += 20f
                }
            }
            BlankTemplate.DOTTED -> {
                paint.style = Paint.Style.FILL
                var y = 28f
                while (y < h - 20f) {
                    var x = 28f
                    while (x < w - 20f) {
                        c.drawCircle(x, y, 0.85f, paint)
                        x += 20f
                    }
                    y += 20f
                }
            }
        }
    }
}
