package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.DocumentBuilderPdf
import com.example.engine.ToolSessionStore
import com.example.model.BlankTemplate
import com.example.model.CustomDocumentOptions
import com.example.model.DocBlock
import com.example.model.GraphBlock
import com.example.model.HeadingBlock
import com.example.model.OperationKind
import com.example.model.PageSizePreset
import com.example.model.ProcessState
import com.example.model.TableBlock
import com.example.model.TextBlock
import com.example.model.nextBlockId
import com.example.model.tableToGraphBlock
import com.example.ui.components.AppTextField
import com.example.ui.components.ChoiceChips
import com.example.ui.components.GlassTopBar
import com.example.ui.components.GraphBlockCard
import com.example.ui.components.HeadingBlockCard
import com.example.ui.components.LabeledSlider
import com.example.ui.components.PrimaryButton
import com.example.ui.components.ProcessStatus
import com.example.ui.components.SwitchRow
import com.example.ui.components.TableBlockCard
import com.example.ui.components.TextBlockCard
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.IndigoSoft
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MeshBackground
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.SurfaceWhite
import com.example.ui.theme.TealAccent
import com.example.ui.theme.TealSoft
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningSoft
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val SettingsCardShape = RoundedCornerShape(16.dp)
private val AddChipShape = RoundedCornerShape(12.dp)

/**
 * Interactive blank document builder where users author custom text, headings,
 * smoothly expandable tables, and Bar/Line/Pie graphs, then export to a crisp vector PDF.
 */
@Composable
fun BlankDocumentScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val session = ToolSessionStore.blankDocument
    val docTitle = session.docTitle
    val sizeIndex = session.sizeIndex
    val landscape = session.landscape
    val templateIndex = session.templateIndex
    val marginPt = session.marginPt
    val pageSettingsExpanded = session.pageSettingsExpanded
    val blocks = session.blocks
    var state by remember { mutableStateOf<ProcessState>(ProcessState.Idle) }

    val sizes = remember { PageSizePreset.values() }
    val templates = remember { BlankTemplate.values() }

    fun resetResultIfNeeded() {
        if (state is ProcessState.Success || state is ProcessState.Error) {
            state = ProcessState.Idle
        }
    }

    fun scrollToEndSoon() {
        scope.launch {
            val target = (blocks.size + 3).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    fun appendBlock(block: DocBlock) {
        blocks.add(block)
        if (state !is ProcessState.Idle && state !is ProcessState.Processing) {
            state = ProcessState.Idle
        }
        scrollToEndSoon()
    }

    fun replaceBlockById(id: String, updated: DocBlock) {
        val idx = blocks.indexOfFirst { it.id == id }
        if (idx >= 0) {
            blocks[idx] = updated
            resetResultIfNeeded()
        }
    }

    fun deleteBlockById(id: String) {
        val idx = blocks.indexOfFirst { it.id == id }
        if (idx >= 0) {
            blocks.removeAt(idx)
            resetResultIfNeeded()
        }
    }

    fun moveBlockById(id: String, delta: Int) {
        val fromIdx = blocks.indexOfFirst { it.id == id }
        val toIdx = fromIdx + delta
        if (fromIdx >= 0 && toIdx in blocks.indices && fromIdx != toIdx) {
            val item = blocks.removeAt(fromIdx)
            blocks.add(toIdx, item)
            resetResultIfNeeded()
        }
    }

    fun createGraphFromTable(tableId: String) {
        val idx = blocks.indexOfFirst { it.id == tableId }
        val table = blocks.getOrNull(idx) as? TableBlock ?: return
        val graph = tableToGraphBlock(table)
        val insertAt = (idx + 1).coerceAtMost(blocks.size)
        blocks.add(insertAt, graph)
        resetResultIfNeeded()
        scope.launch {
            listState.animateScrollToItem((insertAt + 2).coerceAtLeast(0))
        }
    }

    fun createPdf() {
        if (state is ProcessState.Processing) return
        scope.launch {
            state = ProcessState.Processing.indeterminate("Building PDF pages", OperationKind.CONVERT)
            try {
                val baseName = docTitle.trim().ifBlank { "Document" }
                val options = CustomDocumentOptions(
                    title = docTitle,
                    pageSize = sizes[sizeIndex],
                    landscape = landscape,
                    template = templates[templateIndex],
                    marginPt = marginPt
                )
                val snapshot = blocks.toList()
                val result = DocumentBuilderPdf.create(
                    context = context,
                    options = options,
                    blocks = snapshot,
                    baseName = baseName,
                    onProgress = { p, stage ->
                        state = ProcessState.Processing.determinate(p, stage, OperationKind.CONVERT)
                    }
                )
                val tableCount = snapshot.count { it is TableBlock }
                val graphCount = snapshot.count { it is GraphBlock }
                val summary = buildList {
                    add("${result.pageCount} ${if (result.pageCount == 1) "page" else "pages"}")
                    add(sizes[sizeIndex].label)
                    if (tableCount > 0) add("$tableCount ${if (tableCount == 1) "table" else "tables"}")
                    if (graphCount > 0) add("$graphCount ${if (graphCount == 1) "graph" else "graphs"}")
                }.joinToString(" · ")
                state = ProcessState.Success(
                    result.file,
                    "${baseName}.pdf",
                    summary,
                    kind = OperationKind.CONVERT,
                    pageCount = result.pageCount
                )
            } catch (e: Exception) {
                state = ProcessState.Error(e.localizedMessage ?: "Could not create the PDF.", OperationKind.CONVERT)
            }
        }
    }

    val busy = state is ProcessState.Processing
    val done = state is ProcessState.Success
    val orientationLabel = if (landscape) "Landscape" else "Portrait"
    val settingsSummary = "${sizes[sizeIndex].label} · $orientationLabel · ${templates[templateIndex].label} · ${marginPt.roundToInt()} pt"

    MeshBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            GlassTopBar(
                title = "Create PDF",
                subtitle = "Type content, expandable tables & graphs",
                onBackClick = onBack
            )

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Document title
                item(key = "doc_title", contentType = "doc_title") {
                    Surface(
                        shape = SettingsCardShape,
                        color = SurfaceWhite,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppTextField(
                                value = docTitle,
                                onValueChange = {
                                    session.docTitle = it
                                    resetResultIfNeeded()
                                },
                                label = "Document title",
                                placeholder = "Optional title shown at top of page",
                                singleLine = true,
                                modifier = Modifier.testTag("doc_title_input")
                            )
                        }
                    }
                }

                // Compact collapsible page settings
                item(key = "page_settings", contentType = "page_settings") {
                    CollapsiblePageSettingsCard(
                        summary = settingsSummary,
                        expanded = pageSettingsExpanded,
                        onToggle = { session.pageSettingsExpanded = !pageSettingsExpanded },
                        sizes = sizes,
                        sizeIndex = sizeIndex,
                        onSelectSize = {
                            session.sizeIndex = it
                            resetResultIfNeeded()
                        },
                        landscape = landscape,
                        onLandscapeChange = {
                            session.landscape = it
                            resetResultIfNeeded()
                        },
                        templates = templates,
                        templateIndex = templateIndex,
                        onSelectTemplate = {
                            session.templateIndex = it
                            resetResultIfNeeded()
                        },
                        marginPt = marginPt,
                        onMarginChange = {
                            session.marginPt = it.roundToInt().toFloat()
                            resetResultIfNeeded()
                        }
                    )
                }

                // Editable content blocks
                itemsIndexed(
                    items = blocks,
                    key = { _, block -> block.id },
                    contentType = { _, block ->
                        when (block) {
                            is HeadingBlock -> "heading"
                            is TextBlock -> "text"
                            is TableBlock -> "table"
                            is GraphBlock -> "graph"
                        }
                    }
                ) { index, block ->
                    val canUp = index > 0
                    val canDown = index < blocks.lastIndex
                    when (block) {
                        is HeadingBlock -> HeadingBlockCard(
                            block = block,
                            canMoveUp = canUp,
                            canMoveDown = canDown,
                            onUpdate = { replaceBlockById(block.id, it) },
                            onMoveUp = { moveBlockById(block.id, -1) },
                            onMoveDown = { moveBlockById(block.id, 1) },
                            onDelete = { deleteBlockById(block.id) }
                        )
                        is TextBlock -> TextBlockCard(
                            block = block,
                            canMoveUp = canUp,
                            canMoveDown = canDown,
                            onUpdate = { replaceBlockById(block.id, it) },
                            onMoveUp = { moveBlockById(block.id, -1) },
                            onMoveDown = { moveBlockById(block.id, 1) },
                            onDelete = { deleteBlockById(block.id) }
                        )
                        is TableBlock -> TableBlockCard(
                            block = block,
                            canMoveUp = canUp,
                            canMoveDown = canDown,
                            onUpdate = { replaceBlockById(block.id, it) },
                            onCreateGraph = { createGraphFromTable(block.id) },
                            onMoveUp = { moveBlockById(block.id, -1) },
                            onMoveDown = { moveBlockById(block.id, 1) },
                            onDelete = { deleteBlockById(block.id) }
                        )
                        is GraphBlock -> GraphBlockCard(
                            block = block,
                            canMoveUp = canUp,
                            canMoveDown = canDown,
                            onUpdate = { replaceBlockById(block.id, it) },
                            onMoveUp = { moveBlockById(block.id, -1) },
                            onMoveDown = { moveBlockById(block.id, 1) },
                            onDelete = { deleteBlockById(block.id) }
                        )
                    }
                }

                // Quick-add toolbar
                item(key = "add_toolbar", contentType = "add_toolbar") {
                    AddBlockBar(
                        onAddText = { appendBlock(TextBlock(id = nextBlockId("txt"))) },
                        onAddHeading = { appendBlock(HeadingBlock(id = nextBlockId("hdg"))) },
                        onAddTable = { appendBlock(TableBlock(id = nextBlockId("tbl"))) },
                        onAddGraph = { appendBlock(GraphBlock(id = nextBlockId("grf"))) }
                    )
                }

                // Export progress / success / error card
                item(key = "process_status", contentType = "status") {
                    ProcessStatus(
                        state = state,
                        onReset = { state = ProcessState.Idle },
                        onRetry = { createPdf() }
                    )
                }
            }

            if (!busy && !done) {
                Surface(color = SurfaceWhite) {
                    Column {
                        HorizontalDivider(color = BorderSubtle)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            PrimaryButton(
                                text = "Create PDF",
                                icon = Icons.Rounded.PictureAsPdf,
                                onClick = { createPdf() },
                                modifier = Modifier.testTag("create_custom_pdf_button")
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun CollapsiblePageSettingsCard(
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    sizes: Array<PageSizePreset>,
    sizeIndex: Int,
    onSelectSize: (Int) -> Unit,
    landscape: Boolean,
    onLandscapeChange: (Boolean) -> Unit,
    templates: Array<BlankTemplate>,
    templateIndex: Int,
    onSelectTemplate: (Int) -> Unit,
    marginPt: Float,
    onMarginChange: (Float) -> Unit
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "settings_chevron"
    )

    Surface(
        shape = SettingsCardShape,
        color = SurfaceWhite,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceSubtle),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = InkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Page settings",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = InkPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = InkMuted,
                            fontSize = 11.5.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse page settings" else "Expand page settings",
                    tint = InkSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(rotation)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut() + shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow))
            ) {
                Column {
                    HorizontalDivider(color = BorderSubtle)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ChoiceChips(
                            options = sizes.map { it.label },
                            selectedIndex = sizeIndex,
                            onSelect = onSelectSize
                        )
                        SwitchRow(
                            label = "Landscape",
                            checked = landscape,
                            onChange = onLandscapeChange
                        )
                        ChoiceChips(
                            options = templates.map { it.label },
                            selectedIndex = templateIndex,
                            onSelect = onSelectTemplate
                        )
                        LabeledSlider(
                            label = "Margins",
                            value = marginPt,
                            onValueChange = onMarginChange,
                            valueRange = 24f..84f,
                            valueText = "${marginPt.roundToInt()} pt"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddBlockBar(
    onAddText: () -> Unit,
    onAddHeading: () -> Unit,
    onAddTable: () -> Unit,
    onAddGraph: () -> Unit
) {
    Surface(
        shape = SettingsCardShape,
        color = SurfaceWhite,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Add to document",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = InkSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AddBlockChip(
                    label = "Text",
                    icon = Icons.Rounded.Notes,
                    tint = PrimaryBlue,
                    bg = PrimaryBlueSoft,
                    testTag = "add_text_block",
                    onClick = onAddText
                )
                AddBlockChip(
                    label = "Heading",
                    icon = Icons.Rounded.Title,
                    tint = IndigoAccent,
                    bg = IndigoSoft,
                    testTag = "add_heading_block",
                    onClick = onAddHeading
                )
                AddBlockChip(
                    label = "Table",
                    icon = Icons.Rounded.TableChart,
                    tint = TealAccent,
                    bg = TealSoft,
                    testTag = "add_table_block",
                    onClick = onAddTable
                )
                AddBlockChip(
                    label = "Graph",
                    icon = Icons.Rounded.BarChart,
                    tint = WarningAmber,
                    bg = WarningSoft,
                    testTag = "add_graph_block",
                    onClick = onAddGraph
                )
            }
        }
    }
}

@Composable
private fun AddBlockChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    bg: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(AddChipShape)
            .background(bg)
            .border(1.dp, tint.copy(alpha = 0.22f), AddChipShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                color = tint,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}
