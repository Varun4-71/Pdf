package com.example.ui.viewer

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.example.engine.AttachmentInfo
import com.example.engine.OutlineEntry
import com.example.engine.PageRanges
import com.example.engine.PdfEngine
import com.example.engine.SearchHit
import com.example.engine.ViewerSession
import com.example.ui.components.AppTextField
import com.example.ui.components.ChoiceChips
import com.example.ui.components.LabeledSlider
import com.example.ui.components.SwitchRow
import com.example.ui.theme.DangerRed
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

import com.example.ui.theme.SurfaceWhite

/** A sheet that slides up from the bottom over a dimmed page. Tapping outside closes it. */
@Composable
fun BottomPanel(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.36f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(SurfaceWhite)
                .pointerInput(Unit) { detectTapGestures { } }
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = InkPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onClose) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "Close", tint = InkSecondary)
                }
            }
            content()
        }
    }
}

// -------------------------------------------------------------------- thumbnails

@Composable
fun ThumbnailsPanel(session: ViewerSession, currentPage: Int, onPick: (Int) -> Unit, onClose: () -> Unit) {
    BottomPanel(title = "Pages", onClose = onClose) {
        val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = max(0, currentPage - 3))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(88.dp),
            state = gridState,
            modifier = Modifier.weight(1f, fill = false),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(count = session.pageCount) { i ->
                ThumbCell(session = session, index = i, selected = i == currentPage, onPick = onPick)
            }
        }
    }
}

@Composable
private fun ThumbCell(session: ViewerSession, index: Int, selected: Boolean, onPick: (Int) -> Unit) {
    var bmp by remember(session, index) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(session, index) { bmp = session.thumbnail(index) }
    val shape = RoundedCornerShape(8.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onPick(index) }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(shape)
                .background(Color.White)
                .then(if (selected) Modifier.border(2.dp, PrimaryBlue, shape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            val shown = bmp
            if (shown != null) {
                Image(
                    bitmap = shown.asImageBitmap(),
                    contentDescription = "Page ${index + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Text(
            text = "${index + 1}",
            color = if (selected) PrimaryBlue else InkMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

// -------------------------------------------------------------------- contents, bookmarks, attachments

@Composable
fun ContentsPanel(
    session: ViewerSession,
    currentPage: Int,
    bookmarks: List<Int>,
    initialTab: Int,
    onToggleBookmark: () -> Unit,
    onJump: (Int) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(initialTab) }
    var outline by remember { mutableStateOf<List<OutlineEntry>?>(null) }
    var attachments by remember { mutableStateOf<List<AttachmentInfo>?>(null) }
    var pendingAttachment by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(session) {
        outline = session.loadOutline()
        attachments = session.loadAttachments()
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val name = pendingAttachment
        if (uri != null && name != null) {
            scope.launch {
                val bytes = session.readAttachment(name)
                if (bytes != null) {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }
                }
            }
        }
    }

    BottomPanel(title = "Navigate", onClose = onClose) {
        ChoiceChips(
            options = listOf("Contents", "Bookmarks", "Attachments"),
            selectedIndex = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )
        when (tab) {
            0 -> {
                val items = outline
                if (items == null) {
                    EmptyNote("Loading table of contents")
                } else if (items.isEmpty()) {
                    EmptyNote("This document has no table of contents. Use Pages to browse it.")
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        itemsIndexed(items) { _, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = entry.pageIndex >= 0) { onJump(entry.pageIndex) }
                                    .padding(start = (20 + entry.level * 16).dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = entry.title,
                                    color = if (entry.pageIndex >= 0) InkPrimary else InkMuted,
                                    fontSize = 14.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (entry.pageIndex >= 0) {
                                    Text(text = "${entry.pageIndex + 1}", color = InkMuted, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
            1 -> {
                val marked = bookmarks.contains(currentPage)
                var confirmRemoveBookmark by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            if (marked) confirmRemoveBookmark = true else onToggleBookmark()
                        }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (marked) Icons.Rounded.Delete else Icons.Rounded.Add,
                        contentDescription = null,
                        tint = PrimaryBlue
                    )
                    Spacer(modifier = Modifier.size(10.dp))
                    Text(
                        text = if (marked) "Remove bookmark from page ${currentPage + 1}" else "Bookmark page ${currentPage + 1}",
                        color = PrimaryBlue,
                        fontSize = 14.sp
                    )
                }
                if (confirmRemoveBookmark) {
                    AlertDialog(
                        onDismissRequest = { confirmRemoveBookmark = false },
                        title = { Text(stringResource(R.string.confirm_remove_bookmark_title)) },
                        text = { Text(stringResource(R.string.confirm_remove_bookmark_body)) },
                        confirmButton = {
                            TextButton(onClick = {
                                confirmRemoveBookmark = false
                                onToggleBookmark()
                            }) {
                                Text(stringResource(R.string.action_remove))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmRemoveBookmark = false }) {
                                Text(stringResource(R.string.action_cancel))
                            }
                        }
                    )
                }
                if (bookmarks.isEmpty()) {
                    EmptyNote("No bookmarks yet.")
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        itemsIndexed(bookmarks) { _, page ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onJump(page) }
                                    .padding(horizontal = 20.dp, vertical = 12.dp)
                            ) {
                                Text(text = "Page ${page + 1}", color = InkPrimary, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
            else -> {
                val files = attachments
                if (files == null) {
                    EmptyNote("Looking for attachments")
                } else if (files.isEmpty()) {
                    EmptyNote("This document has no attached files.")
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        itemsIndexed(files) { _, file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = file.name, color = InkPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(text = PdfEngine.formatFileSize(file.sizeBytes), color = InkMuted, fontSize = 12.sp)
                                }
                                IconButton(onClick = {
                                    pendingAttachment = file.name
                                    saver.launch(file.name)
                                }) {
                                    Icon(imageVector = Icons.Rounded.Download, contentDescription = "Save ${file.name}", tint = PrimaryBlue)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyNote(text: String) {
    Text(
        text = text,
        color = InkMuted,
        fontSize = 13.sp,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
    )
}

// -------------------------------------------------------------------- search results

@Composable
fun SearchResultsPanel(
    hits: List<SearchHit>,
    current: Int,
    running: Boolean,
    onPick: (Int) -> Unit,
    onClose: () -> Unit
) {
    BottomPanel(title = if (running) "Results (searching)" else "Results: ${hits.size}", onClose = onClose) {
        if (hits.isEmpty()) {
            EmptyNote(if (running) "Searching the document" else "No matches found.")
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                itemsIndexed(hits) { index, hit ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(index) }
                            .background(if (index == current) PrimaryBlueSoft else Color.Transparent)
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        Text(text = "Page ${hit.page + 1}", color = PrimaryBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(text = hit.snippet, color = InkPrimary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------- options

@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.size(14.dp))
        Text(text = label, color = InkPrimary, fontSize = 15.sp)
    }
}

@Composable
private fun OptionLabel(text: String) {
    Text(text = text, color = InkMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun OptionsPanel(
    state: ViewerState,
    pageCount: Int,
    onClose: () -> Unit,
    onGoTo: () -> Unit,
    onPrint: () -> Unit,
    onShare: () -> Unit,
    onSaveCopy: () -> Unit,
    onFullscreen: () -> Unit,
    onPresent: () -> Unit,
    onFitWidth: () -> Unit = { state.resetZoom() },
    onFitPage: () -> Unit = { state.viewMode = ViewMode.SINGLE; state.resetZoom() }
) {
    BottomPanel(title = "View options", onClose = onClose) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OptionLabel("Page layout")
            ChoiceChips(
                options = ViewMode.values().map { it.label },
                selectedIndex = state.viewMode.ordinal,
                onSelect = {
                    state.viewMode = ViewMode.values()[it]
                    state.resetZoom()
                }
            )
            OptionLabel("Zoom and rotation")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = { state.zoom = (state.zoom - 0.5f).coerceAtLeast(1f); if (state.zoom <= 1f) state.resetZoom() }) {
                    Icon(imageVector = Icons.Rounded.ZoomOut, contentDescription = "Zoom out", tint = InkPrimary)
                }
                Text(text = "${(state.zoom * 100f).roundToInt()}%", color = InkPrimary, fontSize = 14.sp)
                IconButton(onClick = { state.zoom = (state.zoom + 0.5f).coerceAtMost(4f) }) {
                    Icon(imageVector = Icons.Rounded.ZoomIn, contentDescription = "Zoom in", tint = InkPrimary)
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = { state.rotation = (state.rotation + 270) % 360 }) {
                    Icon(imageVector = Icons.Rounded.RotateLeft, contentDescription = "Rotate left", tint = InkPrimary)
                }
                IconButton(onClick = { state.rotation = (state.rotation + 90) % 360 }) {
                    Icon(imageVector = Icons.Rounded.RotateRight, contentDescription = "Rotate right", tint = InkPrimary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onFitWidth() }) { Text("Fit to width", color = PrimaryBlue) }
                TextButton(onClick = { onFitPage() }) { Text("Fit to page", color = PrimaryBlue) }
            }
            OptionLabel("Appearance")
            ChoiceChips(
                options = ColorMode.values().map { it.label },
                selectedIndex = state.colorMode.ordinal,
                onSelect = { state.colorMode = ColorMode.values()[it] }
            )
            OptionLabel("Reading")
            SwitchRow(
                label = "Reflow text view",
                checked = state.reflow,
                onChange = { state.reflow = it },
                description = "Shows the text only, large and easy to read. Works with screen readers."
            )
            if (state.reflow) {
                LabeledSlider(
                    label = "Text size",
                    value = state.reflowTextSize,
                    onValueChange = { state.reflowTextSize = it },
                    valueRange = 14f..36f,
                    valueText = "${state.reflowTextSize.roundToInt()} sp"
                )
            }
            ActionRow(Icons.Rounded.FormatListNumbered, "Go to page (1 to $pageCount)", onGoTo)
            ActionRow(Icons.Rounded.Slideshow, "Start slide show", onPresent)
            ActionRow(Icons.Rounded.Fullscreen, if (state.fullscreen) "Leave full screen" else "Full screen", onFullscreen)
            ActionRow(Icons.Rounded.Print, "Print", onPrint)
            ActionRow(Icons.Rounded.Share, "Share PDF", onShare)
            ActionRow(Icons.Rounded.Download, "Save a copy", onSaveCopy)
        }
    }
}

// -------------------------------------------------------------------- dialogs

@Composable
fun GoToPageDialog(pageCount: Int, onDismiss: () -> Unit, onGo: (Int) -> Unit) {
    var text by remember { mutableStateOf("") }
    val number = text.toIntOrNull()
    val valid = number != null && number >= 1 && number <= pageCount
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        title = { Text("Go to page", color = InkPrimary) },
        text = {
            AppTextField(
                value = text,
                onValueChange = { input -> text = input.filter { it.isDigit() }.take(6) },
                label = "Page number (1 to $pageCount)",
                keyboardType = KeyboardType.Number
            )
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { if (number != null) onGo(number - 1) }) {
                Text("Go", color = if (valid) PrimaryBlue else InkMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = InkSecondary) }
        }
    )
}

@Composable
fun PrintDialog(
    pageCount: Int,
    currentPage: Int,
    onDismiss: () -> Unit,
    onPrint: (List<Int>?, Boolean) -> Unit
) {
    var mode by remember { mutableIntStateOf(0) }
    var range by remember { mutableStateOf("") }
    var annotations by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        title = { Text("Print", color = InkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ChoiceChips(
                    options = listOf("Whole document", "This page", "Page range"),
                    selectedIndex = mode,
                    onSelect = {
                        mode = it
                        error = null
                    }
                )
                if (mode == 2) {
                    AppTextField(
                        value = range,
                        onValueChange = { range = it },
                        label = "Pages",
                        placeholder = "For example 1-3, 7"
                    )
                }
                SwitchRow(label = "Include annotations", checked = annotations, onChange = { annotations = it })
                val problem = error
                if (problem != null) {
                    Text(text = problem, color = DangerRed, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                try {
                    val pages: List<Int>? = when (mode) {
                        0 -> null
                        1 -> listOf(currentPage)
                        else -> PageRanges.parse(range, pageCount)
                    }
                    onPrint(pages, annotations)
                } catch (e: IllegalArgumentException) {
                    error = e.message
                }
            }) { Text("Print", color = PrimaryBlue) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = InkSecondary) }
        }
    )
}

@Composable
fun PasswordDialog(wrong: Boolean, onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = SurfaceWhite,
        title = { Text("This PDF is password protected", color = InkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedTextColor = InkPrimary,
                        unfocusedTextColor = InkPrimary,
                        focusedBorderColor = PrimaryBlue,
                        unfocusedBorderColor = com.example.ui.theme.BorderStrong,
                        focusedLabelColor = PrimaryBlue,
                        unfocusedLabelColor = InkMuted,
                        cursorColor = PrimaryBlue
                    )
                )
                if (wrong) {
                    Text(text = "That password is not correct. Try again.", color = DangerRed, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = password.isNotEmpty(), onClick = { onSubmit(password) }) {
                Text("Open", color = if (password.isNotEmpty()) PrimaryBlue else InkMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel", color = InkSecondary) }
        }
    )
}

// -------------------------------------------------------------------- reflow

@Composable
fun ReflowView(
    session: ViewerSession,
    state: ViewerState,
    topPad: Dp,
    bottomPad: Dp,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = reflowColors(state.colorMode)
    val background = colors.first
    val foreground = colors.second
    val lastIndex = max(0, session.pageCount - 1)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.currentPage.coerceIn(0, lastIndex))
    LaunchedEffect(listState) {
        snapshotFlow {
            Triple(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, listState.isScrollInProgress)
        }.collect { (page, offset, inProgress) ->
            state.currentPage = page
            state.scrollOffset = offset
            state.scrolling = inProgress
            if (inProgress) state.pulsePageIndicator()
        }
    }
    LaunchedEffect(state.jumpTo) {
        val target = state.jumpTo
        if (target != null) {
            listState.scrollToItem(target.coerceIn(0, lastIndex))
            state.pulsePageIndicator()
            state.jumpTo = null
        }
    }
    SelectionContainer {
        LazyColumn(
            state = listState,
            modifier = modifier
                .fillMaxSize()
                .background(background)
                .tapGestures(onTap = onTap, onDoubleTap = { }),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = topPad + 12.dp, bottom = bottomPad + 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            items(count = session.pageCount, key = { it }) { i ->
                ReflowPage(session = session, index = i, color = foreground, sizeSp = state.reflowTextSize)
            }
        }
    }
}

@Composable
private fun ReflowPage(session: ViewerSession, index: Int, color: Color, sizeSp: Float) {
    val text by produceState<String?>(initialValue = null, session, index) {
        value = session.pageText(index)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = "Page ${index + 1}", color = color.copy(alpha = 0.55f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        val shown = text
        if (shown == null) {
            Text(text = "Loading", color = color.copy(alpha = 0.55f), fontSize = sizeSp.sp)
        } else if (shown.isBlank()) {
            Text(
                text = "No readable text on this page. It may be a scanned image.",
                color = color.copy(alpha = 0.55f),
                fontSize = (sizeSp * 0.8f).sp
            )
        } else {
            Text(text = shown, color = color, fontSize = sizeSp.sp, lineHeight = (sizeSp * 1.55f).sp)
        }
    }
}
