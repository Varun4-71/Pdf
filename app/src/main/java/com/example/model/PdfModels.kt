package com.example.model

import android.net.Uri
import java.io.File

enum class PdfToolAccent {
    PRIMARY, INDIGO, SUCCESS, WARNING, DANGER, TEAL, VIOLET
}

enum class PdfTool(
    val id: String,
    val title: String,
    val shortDescription: String,
    val accent: PdfToolAccent,
    val badge: String
) {
    MERGE(
        id = "merge",
        title = "Merge PDFs",
        shortDescription = "Combine multiple PDF documents into a single document",
        accent = PdfToolAccent.PRIMARY,
        badge = "1"
    ),
    SPLIT(
        id = "split",
        title = "Split PDF",
        shortDescription = "Extract specific page ranges or split into parts",
        accent = PdfToolAccent.INDIGO,
        badge = "2"
    ),
    COMPRESS(
        id = "compress",
        title = "Compress PDF",
        shortDescription = "Reduce file size with optimized compression presets",
        accent = PdfToolAccent.SUCCESS,
        badge = "3"
    ),
    EDIT_METADATA(
        id = "metadata",
        title = "Edit PDF / Metadata",
        shortDescription = "View and modify Title, Author, Subject & Keywords",
        accent = PdfToolAccent.WARNING,
        badge = "4"
    ),
    IMAGES_TO_PDF(
        id = "images_to_pdf",
        title = "Images to PDF",
        shortDescription = "Convert JPG & PNG images into a clean PDF document",
        accent = PdfToolAccent.DANGER,
        badge = "5"
    ),
    PDF_TO_IMAGES(
        id = "pdf_to_images",
        title = "PDF to Images",
        shortDescription = "Render and export PDF pages as high-res images",
        accent = PdfToolAccent.TEAL,
        badge = "6"
    ),
    ORGANIZE_PAGES(
        id = "organize",
        title = "Organize / Reorder",
        shortDescription = "Visually reorder, rotate 90°, or remove pages",
        accent = PdfToolAccent.INDIGO,
        badge = "7"
    ),
    ADD_PAGE_NUMBERS(
        id = "page_numbers",
        title = "Add Page Numbers",
        shortDescription = "Stamp custom page numbers with position and formatting",
        accent = PdfToolAccent.VIOLET,
        badge = "8"
    )
}

data class SelectedFile(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val pageCount: Int = 0
)

data class PdfMetadata(
    val title: String = "",
    val author: String = "",
    val subject: String = "",
    val keywords: String = "",
    val creator: String = "",
    val producer: String = "",
    val pageCount: Int = 0,
    val fileSizeFormatted: String = ""
)

data class PageItem(
    val pageIndex: Int, // 0-based
    val originalPageNumber: Int, // 1-based display
    var rotationDegrees: Int = 0, // 0, 90, 180, 270
    var isSelected: Boolean = true
)

enum class CompressionLevel(
    val title: String,
    val description: String,
    val scale: Float,
    val quality: Int,
    val targetDpi: Int
) {
    LIGHT("Light Compression", "High quality (150 DPI images, 85% JPEG)", 1.0f, 85, 150),
    STANDARD("Standard (Recommended)", "Balanced size & quality (120 DPI images, 70% JPEG)", 0.8f, 70, 120),
    STRONG("Strong Compression", "Smallest size for sharing (90 DPI images, 50% JPEG)", 0.6f, 50, 90)
}

enum class PageNumberPosition(val title: String) {
    BOTTOM_CENTER("Bottom Center"),
    BOTTOM_RIGHT("Bottom Right"),
    BOTTOM_LEFT("Bottom Left"),
    TOP_CENTER("Top Center"),
    TOP_RIGHT("Top Right"),
    TOP_LEFT("Top Left")
}

enum class PageNumberFormat(val template: String, val preview: String) {
    PAGE_N("Page {n}", "Page 1"),
    PAGE_N_OF_TOTAL("Page {n} of {total}", "Page 1 of 5"),
    N_SLASH_TOTAL("{n} / {total}", "1 / 5"),
    DASH_N_DASH("- {n} -", "- 1 -"),
    ONLY_N("{n}", "1")
}

/** Operation families used by the shared Nexus processing animation system. */
enum class OperationKind(val label: String) {
    CONVERT("Converting"),
    COMPRESS("Compressing"),
    MERGE("Merging"),
    SPLIT("Splitting"),
    ORGANIZE("Organizing"),
    PAGE_OPS("Updating pages"),
    IMAGE_TO_PDF("Binding images"),
    PDF_TO_IMAGES("Rendering pages"),
    BATCH("Batch queue")
}

sealed class ProcessState {
    object Idle : ProcessState()

    /**
     * Active processing state.
     * [progress] is `null` when an operation cannot report a truthful percentage (indeterminate),
     * or a real fraction in `0f..1f` reported by the engine (determinate).
     */
    data class Processing(
        val progress: Float? = null,
        val message: String,
        val kind: OperationKind = OperationKind.PAGE_OPS
    ) : ProcessState() {
        val isIndeterminate: Boolean
            get() = progress == null || !progress.isFinite()

        val clampedProgress: Float?
            get() = progress?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)

        companion object {
            fun indeterminate(
                stage: String,
                kind: OperationKind = OperationKind.PAGE_OPS
            ): Processing = Processing(progress = null, message = stage, kind = kind)

            fun determinate(
                fraction: Float,
                stage: String,
                kind: OperationKind = OperationKind.PAGE_OPS
            ): Processing = Processing(
                progress = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else null,
                message = stage,
                kind = kind
            )
        }
    }

    data class Success(
        val outputFile: File,
        val outputName: String,
        val details: String,
        val isImageCollection: Boolean = false,
        val imageFiles: List<File> = emptyList(),
        val kind: OperationKind = OperationKind.PAGE_OPS,
        val pageCount: Int? = null
    ) : ProcessState()

    data class Error(
        val message: String,
        val kind: OperationKind = OperationKind.PAGE_OPS
    ) : ProcessState()
}

