package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.PdfEngine
import com.example.engine.ToolSessionStore
import com.example.model.OperationKind
import com.example.model.ProcessState
import com.example.model.SelectedFile
import com.example.ui.components.ErrorBanner
import com.example.ui.components.GlassTopBar
import com.example.ui.components.ProcessingCard
import com.example.ui.components.SuccessCard
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DangerRed
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.MeshBackground
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.SurfaceWhite
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun MergeScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val selectedFiles = ToolSessionStore.merge.selectedFiles
    var processState by remember { mutableStateOf<ProcessState>(ProcessState.Idle) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            coroutineScope.launch {
                uris.forEach { uri ->
                    val name = PdfEngine.getFileName(context, uri)
                    val size = PdfEngine.getFileSize(context, uri)
                    val pages = PdfEngine.getPageCount(context, uri)
                    selectedFiles.add(SelectedFile(uri, name, size, pages))
                }
            }
        }
    }

    fun runMerge() {
        if (selectedFiles.size < 2) return
        coroutineScope.launch {
            processState = ProcessState.Processing.indeterminate("Initializing merge...", OperationKind.MERGE)
            try {
                val outputFile = PdfEngine.mergePdfs(
                    context = context,
                    inputUris = selectedFiles.map { it.uri },
                    onProgress = { p, msg ->
                        processState = ProcessState.Processing.determinate(p, msg, OperationKind.MERGE)
                    }
                )
                val totalPages = PdfEngine.getPageCount(context, Uri.fromFile(outputFile))
                val fileSizeFormatted = PdfEngine.formatFileSize(outputFile.length())
                processState = ProcessState.Success(
                    outputFile = outputFile,
                    outputName = "Merged_Document.pdf",
                    details = "Successfully merged ${selectedFiles.size} PDFs into $totalPages pages ($fileSizeFormatted)",
                    kind = OperationKind.MERGE,
                    pageCount = totalPages.takeIf { it > 0 }
                )
            } catch (e: Exception) {
                processState = ProcessState.Error(e.localizedMessage ?: "Failed to merge PDFs", OperationKind.MERGE)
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
                title = "Merge PDFs",
                subtitle = "Combine multiple documents into one",
                onBackClick = onNavigateBack
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    // Add Files Button / Card
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_pdf_files_card"),
                        onClick = { filePickerLauncher.launch(arrayOf("application/pdf")) },
                        backgroundColor = PrimaryBlueSoft,
                        borderColor = PrimaryBlue.copy(alpha = 0.35f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add Files",
                                tint = CyanAccent,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (selectedFiles.isEmpty()) "Select PDF Files to Merge" else "Add More PDF Files",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                            )
                        }
                    }
                }

                if (selectedFiles.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Documents to Merge (${selectedFiles.size})",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = TextSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = "Drag or use arrows to reorder",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }

                    itemsIndexed(
                        items = selectedFiles,
                        key = { index, item -> "${item.uri}_$index" },
                        contentType = { _, _ -> "merge_item" }
                    ) { index, item ->
                        MergeItemCard(
                            file = item,
                            index = index,
                            isFirst = index == 0,
                            isLast = index == selectedFiles.size - 1,
                            onMoveUp = {
                                if (index > 0) {
                                    val temp = selectedFiles[index]
                                    selectedFiles[index] = selectedFiles[index - 1]
                                    selectedFiles[index - 1] = temp
                                }
                            },
                            onMoveDown = {
                                if (index < selectedFiles.size - 1) {
                                    val temp = selectedFiles[index]
                                    selectedFiles[index] = selectedFiles[index + 1]
                                    selectedFiles[index + 1] = temp
                                }
                            },
                            onRemove = {
                                selectedFiles.removeAt(index)
                            }
                        )
                    }
                }

                // Process States
                item {
                    when (val state = processState) {
                        is ProcessState.Processing -> {
                            ProcessingCard(
                                progress = state.progress,
                                message = state.message,
                                kind = state.kind,
                                modifier = Modifier.padding(top = 10.dp)
                            )
                        }
                        is ProcessState.Success -> {
                            SuccessCard(
                                state = state,
                                onReset = {
                                    processState = ProcessState.Idle
                                },
                                modifier = Modifier.padding(top = 10.dp)
                            )
                        }
                        is ProcessState.Error -> {
                            ErrorBanner(
                                message = state.message,
                                onDismiss = { processState = ProcessState.Idle },
                                onRetry = if (selectedFiles.size >= 2) {
                                    { runMerge() }
                                } else null,
                                modifier = Modifier.padding(top = 10.dp)
                            )
                        }
                        else -> {}
                    }
                }

                item { Spacer(modifier = Modifier.height(20.dp)) }
            }

            // Bottom Merge Action Button
            AnimatedVisibility(visible = selectedFiles.size >= 2 && processState !is ProcessState.Processing) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    GlassButton(
                        onClick = { runMerge() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("execute_merge_button"),
                        isPrimary = true
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.CallMerge,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Merge ${selectedFiles.size} PDFs",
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
private fun MergeItemCard(
    file: SelectedFile,
    index: Int,
    isFirst: Boolean,
    isLast: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        backgroundColor = SurfaceWhite,
        borderColor = BorderSubtle
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Index Pill
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(PrimaryBlueSoft),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${index + 1}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = PrimaryBlue
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${PdfEngine.formatFileSize(file.sizeBytes)}" +
                            if (file.pageCount > 0) " • ${file.pageCount} pages" else "",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextMuted)
                )
            }

            // Move Up/Down Controls
            IconButton(
                onClick = onMoveUp,
                enabled = !isFirst
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowUpward,
                    contentDescription = "Move Up",
                    tint = if (!isFirst) TextSecondary else BorderSubtle,
                    modifier = Modifier.size(19.dp)
                )
            }

            IconButton(
                onClick = onMoveDown,
                enabled = !isLast
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowDownward,
                    contentDescription = "Move Down",
                    tint = if (!isLast) TextSecondary else BorderSubtle,
                    modifier = Modifier.size(19.dp)
                )
            }

            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Remove",
                    tint = DangerRed,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}
