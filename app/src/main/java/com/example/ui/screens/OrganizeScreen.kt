package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.PdfEngine
import com.example.engine.ThumbnailSession
import com.example.engine.ToolSessionStore
import com.example.model.OperationKind
import com.example.model.PageItem
import com.example.model.ProcessState
import com.example.model.SelectedFile
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FilePickerCard
import com.example.ui.components.GlassTopBar
import com.example.ui.components.ProcessingCard
import com.example.ui.components.SuccessCard
import com.example.ui.components.ThumbCache
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerSoft
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.MeshBackground
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import com.example.ui.theme.SurfaceWhite
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

@Composable
fun OrganizeScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val session = ToolSessionStore.organize
    val selectedFile = session.selectedFile
    val pageItems = session.pageItems
    var thumbSession by remember { mutableStateOf<ThumbnailSession?>(null) }
    var processState by remember { mutableStateOf<ProcessState>(ProcessState.Idle) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    var docGeneration by remember { mutableIntStateOf(0) }

    fun releaseSession() {
        val old = thumbSession
        thumbSession = null
        old?.close()
    }

    fun clearLoadedDocument() {
        docGeneration += 1
        loadJob?.cancel()
        loadJob = null
        releaseSession()
        session.selectedFile = null
        pageItems.clear()
        processState = ProcessState.Idle
    }

    LaunchedEffect(session.selectedFile?.uri) {
        val doc = session.selectedFile
        if (doc != null && thumbSession == null) {
            val myGen = docGeneration
            try {
                val reopened = ThumbnailSession.open(context, doc.uri)
                if (docGeneration == myGen && session.selectedFile?.uri == doc.uri) {
                    thumbSession = reopened
                } else {
                    reopened?.close()
                }
            } catch (_: Exception) {
                // Keep session metadata; thumbnails degrade gracefully if permission lapsed
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            loadJob?.cancel()
            loadJob = null
            releaseSession()
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            docGeneration += 1
            val myGen = docGeneration
            loadJob?.cancel()
            releaseSession()
            pageItems.clear()
            session.selectedFile = null
            processState = ProcessState.Idle

            loadJob = coroutineScope.launch {
                try {
                    val name = PdfEngine.getFileName(context, uri)
                    val size = PdfEngine.getFileSize(context, uri)
                    val sessionThumb = ThumbnailSession.open(context, uri)
                    ensureActive()
                    if (docGeneration != myGen) {
                        sessionThumb?.close()
                        return@launch
                    }

                    val pages = sessionThumb?.pageCount ?: PdfEngine.getPageCount(context, uri)
                    ensureActive()
                    if (docGeneration != myGen) {
                        sessionThumb?.close()
                        return@launch
                    }

                    if (pages <= 0) {
                        sessionThumb?.close()
                        processState = ProcessState.Error(
                            "This PDF has no readable pages. It may be password-protected, damaged, or unsupported."
                        )
                        return@launch
                    }

                    thumbSession = sessionThumb
                    session.selectedFile = SelectedFile(uri, name, size, pages)
                    for (i in 0 until pages) {
                        pageItems.add(PageItem(pageIndex = i, originalPageNumber = i + 1))
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    if (docGeneration == myGen) {
                        releaseSession()
                        processState = ProcessState.Error(
                            e.localizedMessage ?: "Failed to load this PDF."
                        )
                    }
                }
            }
        }
    }

    fun runOrganize() {
        val doc = selectedFile ?: return
        if (pageItems.none { it.isSelected }) return
        coroutineScope.launch {
            processState = ProcessState.Processing.indeterminate("Applying reordering and rotations...", OperationKind.ORGANIZE)
            try {
                val out = PdfEngine.organizePages(
                    context = context,
                    inputUri = doc.uri,
                    pageItems = pageItems.toList(),
                    onProgress = { p, msg ->
                        processState = ProcessState.Processing.determinate(p, msg, OperationKind.ORGANIZE)
                    }
                )
                val newCount = PdfEngine.getPageCount(context, Uri.fromFile(out))
                processState = ProcessState.Success(
                    outputFile = out,
                    outputName = "Organized_${doc.name}",
                    details = "Successfully saved reorganized document ($newCount pages, ${PdfEngine.formatFileSize(out.length())})",
                    kind = OperationKind.ORGANIZE,
                    pageCount = newCount.takeIf { it > 0 }
                )
            } catch (e: Exception) {
                processState = ProcessState.Error(e.localizedMessage ?: "Failed to organize PDF", OperationKind.ORGANIZE)
            }
        }
    }

    MeshBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            GlassTopBar(
                title = "Organize / Reorder Pages",
                subtitle = "Reorder, rotate, or remove pages visually",
                onBackClick = onNavigateBack
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    FilePickerCard(
                        selectedFile = selectedFile,
                        onPickFile = { filePickerLauncher.launch(arrayOf("application/pdf")) },
                        onRemoveFile = { clearLoadedDocument() },
                        title = "Select PDF to Organize Pages"
                    )
                }

                if (selectedFile != null && pageItems.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Document Pages (${pageItems.count { it.isSelected }} of ${pageItems.size} active)",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }

                    // Pages grid (on-demand thumbnail loading via shared ThumbnailSession + bounded ThumbCache)
                    item {
                        val currentDoc = selectedFile
                        val docStamp = if (currentDoc != null) {
                            "${currentDoc.uri}|${currentDoc.sizeBytes}|${currentDoc.pageCount}"
                        } else {
                            ""
                        }
                        Box(modifier = Modifier.height(380.dp)) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(
                                    items = pageItems,
                                    key = { _, item -> item.pageIndex },
                                    contentType = { _, _ -> "page_card" }
                                ) { index, item ->
                                    val cacheKey = "$docStamp#${item.pageIndex}@250"
                                    var thumb by remember(cacheKey) { mutableStateOf(ThumbCache.get(cacheKey)) }
                                    val activeSession = thumbSession
                                    LaunchedEffect(cacheKey, activeSession) {
                                        if (thumb == null && activeSession != null) {
                                            val bmp = activeSession.renderPage(item.pageIndex, targetWidth = 250)
                                            if (bmp != null && !bmp.isRecycled) {
                                                ThumbCache.put(cacheKey, bmp)
                                                thumb = bmp
                                            }
                                        }
                                    }
                                    PageCard(
                                        item = item,
                                        bitmap = thumb,
                                        currentIndex = index,
                                        isFirst = index == 0,
                                        isLast = index == pageItems.size - 1,
                                        onMoveLeft = {
                                            if (index > 0) {
                                                val tmp = pageItems[index]
                                                pageItems[index] = pageItems[index - 1]
                                                pageItems[index - 1] = tmp
                                            }
                                        },
                                        onMoveRight = {
                                            if (index < pageItems.size - 1) {
                                                val tmp = pageItems[index]
                                                pageItems[index] = pageItems[index + 1]
                                                pageItems[index + 1] = tmp
                                            }
                                        },
                                        onRotate = {
                                            val newRot = (item.rotationDegrees + 90) % 360
                                            pageItems[index] = item.copy(rotationDegrees = newRot)
                                        },
                                        onToggleDelete = {
                                            val currentSel = item.isSelected
                                            pageItems[index] = item.copy(isSelected = !currentSel)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Process State
                item {
                    when (val state = processState) {
                        is ProcessState.Processing -> {
                            ProcessingCard(
                                progress = state.progress,
                                message = state.message,
                                kind = state.kind
                            )
                        }
                        is ProcessState.Success -> {
                            SuccessCard(
                                state = state,
                                onReset = { processState = ProcessState.Idle }
                            )
                        }
                        is ProcessState.Error -> {
                            ErrorBanner(
                                message = state.message,
                                onDismiss = { processState = ProcessState.Idle },
                                onRetry = if (selectedFile != null && pageItems.any { it.isSelected }) {
                                    { runOrganize() }
                                } else null
                            )
                        }
                        else -> {}
                    }
                }

                item { Spacer(modifier = Modifier.height(20.dp)) }
            }

            if (selectedFile != null && pageItems.any { it.isSelected } && processState !is ProcessState.Processing) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    GlassButton(
                        onClick = { runOrganize() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("execute_organize_button"),
                        isPrimary = true
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.GridView,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Export Organized PDF (${pageItems.count { it.isSelected }} Pages)",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageCard(
    item: PageItem,
    bitmap: Bitmap?,
    currentIndex: Int,
    isFirst: Boolean,
    isLast: Boolean,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onRotate: () -> Unit,
    onToggleDelete: () -> Unit
) {
    val isDeleted = !item.isSelected

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(228.dp)
            .semantics {
                stateDescription = if (isDeleted) "Removed from output" else "Included in output"
            },
        backgroundColor = if (isDeleted) DangerSoft else SurfaceWhite,
        borderColor = if (isDeleted) DangerRed.copy(alpha = 0.45f) else BorderSubtle
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header bar of card: Index & Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isDeleted) DangerRed.copy(alpha = 0.14f) else PrimaryBlueSoft)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "Page ${item.originalPageNumber}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDeleted) DangerRed else PrimaryBlue
                    )
                }

                IconButton(onClick = onToggleDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = if (isDeleted) "Restore page ${item.originalPageNumber}" else "Remove page ${item.originalPageNumber}",
                        tint = if (isDeleted) DangerRed else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Thumbnail preview with rotation applied
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(end = 4.dp, top = 2.dp, bottom = 2.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null && !bitmap.isRecycled) {
                    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = "Page ${item.originalPageNumber} thumbnail",
                        modifier = Modifier
                            .fillMaxSize()
                            .rotate(item.rotationDegrees.toFloat()),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = PrimaryBlue)
                }

                if (item.rotationDegrees != 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xCC0F172A))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text("${item.rotationDegrees}°", fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Medium)
                    }
                }
            }

            // Controls footer: Move Left, Rotate, Move Right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onMoveLeft,
                    enabled = !isFirst
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Move page ${item.originalPageNumber} left",
                        tint = if (!isFirst) TextPrimary else BorderSubtle,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(onClick = onRotate) {
                    Icon(
                        imageVector = Icons.Rounded.RotateRight,
                        contentDescription = "Rotate page ${item.originalPageNumber} 90 degrees",
                        tint = PrimaryBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onMoveRight,
                    enabled = !isLast
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Move page ${item.originalPageNumber} right",
                        tint = if (!isLast) TextPrimary else BorderSubtle,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
