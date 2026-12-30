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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.engine.PdfEngine
import com.example.engine.ToolSessionStore
import com.example.model.OperationKind
import com.example.model.ProcessState
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.ui.components.ErrorBanner
import com.example.ui.components.GlassTopBar
import com.example.ui.components.ProcessingCard
import com.example.ui.components.SuccessCard
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.MeshBackground
import com.example.ui.theme.PdfRed
import com.example.ui.theme.PdfRedSoft
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.SurfaceWhite
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun ImagesToPdfScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val session = ToolSessionStore.imagesToPdf
    val imageUris = session.imageUris
    val selectedPageFit = session.selectedPageFit
    var processState by remember { mutableStateOf<ProcessState>(ProcessState.Idle) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            imageUris.addAll(uris)
            processState = ProcessState.Idle
        }
    }

    fun runConvertImages() {
        if (imageUris.isEmpty()) return
        coroutineScope.launch {
            processState = ProcessState.Processing.indeterminate("Compiling images to PDF...", OperationKind.IMAGE_TO_PDF)
            try {
                val result = PdfEngine.convertImagesToPdfWithStats(
                    context = context,
                    imageUris = imageUris.toList(),
                    pageFit = selectedPageFit,
                    onProgress = { p, msg ->
                        processState = ProcessState.Processing.determinate(p, msg, OperationKind.IMAGE_TO_PDF)
                    }
                )
                val details = if (result.skippedImages.isEmpty()) {
                    "Created ${result.pageCount}-page PDF from all ${result.totalRequested} images (${PdfEngine.formatFileSize(result.file.length())})."
                } else {
                    val skippedSummary = result.skippedImages.joinToString("\n") {
                        "• #${it.position} ${it.name}: ${it.reason}"
                    }
                    "Created ${result.pageCount}-page PDF (${PdfEngine.formatFileSize(result.file.length())}).\nSkipped ${result.skippedImages.size} unreadable ${if (result.skippedImages.size == 1) "image" else "images"}:\n$skippedSummary"
                }
                processState = ProcessState.Success(
                    outputFile = result.file,
                    outputName = "Converted_Images.pdf",
                    details = details,
                    kind = OperationKind.IMAGE_TO_PDF,
                    pageCount = result.pageCount.takeIf { it > 0 }
                )
            } catch (e: Exception) {
                processState = ProcessState.Error(e.localizedMessage ?: "Failed to convert images", OperationKind.IMAGE_TO_PDF)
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
                title = "Images to PDF",
                subtitle = "Convert JPG & PNG photos into a clean document",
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
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_images_card"),
                        onClick = { imagePickerLauncher.launch(arrayOf("image/*")) },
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
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = "Add Images",
                                tint = PrimaryBlue,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (imageUris.isEmpty()) "Select Photos / Images" else "Add More Images",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                            )
                        }
                    }
                }

                if (imageUris.isNotEmpty()) {
                    item {
                        // Page Size Format selector
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            backgroundColor = SurfaceWhite,
                            borderColor = BorderSubtle
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = "Page Format",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf("A4", "Letter", "FitImage").forEach { format ->
                                        val isSelected = format == selectedPageFit
                                        val label = if (format == "FitImage") "Fit to Image" else format
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isSelected) PdfRedSoft else SurfaceSubtle)
                                                .border(
                                                    1.dp,
                                                    if (isSelected) PdfRed else BorderSubtle,
                                                    RoundedCornerShape(10.dp)
                                                )
                                                .clickable { session.selectedPageFit = format }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSelected) PdfRed else TextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Selected Images (${imageUris.size})",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = TextSecondary,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }

                    // Grid preview of images
                    item {
                        Box(modifier = Modifier.height(260.dp)) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(
                                    items = imageUris,
                                    key = { index, uri -> "${uri}_$index" },
                                    contentType = { _, _ -> "image_tile" }
                                ) { index, uri ->
                                    Box(
                                        modifier = Modifier
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                                    ) {
                                        AsyncImage(
                                            model = uri,
                                            contentDescription = "Image $index",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )

                                        // Index Badge
                                        Box(
                                            modifier = Modifier
                                                .padding(6.dp)
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xCC0F172A))
                                                .align(Alignment.TopStart),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "${index + 1}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }

                                        // Delete button
                                        IconButton(
                                            onClick = { imageUris.removeAt(index) },
                                            modifier = Modifier.align(Alignment.TopEnd)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xE6DC2626)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Remove image",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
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
                                onRetry = if (imageUris.isNotEmpty()) {
                                    { runConvertImages() }
                                } else null
                            )
                        }
                        else -> {}
                    }
                }

                item { Spacer(modifier = Modifier.height(20.dp)) }
            }

            if (imageUris.isNotEmpty() && processState !is ProcessState.Processing) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    GlassButton(
                        onClick = { runConvertImages() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("execute_images_to_pdf_button"),
                        isPrimary = true
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Convert ${imageUris.size} Images to PDF",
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
