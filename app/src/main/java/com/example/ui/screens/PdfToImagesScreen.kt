package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.engine.FileUtils
import com.example.engine.PageRanges
import com.example.engine.PdfEngine
import com.example.engine.ToolSessionStore
import com.example.model.OperationKind
import com.example.model.ProcessState
import com.example.model.SelectedFile
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.ui.theme.PdfRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.SurfaceWhite
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PdfToImagesScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val session = ToolSessionStore.pdfToImages
    val selectedFile = session.selectedFile
    val selectedFormat = session.selectedFormat
    val selectedDpi = session.selectedDpi
    val pageRangeText = session.pageRangeText
    val extractedImagePaths = session.extractedImagePaths
    androidx.compose.runtime.LaunchedEffect(extractedImagePaths.size) {
        val missing = extractedImagePaths.filter { !File(it).exists() }
        if (missing.isNotEmpty()) extractedImagePaths.removeAll(missing.toSet())
    }
    val extractedImages = remember(extractedImagePaths.toList()) {
        extractedImagePaths.mapNotNull { path -> File(path).takeIf { it.exists() } }
    }
    var processState by remember { mutableStateOf<ProcessState>(ProcessState.Idle) }

    val rangeValidation = remember(pageRangeText, selectedFile?.pageCount) {
        val total = selectedFile?.pageCount ?: 0
        if (total <= 0) {
            null to null
        } else {
            try {
                PageRanges.parse(pageRangeText, total, allowBlank = true) to null
            } catch (e: IllegalArgumentException) {
                null to (e.localizedMessage ?: "Invalid page range")
            }
        }
    }
    val selectedPageIndices = rangeValidation.first
    val rangeError = rangeValidation.second

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val name = PdfEngine.getFileName(context, uri)
                val size = PdfEngine.getFileSize(context, uri)
                val pages = PdfEngine.getPageCount(context, uri)
                session.selectedFile = SelectedFile(uri, name, size, pages)
                session.pageRangeText = ""
                extractedImagePaths.clear()
                processState = ProcessState.Idle
            }
        }
    }

    fun runExportImages() {
        if (rangeError != null) {
            processState = ProcessState.Error(rangeError, OperationKind.PDF_TO_IMAGES)
            return
        }
        val file = selectedFile ?: return
        coroutineScope.launch {
            processState = ProcessState.Processing.indeterminate("Rendering PDF pages...", OperationKind.PDF_TO_IMAGES)
            try {
                val factor = if (selectedDpi == "High") 300f / 72f else 150f / 72f
                val indicesToExport = if (pageRangeText.isBlank()) null else selectedPageIndices
                val images = PdfEngine.convertPdfToImages(
                    context = context,
                    inputUri = file.uri,
                    format = selectedFormat,
                    dpiFactor = factor,
                    baseName = file.name,
                    selectedPageIndices = indicesToExport,
                    onProgress = { p, msg ->
                        processState = ProcessState.Processing.determinate(p, msg, OperationKind.PDF_TO_IMAGES)
                    }
                )
                extractedImagePaths.clear()
                extractedImagePaths.addAll(images.map { it.absolutePath })

                if (images.size > 1) {
                    processState = ProcessState.Processing.indeterminate("Packaging ${images.size} images into ZIP...", OperationKind.PDF_TO_IMAGES)
                    val base = FileUtils.baseNameOf(file.name)
                    val zipFile = PdfEngine.zipFiles(context, images, "${base}_images")
                    processState = ProcessState.Success(
                        outputFile = zipFile,
                        outputName = "${FileUtils.safeName(base)}_images.zip",
                        details = "Exported ${images.size} $selectedFormat images (${PdfEngine.formatFileSize(zipFile.length())} ZIP). Save as ZIP, save to a folder, or share all images.",
                        isImageCollection = true,
                        imageFiles = images,
                        kind = OperationKind.PDF_TO_IMAGES
                    )
                } else {
                    val single = images.first()
                    processState = ProcessState.Success(
                        outputFile = single,
                        outputName = single.name,
                        details = "Exported 1 $selectedFormat image (${single.name}, ${PdfEngine.formatFileSize(single.length())}).",
                        isImageCollection = true,
                        imageFiles = images,
                        kind = OperationKind.PDF_TO_IMAGES
                    )
                }
            } catch (e: Exception) {
                processState = ProcessState.Error(e.localizedMessage ?: "Failed to convert PDF to images", OperationKind.PDF_TO_IMAGES)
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
                title = "PDF to Images",
                subtitle = "Render and export PDF pages as high-res images",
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
                            session.pageRangeText = ""
                            extractedImagePaths.clear()
                            processState = ProcessState.Idle
                        },
                        title = "Select PDF to Extract Images"
                    )
                }

                if (selectedFile != null) {
                    item {
                        // Options Card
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
                                    text = "Export Settings",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Spacer(modifier = Modifier.height(12.dp))

                                // Format row
                                Text("Image Format", style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary))
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    listOf("PNG", "JPG").forEach { fmt ->
                                        val isSel = fmt == selectedFormat
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isSel) PrimaryBlueSoft else SurfaceSubtle)
                                                .border(1.dp, if (isSel) PrimaryBlue else BorderSubtle, RoundedCornerShape(10.dp))
                                                .clickable { session.selectedFormat = fmt }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (fmt == "PNG") "PNG (Lossless)" else "JPG (Compact)",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSel) PrimaryBlue else TextSecondary
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // Resolution row
                                Text("Resolution / DPI", style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary))
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    listOf("Standard", "High").forEach { res ->
                                        val isSel = res == selectedDpi
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isSel) PrimaryBlueSoft else SurfaceSubtle)
                                                .border(1.dp, if (isSel) PrimaryBlue else BorderSubtle, RoundedCornerShape(10.dp))
                                                .clickable { session.selectedDpi = res }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (res == "Standard") "Standard (150 DPI)" else "Ultra (300 DPI)",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSel) PrimaryBlue else TextSecondary
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // Optional page selection
                                Text(
                                    text = "Pages to Export (leave blank for all)",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = pageRangeText,
                                    onValueChange = {
                                        session.pageRangeText = it
                                        if (processState is ProcessState.Error || processState is ProcessState.Success) {
                                            processState = ProcessState.Idle
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("pdf_to_images_page_range_input"),
                                    singleLine = true,
                                    isError = rangeError != null,
                                    shape = RoundedCornerShape(10.dp),
                                    placeholder = {
                                        val total = selectedFile?.pageCount ?: 1
                                        Text("All pages (1-$total), e.g. 1-3, 5", color = TextMuted)
                                    },
                                    supportingText = {
                                        val total = selectedFile?.pageCount ?: 0
                                        when {
                                            rangeError != null -> Text(rangeError, color = PdfRed)
                                            pageRangeText.isBlank() && total > 0 ->
                                                Text("All $total pages will be exported", color = TextMuted)
                                            selectedPageIndices != null ->
                                                Text(
                                                    "Will export ${selectedPageIndices.size} ${if (selectedPageIndices.size == 1) "page" else "pages"}: ${PageRanges.describe(selectedPageIndices)}",
                                                    color = TextSecondary
                                                )
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = PrimaryBlue,
                                        unfocusedBorderColor = BorderStrong,
                                        errorBorderColor = PdfRed,
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary,
                                        focusedContainerColor = SurfaceWhite,
                                        unfocusedContainerColor = SurfaceWhite,
                                        cursorColor = PrimaryBlue
                                    )
                                )
                            }
                        }
                    }
                }

                // Extracted images preview grid
                if (extractedImages.isNotEmpty()) {
                    item {
                        Text(
                            text = "Rendered Pages (${extractedImages.size})",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    item {
                        Box(modifier = Modifier.height(280.dp)) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(
                                    items = extractedImages,
                                    key = { _, imgFile -> imgFile.absolutePath },
                                    contentType = { _, _ -> "rendered_page" }
                                ) { index, imgFile ->
                                    val pageLabel = remember(imgFile.name, index) {
                                        val m = Regex("_page_(\\d+)\\.").find(imgFile.name)
                                        val num = m?.groupValues?.getOrNull(1)?.toIntOrNull() ?: (index + 1)
                                        "Page $num"
                                    }
                                    Box(
                                        modifier = Modifier
                                            .aspectRatio(0.75f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White)
                                            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                    ) {
                                        AsyncImage(
                                            model = imgFile,
                                            contentDescription = pageLabel,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Fit
                                        )

                                        Box(
                                            modifier = Modifier
                                                .padding(4.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0xCC000000))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                                .align(Alignment.BottomCenter)
                                        ) {
                                            Text(
                                                text = pageLabel,
                                                fontSize = 10.sp,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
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
                                onRetry = if (selectedFile != null && rangeError == null) {
                                    { runExportImages() }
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
                    val exportCount = selectedPageIndices?.size ?: selectedFile!!.pageCount
                    GlassButton(
                        onClick = { runExportImages() },
                        enabled = rangeError == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("execute_pdf_to_images_button"),
                        isPrimary = true
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    exportCount == 1 -> "Export 1 Page as Image"
                                    pageRangeText.isBlank() -> "Export All $exportCount Pages as Images"
                                    else -> "Export $exportCount Selected Pages"
                                },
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
