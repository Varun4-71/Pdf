package com.example.ui.components

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.R
import com.example.engine.FileUtils
import com.example.engine.FolderSaver
import com.example.engine.OutputFile
import com.example.engine.PdfEngine
import com.example.model.OperationKind
import com.example.model.ProcessState
import com.example.model.SelectedFile
import com.example.ui.theme.AppBackground
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.NexusRadii
import com.example.ui.theme.OnPrimary
import com.example.ui.theme.PdfRed
import com.example.ui.theme.PdfRedSoft
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.SurfaceWhite
import kotlinx.coroutines.launch
import java.io.File

/**
 * Clean, minimal pinned header with subtle hairline divider.
 * Keeps the existing composable signature for full compatibility.
 */
@Composable
fun GlassTopBar(
    title: String,
    subtitle: String? = null,
    onBackClick: (() -> Unit)? = null,
    actions: @Composable (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = SurfaceWhite
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (onBackClick != null) {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier.testTag("top_bar_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = InkPrimary
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 18.sp,
                                color = InkPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = InkMuted,
                                    fontSize = 12.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (actions != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        actions()
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
        }
    }
}

@Composable
fun FilePickerCard(
    selectedFile: SelectedFile?,
    onPickFile: () -> Unit,
    onRemoveFile: (() -> Unit)? = null,
    title: String = "Select PDF Document",
    helperText: String = "Choose any PDF file from your device"
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("file_picker_card"),
        onClick = if (selectedFile == null) onPickFile else null,
        backgroundColor = SurfaceWhite,
        borderColor = if (selectedFile != null) PrimaryBlue.copy(alpha = 0.35f) else BorderSubtle,
        shape = RoundedCornerShape(NexusRadii.Card)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selectedFile != null) PdfRedSoft else PrimaryBlueSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (selectedFile != null) Icons.Rounded.PictureAsPdf else Icons.Rounded.UploadFile,
                    contentDescription = "File icon",
                    tint = if (selectedFile != null) PdfRed else PrimaryBlue,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                if (selectedFile != null) {
                    Text(
                        text = selectedFile.name,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = InkPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = PdfEngine.formatFileSize(selectedFile.sizeBytes) +
                            if (selectedFile.pageCount > 0) " • ${selectedFile.pageCount} pages" else "",
                        style = MaterialTheme.typography.bodySmall.copy(color = InkMuted)
                    )
                } else {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = InkPrimary
                        )
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = helperText,
                        style = MaterialTheme.typography.bodySmall.copy(color = InkMuted)
                    )
                }
            }

            if (selectedFile != null && onRemoveFile != null) {
                IconButton(
                    onClick = onRemoveFile,
                    modifier = Modifier.testTag("remove_file_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(SurfaceSubtle),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove file",
                            tint = InkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else if (selectedFile == null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(PrimaryBlueSoft)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_choose),
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = PrimaryBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun ProcessingCard(
    progress: Float?,
    message: String,
    kind: OperationKind = OperationKind.PAGE_OPS,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val safeProgress = progress?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = safeProgress ?: 0f,
        animationSpec = if (reducedMotion) {
            spring(stiffness = Spring.StiffnessHigh)
        } else {
            spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioNoBouncy)
        },
        label = "processing_progress"
    )

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("processing_card"),
        backgroundColor = SurfaceWhite,
        borderColor = BorderSubtle,
        shape = RoundedCornerShape(NexusRadii.Card)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            DocumentProcessAnimation(
                kind = kind,
                size = 76.dp,
                reducedMotion = reducedMotion
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = kind.label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = PrimaryBlue,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                )
            )

            Spacer(modifier = Modifier.height(4.dp))

            if (safeProgress != null) {
                Text(
                    text = "${(safeProgress * 100).toInt()}%",
                    modifier = Modifier.testTag("processing_percent_label"),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = InkPrimary
                    )
                )
            } else {
                Text(
                    text = stringResource(R.string.process_working),
                    modifier = Modifier.testTag("processing_indeterminate_label"),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = InkPrimary
                    )
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = InkSecondary,
                    textAlign = TextAlign.Center
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (safeProgress != null) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = PrimaryBlue,
                    trackColor = SurfaceSubtle,
                    strokeCap = StrokeCap.Round
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = PrimaryBlue,
                    trackColor = SurfaceSubtle,
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
fun SuccessCard(
    state: ProcessState.Success,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val openInViewer = LocalOpenInViewer.current
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    val coroutineScope = rememberCoroutineScope()
    var showPreview by remember { mutableStateOf(false) }
    var saveStatusMessage by remember { mutableStateOf<String?>(null) }
    var saveIsError by remember { mutableStateOf(false) }
    var savedUri by remember(state.outputFile.absolutePath) { mutableStateOf<Uri?>(null) }
    var savedTreeUri by remember(state.outputFile.absolutePath) { mutableStateOf<Uri?>(null) }
    var badgeVisible by remember(state.outputFile.absolutePath) { mutableStateOf(reducedMotion) }

    LaunchedEffect(state.outputFile.absolutePath, reducedMotion) {
        badgeVisible = true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    val displayName = OutputMetadataFormatter.safeFileName(state.outputName, state.outputFile)
    val outputExt = FileUtils.extensionOf(displayName)
    val saveMimeType = outputMimeTypeOf(displayName)
    val hasMultipleImages = state.isImageCollection && state.imageFiles.size > 1
    val isSingleImage = state.isImageCollection && state.imageFiles.size == 1
    val isPdfOutput = !state.isImageCollection && outputExt == "pdf"
    val metadataSummary = OutputMetadataFormatter.summaryForSingle(
        outputFile = state.outputFile,
        isImageCollection = state.isImageCollection,
        imageFiles = state.imageFiles,
        pageCount = state.pageCount
    )
    val unsavedLocateHint = stringResource(R.string.process_locate_unsaved_hint)

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(saveMimeType)
    ) { destinationUri ->
        if (destinationUri != null) {
            coroutineScope.launch {
                try {
                    PdfEngine.saveFileToDestination(context, state.outputFile, destinationUri)
                    savedUri = destinationUri
                    saveIsError = false
                    saveStatusMessage = if (outputExt == "zip") {
                        "Saved ZIP archive with ${state.imageFiles.size} images."
                    } else {
                        "Saved successfully to your selected location."
                    }
                } catch (e: Exception) {
                    saveIsError = true
                    saveStatusMessage = "Failed to save: ${e.localizedMessage ?: "Unknown error"}"
                }
            }
        }
    }

    val saveFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            coroutineScope.launch {
                try {
                    val outputs = state.imageFiles.map { OutputFile(it, it.name) }
                    val savedCount = FolderSaver.saveAll(context, treeUri, outputs)
                    if (savedCount > 0) savedTreeUri = treeUri
                    saveIsError = savedCount == 0
                    saveStatusMessage = if (savedCount == outputs.size) {
                        "Saved all $savedCount images to your selected folder."
                    } else {
                        "Saved $savedCount of ${outputs.size} images to your selected folder."
                    }
                } catch (e: Exception) {
                    saveIsError = true
                    saveStatusMessage = "Failed to save folder: ${e.localizedMessage ?: "Unknown error"}"
                }
            }
        }
    }

    val openAction: () -> Unit = {
        val targetFile = if (isSingleImage) state.imageFiles.first() else state.outputFile
        val targetMime = if (isSingleImage) imageMimeType(listOf(targetFile)) else saveMimeType
        val error = openOutputInViewerOrExternal(
            context = context,
            file = targetFile,
            mimeType = targetMime,
            openInNexusViewer = if (isPdfOutput) openInViewer else null
        )
        if (error != null) {
            saveIsError = true
            saveStatusMessage = error
        }
    }

    val locateAction: () -> Unit = {
        val targetUri = savedTreeUri ?: savedUri
        if (targetUri != null) {
            val notice = locateSavedLocation(context, targetUri)
            if (notice != null) {
                saveIsError = false
                saveStatusMessage = notice
            }
        } else {
            saveIsError = false
            saveStatusMessage = unsavedLocateHint
            if (hasMultipleImages) {
                saveFolderLauncher.launch(null)
            } else {
                saveFileLauncher.launch(displayName)
            }
        }
    }

    val saveLabel = when {
        outputExt == "zip" -> stringResource(R.string.process_save_zip)
        isSingleImage -> stringResource(R.string.process_save_image)
        else -> stringResource(R.string.process_save_file)
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("success_card"),
        backgroundColor = SurfaceWhite,
        borderColor = SuccessGreen.copy(alpha = 0.35f),
        shape = RoundedCornerShape(NexusRadii.Card)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(
                visible = badgeVisible,
                enter = if (reducedMotion) {
                    fadeIn()
                } else {
                    scaleIn(
                        initialScale = 0.72f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) + fadeIn()
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(SuccessSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Success",
                        tint = SuccessGreen,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.process_ready_to_save),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = InkPrimary
                )
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = displayName,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Medium,
                    color = InkPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceSubtle)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = metadataSummary,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = InkSecondary,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (state.details.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = state.details,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = InkMuted,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (saveStatusMessage != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = saveStatusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = if (saveIsError) PdfRed else SuccessGreen,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Primary row: Open (or Save Folder) + Save
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (hasMultipleImages) {
                    GlassButton(
                        onClick = { saveFolderLauncher.launch(null) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_folder_button"),
                        isPrimary = false
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = stringResource(R.string.process_save_folder),
                                tint = InkPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.process_save_folder),
                                color = InkPrimary,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    GlassButton(
                        onClick = openAction,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_result_button"),
                        isPrimary = false
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = stringResource(R.string.process_open_desc),
                                tint = InkPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_open),
                                color = InkPrimary,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                GlassButton(
                    onClick = { saveFileLauncher.launch(displayName) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_result_button"),
                    isPrimary = true
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = saveLabel,
                            tint = OnPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = saveLabel,
                            color = OnPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Secondary row: Share + Locate
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    onClick = {
                        when {
                            hasMultipleImages -> shareMultipleImages(context, state.imageFiles)
                            isSingleImage -> {
                                val img = state.imageFiles.first()
                                shareSingleFile(context, img, imageMimeType(listOf(img)))
                            }
                            else -> shareSingleFile(context, state.outputFile, saveMimeType)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_result_button"),
                    isPrimary = false
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share",
                            tint = InkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (hasMultipleImages) "Share (${state.imageFiles.size})" else "Share",
                            color = InkSecondary,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                GlassButton(
                    onClick = locateAction,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("locate_result_button"),
                    isPrimary = false
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = stringResource(R.string.process_locate_desc),
                            tint = InkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.process_locate),
                            color = InkSecondary,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Utility row: Preview (for single PDFs) + New task
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isPdfOutput) {
                    GlassButton(
                        onClick = { showPreview = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("preview_result_button"),
                        isPrimary = false
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = stringResource(R.string.process_preview),
                                tint = InkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.process_preview),
                                color = InkSecondary,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                GlassButton(
                    onClick = onReset,
                    modifier = Modifier.weight(1f),
                    isPrimary = false
                ) {
                    Text(
                        text = stringResource(R.string.process_new_task),
                        color = InkSecondary,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showPreview) {
        PdfPreviewDialog(
            pdfFile = state.outputFile,
            onDismiss = { showPreview = false }
        )
    }
}

private fun imageMimeType(files: List<File>): String {
    val exts = files.map { FileUtils.extensionOf(it.name) }.toSet()
    return when {
        exts == setOf("png") -> "image/png"
        exts.all { it == "jpg" || it == "jpeg" } -> "image/jpeg"
        else -> "image/*"
    }
}

private fun shareSingleFile(context: Context, file: File, mimeType: String) {
    try {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val title = if (mimeType.startsWith("image/")) "Share Image" else "Share PDF File"
        context.startActivity(Intent.createChooser(shareIntent, title))
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

private fun shareMultipleImages(context: Context, files: List<File>) {
    val validFiles = files.filter { it.exists() }
    if (validFiles.isEmpty()) return
    try {
        val mime = imageMimeType(validFiles)
        val uris = ArrayList<Uri>(validFiles.size)
        for (file in validFiles) {
            uris.add(
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
            )
        }
        val clip = ClipData.newRawUri(validFiles.first().name, uris.first()).apply {
            for (i in 1 until uris.size) {
                addItem(ClipData.Item(uris[i]))
            }
        }
        val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mime
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share ${validFiles.size} Images"))
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

@Composable
fun PdfPreviewDialog(
    pdfFile: File,
    onDismiss: () -> Unit
) {
    var currentPage by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(1) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(pdfFile, currentPage) {
        isLoading = true
        val bmp = PdfEngine.renderPageThumbnailFromFile(pdfFile, currentPage, targetWidth = 900)
        renderedBitmap = bmp
        isLoading = false
    }

    LaunchedEffect(pdfFile) {
        try {
            android.os.ParcelFileDescriptor.open(pdfFile, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                android.graphics.pdf.PdfRenderer(pfd).use { renderer ->
                    totalPages = renderer.pageCount
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = AppBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Header
                Surface(color = SurfaceWhite) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Preview",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = InkPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Text(
                                    text = "Page ${currentPage + 1} of $totalPages",
                                    style = MaterialTheme.typography.bodySmall.copy(color = InkMuted)
                                )
                            }

                            IconButton(onClick = onDismiss) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(SurfaceSubtle),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Close preview",
                                        tint = InkPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = BorderSubtle)
                    }
                }

                // Page canvas
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceWhite)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = renderedBitmap
                    if (isLoading) {
                        CircularProgressIndicator(color = PrimaryBlue, strokeWidth = 3.dp)
                    } else if (bmp != null) {
                        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = "Page ${currentPage + 1}",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Text("Unable to render page preview", color = InkMuted)
                    }
                }

                // Footer navigation
                Surface(color = SurfaceWhite) {
                    Column {
                        HorizontalDivider(color = BorderSubtle)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassButton(
                                onClick = { if (currentPage > 0) currentPage-- },
                                enabled = currentPage > 0,
                                modifier = Modifier.width(124.dp),
                                isPrimary = false
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronLeft,
                                        contentDescription = "Previous page",
                                        tint = if (currentPage > 0) InkPrimary else InkMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(
                                        "Previous",
                                        color = if (currentPage > 0) InkPrimary else InkMuted,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }

                            Text(
                                text = "${currentPage + 1} / $totalPages",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = PrimaryBlue
                                )
                            )

                            GlassButton(
                                onClick = { if (currentPage < totalPages - 1) currentPage++ },
                                enabled = currentPage < totalPages - 1,
                                modifier = Modifier.width(124.dp),
                                isPrimary = false
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "Next",
                                        color = if (currentPage < totalPages - 1) InkPrimary else InkMuted,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = "Next page",
                                        tint = if (currentPage < totalPages - 1) InkPrimary else InkMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
