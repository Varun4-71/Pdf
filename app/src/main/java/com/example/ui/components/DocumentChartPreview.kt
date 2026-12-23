package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.ChartPalette
import com.example.model.GraphBlock
import com.example.model.GraphEntry
import com.example.model.GraphType
import com.example.ui.theme.BorderStrong
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.SurfaceWhite
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min

private val PreviewCardShape = RoundedCornerShape(12.dp)
private val SwatchShape = RoundedCornerShape(3.dp)

@Composable
fun DocumentChartPreview(
    block: GraphBlock,
    modifier: Modifier = Modifier
) {
    val entries = block.entries
    val total = remember(entries) { entries.sumOf { it.numericValue.toDouble() }.toFloat() }
    val paletteColors = remember { ChartPalette.argb.map { Color(it) } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(PreviewCardShape)
            .background(SurfaceWhite)
            .border(1.dp, BorderSubtle, PreviewCardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (block.title.isNotBlank()) {
            Text(
                text = block.title.trim(),
                style = MaterialTheme.typography.titleSmall.copy(
                    color = InkPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceSubtle),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Add a data point to preview",
                    style = MaterialTheme.typography.bodySmall.copy(color = InkMuted)
                )
            }
        } else {
            when (block.type) {
                GraphType.BAR -> BarChartCanvas(entries, paletteColors)
                GraphType.LINE -> LineChartCanvas(entries)
                GraphType.PIE -> PieChartWithLegend(entries, total, paletteColors)
            }
        }
    }
}

@Composable
private fun BarChartCanvas(
    entries: List<GraphEntry>,
    palette: List<Color>
) {
    val maxVal = remember(entries) { niceMaxValue(entries.maxOfOrNull { it.numericValue } ?: 0f) }
    val gridPaintColor = BorderSubtle
    val axisPaintColor = BorderStrong
    val tickColorInt = InkMuted.toArgb()
    val valColorInt = InkSecondary.toArgb()
    val lblColorInt = InkMuted.toArgb()

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp)
    ) {
        val yLabelSpace = 34.dp.toPx()
        val xLabelSpace = 24.dp.toPx()
        val topSpace = 18.dp.toPx()
        val axisLeft = yLabelSpace
        val axisTop = topSpace
        val axisBottom = size.height - xLabelSpace
        val chartW = (size.width - axisLeft - 4.dp.toPx()).coerceAtLeast(10f)
        val chartH = (axisBottom - axisTop).coerceAtLeast(10f)

        val tickPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = tickColorInt
            textSize = 9.5.sp.toPx()
            textAlign = android.graphics.Paint.Align.RIGHT
        }
        val valPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = valColorInt
            textSize = 9.5.sp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }
        val lblPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = lblColorInt
            textSize = 9.5.sp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
        }

        for (i in 0..4) {
            val frac = i / 4f
            val gy = axisTop + chartH * (1f - frac)
            drawLine(
                color = if (i == 0) axisPaintColor else gridPaintColor,
                start = Offset(axisLeft, gy),
                end = Offset(axisLeft + chartW, gy),
                strokeWidth = if (i == 0) 1.2.dp.toPx() else 0.8.dp.toPx()
            )
            drawContext.canvas.nativeCanvas.drawText(
                formatPreviewNumber(maxVal * frac),
                axisLeft - 6.dp.toPx(),
                gy + 3.dp.toPx(),
                tickPaint
            )
        }

        val count = entries.size
        val slotW = chartW / count
        val barW = (slotW * 0.56f).coerceIn(8.dp.toPx(), 44.dp.toPx())
        val radius = min(6.dp.toPx(), barW / 2f)

        val maxLabels = (chartW / 44.dp.toPx()).toInt().coerceAtLeast(2)
        val labelStep = ceil(count.toFloat() / maxLabels).toInt().coerceAtLeast(1)
        val showValueLabels = slotW >= 26.dp.toPx()

        entries.forEachIndexed { idx, entry ->
            val v = entry.numericValue
            val barH = chartH * (v / maxVal).coerceIn(0f, 1f)
            val cx = axisLeft + slotW * idx + slotW / 2f
            val bx = cx - barW / 2f
            val by = axisBottom - barH
            if (barH > 1f) {
                drawRoundRect(
                    color = palette[idx % palette.size],
                    topLeft = Offset(bx, by),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(radius, radius)
                )
            }
            if (showValueLabels || idx % labelStep == 0) {
                drawContext.canvas.nativeCanvas.drawText(
                    formatPreviewNumber(v),
                    cx,
                    by - 5.dp.toPx(),
                    valPaint
                )
            }
            if (idx % labelStep == 0) {
                val maxChars = ((slotW * labelStep) / 6.dp.toPx()).toInt().coerceAtLeast(3)
                val clean = entry.label.trim().ifEmpty { "-" }.let {
                    if (it.length > maxChars) it.take(maxChars - 1) + "…" else it
                }
                drawContext.canvas.nativeCanvas.drawText(
                    clean,
                    cx,
                    axisBottom + 15.dp.toPx(),
                    lblPaint
                )
            }
        }
    }
}

@Composable
private fun LineChartCanvas(entries: List<GraphEntry>) {
    val maxVal = remember(entries) { niceMaxValue(entries.maxOfOrNull { it.numericValue } ?: 0f) }
    val gridPaintColor = BorderSubtle
    val axisPaintColor = BorderStrong
    val dotRingColor = SurfaceWhite
    val lineColor = PrimaryBlue
    val tickColorInt = InkMuted.toArgb()
    val valColorInt = InkSecondary.toArgb()
    val lblColorInt = InkMuted.toArgb()

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp)
    ) {
        val yLabelSpace = 34.dp.toPx()
        val xLabelSpace = 24.dp.toPx()
        val topSpace = 18.dp.toPx()
        val axisLeft = yLabelSpace
        val axisTop = topSpace
        val axisBottom = size.height - xLabelSpace
        val chartW = (size.width - axisLeft - 8.dp.toPx()).coerceAtLeast(10f)
        val chartH = (axisBottom - axisTop).coerceAtLeast(10f)

        val tickPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = tickColorInt
            textSize = 9.5.sp.toPx()
            textAlign = android.graphics.Paint.Align.RIGHT
        }
        val valPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = valColorInt
            textSize = 9.5.sp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }
        val lblPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = lblColorInt
            textSize = 9.5.sp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
        }

        for (i in 0..4) {
            val frac = i / 4f
            val gy = axisTop + chartH * (1f - frac)
            drawLine(
                color = if (i == 0) axisPaintColor else gridPaintColor,
                start = Offset(axisLeft, gy),
                end = Offset(axisLeft + chartW, gy),
                strokeWidth = if (i == 0) 1.2.dp.toPx() else 0.8.dp.toPx()
            )
            drawContext.canvas.nativeCanvas.drawText(
                formatPreviewNumber(maxVal * frac),
                axisLeft - 6.dp.toPx(),
                gy + 3.dp.toPx(),
                tickPaint
            )
        }

        val count = entries.size
        val stepX = if (count <= 1) 0f else chartW / (count - 1)
        val points = entries.mapIndexed { idx, entry ->
            val px = if (count == 1) axisLeft + chartW / 2f else axisLeft + idx * stepX
            val py = axisBottom - chartH * (entry.numericValue / maxVal).coerceIn(0f, 1f)
            Offset(px, py)
        }

        if (points.size >= 2) {
            val areaPath = Path().apply {
                moveTo(points.first().x, axisBottom)
                points.forEach { lineTo(it.x, it.y) }
                lineTo(points.last().x, axisBottom)
                close()
            }
            drawPath(path = areaPath, color = lineColor.copy(alpha = 0.14f))

            val linePath = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
            }
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        val slotW = if (count <= 1) chartW else chartW / count
        val maxLabels = (chartW / 44.dp.toPx()).toInt().coerceAtLeast(2)
        val labelStep = ceil(count.toFloat() / maxLabels).toInt().coerceAtLeast(1)
        val showValueLabels = slotW >= 28.dp.toPx()
        points.forEachIndexed { idx, pt ->
            drawCircle(color = dotRingColor, radius = 5.5.dp.toPx(), center = pt)
            drawCircle(color = lineColor, radius = 3.8.dp.toPx(), center = pt)
            if (showValueLabels || idx % labelStep == 0 || idx == points.lastIndex) {
                drawContext.canvas.nativeCanvas.drawText(
                    formatPreviewNumber(entries[idx].numericValue),
                    pt.x,
                    pt.y - 8.dp.toPx(),
                    valPaint
                )
            }
            if (idx % labelStep == 0 || idx == points.lastIndex) {
                val maxChars = ((slotW * labelStep) / 6.dp.toPx()).toInt().coerceAtLeast(3)
                val clean = entries[idx].label.trim().ifEmpty { "-" }.let {
                    if (it.length > maxChars) it.take(maxChars - 1) + "…" else it
                }
                drawContext.canvas.nativeCanvas.drawText(
                    clean,
                    pt.x,
                    axisBottom + 15.dp.toPx(),
                    lblPaint
                )
            }
        }
    }
}

@Composable
private fun PieChartWithLegend(
    entries: List<GraphEntry>,
    total: Float,
    palette: List<Color>
) {
    val emptyPieColor = BorderSubtle
    val sepPieColor = SurfaceWhite
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Canvas(modifier = Modifier.size(126.dp)) {
            if (total <= 0f) {
                drawCircle(color = emptyPieColor)
            } else {
                var startAngle = -90f
                val activeCount = entries.count { it.numericValue > 0f }
                entries.forEachIndexed { idx, entry ->
                    val v = entry.numericValue
                    if (v <= 0f) return@forEachIndexed
                    val sweep = (v / total) * 360f
                    drawArc(
                        color = palette[idx % palette.size],
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = true
                    )
                    if (activeCount > 1) {
                        drawArc(
                            color = sepPieColor,
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = true,
                            style = Stroke(width = 1.8.dp.toPx())
                        )
                    }
                    startAngle += sweep
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            entries.forEachIndexed { idx, entry ->
                val pct = if (total > 0f) kotlin.math.round(entry.numericValue / total * 100f).toInt() else 0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(SwatchShape)
                            .background(palette[idx % palette.size])
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = entry.label.ifBlank { "Item ${idx + 1}" },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = InkPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${formatPreviewNumber(entry.numericValue)} ($pct%)",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = InkMuted,
                            fontSize = 11.sp
                        )
                    )
                }
            }
        }
    }
}

private fun niceMaxValue(rawMax: Float): Float {
    if (rawMax <= 0f) return 10f
    val padded = rawMax * 1.1f
    return when {
        padded <= 10f -> ceil(padded)
        padded <= 50f -> ceil(padded / 5f) * 5f
        padded <= 100f -> ceil(padded / 10f) * 10f
        else -> ceil(padded / 25f) * 25f
    }
}

private fun formatPreviewNumber(value: Float): String {
    if (!value.isFinite()) return "0"
    val absVal = abs(value)
    return when {
        absVal >= 1_000_000f -> String.format(Locale.US, "%.1fM", value / 1_000_000f)
        absVal >= 10_000f -> String.format(Locale.US, "%.1fK", value / 1_000f)
        abs(value - value.toLong()) < 0.01f -> value.toLong().toString()
        else -> String.format(Locale.US, "%.1f", value)
    }
}
