package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.BackgroundSpec
import com.example.engine.FileUtils
import com.example.engine.HeaderFooterSpec
import com.example.engine.LayerKind
import com.example.engine.OutputFile
import com.example.engine.PageOps
import com.example.engine.PageRanges
import com.example.engine.PdfEngine
import com.example.engine.ToolSessionStore
import com.example.engine.WatermarkSpec
import com.example.model.OperationKind
import com.example.model.PageSizePreset
import com.example.model.ProcessState
import com.example.model.SelectedFile
import com.example.ui.components.AppTextField
import com.example.ui.components.ChoiceChips
import com.example.ui.components.FilePickerCard
import com.example.ui.components.HelperText
import com.example.ui.components.LabeledSlider
import com.example.ui.components.OutputFilesCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.ProcessStatus
import com.example.ui.components.ScrollFrame
import com.example.ui.components.SectionCard
import com.example.ui.components.SwitchRow
import com.example.ui.components.rememberPdfPicker
import com.example.ui.components.rememberSingleFilePicker
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

private class ToolEnv(
    val context: Context,
    val file: File,
    val name: String,
    val pageCount: Int,
    val busy: Boolean,
    val start: (OperationKind, String, suspend ((Float, String) -> Unit) -> ProcessState.Success) -> Unit,
    val startMany: (OperationKind, String, suspend ((Float, String) -> Unit) -> List<OutputFile>) -> Unit
) {
    val baseName: String
        get() = FileUtils.baseNameOf(name)
}

@Composable
private fun PageScopeCard(scope: ToolSessionStore.PageScopeSession, pageCount: Int) {
    SectionCard(title = "Pages to change") {
        ChoiceChips(
            options = listOf("All " + pageCount + (if (pageCount == 1) " page" else " pages"), "Choose pages"),
            selectedIndex = if (scope.all) 0 else 1,
            onSelect = { scope.all = it == 0 }
        )
        if (!scope.all) {
            AppTextField(
                value = scope.text,
                onValueChange = { scope.text = it },
                label = "Pages",
                placeholder = "For example 1-3, 7, 10-end"
            )
        }
    }
}

private val swatchColors = listOf(
    0xFFFFFF, 0xFFF8E7, 0xE9EDF2, 0xDCEBFF, 0xE3F6E8, 0xFDE4EC, 0xFFF3B0, 0x808080, 0xC62828, 0x1565C0, 0x1E293B, 0x000000
)

@Composable
private fun Swatches(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        swatchColors.forEachIndexed { index, rgb ->
            val chosen = index == selected
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .semantics {
                        this.selected = chosen
                        contentDescription = "Colour swatch ${index + 1}" + if (chosen) ", selected" else ""
                    }
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF000000.toInt() or rgb))
                    .border(if (chosen) 3.dp else 1.dp, if (chosen) CyanAccent else com.example.ui.theme.BorderStrong, CircleShape)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                if (chosen) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (rgb == 0xFFFFFF || rgb == 0xFFF8E7 || rgb == 0xE9EDF2 || rgb == 0xFFF3B0) Color.Black else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PageToolsScreen(initialTool: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session = ToolSessionStore.pageTools
    val toolIds = listOf("crop", "resize", "split", "extract", "replace", "background", "watermark", "headerfooter", "transitions")
    val toolNames = listOf("Crop", "Resize", "Split", "Extract or delete", "Replace", "Background", "Watermark", "Header and footer", "Transitions")
    LaunchedEffect(initialTool) {
        val requestedIdx = toolIds.indexOf(initialTool)
        if (requestedIdx >= 0) {
            session.toolIndex = requestedIdx
        }
    }
    LaunchedEffect(session.localPath) {
        val lp = session.localPath
        if (lp != null && !File(lp).exists()) {
            session.picked = null
            session.localPath = null
            session.pageCount = 0
        }
    }
    val toolIndex = session.toolIndex.coerceIn(0, toolIds.lastIndex)
    val picked = session.picked
    val local = session.localPath?.let { File(it) }?.takeIf { it.exists() }
    val pageCount = session.pageCount
    var state by remember { mutableStateOf<ProcessState>(ProcessState.Idle) }
    var outputs by remember { mutableStateOf<List<OutputFile>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var lastAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val pick = rememberPdfPicker { sel ->
        scope.launch {
            loading = true
            state = ProcessState.Idle
            outputs = emptyList()
            lastAction = null
            try {
                val copy = withContext(Dispatchers.IO) { FileUtils.copyToCache(context, sel.uri, "pdf", "tool") }
                val count = withContext(Dispatchers.IO) { PageOps.pageCountOf(copy) }
                if (count <= 0) {
                    session.picked = null
                    session.localPath = null
                    session.pageCount = 0
                    state = ProcessState.Error("This PDF can't be read. It may be password protected.")
                } else {
                    session.picked = sel
                    session.localPath = copy.absolutePath
                    session.pageCount = count
                }
            } catch (e: Exception) {
                state = ProcessState.Error(e.localizedMessage ?: "Could not open the file.")
            }
            loading = false
        }
    }

    val runner: (OperationKind, String, suspend ((Float, String) -> Unit) -> ProcessState.Success) -> Unit = { kind, message, block ->
        val runBlock: () -> Unit = {
            scope.launch {
                outputs = emptyList()
                state = ProcessState.Processing.indeterminate(message, kind)
                try {
                    state = block { p, stage ->
                        state = ProcessState.Processing.determinate(p, stage, kind)
                    }
                } catch (e: Exception) {
                    state = ProcessState.Error(e.localizedMessage ?: "Something went wrong", kind)
                }
            }
        }
        lastAction = runBlock
        runBlock()
    }
    val manyRunner: (OperationKind, String, suspend ((Float, String) -> Unit) -> List<OutputFile>) -> Unit = { kind, message, block ->
        val runBlock: () -> Unit = {
            scope.launch {
                outputs = emptyList()
                state = ProcessState.Processing.indeterminate(message, kind)
                try {
                    outputs = block { p, stage ->
                        state = ProcessState.Processing.determinate(p, stage, kind)
                    }
                    state = ProcessState.Idle
                } catch (e: Exception) {
                    state = ProcessState.Error(e.localizedMessage ?: "Something went wrong", kind)
                }
            }
        }
        lastAction = runBlock
        runBlock()
    }

    ScrollFrame(title = "Page tools", subtitle = toolNames[toolIndex], onBack = onBack) {
        FilePickerCard(
            selectedFile = picked?.copy(pageCount = pageCount),
            onPickFile = { pick() },
            onRemoveFile = {
                session.picked = null
                session.localPath = null
                session.pageCount = 0
                state = ProcessState.Idle
                outputs = emptyList()
            },
            title = if (loading) "Opening PDF..." else "Select a PDF",
            helperText = "Choose any PDF file from your device"
        )
        ChoiceChips(
            options = toolNames,
            selectedIndex = toolIndex,
            onSelect = {
                session.toolIndex = it
                state = ProcessState.Idle
                outputs = emptyList()
            }
        )
        val file = local
        val sel = picked
        if (file != null && sel != null) {
            val env = ToolEnv(context, file, sel.name, pageCount, state is ProcessState.Processing, runner, manyRunner)
            when (toolIds[toolIndex]) {
                "crop" -> CropTool(env)
                "resize" -> ResizeTool(env)
                "split" -> SplitTool(env)
                "extract" -> ExtractTool(env)
                "replace" -> ReplaceTool(env)
                "background" -> BackgroundTool(env)
                "watermark" -> WatermarkTool(env)
                "headerfooter" -> HeaderFooterTool(env)
                else -> TransitionsTool(env)
            }
        } else {
            HelperText("Choose a PDF first, then pick what you want to do with its pages.")
        }
        ProcessStatus(
            state = state,
            onReset = { state = ProcessState.Idle },
            onRetry = if (local != null) lastAction else null
        )
        if (outputs.isNotEmpty()) {
            OutputFilesCard(
                title = outputs.size.toString() + " files created",
                outputs = outputs,
                onReset = { outputs = emptyList() }
            )
        }
    }
}

// -------------------------------------------------------------------- crop

@Composable
private fun CropPreview(file: File, pageIndex: Int, l: Float, t: Float, r: Float, b: Float) {
    var bmp by remember(file, pageIndex) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file, pageIndex) {
        bmp = PdfEngine.renderPageThumbnailFromFile(file, pageIndex, 640)
    }
    val shown = bmp
    if (shown == null) {
        Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = CyanAccent)
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(shown.width.toFloat() / shown.height.toFloat())
                .background(Color.White)
        ) {
            Image(
                bitmap = shown.asImageBitmap(),
                contentDescription = "Preview of page " + (pageIndex + 1),
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dim = Color(0xB3000000)
                val w = size.width
                val h = size.height
                drawRect(dim, Offset(0f, 0f), Size(w * l, h))
                drawRect(dim, Offset(w * (1f - r), 0f), Size(w * r, h))
                drawRect(dim, Offset(w * l, 0f), Size(w * (1f - l - r), h * t))
                drawRect(dim, Offset(w * l, h * (1f - b)), Size(w * (1f - l - r), h * b))
            }
        }
    }
}

@Composable
private fun ColumnScope.CropTool(env: ToolEnv) {
    val crop = ToolSessionStore.pageTools.crop
    val pages = crop.pageScope
    SectionCard(title = "Preview") {
        CropPreview(env.file, pages.first(env.pageCount), crop.left / 100f, crop.top / 100f, crop.right / 100f, crop.bottom / 100f)
        HelperText("The darker area will be removed.")
    }
    SectionCard(title = "Trim margins") {
        LabeledSlider("Left", crop.left, { crop.left = it }, 0f..40f, crop.left.roundToInt().toString() + "%")
        LabeledSlider("Top", crop.top, { crop.top = it }, 0f..40f, crop.top.roundToInt().toString() + "%")
        LabeledSlider("Right", crop.right, { crop.right = it }, 0f..40f, crop.right.roundToInt().toString() + "%")
        LabeledSlider("Bottom", crop.bottom, { crop.bottom = it }, 0f..40f, crop.bottom.roundToInt().toString() + "%")
    }
    PageScopeCard(pages, env.pageCount)
    PrimaryButton(
        text = "Crop pages",
        icon = Icons.Rounded.PictureAsPdf,
        enabled = !env.busy && (crop.left + crop.top + crop.right + crop.bottom) > 0f,
        onClick = {
            env.start(OperationKind.PAGE_OPS, "Cropping pages") { onProgress ->
                val indices = pages.resolve(env.pageCount)
                val out = PageOps.cropPages(env.context, env.file, indices, crop.left / 100f, crop.top / 100f, crop.right / 100f, crop.bottom / 100f, onProgress)
                ProcessState.Success(out, env.baseName + "_cropped.pdf", indices.size.toString() + " pages cropped", kind = OperationKind.PAGE_OPS, pageCount = env.pageCount)
            }
        }
    )
}

// -------------------------------------------------------------------- resize

@Composable
private fun ColumnScope.ResizeTool(env: ToolEnv) {
    val presets = PageSizePreset.values()
    val resize = ToolSessionStore.pageTools.resize
    val pages = resize.pageScope
    val custom = resize.sizeIndex == presets.size
    SectionCard(title = "New page size") {
        ChoiceChips(
            options = presets.map { it.label } + "Custom",
            selectedIndex = resize.sizeIndex,
            onSelect = { resize.sizeIndex = it }
        )
        if (custom) {
            AppTextField(resize.customW, { resize.customW = it }, "Width (mm)", keyboardType = KeyboardType.Number)
            AppTextField(resize.customH, { resize.customH = it }, "Height (mm)", keyboardType = KeyboardType.Number)
        }
        HelperText("Content is scaled to fit and centred. Landscape pages stay landscape.")
    }
    PageScopeCard(pages, env.pageCount)
    PrimaryButton(
        text = "Resize pages",
        icon = Icons.Rounded.PictureAsPdf,
        enabled = !env.busy,
        onClick = {
            env.start(OperationKind.PAGE_OPS, "Resizing pages") { onProgress ->
                val widthPt: Float
                val heightPt: Float
                if (custom) {
                    val wMm = resize.customW.toFloatOrNull()
                    val hMm = resize.customH.toFloatOrNull()
                    if (wMm == null || hMm == null || wMm < 20f || hMm < 20f) {
                        throw IllegalArgumentException("Enter a width and height of at least 20 mm.")
                    }
                    widthPt = wMm * 72f / 25.4f
                    heightPt = hMm * 72f / 25.4f
                } else {
                    widthPt = presets[resize.sizeIndex].widthPt.toFloat()
                    heightPt = presets[resize.sizeIndex].heightPt.toFloat()
                }
                val indices = pages.resolve(env.pageCount)
                val out = PageOps.resizePages(env.context, env.file, indices, widthPt, heightPt, onProgress)
                ProcessState.Success(out, env.baseName + "_resized.pdf", indices.size.toString() + " pages resized", kind = OperationKind.PAGE_OPS, pageCount = env.pageCount)
            }
        }
    )
}

// -------------------------------------------------------------------- split

@Composable
private fun ColumnScope.SplitTool(env: ToolEnv) {
    val split = ToolSessionStore.pageTools.split
    SectionCard(title = "Split into several PDFs") {
        ChoiceChips(
            options = listOf("Every N pages", "Custom ranges", "Each page"),
            selectedIndex = split.mode,
            onSelect = { split.mode = it }
        )
        if (split.mode == 0) {
            AppTextField(split.every, { split.every = it.filter { c -> c.isDigit() }.take(4) }, "Pages in each file", keyboardType = KeyboardType.Number)
        } else if (split.mode == 1) {
            AppTextField(split.ranges, { split.ranges = it }, "Ranges, one file each", placeholder = "For example 1-3, 4-6, 7-end")
        }
        HelperText("This document has " + env.pageCount + (if (env.pageCount == 1) " page." else " pages."))
    }
    PrimaryButton(
        text = "Split PDF",
        icon = Icons.Rounded.PictureAsPdf,
        enabled = !env.busy,
        onClick = {
            env.startMany(OperationKind.SPLIT, "Splitting the PDF") { onProgress ->
                val total = env.pageCount
                val groups: List<List<Int>> = when (split.mode) {
                    0 -> {
                        val n = split.every.toIntOrNull()
                        if (n == null || n < 1) throw IllegalArgumentException("Enter how many pages each file should have.")
                        (0 until total).toList().chunked(n)
                    }
                    1 -> PageRanges.parseGroups(split.ranges, total)
                    else -> (0 until total).map { listOf(it) }
                }
                if (groups.size > 300) {
                    throw IllegalArgumentException("That would make " + groups.size + " files. Use larger parts.")
                }
                PageOps.splitPages(env.context, env.file, groups, env.baseName, onProgress)
            }
        }
    )
}

// -------------------------------------------------------------------- extract / delete

@Composable
private fun ColumnScope.ExtractTool(env: ToolEnv) {
    val extract = ToolSessionStore.pageTools.extract
    SectionCard(title = "Choose pages") {
        ChoiceChips(
            options = listOf("Extract these pages", "Delete these pages"),
            selectedIndex = extract.mode,
            onSelect = { extract.mode = it }
        )
        AppTextField(extract.text, { extract.text = it }, "Pages", placeholder = "For example 1-3, 7, 10-end")
        HelperText(
            if (extract.mode == 0) {
                "The chosen pages are copied into a new PDF. The original is not changed."
            } else {
                "The chosen pages are removed in a new copy. The original is not changed."
            }
        )
    }
    PrimaryButton(
        text = if (extract.mode == 0) "Extract pages" else "Delete pages",
        icon = Icons.Rounded.PictureAsPdf,
        enabled = !env.busy,
        onClick = {
            env.start(OperationKind.PAGE_OPS, if (extract.mode == 0) "Extracting pages" else "Deleting pages") { onProgress ->
                val indices = PageRanges.parse(extract.text, env.pageCount)
                if (extract.mode == 0) {
                    val out = PageOps.extractPages(env.context, env.file, indices, onProgress = onProgress)
                    ProcessState.Success(out, env.baseName + "_extracted.pdf", indices.size.toString() + " pages extracted", kind = OperationKind.PAGE_OPS, pageCount = indices.size)
                } else {
                    val out = PageOps.deletePages(env.context, env.file, indices, onProgress)
                    ProcessState.Success(out, env.baseName + "_trimmed.pdf", indices.size.toString() + " pages deleted", kind = OperationKind.PAGE_OPS, pageCount = (env.pageCount - indices.size).coerceAtLeast(1))
                }
            }
        }
    )
}

// -------------------------------------------------------------------- replace

@Composable
private fun ColumnScope.ReplaceTool(env: ToolEnv) {
    val scope = rememberCoroutineScope()
    val replace = ToolSessionStore.pageTools.replace
    LaunchedEffect(replace.otherPath) {
        val op = replace.otherPath
        if (op != null && !File(op).exists()) {
            replace.otherPath = null
            replace.otherName = ""
            replace.otherPages = 0
        }
    }
    val other = replace.otherPath?.let { File(it) }?.takeIf { it.exists() }
    val pickOther = rememberPdfPicker { sel ->
        scope.launch {
            try {
                val copy = withContext(Dispatchers.IO) { FileUtils.copyToCache(env.context, sel.uri, "pdf", "replace") }
                val count = withContext(Dispatchers.IO) { PageOps.pageCountOf(copy) }
                if (count <= 0) {
                    replace.problem = "That PDF can't be read. It may be password protected."
                } else {
                    replace.otherPath = copy.absolutePath
                    replace.otherName = sel.name
                    replace.otherPages = count
                    replace.problem = null
                }
            } catch (e: Exception) {
                replace.problem = e.localizedMessage ?: "Could not open that file."
            }
        }
    }
    SectionCard(title = "Replacement pages") {
        PrimaryButton(
            text = if (other == null) "Choose the other PDF" else "Using " + replace.otherName + " (" + replace.otherPages + " pages)",
            icon = Icons.Rounded.PictureAsPdf,
            isPrimary = false,
            onClick = { pickOther() }
        )
        AppTextField(replace.target, { replace.target = it }, "Pages to replace in this PDF", placeholder = "For example 2-3")
        AppTextField(replace.source, { replace.source = it }, "Use these pages from the other PDF", placeholder = "For example 1-2")
        val note = replace.problem
        if (note != null) Text(text = note, color = TextMuted, fontSize = 13.sp)
        HelperText("The new pages are placed where the first replaced page was. The number of pages may change.")
    }
    PrimaryButton(
        text = "Replace pages",
        icon = Icons.Rounded.PictureAsPdf,
        enabled = !env.busy && other != null,
        onClick = {
            val second = other
            if (second != null) {
                env.start(OperationKind.PAGE_OPS, "Replacing pages") { onProgress ->
                    val targetIdx = PageRanges.parse(replace.target, env.pageCount)
                    val sourceIdx = PageRanges.parse(replace.source, replace.otherPages)
                    val out = PageOps.replacePages(env.context, env.file, env.pageCount, targetIdx, second, sourceIdx, onProgress)
                    val finalCount = (env.pageCount - targetIdx.size + sourceIdx.size).coerceAtLeast(1)
                    ProcessState.Success(out, env.baseName + "_replaced.pdf", targetIdx.size.toString() + " pages replaced with " + sourceIdx.size, kind = OperationKind.PAGE_OPS, pageCount = finalCount)
                }
            }
        }
    )
}

// -------------------------------------------------------------------- background

@Composable
private fun ColumnScope.BackgroundTool(env: ToolEnv) {
    val scope = rememberCoroutineScope()
    val bg = ToolSessionStore.pageTools.background
    LaunchedEffect(bg.imagePath) {
        val ip = bg.imagePath
        if (ip != null && !File(ip).exists()) bg.imagePath = null
    }
    val image = bg.imagePath?.let { File(it) }?.takeIf { it.exists() }
    val pages = bg.pageScope
    val pickImage = rememberSingleFilePicker(arrayOf("image/*")) { uri ->
        scope.launch {
            bg.imagePath = withContext(Dispatchers.IO) { FileUtils.copyToCache(env.context, uri, "img", "background").absolutePath }
        }
    }
    SectionCard(title = "Background") {
        ChoiceChips(options = listOf("Colour", "Picture"), selectedIndex = bg.mode, onSelect = { bg.mode = it })
        if (bg.mode == 0) {
            Swatches(selected = bg.colorIndex, onSelect = { bg.colorIndex = it })
        } else {
            PrimaryButton(
                text = if (image == null) "Choose a picture" else "Picture chosen. Tap to change",
                icon = Icons.Rounded.Image,
                isPrimary = false,
                onClick = { pickImage() }
            )
        }
        LabeledSlider("Strength", bg.opacity, { bg.opacity = it }, 10f..100f, bg.opacity.roundToInt().toString() + "%")
        HelperText("The background goes behind the existing content of each page.")
    }
    PageScopeCard(pages, env.pageCount)
    PrimaryButton(
        text = "Add background",
        icon = Icons.Rounded.PictureAsPdf,
        enabled = !env.busy && (bg.mode == 0 || image != null),
        onClick = {
            env.start(OperationKind.PAGE_OPS, "Adding the background") { onProgress ->
                val indices = pages.resolve(env.pageCount)
                val spec = if (bg.mode == 0) {
                    BackgroundSpec(colorRgb = swatchColors[bg.colorIndex], opacity = bg.opacity / 100f)
                } else {
                    BackgroundSpec(imageFile = image, opacity = bg.opacity / 100f)
                }
                val out = PageOps.addBackground(env.context, env.file, indices, spec, onProgress)
                ProcessState.Success(out, env.baseName + "_background.pdf", "Background added to " + indices.size + " pages", kind = OperationKind.PAGE_OPS, pageCount = env.pageCount)
            }
        }
    )
    PrimaryButton(
        text = "Remove backgrounds",
        isPrimary = false,
        enabled = !env.busy,
        onClick = {
            env.start(OperationKind.PAGE_OPS, "Removing backgrounds") { onProgress ->
                val indices = pages.resolve(env.pageCount)
                val result = PageOps.removeLayers(env.context, env.file, indices, setOf(LayerKind.BACKGROUND), false, onProgress)
                if (result.second == 0) {
                    throw IllegalArgumentException("No backgrounds added by this app were found on those pages.")
                }
                ProcessState.Success(result.first, env.baseName + "_no_background.pdf", result.second.toString() + " backgrounds removed", kind = OperationKind.PAGE_OPS, pageCount = env.pageCount)
            }
        }
    )
}

// -------------------------------------------------------------------- watermark

@Composable
private fun ColumnScope.WatermarkTool(env: ToolEnv) {
    val scope = rememberCoroutineScope()
    val wm = ToolSessionStore.pageTools.watermark
    LaunchedEffect(wm.imagePath) {
        val ip = wm.imagePath
        if (ip != null && !File(ip).exists()) wm.imagePath = null
    }
    val image = wm.imagePath?.let { File(it) }?.takeIf { it.exists() }
    val pages = wm.pageScope
    val angles = listOf(0f, 30f, 45f, 90f, -45f)
    val pickImage = rememberSingleFilePicker(arrayOf("image/*")) { uri ->
        scope.launch {
            wm.imagePath = withContext(Dispatchers.IO) { FileUtils.copyToCache(env.context, uri, "img", "watermark").absolutePath }
        }
    }
    SectionCard(title = "Watermark") {
        ChoiceChips(options = listOf("Text", "Picture"), selectedIndex = wm.mode, onSelect = { wm.mode = it })
        if (wm.mode == 0) {
            AppTextField(wm.text, { wm.text = it }, "Text")
            LabeledSlider("Text size", wm.fontSize, { wm.fontSize = it }, 16f..140f, wm.fontSize.roundToInt().toString() + " pt")
            Swatches(selected = wm.colorIndex, onSelect = { wm.colorIndex = it })
            SwitchRow(label = "Repeat across the page", checked = wm.tiled, onChange = { wm.tiled = it })
        } else {
            PrimaryButton(
                text = if (image == null) "Choose a picture" else "Picture chosen. Tap to change",
                icon = Icons.Rounded.Image,
                isPrimary = false,
                onClick = { pickImage() }
            )
            LabeledSlider("Picture width", wm.imageScale, { wm.imageScale = it }, 10f..100f, wm.imageScale.roundToInt().toString() + "% of the page")
        }
        LabeledSlider("Strength", wm.opacity, { wm.opacity = it }, 5f..100f, wm.opacity.roundToInt().toString() + "%")
        ChoiceChips(
            options = angles.map { it.roundToInt().toString() + "\u00B0" },
            selectedIndex = wm.angleIndex,
            onSelect = { wm.angleIndex = it }
        )
    }
    PageScopeCard(pages, env.pageCount)
    PrimaryButton(
        text = "Add watermark",
        icon = Icons.Rounded.PictureAsPdf,
        enabled = !env.busy && (if (wm.mode == 0) wm.text.isNotBlank() else image != null),
        onClick = {
            env.start(OperationKind.PAGE_OPS, "Adding the watermark") { onProgress ->
                val indices = pages.resolve(env.pageCount)
                val spec = if (wm.mode == 0) {
                    WatermarkSpec(
                        text = wm.text,
                        fontSize = wm.fontSize,
                        colorRgb = swatchColors[wm.colorIndex],
                        opacity = wm.opacity / 100f,
                        angleDeg = angles[wm.angleIndex],
                        tiled = wm.tiled
                    )
                } else {
                    WatermarkSpec(
                        imageFile = image,
                        opacity = wm.opacity / 100f,
                        angleDeg = angles[wm.angleIndex],
                        imageScale = wm.imageScale / 100f
                    )
                }
                val out = PageOps.addWatermark(env.context, env.file, indices, spec, onProgress)
                ProcessState.Success(out, env.baseName + "_watermarked.pdf", "Watermark added to " + indices.size + " pages", kind = OperationKind.PAGE_OPS, pageCount = env.pageCount)
            }
        }
    )
    PrimaryButton(
        text = "Remove watermarks",
        isPrimary = false,
        enabled = !env.busy,
        onClick = {
            env.start(OperationKind.PAGE_OPS, "Removing watermarks") { onProgress ->
                val indices = pages.resolve(env.pageCount)
                val result = PageOps.removeLayers(env.context, env.file, indices, setOf(LayerKind.WATERMARK), true, onProgress)
                if (result.second == 0) {
                    throw IllegalArgumentException(
                        "No removable watermark was found. This app removes watermarks it added and standard watermark marks. " +
                            "A watermark that is part of a page picture can't be removed."
                    )
                }
                ProcessState.Success(result.first, env.baseName + "_no_watermark.pdf", result.second.toString() + " watermarks removed", kind = OperationKind.PAGE_OPS, pageCount = env.pageCount)
            }
        }
    )
}

// -------------------------------------------------------------------- header and footer

@Composable
private fun ColumnScope.HeaderFooterTool(env: ToolEnv) {
    val hf = ToolSessionStore.pageTools.headerFooter
    val pages = hf.pageScope
    SectionCard(title = "Quick start") {
        ChoiceChips(
            options = listOf("Page X of Y", "Page number", "Date and file name"),
            selectedIndex = -1,
            onSelect = { choice ->
                hf.headerLeft = ""
                hf.headerCenter = ""
                hf.headerRight = ""
                hf.footerLeft = ""
                hf.footerCenter = ""
                hf.footerRight = ""
                when (choice) {
                    0 -> hf.footerCenter = "Page {page} of {total}"
                    1 -> hf.footerRight = "{page}"
                    else -> {
                        hf.headerLeft = "{name}"
                        hf.headerRight = "{date}"
                    }
                }
            }
        )
        HelperText("In your own text, {page} is the page number, {total} the page count, {date} today's date and {name} the file name.")
    }
    SectionCard(title = "Header") {
        AppTextField(hf.headerLeft, { hf.headerLeft = it }, "Left")
        AppTextField(hf.headerCenter, { hf.headerCenter = it }, "Centre")
        AppTextField(hf.headerRight, { hf.headerRight = it }, "Right")
    }
    SectionCard(title = "Footer") {
        AppTextField(hf.footerLeft, { hf.footerLeft = it }, "Left")
        AppTextField(hf.footerCenter, { hf.footerCenter = it }, "Centre")
        AppTextField(hf.footerRight, { hf.footerRight = it }, "Right")
    }
    SectionCard(title = "Style") {
        LabeledSlider("Text size", hf.fontSize, { hf.fontSize = it }, 7f..18f, hf.fontSize.roundToInt().toString() + " pt")
        LabeledSlider("Distance from the edge", hf.margin, { hf.margin = it }, 12f..72f, hf.margin.roundToInt().toString() + " pt")
        Swatches(selected = hf.colorIndex, onSelect = { hf.colorIndex = it })
        SwitchRow(label = "Skip the first page", checked = hf.skipFirst, onChange = { hf.skipFirst = it })
        AppTextField(hf.startNumber, { hf.startNumber = it.filter { c -> c.isDigit() }.take(5) }, "First page number", keyboardType = KeyboardType.Number)
    }
    PageScopeCard(pages, env.pageCount)
    PrimaryButton(
        text = "Add header and footer",
        icon = Icons.Rounded.PictureAsPdf,
        enabled = !env.busy,
        onClick = {
            env.start(OperationKind.PAGE_OPS, "Adding header and footer") { onProgress ->
                val indices = pages.resolve(env.pageCount)
                val spec = HeaderFooterSpec(
                    headerLeft = hf.headerLeft,
                    headerCenter = hf.headerCenter,
                    headerRight = hf.headerRight,
                    footerLeft = hf.footerLeft,
                    footerCenter = hf.footerCenter,
                    footerRight = hf.footerRight,
                    fontSize = hf.fontSize,
                    margin = hf.margin,
                    colorRgb = swatchColors[hf.colorIndex],
                    skipFirstPage = hf.skipFirst,
                    startNumber = hf.startNumber.toIntOrNull() ?: 1
                )
                val out = PageOps.addHeaderFooter(env.context, env.file, indices, spec, env.baseName, onProgress)
                ProcessState.Success(out, env.baseName + "_stamped.pdf", "Added to " + indices.size + " pages", kind = OperationKind.PAGE_OPS, pageCount = env.pageCount)
            }
        }
    )
    PrimaryButton(
        text = "Remove headers and footers",
        isPrimary = false,
        enabled = !env.busy,
        onClick = {
            env.start(OperationKind.PAGE_OPS, "Removing headers and footers") { onProgress ->
                val indices = pages.resolve(env.pageCount)
                val result = PageOps.removeLayers(env.context, env.file, indices, setOf(LayerKind.HEADER_FOOTER), false, onProgress)
                if (result.second == 0) {
                    throw IllegalArgumentException("No headers or footers added by this app were found on those pages.")
                }
                ProcessState.Success(result.first, env.baseName + "_clean.pdf", result.second.toString() + " items removed", kind = OperationKind.PAGE_OPS, pageCount = env.pageCount)
            }
        }
    )
}

// -------------------------------------------------------------------- transitions

@Composable
private fun ColumnScope.TransitionsTool(env: ToolEnv) {
    val styles = listOf("None", "Fade", "Dissolve", "Wipe", "Push", "Cover", "Uncover", "Split", "Blinds", "Box", "Fly", "Glitter")
    val tr = ToolSessionStore.pageTools.transitions
    val pages = tr.pageScope
    SectionCard(title = "Transition between pages") {
        ChoiceChips(options = styles, selectedIndex = tr.styleIndex, onSelect = { tr.styleIndex = it })
        if (tr.styleIndex > 0) {
            LabeledSlider("Speed", tr.duration, { tr.duration = (it * 10f).roundToInt() / 10f }, 0.3f..3f, "%.1f s".format(tr.duration))
        }
        SwitchRow(
            label = "Move on automatically",
            checked = tr.auto,
            onChange = { tr.auto = it },
            description = "Each page stays on screen for a set time during a slide show."
        )
        if (tr.auto) {
            LabeledSlider("Time on each page", tr.autoSeconds, { tr.autoSeconds = it.roundToInt().toFloat() }, 1f..60f, tr.autoSeconds.roundToInt().toString() + " s")
        }
        HelperText(
            "Transitions play in full-screen presentation mode, in this app's slide show and in viewers such as Adobe Acrobat. " +
                "Choose None to remove them."
        )
    }
    PageScopeCard(pages, env.pageCount)
    PrimaryButton(
        text = if (tr.styleIndex == 0) "Remove transitions" else "Apply transitions",
        icon = Icons.Rounded.PictureAsPdf,
        enabled = !env.busy,
        onClick = {
            env.start(OperationKind.PAGE_OPS, "Updating pages") { onProgress ->
                val indices = pages.resolve(env.pageCount)
                val style: String? = if (tr.styleIndex == 0) null else styles[tr.styleIndex]
                val wait: Float? = if (tr.auto && tr.styleIndex >= 0) tr.autoSeconds else null
                val out = PageOps.setTransitions(env.context, env.file, indices, style, tr.duration, wait, onProgress)
                ProcessState.Success(
                    out,
                    env.baseName + "_slides.pdf",
                    if (style == null) "Transitions removed from " + indices.size + " pages" else style + " transition set on " + indices.size + " pages",
                    kind = OperationKind.PAGE_OPS,
                    pageCount = env.pageCount
                )
            }
        }
    )
    HelperText("Open the result in this app and choose More, then Start slide show, to preview it.")
}

