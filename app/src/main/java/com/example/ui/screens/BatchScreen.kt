package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.batch.BatchManager
import com.example.batch.BatchOperation
import com.example.batch.BatchOptions
import com.example.batch.JobStatus
import com.example.engine.HeaderFooterSpec
import com.example.engine.OutputFile
import com.example.engine.PdfEngine
import com.example.engine.ToolSessionStore
import com.example.engine.WatermarkSpec
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Refresh
import com.example.model.CompressionLevel
import com.example.model.OperationKind
import com.example.ui.components.AppTextField
import com.example.ui.components.ChoiceChips
import com.example.ui.components.DocumentProcessAnimation
import com.example.ui.components.FileRow
import com.example.ui.components.HelperText
import com.example.ui.components.LabeledSlider
import com.example.ui.components.OutputFilesCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SectionCard
import com.example.ui.components.ToolScreenFrame
import com.example.ui.components.rememberFilesPicker
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.RadiantRose
import com.example.ui.theme.SoftEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Runs one task over many files in the background, with progress and a notification. */
@Composable
fun BatchScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val batch by BatchManager.state.collectAsState()
    val session = ToolSessionStore.batch
    val operations = BatchOperation.values()
    val opIndex = session.opIndex.coerceIn(0, operations.lastIndex)
    val files = session.files

    val levelIndex = session.levelIndex
    val wmText = session.wmText
    val wmOpacity = session.wmOpacity
    val hfIndex = session.hfIndex
    val hfCustom = session.hfCustom
    val rotateIndex = session.rotateIndex
    val pngImages = session.pngImages

    val operation = operations[opIndex]
    val levels = CompressionLevel.values()

    val picker = rememberFilesPicker(
        if (operation == BatchOperation.CONVERT) arrayOf("*/*") else arrayOf("application/pdf")
    ) { uris ->
        scope.launch {
            for (u in uris) {
                if (files.none { it.first == u }) {
                    val name = withContext(Dispatchers.IO) { PdfEngine.getFileName(context, u) }
                    files.add(Pair(u, name))
                }
            }
        }
    }

    fun buildOptions(): BatchOptions {
        val footer = when (hfIndex) {
            0 -> HeaderFooterSpec(footerCenter = "Page {page} of {total}")
            1 -> HeaderFooterSpec(footerRight = "{page}")
            2 -> HeaderFooterSpec(headerLeft = "{name}", headerRight = "{date}")
            else -> HeaderFooterSpec(footerCenter = hfCustom)
        }
        val degrees = when (rotateIndex) {
            0 -> 90
            1 -> 180
            else -> 270
        }
        return BatchOptions(
            compression = levels[levelIndex],
            watermark = WatermarkSpec(text = wmText, opacity = wmOpacity / 100f),
            headerFooter = footer,
            rotateDegrees = degrees,
            imagesAsPng = pngImages == 1
        )
    }

    fun begin() {
        BatchManager.start(context, operation, buildOptions(), files.toList())
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _: Boolean ->
        begin()
    }

    fun startWithPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            begin()
        }
    }

    val hasJobs = batch.jobs.isNotEmpty()
    var confirmCancelBatch by remember { mutableStateOf(false) }

    ToolScreenFrame(
        title = "Batch tasks",
        subtitle = if (hasJobs) (batch.operation?.title ?: "") else "Do the same job on many files",
        onBack = onBack,
        bottomBar = {
            if (!hasJobs) {
                PrimaryButton(
                    text = "Start (" + files.size + (if (files.size == 1) " file)" else " files)"),
                    icon = Icons.Rounded.PlayArrow,
                    enabled = files.isNotEmpty(),
                    onClick = { startWithPermission() }
                )
            } else if (batch.running) {
                PrimaryButton(
                    text = "Cancel",
                    icon = Icons.Rounded.Close,
                    isPrimary = false,
                    onClick = { confirmCancelBatch = true }
                )
            }
        }
    ) {
        if (!hasJobs) {
            item {
                SectionCard(title = "What should happen to every file?") {
                    ChoiceChips(
                        options = operations.map { it.title },
                        selectedIndex = opIndex,
                        onSelect = {
                            if (it != opIndex) files.clear()
                            session.opIndex = it
                        }
                    )
                    HelperText(operation.description)
                }
            }
            item {
                SectionCard(title = "Files") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        files.forEachIndexed { index, f ->
                            FileRow(
                                name = f.second,
                                detail = "Ready",
                                icon = Icons.Rounded.PictureAsPdf,
                                onRemove = { files.removeAt(index) }
                            )
                        }
                    }
                    PrimaryButton(
                        text = if (files.isEmpty()) "Choose files" else "Add more files",
                        icon = Icons.Rounded.Add,
                        isPrimary = false,
                        onClick = { picker() }
                    )
                }
            }
            item {
                SectionCard(title = "Settings") {
                    when (operation) {
                        BatchOperation.CONVERT -> {
                            HelperText("Each Word, Excel, PowerPoint, image or text file becomes its own PDF. PDFs are copied as they are.")
                        }
                        BatchOperation.COMPRESS -> {
                            ChoiceChips(
                                options = levels.map { it.title },
                                selectedIndex = levelIndex,
                                onSelect = { session.levelIndex = it }
                            )
                            HelperText(levels[levelIndex].description)
                        }
                        BatchOperation.WATERMARK -> {
                            AppTextField(wmText, { session.wmText = it }, "Watermark text")
                            LabeledSlider("Strength", wmOpacity, { session.wmOpacity = it }, 5f..100f, wmOpacity.roundToInt().toString() + "%")
                        }
                        BatchOperation.HEADER_FOOTER -> {
                            ChoiceChips(
                                options = listOf("Page X of Y", "Page number", "Name and date", "Custom footer"),
                                selectedIndex = hfIndex,
                                onSelect = { session.hfIndex = it }
                            )
                            if (hfIndex == 3) {
                                AppTextField(hfCustom, { session.hfCustom = it }, "Footer text")
                                HelperText("Use {page}, {total}, {date} and {name}.")
                            }
                        }
                        BatchOperation.ROTATE -> {
                            ChoiceChips(
                                options = listOf("90\u00B0 clockwise", "180\u00B0", "90\u00B0 anticlockwise"),
                                selectedIndex = rotateIndex,
                                onSelect = { session.rotateIndex = it }
                            )
                        }
                        BatchOperation.TO_IMAGES -> {
                            ChoiceChips(
                                options = listOf("JPG (smaller)", "PNG (sharper)"),
                                selectedIndex = pngImages,
                                onSelect = { session.pngImages = it }
                            )
                        }
                    }
                }
            }
        } else {
            item {
                val runningJobs = batch.jobs.filter { it.status == JobStatus.RUNNING }
                val showIndeterminateBar = batch.running &&
                    runningJobs.isNotEmpty() &&
                    runningJobs.all { it.indeterminate } &&
                    batch.doneCount == 0 &&
                    batch.failedCount == 0
                SectionCard(title = if (batch.running) "Working" else "Finished") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (batch.running) {
                            DocumentProcessAnimation(
                                kind = OperationKind.BATCH,
                                size = 48.dp
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (showIndeterminateBar) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = CyanAccent,
                                    trackColor = com.example.ui.theme.BorderSubtle
                                )
                            } else {
                                LinearProgressIndicator(
                                    progress = { batch.overallProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = CyanAccent,
                                    trackColor = com.example.ui.theme.BorderSubtle
                                )
                            }
                            Text(
                                text = batch.doneCount.toString() + " of " + batch.jobs.size + " done" +
                                    (if (batch.failedCount > 0) ", " + batch.failedCount + " failed" else ""),
                                color = TextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                    if (batch.running) {
                        HelperText("You can leave this screen or the app. A notification shows progress.")
                    }
                }
            }
            for (job in batch.jobs) {
                item(key = job.id) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (job.status) {
                            JobStatus.DONE -> Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = stringResource(R.string.batch_status_done), tint = SoftEmerald)
                            JobStatus.FAILED -> Icon(imageVector = Icons.Rounded.ErrorOutline, contentDescription = stringResource(R.string.batch_status_failed), tint = RadiantRose)
                            JobStatus.CANCELLED -> Icon(imageVector = Icons.Rounded.Close, contentDescription = stringResource(R.string.batch_status_cancelled), tint = TextMuted)
                            else -> Icon(imageVector = Icons.Rounded.PictureAsPdf, contentDescription = null, tint = TextMuted)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = job.name,
                                color = TextPrimary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val statusPrefix = when (job.status) {
                                JobStatus.QUEUED -> stringResource(R.string.batch_status_queued)
                                JobStatus.RUNNING -> stringResource(R.string.batch_status_running)
                                JobStatus.DONE -> stringResource(R.string.batch_status_done)
                                JobStatus.FAILED -> stringResource(R.string.batch_status_failed)
                                JobStatus.CANCELLED -> stringResource(R.string.batch_status_cancelled)
                            }
                            val detail = when (job.status) {
                                JobStatus.QUEUED -> statusPrefix
                                JobStatus.RUNNING -> if (job.indeterminate) {
                                    "$statusPrefix · ${job.stage.ifBlank { "Working..." }}"
                                } else {
                                    val pct = (job.progress.coerceIn(0f, 1f) * 100f).roundToInt()
                                    if (job.stage.isNotBlank()) "$statusPrefix · ${job.stage} · $pct%" else "$statusPrefix · $pct%"
                                }
                                JobStatus.DONE -> "$statusPrefix · " + job.outputs.size.toString() + (if (job.outputs.size == 1) " file" else " files")
                                JobStatus.FAILED -> "$statusPrefix · ${job.error ?: "Failed"}"
                                JobStatus.CANCELLED -> statusPrefix
                            }
                            Text(
                                text = detail,
                                color = if (job.status == JobStatus.FAILED) RadiantRose else TextMuted,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            if (!batch.running && batch.failedCount > 0) {
                val failedFiles = batch.jobs.filter { it.status == JobStatus.FAILED }.map { Pair(it.uri, it.name) }
                val activeOp = batch.operation ?: operation
                if (failedFiles.isNotEmpty()) {
                    item {
                        PrimaryButton(
                            text = "Retry failed (${failedFiles.size})",
                            icon = Icons.Rounded.Refresh,
                            isPrimary = false,
                            onClick = { BatchManager.start(context, activeOp, buildOptions(), failedFiles) }
                        )
                    }
                }
            }
            if (!batch.running) {
                val results = ArrayList<OutputFile>()
                for (job in batch.jobs) results.addAll(job.outputs)
                if (results.isNotEmpty()) {
                    item {
                        OutputFilesCard(
                            title = results.size.toString() + (if (results.size == 1) " file ready" else " files ready"),
                            outputs = results,
                            onReset = {
                                BatchManager.clear()
                                files.clear()
                            }
                        )
                    }
                } else {
                    item {
                        Text(
                            text = "Start over",
                            color = CyanAccent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .padding(vertical = 8.dp)
                                .clickable {
                                    BatchManager.clear()
                                    files.clear()
                                }
                        )
                    }
                }
            }
        }
    }

    if (confirmCancelBatch) {
        AlertDialog(
            onDismissRequest = { confirmCancelBatch = false },
            title = { Text(stringResource(R.string.confirm_cancel_batch_title)) },
            text = { Text(stringResource(R.string.confirm_cancel_batch_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancelBatch = false
                    BatchManager.cancel()
                }) {
                    Text(stringResource(R.string.action_stop), color = RadiantRose)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancelBatch = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
