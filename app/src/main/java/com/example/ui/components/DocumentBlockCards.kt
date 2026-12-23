package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.GraphBlock
import com.example.model.GraphEntry
import com.example.model.GraphType
import com.example.model.HeadingBlock
import com.example.model.TableBlock
import com.example.model.TextBlock
import com.example.model.nextBlockId
import com.example.ui.theme.BorderStrong
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DangerRed
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.IndigoSoft
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.SurfaceWhite
import com.example.ui.theme.TealAccent
import com.example.ui.theme.TealSoft
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningSoft

private val BlockCardShape = RoundedCornerShape(16.dp)
private val IconBadgeShape = RoundedCornerShape(10.dp)
private val TableOuterShape = RoundedCornerShape(12.dp)
private val PillShape = RoundedCornerShape(50)

@Composable
private fun BlockCardShell(
    title: String,
    badge: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    isExpanded: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggleExpand: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "expand_chevron"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
        shape = BlockCardShape,
        color = SurfaceWhite,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact header bar with accessible 48.dp targets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(IconBadgeShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = InkPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = InkMuted,
                            fontSize = 11.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Move block up",
                        tint = if (canMoveUp) InkSecondary else BorderStrong,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Move block down",
                        tint = if (canMoveDown) InkSecondary else BorderStrong,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete block",
                        tint = DangerRed.copy(alpha = 0.85f),
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onToggleExpand) {
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse block" else "Expand block",
                        tint = InkSecondary,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(chevronRotation)
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut() + shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    HorizontalDivider(color = BorderSubtle)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content
                    )
                }
            }
        }
    }
}

@Composable
fun HeadingBlockCard(
    block: HeadingBlock,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onUpdate: (HeadingBlock) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val summary = if (block.text.isBlank()) {
        if (block.level == 1) "Section heading" else "Subheading"
    } else {
        block.text.trim()
    }
    BlockCardShell(
        title = if (block.level == 1) "Heading" else "Subheading",
        badge = summary,
        icon = Icons.Rounded.Title,
        iconTint = IndigoAccent,
        iconBg = IndigoSoft,
        isExpanded = block.isExpanded,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        onToggleExpand = { onUpdate(block.copy(isExpanded = !block.isExpanded)) },
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onDelete = onDelete
    ) {
        ChoiceChips(
            options = listOf("Heading", "Subheading"),
            selectedIndex = if (block.level == 1) 0 else 1,
            onSelect = { onUpdate(block.copy(level = it + 1)) }
        )
        AppTextField(
            value = block.text,
            onValueChange = { onUpdate(block.copy(text = it)) },
            label = if (block.level == 1) "Section heading" else "Subheading text",
            singleLine = true
        )
    }
}

@Composable
fun TextBlockCard(
    block: TextBlock,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onUpdate: (TextBlock) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val wordCount = block.text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
    val badge = if (wordCount == 0) "Empty paragraph" else "$wordCount ${if (wordCount == 1) "word" else "words"}"

    BlockCardShell(
        title = "Text",
        badge = badge,
        icon = Icons.Rounded.Notes,
        iconTint = PrimaryBlue,
        iconBg = PrimaryBlueSoft,
        isExpanded = block.isExpanded,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        onToggleExpand = { onUpdate(block.copy(isExpanded = !block.isExpanded)) },
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onDelete = onDelete
    ) {
        AppTextField(
            value = block.text,
            onValueChange = { onUpdate(block.copy(text = it)) },
            label = "Write your content here",
            singleLine = false,
            minLines = 4
        )
    }
}

@Composable
fun TableBlockCard(
    block: TableBlock,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onUpdate: (TableBlock) -> Unit,
    onCreateGraph: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val badge = "${block.rowCount} ${if (block.rowCount == 1) "row" else "rows"} · ${block.columnCount} ${if (block.columnCount == 1) "column" else "columns"}"
    val horizontalScroll = rememberScrollState()
    val colWidth = 124.dp

    BlockCardShell(
        title = block.title.trim().ifEmpty { "Table" },
        badge = badge,
        icon = Icons.Rounded.TableChart,
        iconTint = TealAccent,
        iconBg = TealSoft,
        isExpanded = block.isExpanded,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        onToggleExpand = { onUpdate(block.copy(isExpanded = !block.isExpanded)) },
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onDelete = onDelete
    ) {
        AppTextField(
            value = block.title,
            onValueChange = { onUpdate(block.copy(title = it)) },
            label = "Table title (optional)",
            singleLine = true
        )

        SwitchRow(
            label = "Header row",
            checked = block.hasHeaderRow,
            onChange = { onUpdate(block.copy(hasHeaderRow = it)) }
        )

        // Smooth horizontally scrollable, auto-height-expanding table grid
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TableOuterShape)
                .border(1.dp, BorderStrong, TableOuterShape)
                .background(SurfaceWhite)
                .horizontalScroll(horizontalScroll)
        ) {
            Column(
                modifier = Modifier.animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            ) {
                if (block.hasHeaderRow) {
                    Row(
                        modifier = Modifier
                            .height(IntrinsicSize.Min)
                            .background(PrimaryBlueSoft)
                    ) {
                        block.headers.forEachIndexed { colIdx, headerVal ->
                            if (colIdx > 0) VerticalDivider(color = BorderStrong)
                            EditableTableCell(
                                value = headerVal,
                                placeholder = "Header ${colIdx + 1}",
                                isHeader = true,
                                modifier = Modifier
                                    .width(colWidth)
                                    .fillMaxHeight(),
                                onValueChange = { newText ->
                                    val updated = block.headers.toMutableList()
                                    updated[colIdx] = newText
                                    onUpdate(block.copy(headers = updated))
                                }
                            )
                        }
                    }
                    HorizontalDivider(color = BorderStrong)
                }

                block.rows.forEachIndexed { rowIdx, row ->
                    if (rowIdx > 0) HorizontalDivider(color = BorderSubtle)
                    Row(
                        modifier = Modifier
                            .height(IntrinsicSize.Min)
                            .background(if (rowIdx % 2 == 1) SurfaceSubtle else SurfaceWhite)
                    ) {
                        for (colIdx in 0 until block.columnCount) {
                            if (colIdx > 0) VerticalDivider(color = BorderSubtle)
                            val cellVal = row.getOrNull(colIdx).orEmpty()
                            EditableTableCell(
                                value = cellVal,
                                placeholder = "R${rowIdx + 1}C${colIdx + 1}",
                                isHeader = false,
                                modifier = Modifier
                                    .width(colWidth)
                                    .fillMaxHeight(),
                                onValueChange = { newText ->
                                    val nextRows = block.rows.mapIndexed { r, currentRow ->
                                        if (r != rowIdx) {
                                            currentRow
                                        } else {
                                            MutableList(block.columnCount) { c ->
                                                if (c == colIdx) newText else currentRow.getOrNull(c).orEmpty()
                                            }
                                        }
                                    }
                                    onUpdate(block.copy(rows = nextRows))
                                }
                            )
                        }
                    }
                }
            }
        }

        // Smooth expandable row / column actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactActionPill(
                label = "Row",
                icon = Icons.Rounded.Add,
                tint = PrimaryBlue,
                bg = PrimaryBlueSoft,
                enabled = block.rowCount < 50,
                onClick = {
                    val emptyRow = List(block.columnCount) { "" }
                    onUpdate(block.copy(rows = block.rows + listOf(emptyRow)))
                }
            )
            CompactActionPill(
                label = "Row",
                icon = Icons.Rounded.Remove,
                tint = InkSecondary,
                bg = SurfaceSubtle,
                enabled = block.rowCount > 1,
                onClick = {
                    if (block.rows.size > 1) {
                        onUpdate(block.copy(rows = block.rows.dropLast(1)))
                    }
                }
            )
            CompactActionPill(
                label = "Column",
                icon = Icons.Rounded.Add,
                tint = TealAccent,
                bg = TealSoft,
                enabled = block.columnCount < 10,
                onClick = {
                    val nextHeaders = block.headers + "Column ${block.columnCount + 1}"
                    val nextRows = block.rows.map { it + "" }
                    onUpdate(block.copy(headers = nextHeaders, rows = nextRows))
                }
            )
            CompactActionPill(
                label = "Column",
                icon = Icons.Rounded.Remove,
                tint = InkSecondary,
                bg = SurfaceSubtle,
                enabled = block.columnCount > 1,
                onClick = {
                    if (block.headers.size > 1) {
                        val nextHeaders = block.headers.dropLast(1)
                        val nextRows = block.rows.map { it.dropLast(1) }
                        onUpdate(block.copy(headers = nextHeaders, rows = nextRows))
                    }
                }
            )
        }

        // One-tap conversion into a graph block
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(12.dp))
                .background(WarningSoft)
                .border(1.dp, WarningAmber.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .clickable(onClick = onCreateGraph)
                .testTag("table_to_graph_button")
                .padding(horizontal = 14.dp, vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.BarChart,
                    contentDescription = null,
                    tint = WarningAmber,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Create graph from this table",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = WarningAmber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }
}

@Composable
private fun EditableTableCell(
    value: String,
    placeholder: String,
    isHeader: Boolean,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    val textStyle = TextStyle(
        color = if (isHeader) PrimaryBlue else InkPrimary,
        fontSize = 13.sp,
        fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
        lineHeight = 18.sp
    )
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = textStyle,
        cursorBrush = SolidColor(PrimaryBlue),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        decorationBox = { inner ->
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = textStyle.copy(
                            color = if (isHeader) PrimaryBlue.copy(alpha = 0.45f) else InkMuted.copy(alpha = 0.65f)
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                inner()
            }
        }
    )
}

@Composable
fun GraphBlockCard(
    block: GraphBlock,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onUpdate: (GraphBlock) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val types = GraphType.values()
    val selectedTypeIdx = types.indexOf(block.type).coerceAtLeast(0)
    val badge = "${block.type.label} chart · ${block.entries.size} ${if (block.entries.size == 1) "point" else "points"}"

    BlockCardShell(
        title = block.title.trim().ifEmpty { "Graph" },
        badge = badge,
        icon = Icons.Rounded.BarChart,
        iconTint = WarningAmber,
        iconBg = WarningSoft,
        isExpanded = block.isExpanded,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        onToggleExpand = { onUpdate(block.copy(isExpanded = !block.isExpanded)) },
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onDelete = onDelete
    ) {
        ChoiceChips(
            options = types.map { it.label },
            selectedIndex = selectedTypeIdx,
            onSelect = { onUpdate(block.copy(type = types[it])) }
        )

        AppTextField(
            value = block.title,
            onValueChange = { onUpdate(block.copy(title = it)) },
            label = "Graph title (optional)",
            singleLine = true
        )

        DocumentChartPreview(block = block)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Data points",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = InkSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            block.entries.forEachIndexed { idx, entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppTextField(
                        value = entry.label,
                        onValueChange = { newLabel ->
                            val next = block.entries.toMutableList()
                            next[idx] = entry.copy(label = newLabel)
                            onUpdate(block.copy(entries = next))
                        },
                        label = "Label",
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    AppTextField(
                        value = entry.valueText,
                        onValueChange = { newVal ->
                            val next = block.entries.toMutableList()
                            next[idx] = entry.copy(valueText = newVal)
                            onUpdate(block.copy(entries = next))
                        },
                        label = "Value",
                        singleLine = true,
                        keyboardType = KeyboardType.Decimal,
                        modifier = Modifier.weight(0.9f)
                    )
                    IconButton(
                        onClick = {
                            if (block.entries.size > 1) {
                                val next = block.entries.toMutableList()
                                next.removeAt(idx)
                                onUpdate(block.copy(entries = next))
                            }
                        },
                        enabled = block.entries.size > 1
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove data point",
                            tint = if (block.entries.size > 1) InkMuted else BorderStrong,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        CompactActionPill(
            label = "Add data point",
            icon = Icons.Rounded.Add,
            tint = PrimaryBlue,
            bg = PrimaryBlueSoft,
            enabled = block.entries.size < 20,
            onClick = {
                val nextEntry = GraphEntry(
                    id = nextBlockId("pt"),
                    label = "Item ${block.entries.size + 1}",
                    valueText = "10"
                )
                onUpdate(block.copy(entries = block.entries + nextEntry))
            }
        )
    }
}

@Composable
private fun CompactActionPill(
    label: String,
    icon: ImageVector,
    tint: Color,
    bg: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val activeAlpha = if (enabled) 1f else 0.4f
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(PillShape)
            .background(bg.copy(alpha = activeAlpha))
            .border(1.dp, tint.copy(alpha = 0.25f * activeAlpha), PillShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint.copy(alpha = activeAlpha),
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                color = tint.copy(alpha = activeAlpha),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}
