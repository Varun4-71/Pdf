package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import com.example.ui.components.rememberReducedMotion
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.PdfEngine
import com.example.engine.RecentFile
import com.example.ui.components.ThumbCache
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DangerRed
import com.example.ui.theme.GlassNestedRowSurface
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.NexusMotion
import com.example.ui.theme.NexusRadii
import com.example.ui.theme.NexusSpacing
import com.example.ui.theme.PdfRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.SurfaceWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@Composable
internal fun HomeTopHeader(
    title: String,
    searchExpanded: Boolean,
    onToggleSearch: () -> Unit,
    onOpenTheme: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = NexusSpacing.Xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 2.dp)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (onOpenTheme != null) {
                IconButton(
                    onClick = onOpenTheme,
                    modifier = Modifier.testTag("theme_picker_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(GlassNestedRowSurface)
                            .border(1.dp, BorderSubtle, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = stringResource(R.string.home_choose_theme),
                            tint = PrimaryBlue,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
            IconButton(
                onClick = onToggleSearch,
                modifier = Modifier.testTag("home_search_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (searchExpanded) PrimaryBlueSoft else GlassNestedRowSurface)
                        .border(
                            width = 1.dp,
                            color = if (searchExpanded) PrimaryBlue.copy(alpha = 0.5f) else BorderSubtle,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = if (searchExpanded) {
                            stringResource(R.string.action_close)
                        } else {
                            stringResource(R.string.home_search_action)
                        },
                        tint = if (searchExpanded) PrimaryBlue else InkPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun ExpandableHomeSearch(
    expanded: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onClearOrClose: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(expanded) {
        if (expanded) {
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {
                // Input can still be tapped directly if not yet attached.
            }
        }
    }

    val reducedMotion = rememberReducedMotion()
    AnimatedVisibility(
        visible = expanded,
        enter = if (reducedMotion) EnterTransition.None else {
            expandVertically(animationSpec = tween(NexusMotion.StandardMs)) +
                fadeIn(animationSpec = tween(NexusMotion.QuickMs))
        },
        exit = if (reducedMotion) ExitTransition.None else {
            shrinkVertically(animationSpec = tween(NexusMotion.StandardMs)) +
                fadeOut(animationSpec = tween(NexusMotion.QuickMs))
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(NexusRadii.Button))
                .background(GlassNestedRowSurface)
                .border(1.dp, PrimaryBlue.copy(alpha = 0.35f), RoundedCornerShape(NexusRadii.Button))
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = PrimaryBlue,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.home_search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = InkPrimary,
                        fontWeight = FontWeight.Normal
                    ),
                    cursorBrush = SolidColor(PrimaryBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("home_search_input")
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = onClearOrClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_clear),
                        tint = InkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Distinctive, restrained horizontal strip for recently launched tools.
 */
@Composable
internal fun RecentlyUsedToolsStrip(
    tools: List<HomeTile>,
    onToolClick: (HomeTile) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(NexusSpacing.Xs)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
                tint = InkMuted,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = stringResource(R.string.home_recently_used),
                style = MaterialTheme.typography.labelLarge,
                color = InkSecondary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${tools.size}",
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(NexusSpacing.Xs),
            contentPadding = PaddingValues(end = 2.dp)
        ) {
            items(
                items = tools,
                key = { "recent_tool_${it.route}" }
            ) { tile ->
                val (iconTint, iconBg) = tileToneColors(tile.tone)
                val pillShape = RoundedCornerShape(NexusRadii.Field)
                Row(
                    modifier = Modifier
                        .animateItem(
                            fadeInSpec = tween(NexusMotion.StandardMs),
                            fadeOutSpec = tween(NexusMotion.QuickMs)
                        )
                        .minimumInteractiveComponentSize()
                        .clip(pillShape)
                        .background(GlassNestedRowSurface)
                        .border(1.dp, BorderSubtle, pillShape)
                        .clickable { onToolClick(tile) }
                        .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
                        .testTag("recent_tool_${tile.route.replace('/', '_')}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(NexusRadii.Chip))
                            .background(iconBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tile.icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = tile.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = InkPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = tile.category.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact, hairline-divided list of recent documents with contextual actions.
 */
@Composable
internal fun CompactRecentFilesList(
    recents: List<RecentFile>,
    onOpen: (RecentFile) -> Unit,
    onShare: (RecentFile) -> Unit,
    onInfo: (RecentFile) -> Unit,
    onRemove: (RecentFile) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(NexusRadii.Card))
            .background(GlassNestedRowSurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(NexusRadii.Card))
    ) {
        recents.forEachIndexed { index, recent ->
            RecentDocumentRow(
                recent = recent,
                onOpen = { onOpen(recent) },
                onShare = { onShare(recent) },
                onInfo = { onInfo(recent) },
                onRemove = { onRemove(recent) }
            )
            if (index < recents.lastIndex) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = BorderSubtle,
                    modifier = Modifier.padding(start = 60.dp)
                )
            }
        }
    }
}

@Composable
internal fun RecentDocumentRow(
    recent: RecentFile,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onInfo: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    val cacheKey = remember(recent.uri) { "recent:${recent.uri}@120" }
    val thumb by produceState<Bitmap?>(initialValue = ThumbCache.get(cacheKey), cacheKey) {
        if (value == null) {
            val rendered = withContext(Dispatchers.IO) {
                try {
                    PdfEngine.renderPageThumbnail(context, Uri.parse(recent.uri), 0, 120)
                } catch (_: Exception) {
                    null
                }
            }
            if (rendered != null) {
                ThumbCache.put(cacheKey, rendered)
                value = rendered
            }
        }
    }

    val metaText = remember(recent.sizeBytes, recent.pageCount, recent.lastPage, recent.openedAt) {
        formatRecentMeta(recent)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable(onClick = onOpen)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 44.dp)
                .clip(RoundedCornerShape(NexusRadii.Chip))
                .background(SurfaceSubtle)
                .border(1.dp, BorderSubtle, RoundedCornerShape(NexusRadii.Chip)),
            contentAlignment = Alignment.Center
        ) {
            val shown = thumb
            if (shown != null) {
                val imageBitmap = remember(shown) { shown.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = recent.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    tint = PdfRed.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = recent.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = metaText,
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.home_more_options),
                    tint = InkSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = SurfaceElevated
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_open), color = InkPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.OpenInNew, null, tint = PrimaryBlue, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuExpanded = false
                        onOpen()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_share), color = InkPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.Share, null, tint = InkSecondary, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuExpanded = false
                        onShare()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_info), color = InkPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.Info, null, tint = InkSecondary, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuExpanded = false
                        onInfo()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_remove), color = DangerRed) },
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = DangerRed, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuExpanded = false
                        onRemove()
                    }
                )
            }
        }
    }
}

@Composable
internal fun RecentFileInfoDialog(
    recent: RecentFile,
    onOpen: () -> Unit,
    onDismiss: () -> Unit
) {
    val openedText = remember(recent.openedAt) {
        if (recent.openedAt > 0L) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(recent.openedAt))
        } else {
            "Unknown"
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.home_file_info_title),
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(NexusSpacing.Xs)) {
                Text(
                    text = recent.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary
                )
                HorizontalDivider(color = BorderSubtle)
                InfoDetailLine("Size", if (recent.sizeBytes > 0L) PdfEngine.formatFileSize(recent.sizeBytes) else "Unavailable")
                InfoDetailLine("Pages", if (recent.pageCount > 0) "${recent.pageCount}" else "Unavailable")
                if (recent.lastPage > 0) {
                    InfoDetailLine("Last read", "Page ${recent.lastPage}")
                }
                InfoDetailLine("Opened", openedText)
            }
        },
        confirmButton = {
            TextButton(onClick = onOpen) {
                Text(stringResource(R.string.action_open), color = PrimaryBlue)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close), color = InkSecondary)
            }
        }
    )
}

@Composable
private fun InfoDetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        Text(text = value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = InkPrimary)
    }
}

@Composable
internal fun SearchResultDocumentRow(
    recent: RecentFile,
    onClick: () -> Unit
) {
    val metaText = remember(recent.sizeBytes, recent.pageCount, recent.lastPage, recent.openedAt) {
        formatRecentMeta(recent)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(NexusRadii.Card))
            .background(GlassNestedRowSurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(NexusRadii.Card))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NexusSpacing.Sm)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(NexusRadii.Small))
                .background(SurfaceSubtle),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PictureAsPdf,
                contentDescription = null,
                tint = PdfRed,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = recent.name,
                style = MaterialTheme.typography.titleSmall,
                color = InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = metaText,
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
            contentDescription = null,
            tint = InkMuted,
            modifier = Modifier.size(13.dp)
        )
    }
}

internal fun formatRecentMeta(recent: RecentFile): String {
    val parts = ArrayList<String>(3)
    if (recent.sizeBytes > 0L) parts.add(PdfEngine.formatFileSize(recent.sizeBytes))
    if (recent.pageCount > 0) {
        parts.add(if (recent.pageCount == 1) "1 page" else "${recent.pageCount} pages")
    }
    if (recent.lastPage > 0) {
        parts.add("p. ${recent.lastPage}")
    }
    if (parts.isEmpty() && recent.openedAt > 0L) {
        parts.add(DateFormat.getDateInstance(DateFormat.SHORT).format(Date(recent.openedAt)))
    }
    return parts.joinToString(" • ").ifEmpty { "PDF document" }
}
