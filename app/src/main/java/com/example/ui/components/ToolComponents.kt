package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.R
import com.example.engine.FileUtils
import com.example.engine.FolderSaver
import com.example.engine.OutputFile
import com.example.engine.PdfEngine
import com.example.model.ProcessState
import com.example.model.SelectedFile
import com.example.ui.theme.BorderStrong
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerSoft
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MeshBackground
import com.example.ui.theme.NexusRadii
import com.example.ui.theme.OnPrimary
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.SurfaceWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Clean layout frame for every tool screen: crisp header, airy scrolling canvas, optional pinned footer action. */
@Composable
fun ToolScreenFrame(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    bottomBar: (@Composable () -> Unit)? = null,
    topActions: @Composable (() -> Unit)? = null,
    content: LazyListScope.() -> Unit
) {
    MeshBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(title = title, subtitle = subtitle, onBackClick = onBack, actions = topActions)
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                content()
            }
            if (bottomBar != null) {
                Surface(color = SurfaceWhite) {
                    Column {
                        HorizontalDivider(color = BorderSubtle)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            bottomBar()
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.navigationBarsPadding())
            }
        }
    }
}

/** Ordinary scrolling column frame for screens whose option state should remain composed. */
@Composable
fun ScrollFrame(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    MeshBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(title = title, subtitle = subtitle, onBackClick = onBack)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NexusRadii.Card),
        backgroundColor = SurfaceWhite,
        borderColor = BorderSubtle
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = InkPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
            content()
        }
    }
}

@Composable
fun HelperText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            color = InkMuted,
            lineHeight = 17.sp
        ),
        modifier = modifier
    )
}

@Composable
fun ChoiceChips(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val shape = RoundedCornerShape(50)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(shape)
                    .background(if (selected) PrimaryBlueSoft else SurfaceSubtle)
                    .border(
                        width = 1.dp,
                        color = if (selected) PrimaryBlue else BorderSubtle,
                        shape = shape
                    )
                    .selectable(
                        selected = selected,
                        onClick = { onSelect(index) },
                        role = Role.RadioButton
                    )
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) PrimaryBlue else InkSecondary,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                )
            }
        }
    }
}

@Composable
fun LabeledSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    steps: Int = 0
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, color = InkSecondary, style = MaterialTheme.typography.bodyMedium)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(PrimaryBlueSoft)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = valueText,
                    color = PrimaryBlue,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = PrimaryBlue,
                activeTrackColor = PrimaryBlue,
                inactiveTrackColor = BorderSubtle
            )
        )
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, description: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, color = InkPrimary, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
            if (description != null) {
                Text(text = description, color = InkMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnPrimary,
                checkedTrackColor = PrimaryBlue,
                uncheckedThumbColor = InkMuted,
                uncheckedTrackColor = SurfaceSubtle,
                uncheckedBorderColor = BorderStrong
            )
        )
    }
}

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
    placeholder: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { hint -> { Text(hint) } },
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NexusRadii.Field),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = InkPrimary,
            unfocusedTextColor = InkPrimary,
            focusedBorderColor = PrimaryBlue,
            unfocusedBorderColor = BorderStrong,
            focusedContainerColor = SurfaceWhite,
            unfocusedContainerColor = SurfaceWhite,
            focusedLabelColor = PrimaryBlue,
            unfocusedLabelColor = InkMuted,
            cursorColor = PrimaryBlue,
            focusedPlaceholderColor = InkMuted,
            unfocusedPlaceholderColor = InkMuted
        )
    )
}

@Composable
fun PrimaryButton(
    text: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isPrimary: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val contentColor = when {
        !enabled -> InkMuted
        isPrimary -> OnPrimary
        else -> InkPrimary
    }
    GlassButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        enabled = enabled,
        isPrimary = isPrimary
    ) {
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(19.dp)
                )
            }
            Text(
                text = text,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp)
            )
        }
    }
}

@Composable
fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null
) {
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("error_banner"),
        backgroundColor = DangerSoft,
        borderColor = DangerRed.copy(alpha = 0.28f),
        shape = RoundedCornerShape(NexusRadii.Button)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = if (onRetry != null) 8.dp else 10.dp, end = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = DangerRed,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = message,
                    color = InkPrimary,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.process_dismiss_error),
                        tint = InkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (onRetry != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 10.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceWhite)
                            .border(1.dp, DangerRed.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onRetry)
                            .testTag("retry_error_button")
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.process_retry_desc),
                            tint = DangerRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.process_retry),
                            color = DangerRed,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

/** Shows progress, single-file result card, or an error for a [ProcessState]. */
@Composable
fun ProcessStatus(
    state: ProcessState,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null
) {
    when (state) {
        is ProcessState.Idle -> {}
        is ProcessState.Processing -> ProcessingCard(
            progress = state.progress,
            message = state.message,
            kind = state.kind,
            modifier = modifier
        )
        is ProcessState.Success -> SuccessCard(state = state, onReset = onReset, modifier = modifier)
        is ProcessState.Error -> ErrorBanner(
            message = state.message,
            onDismiss = onReset,
            modifier = modifier,
            onRetry = onRetry
        )
    }
}

private fun mimeOf(name: String): String {
    return when (FileUtils.extensionOf(name)) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "*/*"
    }
}

/** Result card for jobs that produce several files: save them all to a folder or share them. */
@Composable
fun OutputFilesCard(
    title: String,
    outputs: List<OutputFile>,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val openInViewer = LocalOpenInViewer.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var savedTreeUri by remember(outputs) { mutableStateOf<Uri?>(null) }
    val unsavedHint = stringResource(R.string.process_locate_unsaved_hint)
    val summary = remember(outputs) { OutputMetadataFormatter.summaryForMultiple(outputs) }

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree: Uri? ->
        if (tree != null) {
            scope.launch {
                try {
                    val saved = FolderSaver.saveAll(context, tree, outputs)
                    if (saved > 0) savedTreeUri = tree
                    isError = saved == 0
                    message = "Saved $saved of ${outputs.size} files to your selected folder."
                } catch (e: Exception) {
                    isError = true
                    message = "Could not save: " + (e.localizedMessage ?: "unknown error")
                }
            }
        }
    }
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("output_files_card"),
        backgroundColor = SurfaceWhite,
        borderColor = SuccessGreen.copy(alpha = 0.35f),
        shape = RoundedCornerShape(NexusRadii.Card)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SuccessSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = InkPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = summary,
                        color = InkMuted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            val shown = outputs.take(8)
            for (item in shown) {
                val itemMime = outputMimeTypeOf(item.name)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceSubtle)
                        .clickable {
                            val err = openOutputInViewerOrExternal(
                                context = context,
                                file = item.file,
                                mimeType = itemMime,
                                openInNexusViewer = if (itemMime == "application/pdf") openInViewer else null
                            )
                            if (err != null) {
                                isError = true
                                message = err
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(imageVector = Icons.Rounded.Description, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                    Text(
                        text = item.name,
                        color = InkPrimary,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(text = OutputMetadataFormatter.formatBytes(item.file.length()), color = InkMuted, style = MaterialTheme.typography.bodySmall)
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = stringResource(R.string.process_open_desc),
                        tint = InkMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            if (outputs.size > shown.size) {
                Text(text = "and ${outputs.size - shown.size} more files", color = InkMuted, style = MaterialTheme.typography.bodySmall)
            }
            val note = message
            if (note != null) {
                Text(
                    text = note,
                    color = if (isError) DangerRed else SuccessGreen,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                PrimaryButton(
                    text = stringResource(R.string.process_save_folder),
                    icon = Icons.Rounded.FolderOpen,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_folder_button"),
                    onClick = { folderLauncher.launch(null) }
                )
                PrimaryButton(
                    text = "Share",
                    icon = Icons.Rounded.Share,
                    isPrimary = false,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_result_button"),
                    onClick = { shareAll(context, outputs) }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                PrimaryButton(
                    text = stringResource(R.string.process_locate),
                    icon = Icons.Rounded.MyLocation,
                    isPrimary = false,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("locate_result_button"),
                    onClick = {
                        val tree = savedTreeUri
                        if (tree != null) {
                            val notice = locateSavedLocation(context, tree)
                            if (notice != null) {
                                isError = false
                                message = notice
                            }
                        } else {
                            isError = false
                            message = unsavedHint
                            folderLauncher.launch(null)
                        }
                    }
                )
                PrimaryButton(
                    text = stringResource(R.string.process_start_over),
                    isPrimary = false,
                    modifier = Modifier.weight(1f),
                    onClick = onReset
                )
            }
        }
    }
}

private fun shareAll(context: Context, outputs: List<OutputFile>) {
    try {
        val uris = ArrayList<Uri>()
        var allPdf = true
        for (o in outputs) {
            uris.add(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", o.file))
            if (mimeOf(o.name) != "application/pdf") allPdf = false
        }
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE)
        intent.type = if (allPdf) "application/pdf" else "*/*"
        intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Share files"))
    } catch (e: Exception) {
        // nothing to share
    }
}

// -------------------------------------------------------------------- pickers

suspend fun describePdf(context: Context, uri: Uri): SelectedFile = withContext(Dispatchers.IO) {
    val name = PdfEngine.getFileName(context, uri)
    val size = PdfEngine.getFileSize(context, uri)
    val pages = try {
        PdfEngine.getPageCount(context, uri)
    } catch (e: Exception) {
        0
    }
    SelectedFile(uri, name, size, pages)
}

/** Returns a function that opens the system picker for one PDF. */
@Composable
fun rememberPdfPicker(onPicked: (SelectedFile) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch { onPicked(describePdf(context, uri)) }
        }
    }
    return remember(launcher) { { launcher.launch(arrayOf("application/pdf")) } }
}

/** Opens the system picker for several files of the given types. */
@Composable
fun rememberFilesPicker(mimeTypes: Array<String>, onPicked: (List<Uri>) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) onPicked(uris)
    }
    val typesKey = mimeTypes.joinToString("|")
    return remember(launcher, typesKey) { { launcher.launch(mimeTypes) } }
}

/** Opens the system picker for one file of the given types. */
@Composable
fun rememberSingleFilePicker(mimeTypes: Array<String>, onPicked: (Uri) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onPicked(uri)
    }
    val typesKey = mimeTypes.joinToString("|")
    return remember(launcher, typesKey) { { launcher.launch(mimeTypes) } }
}

// -------------------------------------------------------------------- list rows and thumbnails

/** Clean file list row with optional remove and reorder actions. */
@Composable
fun FileRow(
    name: String,
    detail: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(NexusRadii.Field))
            .background(SurfaceSubtle)
            .border(1.dp, BorderSubtle, RoundedCornerShape(NexusRadii.Field))
            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(SurfaceWhite),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = InkPrimary,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = detail,
                color = InkMuted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onMoveUp != null) {
            IconButton(onClick = onMoveUp) {
                Icon(imageVector = Icons.Rounded.ArrowUpward, contentDescription = "Move up", tint = InkSecondary, modifier = Modifier.size(18.dp))
            }
        }
        if (onMoveDown != null) {
            IconButton(onClick = onMoveDown) {
                Icon(imageVector = Icons.Rounded.ArrowDownward, contentDescription = "Move down", tint = InkSecondary, modifier = Modifier.size(18.dp))
            }
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(imageVector = Icons.Rounded.Close, contentDescription = "Remove", tint = InkSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

object ThumbCache {
    private val maxCacheBytes: Int = (Runtime.getRuntime().maxMemory() / 12L)
        .toInt()
        .coerceIn(8 * 1024 * 1024, 24 * 1024 * 1024)

    private val cache = object : LruCache<String, Bitmap>(maxCacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun get(key: String): Bitmap? {
        val bmp = cache.get(key) ?: return null
        if (bmp.isRecycled) {
            cache.remove(key)
            return null
        }
        return bmp
    }

    fun put(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            cache.put(key, bitmap)
        }
    }

    fun trim(severe: Boolean) {
        if (severe) {
            cache.evictAll()
        } else {
            cache.trimToSize(maxCacheBytes / 2)
        }
    }

    fun clear() {
        cache.evictAll()
    }

    internal fun maxBytes(): Int = maxCacheBytes

    internal fun sizeBytes(): Int = cache.size()
}

/** One page of a local PDF file as a small picture, optionally turned by [rotation] degrees. */
@Composable
fun PdfThumbnail(
    file: File,
    pageIndex: Int,
    modifier: Modifier = Modifier,
    widthPx: Int = 260,
    rotation: Int = 0
) {
    val turn = ((rotation % 360) + 360) % 360
    val stamp = "${file.length()}_${file.lastModified()}"
    val key = "${file.absolutePath}|$stamp#$pageIndex@${widthPx}r$turn"
    var bitmap by remember(key) { mutableStateOf<Bitmap?>(ThumbCache.get(key)) }
    LaunchedEffect(key) {
        if (bitmap == null) {
            val base = com.example.engine.ThumbnailPool.render(file, pageIndex, widthPx)
            if (base != null && !base.isRecycled) {
                val result: Bitmap = if (turn != 0) {
                    withContext(Dispatchers.Default) {
                        val m = Matrix()
                        m.postRotate(turn.toFloat())
                        val rotated = Bitmap.createBitmap(base, 0, 0, base.width, base.height, m, true)
                        if (rotated !== base) {
                            base.recycle()
                        }
                        rotated
                    }
                } else {
                    base
                }
                ThumbCache.put(key, result)
                bitmap = result
            }
        }
    }
    Box(modifier = modifier.background(Color.White), contentAlignment = Alignment.Center) {
        val shown = bitmap
        if (shown != null && !shown.isRecycled) {
            val imageBitmap = remember(shown) { shown.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = PrimaryBlue)
        }
    }
}
