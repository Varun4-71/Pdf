package com.example.model

import androidx.compose.runtime.Immutable
import java.util.concurrent.atomic.AtomicInteger

private val blockIdCounter = AtomicInteger(1)

fun nextBlockId(prefix: String = "blk"): String = "${prefix}_${blockIdCounter.getAndIncrement()}"

@Immutable
enum class GraphType(val label: String) {
    BAR("Bar"),
    LINE("Line"),
    PIE("Pie")
}

@Immutable
data class GraphEntry(
    val id: String = nextBlockId("pt"),
    val label: String,
    val valueText: String
) {
    val numericValue: Float
        get() = valueText.trim()
            .replace(",", "")
            .replace("%", "")
            .toFloatOrNull()
            ?.takeIf { it.isFinite() }
            ?.coerceAtLeast(0f) ?: 0f
}

@Immutable
sealed interface DocBlock {
    val id: String
    val isExpanded: Boolean
}

@Immutable
data class HeadingBlock(
    override val id: String = nextBlockId("hdg"),
    val text: String = "",
    val level: Int = 1,
    override val isExpanded: Boolean = true
) : DocBlock

@Immutable
data class TextBlock(
    override val id: String = nextBlockId("txt"),
    val text: String = "",
    override val isExpanded: Boolean = true
) : DocBlock

@Immutable
data class TableBlock(
    override val id: String = nextBlockId("tbl"),
    val title: String = "",
    val headers: List<String> = listOf("Column 1", "Column 2", "Column 3"),
    val rows: List<List<String>> = listOf(
        listOf("", "", ""),
        listOf("", "", "")
    ),
    val hasHeaderRow: Boolean = true,
    override val isExpanded: Boolean = true
) : DocBlock {
    val columnCount: Int get() = headers.size.coerceAtLeast(1)
    val rowCount: Int get() = rows.size
}

@Immutable
data class GraphBlock(
    override val id: String = nextBlockId("grf"),
    val title: String = "",
    val type: GraphType = GraphType.BAR,
    val entries: List<GraphEntry> = listOf(
        GraphEntry(label = "Item 1", valueText = "24"),
        GraphEntry(label = "Item 2", valueText = "42"),
        GraphEntry(label = "Item 3", valueText = "31")
    ),
    override val isExpanded: Boolean = true
) : DocBlock

@Immutable
data class CustomDocumentOptions(
    val title: String = "",
    val pageSize: PageSizePreset = PageSizePreset.A4,
    val landscape: Boolean = false,
    val template: BlankTemplate = BlankTemplate.PLAIN,
    val marginPt: Float = 44f
)

@Immutable
data class CustomDocumentResult(
    val file: java.io.File,
    val pageCount: Int
)

/**
 * Extracts chartable label/value pairs from a table.
 * Picks column 0 for labels and the first column (index >= 1) containing numeric data for values.
 */
fun tableToGraphBlock(table: TableBlock): GraphBlock {
    val colCount = table.columnCount
    val labelCol = 0
    val valueCol = if (colCount < 2) {
        0
    } else {
        (1 until colCount).firstOrNull { col ->
            table.rows.any { row ->
                row.getOrNull(col)
                    ?.trim()
                    ?.replace(",", "")
                    ?.replace("%", "")
                    ?.toFloatOrNull() != null
            }
        } ?: 1
    }

    val entries = table.rows.mapIndexedNotNull { idx, row ->
        val rawLabel = row.getOrNull(labelCol)?.trim().orEmpty()
        val rawVal = row.getOrNull(valueCol)?.trim().orEmpty()
        if (rawLabel.isEmpty() && rawVal.isEmpty()) {
            null
        } else {
            GraphEntry(
                id = nextBlockId("pt"),
                label = rawLabel.ifEmpty { "Row ${idx + 1}" },
                valueText = rawVal.ifEmpty { "0" }
            )
        }
    }.ifEmpty {
        listOf(
            GraphEntry(label = "Row 1", valueText = "0"),
            GraphEntry(label = "Row 2", valueText = "0")
        )
    }

    val graphTitle = when {
        table.title.isNotBlank() -> table.title.trim()
        table.hasHeaderRow && table.headers.getOrNull(valueCol)?.isNotBlank() == true ->
            table.headers[valueCol].trim()
        else -> "Chart"
    }

    return GraphBlock(
        id = nextBlockId("grf"),
        title = graphTitle,
        type = GraphType.BAR,
        entries = entries,
        isExpanded = true
    )
}
