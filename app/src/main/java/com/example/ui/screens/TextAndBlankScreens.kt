package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.BlankPdfOptions
import com.example.engine.FileUtils
import com.example.engine.ImageInput
import com.example.engine.ImagePdfOptions
import com.example.engine.PdfCreators
import com.example.engine.TextPdfOptions
import com.example.engine.ToolSessionStore
import com.example.engine.PageOps
import com.example.model.BlankTemplate
import com.example.model.OperationKind
import com.example.model.PageSizePreset
import com.example.model.ProcessState
import com.example.ui.components.AppTextField
import com.example.ui.components.ChoiceChips
import com.example.ui.components.HelperText
import com.example.ui.components.LabeledSlider
import com.example.ui.components.PrimaryButton
import com.example.ui.components.ProcessStatus
import com.example.ui.components.SectionCard
import com.example.ui.components.SwitchRow
import com.example.ui.components.ToolScreenFrame
import com.example.ui.components.rememberSingleFilePicker
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val textPageSizes = listOf(PageSizePreset.A4, PageSizePreset.LETTER, PageSizePreset.A5, PageSizePreset.LEGAL)

/** Type, paste or open text and save it as a PDF. Also turns a picture on the clipboard into a PDF. */
@Composable
fun TextPdfScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session = ToolSessionStore.textPdf
    val text = session.text
    val fontIndex = session.fontIndex
    val sizePt = session.sizePt
    val sizeIndex = session.sizeIndex
    val landscape = session.landscape
    val margin = session.margin
    val clipImage = session.clipImageUri
    var state by remember { mutableStateOf<ProcessState>(ProcessState.Idle) }
    var lastAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val openText = rememberSingleFilePicker(arrayOf("text/*", "application/json", "application/xml")) { uri ->
        scope.launch {
            try {
                val content = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                }
                session.text = content
                session.notice = null
            } catch (e: Exception) {
                session.notice = "That file could not be read as text."
            }
        }
    }

    fun paste() {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = manager.primaryClip
        if (clip == null || clip.itemCount == 0) {
            session.notice = "The clipboard is empty."
            session.clipImageUri = null
            return
        }
        val item = clip.getItemAt(0)
        val itemUri = item.uri
        val type = if (itemUri != null) context.contentResolver.getType(itemUri) else null
        if (itemUri != null && type != null && type.startsWith("image/")) {
            session.clipImageUri = itemUri
            session.notice = "A picture is on the clipboard. You can turn it into a PDF below."
        } else {
            session.clipImageUri = null
            val pasted = item.coerceToText(context).toString()
            if (pasted.isBlank()) {
                session.notice = "There is no text on the clipboard."
            } else {
                session.text = if (session.text.isBlank()) pasted else session.text + "\n" + pasted
                session.notice = null
            }
        }
    }

    fun create() {
        lastAction = { create() }
        scope.launch {
            state = ProcessState.Processing.indeterminate("Creating PDF", OperationKind.CONVERT)
            try {
                val family = when (fontIndex) {
                    0 -> "sans-serif"
                    1 -> "serif"
                    else -> "monospace"
                }
                val file = PdfCreators.textToPdf(
                    context,
                    text,
                    TextPdfOptions(
                        pageSize = textPageSizes[sizeIndex],
                        landscape = landscape,
                        fontFamily = family,
                        fontSizePt = sizePt,
                        marginPt = margin
                    ),
                    "Text"
                ) { p, stage ->
                    state = ProcessState.Processing.determinate(p, stage, OperationKind.CONVERT)
                }
                val pages = withContext(Dispatchers.IO) { PageOps.pageCountOf(file) }.takeIf { it > 0 }
                state = ProcessState.Success(file, "Text.pdf", text.length.toString() + " characters", kind = OperationKind.CONVERT, pageCount = pages)
            } catch (e: Exception) {
                state = ProcessState.Error(e.localizedMessage ?: "Could not create the PDF.", OperationKind.CONVERT)
            }
        }
    }

    fun createFromClipboardImage(uri: Uri) {
        lastAction = { createFromClipboardImage(uri) }
        scope.launch {
            state = ProcessState.Processing.indeterminate("Creating PDF from the picture", OperationKind.IMAGE_TO_PDF)
            try {
                val file = PdfCreators.imagesToPdf(
                    context,
                    listOf(ImageInput(uri)),
                    ImagePdfOptions(PageSizePreset.A4, 18f, 88, 2000),
                    "Clipboard"
                ) { p, stage ->
                    state = ProcessState.Processing.determinate(p, stage, OperationKind.IMAGE_TO_PDF)
                }
                state = ProcessState.Success(file, "Clipboard.pdf", "Created from a picture on the clipboard", kind = OperationKind.IMAGE_TO_PDF, pageCount = 1)
            } catch (e: Exception) {
                state = ProcessState.Error(e.localizedMessage ?: "Could not read the picture.", OperationKind.IMAGE_TO_PDF)
            }
        }
    }

    val busy = state is ProcessState.Processing
    val done = state is ProcessState.Success

    ToolScreenFrame(
        title = "Text to PDF",
        subtitle = "Type, paste or open a text file",
        onBack = onBack,
        bottomBar = {
            if (!busy && !done) {
                PrimaryButton(
                    text = "Create PDF",
                    icon = Icons.Rounded.PictureAsPdf,
                    enabled = text.isNotBlank(),
                    onClick = { create() }
                )
            }
        }
    ) {
        item {
            SectionCard(title = "Your text") {
                AppTextField(
                    value = text,
                    onValueChange = { session.text = it },
                    label = "Text",
                    singleLine = false,
                    minLines = 8,
                    placeholder = "Type or paste here"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    PrimaryButton(
                        text = "Paste",
                        icon = Icons.Rounded.ContentPaste,
                        isPrimary = false,
                        modifier = Modifier.weight(1f),
                        onClick = { paste() }
                    )
                    PrimaryButton(
                        text = "Open file",
                        icon = Icons.Rounded.FolderOpen,
                        isPrimary = false,
                        modifier = Modifier.weight(1f),
                        onClick = { openText() }
                    )
                }
                val note = session.notice
                if (note != null) HelperText(note)
                val image = clipImage
                if (image != null) {
                    PrimaryButton(
                        text = "Create PDF from the clipboard picture",
                        icon = Icons.Rounded.PictureAsPdf,
                        enabled = !busy,
                        onClick = { createFromClipboardImage(image) }
                    )
                }
            }
        }
        item {
            SectionCard(title = "Page") {
                ChoiceChips(
                    options = listOf("Sans serif", "Serif", "Monospace"),
                    selectedIndex = fontIndex,
                    onSelect = { session.fontIndex = it }
                )
                LabeledSlider(
                    label = "Text size",
                    value = sizePt,
                    onValueChange = { session.sizePt = it.roundToInt().toFloat() },
                    valueRange = 8f..28f,
                    valueText = sizePt.roundToInt().toString() + " pt"
                )
                ChoiceChips(
                    options = textPageSizes.map { it.label },
                    selectedIndex = sizeIndex,
                    onSelect = { session.sizeIndex = it }
                )
                SwitchRow(label = "Landscape", checked = landscape, onChange = { session.landscape = it })
                LabeledSlider(
                    label = "Margins",
                    value = margin,
                    onValueChange = { session.margin = it.roundToInt().toFloat() },
                    valueRange = 18f..96f,
                    valueText = margin.roundToInt().toString() + " pt"
                )
            }
        }
        item {
            ProcessStatus(
                state = state,
                onReset = { state = ProcessState.Idle },
                onRetry = lastAction
            )
        }
    }
}

/** Interactive custom document builder with editable text, expandable tables, and graphs. */
@Composable
fun BlankPdfScreen(onBack: () -> Unit) {
    BlankDocumentScreen(onBack = onBack)
}
