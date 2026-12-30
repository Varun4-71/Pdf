package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.PdfEngine
import com.example.engine.ToolSessionStore
import com.example.model.OperationKind
import com.example.model.PdfMetadata
import com.example.model.ProcessState
import com.example.model.SelectedFile
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FilePickerCard
import com.example.ui.components.GlassTopBar
import com.example.ui.components.ProcessingCard
import com.example.ui.components.SuccessCard
import com.example.ui.theme.BorderStrong
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.MeshBackground
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.SurfaceWhite
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun MetadataScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val session = ToolSessionStore.metadata
    val selectedFile = session.selectedFile
    val metadata = session.metadata
    var processState by remember { mutableStateOf<ProcessState>(ProcessState.Idle) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                processState = ProcessState.Processing.indeterminate("Reading PDF metadata...", OperationKind.PAGE_OPS)
                try {
                    val name = PdfEngine.getFileName(context, uri)
                    val size = PdfEngine.getFileSize(context, uri)
                    val loadedMeta = PdfEngine.readMetadata(context, uri)
                    session.selectedFile = SelectedFile(uri, name, size, loadedMeta.pageCount)
                    session.metadata = loadedMeta
                    processState = ProcessState.Idle
                } catch (e: Exception) {
                    session.selectedFile = null
                    session.metadata = PdfMetadata()
                    processState = ProcessState.Error(
                        e.localizedMessage ?: "Unable to read metadata from this file.",
                        OperationKind.PAGE_OPS
                    )
                }
            }
        }
    }

    fun runSaveMetadata() {
        val doc = selectedFile ?: return
        coroutineScope.launch {
            processState = ProcessState.Processing.indeterminate("Writing updated metadata...", OperationKind.PAGE_OPS)
            try {
                val out = PdfEngine.writeMetadata(
                    context = context,
                    inputUri = doc.uri,
                    metadata = metadata,
                    onProgress = { p, msg ->
                        processState = ProcessState.Processing.determinate(p, msg, OperationKind.PAGE_OPS)
                    }
                )
                processState = ProcessState.Success(
                    outputFile = out,
                    outputName = "Updated_${doc.name}",
                    details = "Successfully updated Title, Author, Subject, and Keywords",
                    kind = OperationKind.PAGE_OPS,
                    pageCount = doc.pageCount.takeIf { it > 0 }
                )
            } catch (e: Exception) {
                processState = ProcessState.Error(e.localizedMessage ?: "Failed to write metadata", OperationKind.PAGE_OPS)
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
                title = "Edit PDF / Metadata",
                subtitle = "View and modify document properties",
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
                        onRemoveFile = {
                            session.selectedFile = null
                            session.metadata = PdfMetadata()
                            processState = ProcessState.Idle
                        },
                        title = "Select PDF Document"
                    )
                }

                if (selectedFile != null) {
                    item {
                        // Technical Summary Card
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            backgroundColor = SurfaceWhite,
                            borderColor = BorderSubtle
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = "Document Properties",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("Page Count", style = MaterialTheme.typography.bodySmall.copy(color = TextMuted))
                                        Text("${metadata.pageCount} pages", style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold))
                                    }
                                    Column {
                                        Text("File Size", style = MaterialTheme.typography.bodySmall.copy(color = TextMuted))
                                        Text(metadata.fileSizeFormatted, style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold))
                                    }
                                    Column {
                                        Text("Producer", style = MaterialTheme.typography.bodySmall.copy(color = TextMuted))
                                        Text(metadata.producer.ifBlank { "Standard PDF" }, style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold), maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        // Metadata Editor Card
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            backgroundColor = SurfaceWhite,
                            borderColor = BorderSubtle
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Editable Fields",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )

                                MetadataInputField(
                                    label = "Document Title",
                                    value = metadata.title,
                                    onValueChange = { session.metadata = metadata.copy(title = it) },
                                    tag = "metadata_title_input"
                                )

                                MetadataInputField(
                                    label = "Author",
                                    value = metadata.author,
                                    onValueChange = { session.metadata = metadata.copy(author = it) },
                                    tag = "metadata_author_input"
                                )

                                MetadataInputField(
                                    label = "Subject",
                                    value = metadata.subject,
                                    onValueChange = { session.metadata = metadata.copy(subject = it) },
                                    tag = "metadata_subject_input"
                                )

                                MetadataInputField(
                                    label = "Keywords (comma separated)",
                                    value = metadata.keywords,
                                    onValueChange = { session.metadata = metadata.copy(keywords = it) },
                                    tag = "metadata_keywords_input"
                                )

                                MetadataInputField(
                                    label = "Creator / Application",
                                    value = metadata.creator,
                                    onValueChange = { session.metadata = metadata.copy(creator = it) },
                                    tag = "metadata_creator_input"
                                )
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
                                onRetry = if (selectedFile != null) {
                                    { runSaveMetadata() }
                                } else null
                            )
                        }
                        else -> {}
                    }
                }

                item { Spacer(modifier = Modifier.height(20.dp)) }
            }

            if (selectedFile != null && processState !is ProcessState.Processing) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    GlassButton(
                        onClick = { runSaveMetadata() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("execute_metadata_button"),
                        isPrimary = true
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Save Updated Metadata",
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
private fun MetadataInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        )
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag),
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PrimaryBlue,
                unfocusedBorderColor = BorderStrong,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedContainerColor = SurfaceWhite,
                unfocusedContainerColor = SurfaceWhite,
                cursorColor = PrimaryBlue
            )
        )
    }
}
