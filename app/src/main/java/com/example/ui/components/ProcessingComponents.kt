package com.example.ui.components

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.engine.FileUtils
import com.example.engine.OutputFile
import com.example.model.OperationKind
import com.example.ui.theme.BorderStrong
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.SurfaceWhite
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

/**
 * Optional navigation hook provided by [com.example.MainActivity] so output cards can open
 * generated PDFs directly inside the Nexus Viewer without passing callbacks through every screen.
 */
val LocalOpenInViewer = compositionLocalOf<((Uri) -> Unit)?> { null }

/** Reads the Android global animator scale so decorative loops pause cleanly under reduced motion. */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * Pure, crash-safe formatter for output metadata pills across single- and multi-file results.
 */
object OutputMetadataFormatter {

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> {
                val kb = safe / 1024.0
                if (kb >= 100.0) String.format(Locale.US, "%.0f KB", kb)
                else String.format(Locale.US, "%.1f KB", kb)
            }
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun safeFileName(outputName: String?, file: File?): String {
        val fromName = outputName?.trim().orEmpty()
        if (fromName.isNotEmpty()) return fromName
        val fromFile = file?.name?.trim().orEmpty()
        if (fromFile.isNotEmpty()) return fromFile
        return "document.pdf"
    }

    fun fileCountLabel(count: Int): String {
        val safe = count.coerceAtLeast(0)
        return if (safe == 1) "1 file" else "$safe files"
    }

    fun pageCountLabel(count: Int?): String? {
        if (count == null || count <= 0) return null
        return if (count == 1) "1 page" else "$count pages"
    }

    fun totalSizeBytes(outputs: List<OutputFile>): Long {
        var total = 0L
        for (item in outputs) {
            try {
                if (item.file.exists()) {
                    total += item.file.length().coerceAtLeast(0L)
                }
            } catch (_: Exception) {
                // Skip unreadable cache entries cleanly.
            }
        }
        return total
    }

    fun summaryForSingle(
        outputFile: File?,
        isImageCollection: Boolean,
        imageFiles: List<File>,
        pageCount: Int? = null
    ): String {
        val parts = ArrayList<String>(3)
        val sizeBytes = try {
            outputFile?.takeIf { it.exists() }?.length() ?: 0L
        } catch (_: Exception) {
            0L
        }
        if (sizeBytes > 0L) parts.add(formatBytes(sizeBytes))
        if (isImageCollection && imageFiles.isNotEmpty()) {
            parts.add(fileCountLabel(imageFiles.size))
        } else {
            pageCountLabel(pageCount)?.let { parts.add(it) }
        }
        return parts.joinToString(" · ").ifEmpty { "Ready" }
    }

    fun summaryForMultiple(outputs: List<OutputFile>): String {
        val count = fileCountLabel(outputs.size)
        val total = totalSizeBytes(outputs)
        return if (total > 0L) "$count · ${formatBytes(total)}" else count
    }
}

/**
 * Shared, restrained Nexus geometric animation cue with operation-specific motion per [OperationKind].
 * Uses pure Compose Canvas with semantic theme tokens and pauses smoothly under reduced motion.
 */
@Composable
fun DocumentProcessAnimation(
    kind: OperationKind,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    reducedMotion: Boolean = rememberReducedMotion()
) {
    val accent = PrimaryBlue
    val accentSoft = PrimaryBlueSoft
    val ink = InkPrimary
    val stroke = BorderStrong
    val surface = SurfaceWhite
    val subtle = SurfaceSubtle
    val trackBg = MaterialTheme.colorScheme.surfaceVariant

    val rawPhase = if (reducedMotion) {
        0.25f
    } else {
        val transition = rememberInfiniteTransition(label = "doc_process_${kind.name}")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )
        animated
    }

    // Smooth sinusoidal pulse in [0f..1f] for calm, non-jarring loops.
    val wave = ((sin((rawPhase * 2.0 * PI) - PI / 2.0) + 1.0) / 2.0).toFloat()

    Canvas(
        modifier = modifier
            .size(size)
            .testTag("process_anim_${kind.name.lowercase(Locale.ROOT)}")
            .semantics { contentDescription = kind.label }
    ) {
        val w = this.size.width
        val h = this.size.height
        val lineW = (w * 0.032f).coerceAtLeast(1.8f)

        // Subtle calm circular backing ring matching Nexus brand aesthetic.
        drawRoundRect(
            color = subtle,
            topLeft = Offset(w * 0.04f, h * 0.04f),
            size = Size(w * 0.92f, h * 0.92f),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f)
        )
        drawRoundRect(
            color = stroke.copy(alpha = 0.5f),
            topLeft = Offset(w * 0.04f, h * 0.04f),
            size = Size(w * 0.92f, h * 0.92f),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
            style = Stroke(width = lineW * 0.7f)
        )

        when (kind) {
            OperationKind.CONVERT -> drawConvert(w, h, lineW, wave, surface, accent, accentSoft, ink, stroke)
            OperationKind.COMPRESS -> drawCompress(w, h, lineW, wave, surface, accent, accentSoft, ink, stroke)
            OperationKind.MERGE -> drawMerge(w, h, lineW, wave, surface, accent, accentSoft, ink, stroke)
            OperationKind.SPLIT -> drawSplit(w, h, lineW, wave, surface, accent, accentSoft, ink, stroke)
            OperationKind.ORGANIZE -> drawOrganize(w, h, lineW, rawPhase, surface, accent, accentSoft, ink, stroke)
            OperationKind.PAGE_OPS -> drawPageOps(w, h, lineW, wave, surface, accent, accentSoft, ink, stroke)
            OperationKind.IMAGE_TO_PDF -> drawImageToPdf(w, h, lineW, wave, surface, accent, accentSoft, ink, stroke)
            OperationKind.PDF_TO_IMAGES -> drawPdfToImages(w, h, lineW, wave, surface, accent, accentSoft, ink, stroke)
            OperationKind.BATCH -> drawBatch(w, h, lineW, rawPhase, surface, accent, accentSoft, ink, trackBg)
        }
    }
}

private fun DrawScope.drawSheet(
    topLeft: Offset,
    sheetSize: Size,
    fill: Color,
    border: Color,
    strokeW: Float,
    corner: Float = sheetSize.minDimension * 0.14f
) {
    drawRoundRect(
        color = fill,
        topLeft = topLeft,
        size = sheetSize,
        cornerRadius = CornerRadius(corner, corner)
    )
    drawRoundRect(
        color = border,
        topLeft = topLeft,
        size = sheetSize,
        cornerRadius = CornerRadius(corner, corner),
        style = Stroke(width = strokeW)
    )
}

private fun DrawScope.drawConvert(
    w: Float,
    h: Float,
    sw: Float,
    wave: Float,
    surface: Color,
    accent: Color,
    accentSoft: Color,
    ink: Color,
    stroke: Color
) {
    // Morph gently between wide source document and portrait PDF sheet.
    val docW = w * (0.50f - 0.10f * wave)
    val docH = h * (0.38f + 0.18f * wave)
    val left = (w - docW) / 2f
    val top = (h - docH) / 2f
    drawSheet(Offset(left, top), Size(docW, docH), surface, ink.copy(alpha = 0.72f), sw)
    // Corner accent badge transforming smoothly.
    val fold = docW * 0.24f
    val cornerPath = Path().apply {
        moveTo(left + docW - fold, top)
        lineTo(left + docW, top + fold)
        lineTo(left + docW - fold, top + fold)
        close()
    }
    drawPath(cornerPath, accent)
    // Content lines
    val padX = docW * 0.18f
    for (row in 0..2) {
        val ly = top + docH * (0.40f + row * 0.18f)
        val endX = if (row == 2) left + docW - padX * 1.6f else left + docW - padX
        drawLine(
            color = if (row == 0) accentSoft else stroke,
            start = Offset(left + padX, ly),
            end = Offset(endX, ly),
            strokeWidth = sw * 1.05f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawCompress(
    w: Float,
    h: Float,
    sw: Float,
    wave: Float,
    surface: Color,
    accent: Color,
    accentSoft: Color,
    ink: Color,
    stroke: Color
) {
    val inset = w * (0.04f + 0.08f * wave)
    val docW = w * 0.42f - inset * 0.5f
    val docH = h * 0.54f - inset * 0.4f
    val left = (w - docW) / 2f
    val top = (h - docH) / 2f
    drawSheet(Offset(left, top), Size(docW, docH), surface, ink.copy(alpha = 0.78f), sw)
    drawRoundRect(
        color = accentSoft,
        topLeft = Offset(left + docW * 0.18f, top + docH * 0.22f),
        size = Size(docW * 0.64f, docH * 0.20f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )
    drawLine(
        color = stroke,
        start = Offset(left + docW * 0.18f, top + docH * 0.58f),
        end = Offset(left + docW * 0.82f, top + docH * 0.58f),
        strokeWidth = sw,
        cap = StrokeCap.Round
    )
    // Inward opposing compression brackets
    val leftBarX = w * (0.14f + 0.08f * wave)
    val rightBarX = w - leftBarX
    drawLine(accent, Offset(leftBarX, h * 0.36f), Offset(leftBarX, h * 0.64f), sw * 1.35f, StrokeCap.Round)
    drawLine(accent, Offset(rightBarX, h * 0.36f), Offset(rightBarX, h * 0.64f), sw * 1.35f, StrokeCap.Round)
}

private fun DrawScope.drawMerge(
    w: Float,
    h: Float,
    sw: Float,
    wave: Float,
    surface: Color,
    accent: Color,
    accentSoft: Color,
    ink: Color,
    stroke: Color
) {
    val sheetW = w * 0.34f
    val sheetH = h * 0.44f
    val spread = w * (0.14f * (1f - wave))
    val cy = (h - sheetH) / 2f
    drawSheet(Offset(w / 2f - sheetW / 2f - spread, cy - spread * 0.15f), Size(sheetW, sheetH), accentSoft, accent.copy(alpha = 0.7f), sw)
    drawSheet(Offset(w / 2f - sheetW / 2f + spread, cy + spread * 0.15f), Size(sheetW, sheetH), surface, ink.copy(alpha = 0.8f), sw)
    drawLine(accent, Offset(w / 2f - sheetW * 0.25f + spread, h * 0.44f + spread * 0.15f), Offset(w / 2f + sheetW * 0.25f + spread, h * 0.44f + spread * 0.15f), sw, StrokeCap.Round)
    drawLine(stroke, Offset(w / 2f - sheetW * 0.25f + spread, h * 0.54f + spread * 0.15f), Offset(w / 2f + sheetW * 0.12f + spread, h * 0.54f + spread * 0.15f), sw, StrokeCap.Round)
}

private fun DrawScope.drawSplit(
    w: Float,
    h: Float,
    sw: Float,
    wave: Float,
    surface: Color,
    accent: Color,
    accentSoft: Color,
    ink: Color,
    stroke: Color
) {
    val halfW = w * 0.22f
    val sheetH = h * 0.48f
    val gap = w * (0.02f + 0.10f * wave)
    val top = (h - sheetH) / 2f
    drawSheet(Offset(w / 2f - halfW - gap / 2f, top), Size(halfW, sheetH), surface, ink.copy(alpha = 0.75f), sw)
    drawSheet(Offset(w / 2f + gap / 2f, top), Size(halfW, sheetH), accentSoft, accent, sw)
    // Clean central cut hairline
    drawLine(
        color = accent,
        start = Offset(w / 2f, h * 0.18f),
        end = Offset(w / 2f, h * 0.82f),
        strokeWidth = sw * 0.9f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = stroke,
        start = Offset(w / 2f - halfW - gap / 2f + halfW * 0.24f, top + sheetH * 0.45f),
        end = Offset(w / 2f - gap / 2f - halfW * 0.22f, top + sheetH * 0.45f),
        strokeWidth = sw * 0.85f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawOrganize(
    w: Float,
    h: Float,
    sw: Float,
    phase: Float,
    surface: Color,
    accent: Color,
    accentSoft: Color,
    ink: Color,
    stroke: Color
) {
    val tile = w * 0.22f
    val gap = w * 0.08f
    val left0 = (w - (tile * 2f + gap)) / 2f
    val top0 = (h - (tile * 2f + gap)) / 2f
    val shift = if (phase < 0.5f) phase * 2f else (1f - (phase - 0.5f) * 2f)
    val dx = (tile + gap) * shift
    // Static background tiles
    drawSheet(Offset(left0 + tile + gap, top0), Size(tile, tile), surface, stroke, sw)
    drawSheet(Offset(left0, top0 + tile + gap), Size(tile, tile), surface, stroke, sw)
    // Swapping primary tiles
    drawSheet(Offset(left0 + dx, top0 + dx * 0.0f), Size(tile, tile), accentSoft, accent, sw)
    drawSheet(Offset(left0 + tile + gap - dx, top0 + tile + gap), Size(tile, tile), surface, ink.copy(alpha = 0.78f), sw)
}

private fun DrawScope.drawPageOps(
    w: Float,
    h: Float,
    sw: Float,
    wave: Float,
    surface: Color,
    accent: Color,
    accentSoft: Color,
    ink: Color,
    stroke: Color
) {
    val sheetW = w * 0.42f
    val sheetH = h * 0.54f
    val left = (w - sheetW) / 2f
    val top = (h - sheetH) / 2f
    drawSheet(Offset(left, top), Size(sheetW, sheetH), surface, ink.copy(alpha = 0.78f), sw)
    // Targeted horizontal layer sweep
    val barY = top + sheetH * (0.24f + 0.46f * wave)
    drawRoundRect(
        color = accentSoft,
        topLeft = Offset(left + sheetW * 0.14f, barY - h * 0.045f),
        size = Size(sheetW * 0.72f, h * 0.09f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )
    drawLine(
        color = accent,
        start = Offset(left - w * 0.05f, barY),
        end = Offset(left + sheetW + w * 0.05f, barY),
        strokeWidth = sw * 1.1f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = stroke,
        start = Offset(left + sheetW * 0.2f, top + sheetH * 0.78f),
        end = Offset(left + sheetW * 0.7f, top + sheetH * 0.78f),
        strokeWidth = sw * 0.9f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawImageToPdf(
    w: Float,
    h: Float,
    sw: Float,
    wave: Float,
    surface: Color,
    accent: Color,
    accentSoft: Color,
    ink: Color,
    stroke: Color
) {
    val sheetW = w * 0.40f
    val sheetH = h * 0.52f
    val left = (w - sheetW) / 2f
    val top = (h - sheetH) / 2f
    drawSheet(Offset(left, top), Size(sheetW, sheetH), surface, ink.copy(alpha = 0.8f), sw)
    // Image frame sliding cleanly into the page bounds
    val slide = (1f - wave) * h * 0.08f
    val fx = left + sheetW * 0.14f
    val fy = top + sheetH * 0.18f - slide
    val fw = sheetW * 0.72f
    val fh = sheetH * 0.46f
    drawSheet(Offset(fx, fy), Size(fw, fh), accentSoft, accent, sw * 0.9f, corner = w * 0.04f)
    val mountain = Path().apply {
        moveTo(fx + fw * 0.12f, fy + fh * 0.82f)
        lineTo(fx + fw * 0.42f, fy + fh * 0.36f)
        lineTo(fx + fw * 0.66f, fy + fh * 0.64f)
        lineTo(fx + fw * 0.82f, fy + fh * 0.46f)
        lineTo(fx + fw * 0.90f, fy + fh * 0.82f)
        close()
    }
    drawPath(mountain, accent.copy(alpha = 0.75f))
    drawLine(stroke, Offset(left + sheetW * 0.18f, top + sheetH * 0.78f), Offset(left + sheetW * 0.78f, top + sheetH * 0.78f), sw, StrokeCap.Round)
}

private fun DrawScope.drawPdfToImages(
    w: Float,
    h: Float,
    sw: Float,
    wave: Float,
    surface: Color,
    accent: Color,
    accentSoft: Color,
    ink: Color,
    stroke: Color
) {
    val cardW = w * 0.32f
    val cardH = h * 0.40f
    val cx = w / 2f
    val cy = h / 2f
    val fanDeg = 6f + 12f * wave
    withTransform({ rotate(degrees = -fanDeg, pivot = Offset(cx, cy + cardH * 0.4f)) }) {
        drawSheet(Offset(cx - cardW / 2f - w * 0.04f, cy - cardH / 2f), Size(cardW, cardH), accentSoft, accent.copy(alpha = 0.8f), sw)
    }
    withTransform({ rotate(degrees = fanDeg, pivot = Offset(cx, cy + cardH * 0.4f)) }) {
        drawSheet(Offset(cx - cardW / 2f + w * 0.04f, cy - cardH / 2f), Size(cardW, cardH), surface, stroke, sw)
    }
    drawSheet(Offset(cx - cardW / 2f, cy - cardH / 2f - h * 0.02f), Size(cardW, cardH), surface, ink.copy(alpha = 0.82f), sw)
    drawCircle(color = accent, radius = w * 0.055f, center = Offset(cx - cardW * 0.18f, cy - cardH * 0.14f))
    drawLine(accent.copy(alpha = 0.7f), Offset(cx - cardW * 0.25f, cy + cardH * 0.14f), Offset(cx + cardW * 0.25f, cy + cardH * 0.14f), sw, StrokeCap.Round)
}

private fun DrawScope.drawBatch(
    w: Float,
    h: Float,
    sw: Float,
    phase: Float,
    surface: Color,
    accent: Color,
    accentSoft: Color,
    ink: Color,
    trackBg: Color
) {
    val barW = w * 0.56f
    val barH = h * 0.10f
    val left = (w - barW) / 2f
    val activeIdx = ((phase * 3f).toInt()).coerceIn(0, 2)
    val localPhase = (phase * 3f) % 1f
    for (row in 0..2) {
        val top = h * (0.26f + row * 0.19f)
        drawRoundRect(
            color = if (row == activeIdx) accentSoft else trackBg,
            topLeft = Offset(left, top),
            size = Size(barW, barH),
            cornerRadius = CornerRadius(barH / 2f, barH / 2f)
        )
        drawRoundRect(
            color = if (row == activeIdx) accent else ink.copy(alpha = 0.16f),
            topLeft = Offset(left, top),
            size = Size(barW, barH),
            cornerRadius = CornerRadius(barH / 2f, barH / 2f),
            style = Stroke(width = sw * 0.45f)
        )
        val fillFrac = when {
            row < activeIdx -> 1f
            row == activeIdx -> (0.22f + 0.78f * localPhase).coerceIn(0f, 1f)
            else -> 0.15f
        }
        drawRoundRect(
            color = if (row <= activeIdx) accent else surface.copy(alpha = 0.45f),
            topLeft = Offset(left, top),
            size = Size(barW * fillFrac, barH),
            cornerRadius = CornerRadius(barH / 2f, barH / 2f)
        )
    }
}

/**
 * Opens an exported or saved file location cleanly, or returns an informative message if no
 * external file browser can handle the location directly.
 */
fun openOutputInViewerOrExternal(
    context: Context,
    file: File,
    mimeType: String,
    openInNexusViewer: ((Uri) -> Unit)?
): String? {
    if (!file.exists()) return "This file is no longer available. Run the task again."
    return try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        if (mimeType == "application/pdf" && openInNexusViewer != null) {
            openInNexusViewer(uri)
            null
        } else {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(viewIntent, "Open file"))
            null
        }
    } catch (_: Exception) {
        "No app found to open this file type."
    }
}

/**
 * Attempts to reveal a previously saved SAF document/folder in the system Files app.
 * Falls back cleanly to Downloads or an informative message if no handler is available.
 */
fun locateSavedLocation(context: Context, savedUri: Uri?): String? {
    if (savedUri == null) return null
    val candidates = ArrayList<Intent>()
    try {
        if (DocumentsContract.isTreeUri(savedUri)) {
            val treeId = DocumentsContract.getTreeDocumentId(savedUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(savedUri, treeId)
            candidates.add(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            )
        } else if (DocumentsContract.isDocumentUri(context, savedUri)) {
            candidates.add(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(savedUri, DocumentsContract.Document.MIME_TYPE_DIR)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            )
            candidates.add(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(savedUri, context.contentResolver.getType(savedUri) ?: "*/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            )
        }
    } catch (_: Exception) {
        // Proceed to generic Downloads/Files fallback.
    }
    candidates.add(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
    for (intent in candidates) {
        try {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                return null
            }
        } catch (_: Exception) {
            // Try next candidate.
        }
    }
    return "File saved. Open your device Files app to view it."
}

/** Utility to resolve a safe MIME type for output filenames. */
fun outputMimeTypeOf(fileName: String): String {
    return when (FileUtils.extensionOf(fileName)) {
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        else -> "*/*"
    }
}
