package com.example.engine

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.model.BlankTemplate
import com.example.model.CompressionLevel
import com.example.model.DocBlock
import com.example.model.FileKind
import com.example.model.GraphBlock
import com.example.model.GraphEntry
import com.example.model.GraphType
import com.example.model.HeadingBlock
import com.example.model.PageItem
import com.example.model.PageNumberFormat
import com.example.model.PageNumberPosition
import com.example.model.PageSizePreset
import com.example.model.PdfMetadata
import com.example.model.ScanFilter
import com.example.model.SelectedFile
import com.example.model.SourceItem
import com.example.model.TableBlock
import com.example.model.TextBlock
import com.example.model.nextBlockId
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Lightweight, bitmap-free session persistence for all tool screens.
 *
 * Keeps selected files, form inputs, options, and page selections alive across
 * navigation transitions and process recreation. Stored in `pdfkit_tool_sessions.xml`,
 * which is intentionally excluded from Android cloud backup allowlists.
 */
object ToolSessionStore {

    private const val PREFS_NAME = "pdfkit_tool_sessions"
    private const val KEY_PAYLOAD = "state_v1"
    private const val SCHEMA_VERSION = 1

    private var initialized = false

    val pageTools = PageToolsSession()
    val pageOrganizer = PageOrganizerSession()
    val organize = OrganizeSession()
    val merge = MergeSession()
    val split = SplitSession()
    val compress = CompressSession()
    val metadata = MetadataSession()
    val pageNumbers = PageNumbersSession()
    val imagesToPdf = ImagesToPdfSession()
    val pdfToImages = PdfToImagesSession()
    val createFromFiles = CreateFromFilesSession()
    val blankDocument = BlankDocumentSession()
    val textPdf = TextPdfSession()
    val scan = ScanSession()
    val batch = BatchSession()
    val multiSearch = MultiSearchSession()

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_PAYLOAD, null)
            if (!raw.isNullOrBlank()) {
                try {
                    fromJson(raw)
                } catch (_: Exception) {
                    // Corrupt snapshot — keep clean defaults
                }
            }
            initialized = true
        }
    }

    fun saveNow(context: Context) {
        try {
            val serialized = toJson()
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PAYLOAD, serialized)
                .apply()
        } catch (_: Exception) {
            // Never crash on background save
        }
    }

    fun clear(context: Context? = null) {
        pageTools.reset()
        pageOrganizer.reset()
        organize.reset()
        merge.reset()
        split.reset()
        compress.reset()
        metadata.reset()
        pageNumbers.reset()
        imagesToPdf.reset()
        pdfToImages.reset()
        createFromFiles.reset()
        blankDocument.reset()
        textPdf.reset()
        scan.reset()
        batch.reset()
        multiSearch.reset()
        context?.applicationContext
            ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.remove(KEY_PAYLOAD)
            ?.apply()
    }

    fun toJson(): String {
        val root = JSONObject()
        root.put("version", SCHEMA_VERSION)
        root.put("pageTools", pageTools.toJson())
        root.put("pageOrganizer", pageOrganizer.toJson())
        root.put("organize", organize.toJson())
        root.put("merge", merge.toJson())
        root.put("split", split.toJson())
        root.put("compress", compress.toJson())
        root.put("metadata", metadata.toJson())
        root.put("pageNumbers", pageNumbers.toJson())
        root.put("imagesToPdf", imagesToPdf.toJson())
        root.put("pdfToImages", pdfToImages.toJson())
        root.put("createFromFiles", createFromFiles.toJson())
        root.put("blankDocument", blankDocument.toJson())
        root.put("textPdf", textPdf.toJson())
        root.put("scan", scan.toJson())
        root.put("batch", batch.toJson())
        root.put("multiSearch", multiSearch.toJson())
        return root.toString()
    }

    fun fromJson(
        json: String,
        fileExists: (String) -> Boolean = { path -> File(path).exists() }
    ) {
        val root = JSONObject(json)
        root.optJSONObject("pageTools")?.let { pageTools.fromJson(it, fileExists) }
        root.optJSONObject("pageOrganizer")?.let { pageOrganizer.fromJson(it, fileExists) }
        root.optJSONObject("organize")?.let { organize.fromJson(it) }
        root.optJSONObject("merge")?.let { merge.fromJson(it) }
        root.optJSONObject("split")?.let { split.fromJson(it) }
        root.optJSONObject("compress")?.let { compress.fromJson(it) }
        root.optJSONObject("metadata")?.let { metadata.fromJson(it) }
        root.optJSONObject("pageNumbers")?.let { pageNumbers.fromJson(it) }
        root.optJSONObject("imagesToPdf")?.let { imagesToPdf.fromJson(it) }
        root.optJSONObject("pdfToImages")?.let { pdfToImages.fromJson(it, fileExists) }
        root.optJSONObject("createFromFiles")?.let { createFromFiles.fromJson(it) }
        root.optJSONObject("blankDocument")?.let { blankDocument.fromJson(it) }
        root.optJSONObject("textPdf")?.let { textPdf.fromJson(it) }
        root.optJSONObject("scan")?.let { scan.fromJson(it, fileExists) }
        root.optJSONObject("batch")?.let { batch.fromJson(it) }
        root.optJSONObject("multiSearch")?.let { multiSearch.fromJson(it) }
    }

    // ------------------------------------------------------------------ Helpers

    private fun safeFloat(obj: JSONObject, key: String, fallback: Float): Float {
        if (!obj.has(key) || obj.isNull(key)) return fallback
        val v = obj.optDouble(key, fallback.toDouble()).toFloat()
        return if (v.isFinite()) v else fallback
    }

    private fun safeUri(raw: String?): Uri? {
        if (raw.isNullOrBlank()) return null
        return try {
            Uri.parse(raw)
        } catch (_: Exception) {
            null
        }
    }

    private fun existingPath(raw: String?, fileExists: (String) -> Boolean): String? {
        if (raw.isNullOrBlank()) return null
        return if (fileExists(raw)) raw else null
    }

    private fun SelectedFile.toJson(): JSONObject = JSONObject().apply {
        put("uri", uri.toString())
        put("name", name)
        put("sizeBytes", sizeBytes)
        put("pageCount", pageCount)
    }

    private fun parseSelectedFile(obj: JSONObject?): SelectedFile? {
        if (obj == null) return null
        val uri = safeUri(obj.optString("uri", "")) ?: return null
        return SelectedFile(
            uri = uri,
            name = obj.optString("name", ""),
            sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
            pageCount = obj.optInt("pageCount", 0).coerceAtLeast(0)
        )
    }

    private inline fun <reified E : Enum<E>> parseEnum(raw: String?, fallback: E): E {
        if (raw.isNullOrBlank()) return fallback
        return enumValues<E>().firstOrNull { it.name == raw } ?: fallback
    }

    // ------------------------------------------------------------------ Page Tools

    @Stable
    class PageScopeSession {
        var all by mutableStateOf(true)
        var text by mutableStateOf("")

        fun resolve(total: Int): List<Int> {
            return if (all) (0 until total).toList() else PageRanges.parse(text, total)
        }

        fun first(total: Int): Int {
            if (all) return 0
            val r = PageRanges.parseOrEmpty(text, total)
            return if (r.isEmpty()) 0 else r[0]
        }

        fun reset() {
            all = true
            text = ""
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("all", all)
            put("text", text)
        }

        fun fromJson(obj: JSONObject) {
            all = obj.optBoolean("all", true)
            text = obj.optString("text", "")
        }
    }

    @Stable
    class CropToolSession {
        var left by mutableFloatStateOf(0f)
        var top by mutableFloatStateOf(0f)
        var right by mutableFloatStateOf(0f)
        var bottom by mutableFloatStateOf(0f)
        val pageScope = PageScopeSession()

        fun reset() {
            left = 0f; top = 0f; right = 0f; bottom = 0f
            pageScope.reset()
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("left", left.toDouble())
            put("top", top.toDouble())
            put("right", right.toDouble())
            put("bottom", bottom.toDouble())
            put("pageScope", pageScope.toJson())
        }

        fun fromJson(obj: JSONObject) {
            left = safeFloat(obj, "left", 0f).coerceIn(0f, 40f)
            top = safeFloat(obj, "top", 0f).coerceIn(0f, 40f)
            right = safeFloat(obj, "right", 0f).coerceIn(0f, 40f)
            bottom = safeFloat(obj, "bottom", 0f).coerceIn(0f, 40f)
            obj.optJSONObject("pageScope")?.let { pageScope.fromJson(it) }
        }
    }

    @Stable
    class ResizeToolSession {
        var sizeIndex by mutableIntStateOf(0)
        var customW by mutableStateOf("210")
        var customH by mutableStateOf("297")
        val pageScope = PageScopeSession()

        fun reset() {
            sizeIndex = 0; customW = "210"; customH = "297"
            pageScope.reset()
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("sizeIndex", sizeIndex)
            put("customW", customW)
            put("customH", customH)
            put("pageScope", pageScope.toJson())
        }

        fun fromJson(obj: JSONObject) {
            sizeIndex = obj.optInt("sizeIndex", 0).coerceIn(0, PageSizePreset.values().size)
            customW = obj.optString("customW", "210")
            customH = obj.optString("customH", "297")
            obj.optJSONObject("pageScope")?.let { pageScope.fromJson(it) }
        }
    }

    @Stable
    class SplitSubToolSession {
        var mode by mutableIntStateOf(0)
        var every by mutableStateOf("5")
        var ranges by mutableStateOf("1-3, 4-6")

        fun reset() {
            mode = 0; every = "5"; ranges = "1-3, 4-6"
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("mode", mode)
            put("every", every)
            put("ranges", ranges)
        }

        fun fromJson(obj: JSONObject) {
            mode = obj.optInt("mode", 0).coerceIn(0, 2)
            every = obj.optString("every", "5")
            ranges = obj.optString("ranges", "1-3, 4-6")
        }
    }

    @Stable
    class ExtractToolSession {
        var mode by mutableIntStateOf(0)
        var text by mutableStateOf("1")

        fun reset() {
            mode = 0; text = "1"
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("mode", mode)
            put("text", text)
        }

        fun fromJson(obj: JSONObject) {
            mode = obj.optInt("mode", 0).coerceIn(0, 1)
            text = obj.optString("text", "1")
        }
    }

    @Stable
    class ReplaceToolSession {
        var otherPath by mutableStateOf<String?>(null)
        var otherName by mutableStateOf("")
        var otherPages by mutableIntStateOf(0)
        var target by mutableStateOf("1")
        var source by mutableStateOf("1")
        var problem by mutableStateOf<String?>(null)

        fun reset() {
            otherPath = null; otherName = ""; otherPages = 0
            target = "1"; source = "1"; problem = null
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("otherPath", otherPath ?: JSONObject.NULL)
            put("otherName", otherName)
            put("otherPages", otherPages)
            put("target", target)
            put("source", source)
            put("problem", problem ?: JSONObject.NULL)
        }

        fun fromJson(obj: JSONObject, fileExists: (String) -> Boolean) {
            val path = if (obj.isNull("otherPath")) null else existingPath(obj.optString("otherPath"), fileExists)
            otherPath = path
            otherName = if (path != null) obj.optString("otherName", "") else ""
            otherPages = if (path != null) obj.optInt("otherPages", 0).coerceAtLeast(0) else 0
            target = obj.optString("target", "1")
            source = obj.optString("source", "1")
            problem = if (obj.isNull("problem")) null else obj.optString("problem").takeIf { it.isNotBlank() }
        }
    }

    @Stable
    class BackgroundToolSession {
        var mode by mutableIntStateOf(0)
        var colorIndex by mutableIntStateOf(1)
        var opacity by mutableFloatStateOf(100f)
        var imagePath by mutableStateOf<String?>(null)
        val pageScope = PageScopeSession()

        fun reset() {
            mode = 0; colorIndex = 1; opacity = 100f; imagePath = null
            pageScope.reset()
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("mode", mode)
            put("colorIndex", colorIndex)
            put("opacity", opacity.toDouble())
            put("imagePath", imagePath ?: JSONObject.NULL)
            put("pageScope", pageScope.toJson())
        }

        fun fromJson(obj: JSONObject, fileExists: (String) -> Boolean) {
            mode = obj.optInt("mode", 0).coerceIn(0, 1)
            colorIndex = obj.optInt("colorIndex", 1).coerceIn(0, 11)
            opacity = safeFloat(obj, "opacity", 100f).coerceIn(10f, 100f)
            imagePath = if (obj.isNull("imagePath")) null else existingPath(obj.optString("imagePath"), fileExists)
            obj.optJSONObject("pageScope")?.let { pageScope.fromJson(it) }
        }
    }

    @Stable
    class WatermarkToolSession {
        var mode by mutableIntStateOf(0)
        var text by mutableStateOf("CONFIDENTIAL")
        var fontSize by mutableFloatStateOf(64f)
        var colorIndex by mutableIntStateOf(7)
        var opacity by mutableFloatStateOf(30f)
        var angleIndex by mutableIntStateOf(2)
        var tiled by mutableStateOf(false)
        var imageScale by mutableFloatStateOf(50f)
        var imagePath by mutableStateOf<String?>(null)
        val pageScope = PageScopeSession()

        fun reset() {
            mode = 0; text = "CONFIDENTIAL"; fontSize = 64f; colorIndex = 7
            opacity = 30f; angleIndex = 2; tiled = false; imageScale = 50f; imagePath = null
            pageScope.reset()
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("mode", mode)
            put("text", text)
            put("fontSize", fontSize.toDouble())
            put("colorIndex", colorIndex)
            put("opacity", opacity.toDouble())
            put("angleIndex", angleIndex)
            put("tiled", tiled)
            put("imageScale", imageScale.toDouble())
            put("imagePath", imagePath ?: JSONObject.NULL)
            put("pageScope", pageScope.toJson())
        }

        fun fromJson(obj: JSONObject, fileExists: (String) -> Boolean) {
            mode = obj.optInt("mode", 0).coerceIn(0, 1)
            text = obj.optString("text", "CONFIDENTIAL")
            fontSize = safeFloat(obj, "fontSize", 64f).coerceIn(16f, 140f)
            colorIndex = obj.optInt("colorIndex", 7).coerceIn(0, 11)
            opacity = safeFloat(obj, "opacity", 30f).coerceIn(5f, 100f)
            angleIndex = obj.optInt("angleIndex", 2).coerceIn(0, 4)
            tiled = obj.optBoolean("tiled", false)
            imageScale = safeFloat(obj, "imageScale", 50f).coerceIn(10f, 100f)
            imagePath = if (obj.isNull("imagePath")) null else existingPath(obj.optString("imagePath"), fileExists)
            obj.optJSONObject("pageScope")?.let { pageScope.fromJson(it) }
        }
    }

    @Stable
    class HeaderFooterToolSession {
        var headerLeft by mutableStateOf("")
        var headerCenter by mutableStateOf("")
        var headerRight by mutableStateOf("")
        var footerLeft by mutableStateOf("")
        var footerCenter by mutableStateOf("Page {page} of {total}")
        var footerRight by mutableStateOf("")
        var fontSize by mutableFloatStateOf(10f)
        var margin by mutableFloatStateOf(28f)
        var colorIndex by mutableIntStateOf(10)
        var skipFirst by mutableStateOf(false)
        var startNumber by mutableStateOf("1")
        val pageScope = PageScopeSession()

        fun reset() {
            headerLeft = ""; headerCenter = ""; headerRight = ""
            footerLeft = ""; footerCenter = "Page {page} of {total}"; footerRight = ""
            fontSize = 10f; margin = 28f; colorIndex = 10; skipFirst = false; startNumber = "1"
            pageScope.reset()
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("headerLeft", headerLeft)
            put("headerCenter", headerCenter)
            put("headerRight", headerRight)
            put("footerLeft", footerLeft)
            put("footerCenter", footerCenter)
            put("footerRight", footerRight)
            put("fontSize", fontSize.toDouble())
            put("margin", margin.toDouble())
            put("colorIndex", colorIndex)
            put("skipFirst", skipFirst)
            put("startNumber", startNumber)
            put("pageScope", pageScope.toJson())
        }

        fun fromJson(obj: JSONObject) {
            headerLeft = obj.optString("headerLeft", "")
            headerCenter = obj.optString("headerCenter", "")
            headerRight = obj.optString("headerRight", "")
            footerLeft = obj.optString("footerLeft", "")
            footerCenter = obj.optString("footerCenter", "Page {page} of {total}")
            footerRight = obj.optString("footerRight", "")
            fontSize = safeFloat(obj, "fontSize", 10f).coerceIn(7f, 18f)
            margin = safeFloat(obj, "margin", 28f).coerceIn(12f, 72f)
            colorIndex = obj.optInt("colorIndex", 10).coerceIn(0, 11)
            skipFirst = obj.optBoolean("skipFirst", false)
            startNumber = obj.optString("startNumber", "1")
            obj.optJSONObject("pageScope")?.let { pageScope.fromJson(it) }
        }
    }

    @Stable
    class TransitionsToolSession {
        var styleIndex by mutableIntStateOf(1)
        var duration by mutableFloatStateOf(1f)
        var auto by mutableStateOf(false)
        var autoSeconds by mutableFloatStateOf(5f)
        val pageScope = PageScopeSession()

        fun reset() {
            styleIndex = 1; duration = 1f; auto = false; autoSeconds = 5f
            pageScope.reset()
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("styleIndex", styleIndex)
            put("duration", duration.toDouble())
            put("auto", auto)
            put("autoSeconds", autoSeconds.toDouble())
            put("pageScope", pageScope.toJson())
        }

        fun fromJson(obj: JSONObject) {
            styleIndex = obj.optInt("styleIndex", 1).coerceIn(0, 11)
            duration = safeFloat(obj, "duration", 1f).coerceIn(0.3f, 3f)
            auto = obj.optBoolean("auto", false)
            autoSeconds = safeFloat(obj, "autoSeconds", 5f).coerceIn(1f, 60f)
            obj.optJSONObject("pageScope")?.let { pageScope.fromJson(it) }
        }
    }

    @Stable
    class PageToolsSession {
        var toolIndex by mutableIntStateOf(0)
        var picked by mutableStateOf<SelectedFile?>(null)
        var localPath by mutableStateOf<String?>(null)
        var pageCount by mutableIntStateOf(0)

        val crop = CropToolSession()
        val resize = ResizeToolSession()
        val split = SplitSubToolSession()
        val extract = ExtractToolSession()
        val replace = ReplaceToolSession()
        val background = BackgroundToolSession()
        val watermark = WatermarkToolSession()
        val headerFooter = HeaderFooterToolSession()
        val transitions = TransitionsToolSession()

        fun reset() {
            toolIndex = 0; picked = null; localPath = null; pageCount = 0
            crop.reset(); resize.reset(); split.reset(); extract.reset(); replace.reset()
            background.reset(); watermark.reset(); headerFooter.reset(); transitions.reset()
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("toolIndex", toolIndex)
            put("picked", picked?.toJson() ?: JSONObject.NULL)
            put("localPath", localPath ?: JSONObject.NULL)
            put("pageCount", pageCount)
            put("crop", crop.toJson())
            put("resize", resize.toJson())
            put("split", split.toJson())
            put("extract", extract.toJson())
            put("replace", replace.toJson())
            put("background", background.toJson())
            put("watermark", watermark.toJson())
            put("headerFooter", headerFooter.toJson())
            put("transitions", transitions.toJson())
        }

        fun fromJson(obj: JSONObject, fileExists: (String) -> Boolean) {
            toolIndex = obj.optInt("toolIndex", 0).coerceIn(0, 8)
            val lp = if (obj.isNull("localPath")) null else existingPath(obj.optString("localPath"), fileExists)
            localPath = lp
            picked = if (lp != null) parseSelectedFile(obj.optJSONObject("picked")) else null
            pageCount = if (lp != null && picked != null) obj.optInt("pageCount", 0).coerceAtLeast(0) else 0
            obj.optJSONObject("crop")?.let { crop.fromJson(it) }
            obj.optJSONObject("resize")?.let { resize.fromJson(it) }
            obj.optJSONObject("split")?.let { split.fromJson(it) }
            obj.optJSONObject("extract")?.let { extract.fromJson(it) }
            obj.optJSONObject("replace")?.let { replace.fromJson(it, fileExists) }
            obj.optJSONObject("background")?.let { background.fromJson(it, fileExists) }
            obj.optJSONObject("watermark")?.let { watermark.fromJson(it, fileExists) }
            obj.optJSONObject("headerFooter")?.let { headerFooter.fromJson(it) }
            obj.optJSONObject("transitions")?.let { transitions.fromJson(it) }
        }
    }

    // ------------------------------------------------------------------ Page Organizer

    data class OrgSourceRecord(val path: String, val name: String)
    data class OrgPageRecord(val uid: Int, val source: Int, val page: Int, val rotation: Int)

    @Stable
    class PageOrganizerSession {
        val sources = mutableStateListOf<OrgSourceRecord>()
        val pages = mutableStateListOf<OrgPageRecord>()
        val selected = mutableStateListOf<Int>()
        val history = mutableStateListOf<List<OrgPageRecord>>()
        var nextUid by mutableIntStateOf(1)
        var docName by mutableStateOf("")
        var notice by mutableStateOf<String?>(null)
        var pendingScanPath by mutableStateOf<String?>(null)

        fun reset() {
            sources.clear(); pages.clear(); selected.clear(); history.clear()
            nextUid = 1; docName = ""; notice = null; pendingScanPath = null
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("docName", docName)
            put("nextUid", nextUid)
            put("notice", notice ?: JSONObject.NULL)
            put("pendingScanPath", pendingScanPath ?: JSONObject.NULL)
            put("sources", JSONArray().apply {
                sources.forEach { s ->
                    put(JSONObject().apply {
                        put("path", s.path)
                        put("name", s.name)
                    })
                }
            })
            put("pages", JSONArray().apply {
                pages.forEach { p -> put(p.toJson()) }
            })
            put("selected", JSONArray().apply { selected.forEach { put(it) } })
            put("history", JSONArray().apply {
                history.forEach { snap ->
                    put(JSONArray().apply { snap.forEach { put(it.toJson()) } })
                }
            })
        }

        private fun OrgPageRecord.toJson(): JSONObject = JSONObject().apply {
            put("uid", uid)
            put("source", source)
            put("page", page)
            put("rotation", rotation)
        }

        private fun parsePage(obj: JSONObject): OrgPageRecord = OrgPageRecord(
            uid = obj.optInt("uid", 0),
            source = obj.optInt("source", 0),
            page = obj.optInt("page", 0).coerceAtLeast(0),
            rotation = (((obj.optInt("rotation", 0)) % 360) + 360) % 360
        )

        fun fromJson(obj: JSONObject, fileExists: (String) -> Boolean) {
            reset()
            pendingScanPath = if (obj.isNull("pendingScanPath")) null else obj.optString("pendingScanPath").takeIf { it.isNotBlank() }
            val srcArr = obj.optJSONArray("sources") ?: return
            val parsedSources = ArrayList<OrgSourceRecord>()
            for (i in 0 until srcArr.length()) {
                val s = srcArr.optJSONObject(i) ?: continue
                val path = s.optString("path", "")
                if (path.isBlank() || !fileExists(path)) {
                    // Any missing source breaks index mapping — clear cleanly
                    return
                }
                parsedSources.add(OrgSourceRecord(path, s.optString("name", "")))
            }
            if (parsedSources.isEmpty()) return
            sources.addAll(parsedSources)
            docName = obj.optString("docName", "")
            notice = if (obj.isNull("notice")) null else obj.optString("notice").takeIf { it.isNotBlank() }
            nextUid = obj.optInt("nextUid", 1).coerceAtLeast(1)

            val pageArr = obj.optJSONArray("pages")
            if (pageArr != null) {
                for (i in 0 until pageArr.length()) {
                    val pObj = pageArr.optJSONObject(i) ?: continue
                    val p = parsePage(pObj)
                    if (p.source in sources.indices) {
                        pages.add(p)
                        if (p.uid >= nextUid) nextUid = p.uid + 1
                    }
                }
            }
            val selArr = obj.optJSONArray("selected")
            if (selArr != null) {
                val validUids = pages.map { it.uid }.toSet()
                for (i in 0 until selArr.length()) {
                    val uid = selArr.optInt(i, -1)
                    if (uid in validUids) selected.add(uid)
                }
            }
            val histArr = obj.optJSONArray("history")
            if (histArr != null) {
                for (i in 0 until histArr.length()) {
                    val snapArr = histArr.optJSONArray(i) ?: continue
                    val snap = ArrayList<OrgPageRecord>()
                    for (j in 0 until snapArr.length()) {
                        val pObj = snapArr.optJSONObject(j) ?: continue
                        val p = parsePage(pObj)
                        if (p.source in sources.indices) snap.add(p)
                    }
                    if (snap.isNotEmpty()) history.add(snap)
                }
            }
        }
    }

    // ------------------------------------------------------------------ Organize (Original)

    @Stable
    class OrganizeSession {
        var selectedFile by mutableStateOf<SelectedFile?>(null)
        val pageItems = mutableStateListOf<PageItem>()

        fun reset() {
            selectedFile = null
            pageItems.clear()
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("selectedFile", selectedFile?.toJson() ?: JSONObject.NULL)
            put("pageItems", JSONArray().apply {
                pageItems.forEach { item ->
                    put(JSONObject().apply {
                        put("pageIndex", item.pageIndex)
                        put("originalPageNumber", item.originalPageNumber)
                        put("rotationDegrees", item.rotationDegrees)
                        put("isSelected", item.isSelected)
                    })
                }
            })
        }

        fun fromJson(obj: JSONObject) {
            selectedFile = parseSelectedFile(obj.optJSONObject("selectedFile"))
            pageItems.clear()
            if (selectedFile != null) {
                val arr = obj.optJSONArray("pageItems")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val p = arr.optJSONObject(i) ?: continue
                        pageItems.add(
                            PageItem(
                                pageIndex = p.optInt("pageIndex", i).coerceAtLeast(0),
                                originalPageNumber = p.optInt("originalPageNumber", i + 1).coerceAtLeast(1),
                                rotationDegrees = (((p.optInt("rotationDegrees", 0)) % 360) + 360) % 360,
                                isSelected = p.optBoolean("isSelected", true)
                            )
                        )
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ Merge

    @Stable
    class MergeSession {
        val selectedFiles = mutableStateListOf<SelectedFile>()

        fun reset() {
            selectedFiles.clear()
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("selectedFiles", JSONArray().apply {
                selectedFiles.forEach { put(it.toJson()) }
            })
        }

        fun fromJson(obj: JSONObject) {
            selectedFiles.clear()
            val arr = obj.optJSONArray("selectedFiles") ?: return
            for (i in 0 until arr.length()) {
                parseSelectedFile(arr.optJSONObject(i))?.let { selectedFiles.add(it) }
            }
        }
    }

    // ------------------------------------------------------------------ Split

    @Stable
    class SplitSession {
        var selectedFile by mutableStateOf<SelectedFile?>(null)
        var pageRangeText by mutableStateOf("1")

        fun reset() {
            selectedFile = null
            pageRangeText = "1"
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("selectedFile", selectedFile?.toJson() ?: JSONObject.NULL)
            put("pageRangeText", pageRangeText)
        }

        fun fromJson(obj: JSONObject) {
            selectedFile = parseSelectedFile(obj.optJSONObject("selectedFile"))
            pageRangeText = obj.optString("pageRangeText", "1")
        }
    }

    // ------------------------------------------------------------------ Compress

    @Stable
    class CompressSession {
        var selectedFile by mutableStateOf<SelectedFile?>(null)
        var selectedLevel by mutableStateOf(CompressionLevel.STANDARD)

        fun reset() {
            selectedFile = null
            selectedLevel = CompressionLevel.STANDARD
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("selectedFile", selectedFile?.toJson() ?: JSONObject.NULL)
            put("selectedLevel", selectedLevel.name)
        }

        fun fromJson(obj: JSONObject) {
            selectedFile = parseSelectedFile(obj.optJSONObject("selectedFile"))
            selectedLevel = parseEnum(obj.optString("selectedLevel"), CompressionLevel.STANDARD)
        }
    }

    // ------------------------------------------------------------------ Metadata

    @Stable
    class MetadataSession {
        var selectedFile by mutableStateOf<SelectedFile?>(null)
        var metadata by mutableStateOf(PdfMetadata())

        fun reset() {
            selectedFile = null
            metadata = PdfMetadata()
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("selectedFile", selectedFile?.toJson() ?: JSONObject.NULL)
            put("metadata", JSONObject().apply {
                put("title", metadata.title)
                put("author", metadata.author)
                put("subject", metadata.subject)
                put("keywords", metadata.keywords)
                put("creator", metadata.creator)
                put("producer", metadata.producer)
                put("pageCount", metadata.pageCount)
                put("fileSizeFormatted", metadata.fileSizeFormatted)
            })
        }

        fun fromJson(obj: JSONObject) {
            selectedFile = parseSelectedFile(obj.optJSONObject("selectedFile"))
            val m = obj.optJSONObject("metadata")
            metadata = if (m != null && selectedFile != null) {
                PdfMetadata(
                    title = m.optString("title", ""),
                    author = m.optString("author", ""),
                    subject = m.optString("subject", ""),
                    keywords = m.optString("keywords", ""),
                    creator = m.optString("creator", ""),
                    producer = m.optString("producer", ""),
                    pageCount = m.optInt("pageCount", 0).coerceAtLeast(0),
                    fileSizeFormatted = m.optString("fileSizeFormatted", "")
                )
            } else {
                PdfMetadata()
            }
        }
    }

    // ------------------------------------------------------------------ Page Numbers

    @Stable
    class PageNumbersSession {
        var selectedFile by mutableStateOf<SelectedFile?>(null)
        var selectedFormat by mutableStateOf(PageNumberFormat.PAGE_N_OF_TOTAL)
        var selectedPosition by mutableStateOf(PageNumberPosition.BOTTOM_CENTER)
        var startFromPage by mutableIntStateOf(1)

        fun reset() {
            selectedFile = null
            selectedFormat = PageNumberFormat.PAGE_N_OF_TOTAL
            selectedPosition = PageNumberPosition.BOTTOM_CENTER
            startFromPage = 1
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("selectedFile", selectedFile?.toJson() ?: JSONObject.NULL)
            put("selectedFormat", selectedFormat.name)
            put("selectedPosition", selectedPosition.name)
            put("startFromPage", startFromPage)
        }

        fun fromJson(obj: JSONObject) {
            selectedFile = parseSelectedFile(obj.optJSONObject("selectedFile"))
            selectedFormat = parseEnum(obj.optString("selectedFormat"), PageNumberFormat.PAGE_N_OF_TOTAL)
            selectedPosition = parseEnum(obj.optString("selectedPosition"), PageNumberPosition.BOTTOM_CENTER)
            startFromPage = obj.optInt("startFromPage", 1).coerceIn(1, 2)
        }
    }

    // ------------------------------------------------------------------ Images to PDF

    @Stable
    class ImagesToPdfSession {
        val imageUris = mutableStateListOf<Uri>()
        var selectedPageFit by mutableStateOf("A4")

        fun reset() {
            imageUris.clear()
            selectedPageFit = "A4"
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("imageUris", JSONArray().apply { imageUris.forEach { put(it.toString()) } })
            put("selectedPageFit", selectedPageFit)
        }

        fun fromJson(obj: JSONObject) {
            imageUris.clear()
            val arr = obj.optJSONArray("imageUris")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    safeUri(arr.optString(i))?.let { imageUris.add(it) }
                }
            }
            val fit = obj.optString("selectedPageFit", "A4")
            selectedPageFit = if (fit in listOf("A4", "Letter", "FitImage")) fit else "A4"
        }
    }

    // ------------------------------------------------------------------ PDF to Images

    @Stable
    class PdfToImagesSession {
        var selectedFile by mutableStateOf<SelectedFile?>(null)
        var selectedFormat by mutableStateOf("PNG")
        var selectedDpi by mutableStateOf("Standard")
        var pageRangeText by mutableStateOf("")
        val extractedImagePaths = mutableStateListOf<String>()

        fun reset() {
            selectedFile = null
            selectedFormat = "PNG"
            selectedDpi = "Standard"
            pageRangeText = ""
            extractedImagePaths.clear()
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("selectedFile", selectedFile?.toJson() ?: JSONObject.NULL)
            put("selectedFormat", selectedFormat)
            put("selectedDpi", selectedDpi)
            put("pageRangeText", pageRangeText)
            put("extractedImagePaths", JSONArray().apply { extractedImagePaths.forEach { put(it) } })
        }

        fun fromJson(obj: JSONObject, fileExists: (String) -> Boolean) {
            selectedFile = parseSelectedFile(obj.optJSONObject("selectedFile"))
            val fmt = obj.optString("selectedFormat", "PNG")
            selectedFormat = if (fmt == "JPG" || fmt == "PNG") fmt else "PNG"
            val dpi = obj.optString("selectedDpi", "Standard")
            selectedDpi = if (dpi == "High" || dpi == "Standard") dpi else "Standard"
            pageRangeText = obj.optString("pageRangeText", "")
            extractedImagePaths.clear()
            val arr = obj.optJSONArray("extractedImagePaths")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    existingPath(arr.optString(i), fileExists)?.let { extractedImagePaths.add(it) }
                }
            }
        }
    }

    // ------------------------------------------------------------------ Create From Files

    @Stable
    class CreateFromFilesSession {
        val items = mutableStateListOf<SourceItem>()
        var combine by mutableStateOf(true)
        var imageSize by mutableIntStateOf(0)
        var notice by mutableStateOf<String?>(null)

        fun reset() {
            items.clear(); combine = true; imageSize = 0; notice = null
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("items", JSONArray().apply {
                items.forEach { item ->
                    put(JSONObject().apply {
                        put("uri", item.uri.toString())
                        put("name", item.name)
                        put("kind", item.kind.name)
                        put("sizeBytes", item.sizeBytes)
                    })
                }
            })
            put("combine", combine)
            put("imageSize", imageSize)
            put("notice", notice ?: JSONObject.NULL)
        }

        fun fromJson(obj: JSONObject) {
            items.clear()
            val arr = obj.optJSONArray("items")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val uri = safeUri(o.optString("uri")) ?: continue
                    items.add(
                        SourceItem(
                            uri = uri,
                            name = o.optString("name", ""),
                            kind = parseEnum(o.optString("kind"), FileKind.PDF),
                            sizeBytes = o.optLong("sizeBytes", 0L).coerceAtLeast(0L)
                        )
                    )
                }
            }
            combine = obj.optBoolean("combine", true)
            imageSize = obj.optInt("imageSize", 0).coerceIn(0, 2)
            notice = if (obj.isNull("notice")) null else obj.optString("notice").takeIf { it.isNotBlank() }
        }
    }

    // ------------------------------------------------------------------ Blank Document Builder

    @Stable
    class BlankDocumentSession {
        var docTitle by mutableStateOf("")
        var sizeIndex by mutableIntStateOf(0)
        var landscape by mutableStateOf(false)
        var templateIndex by mutableIntStateOf(0)
        var marginPt by mutableFloatStateOf(44f)
        var pageSettingsExpanded by mutableStateOf(false)
        val blocks = mutableStateListOf<DocBlock>(
            TextBlock(id = nextBlockId("txt"), text = "", isExpanded = true)
        )

        fun reset() {
            docTitle = ""; sizeIndex = 0; landscape = false; templateIndex = 0
            marginPt = 44f; pageSettingsExpanded = false
            blocks.clear()
            blocks.add(TextBlock(id = nextBlockId("txt"), text = "", isExpanded = true))
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("docTitle", docTitle)
            put("sizeIndex", sizeIndex)
            put("landscape", landscape)
            put("templateIndex", templateIndex)
            put("marginPt", marginPt.toDouble())
            put("pageSettingsExpanded", pageSettingsExpanded)
            put("blocks", JSONArray().apply {
                blocks.forEach { block -> put(blockToJson(block)) }
            })
        }

        private fun blockToJson(block: DocBlock): JSONObject = JSONObject().apply {
            put("id", block.id)
            put("isExpanded", block.isExpanded)
            when (block) {
                is HeadingBlock -> {
                    put("type", "heading")
                    put("text", block.text)
                    put("level", block.level)
                }
                is TextBlock -> {
                    put("type", "text")
                    put("text", block.text)
                }
                is TableBlock -> {
                    put("type", "table")
                    put("title", block.title)
                    put("hasHeaderRow", block.hasHeaderRow)
                    put("headers", JSONArray().apply { block.headers.forEach { put(it) } })
                    put("rows", JSONArray().apply {
                        block.rows.forEach { row ->
                            put(JSONArray().apply { row.forEach { put(it) } })
                        }
                    })
                }
                is GraphBlock -> {
                    put("type", "graph")
                    put("title", block.title)
                    put("graphType", block.type.name)
                    put("entries", JSONArray().apply {
                        block.entries.forEach { entry ->
                            put(JSONObject().apply {
                                put("id", entry.id)
                                put("label", entry.label)
                                put("valueText", entry.valueText)
                            })
                        }
                    })
                }
            }
        }

        private fun parseBlock(obj: JSONObject): DocBlock? {
            val id = obj.optString("id", "").ifBlank { nextBlockId("blk") }
            val expanded = obj.optBoolean("isExpanded", true)
            return when (obj.optString("type")) {
                "heading" -> HeadingBlock(
                    id = id,
                    text = obj.optString("text", ""),
                    level = obj.optInt("level", 1).coerceIn(1, 3),
                    isExpanded = expanded
                )
                "text" -> TextBlock(
                    id = id,
                    text = obj.optString("text", ""),
                    isExpanded = expanded
                )
                "table" -> {
                    val headers = ArrayList<String>()
                    obj.optJSONArray("headers")?.let { arr ->
                        for (i in 0 until arr.length()) headers.add(arr.optString(i, ""))
                    }
                    val rows = ArrayList<List<String>>()
                    obj.optJSONArray("rows")?.let { rArr ->
                        for (r in 0 until rArr.length()) {
                            val rowJson = rArr.optJSONArray(r) ?: continue
                            val row = ArrayList<String>()
                            for (c in 0 until rowJson.length()) row.add(rowJson.optString(c, ""))
                            rows.add(row)
                        }
                    }
                    TableBlock(
                        id = id,
                        title = obj.optString("title", ""),
                        headers = if (headers.isNotEmpty()) headers else listOf("Column 1", "Column 2"),
                        rows = if (rows.isNotEmpty()) rows else listOf(listOf("", "")),
                        hasHeaderRow = obj.optBoolean("hasHeaderRow", true),
                        isExpanded = expanded
                    )
                }
                "graph" -> {
                    val entries = ArrayList<GraphEntry>()
                    obj.optJSONArray("entries")?.let { eArr ->
                        for (i in 0 until eArr.length()) {
                            val e = eArr.optJSONObject(i) ?: continue
                            entries.add(
                                GraphEntry(
                                    id = e.optString("id", "").ifBlank { nextBlockId("pt") },
                                    label = e.optString("label", ""),
                                    valueText = e.optString("valueText", "0")
                                )
                            )
                        }
                    }
                    GraphBlock(
                        id = id,
                        title = obj.optString("title", ""),
                        type = parseEnum(obj.optString("graphType"), GraphType.BAR),
                        entries = if (entries.isNotEmpty()) entries else listOf(GraphEntry(label = "Item 1", valueText = "0")),
                        isExpanded = expanded
                    )
                }
                else -> null
            }
        }

        fun fromJson(obj: JSONObject) {
            docTitle = obj.optString("docTitle", "")
            sizeIndex = obj.optInt("sizeIndex", 0).coerceIn(0, PageSizePreset.values().lastIndex)
            landscape = obj.optBoolean("landscape", false)
            templateIndex = obj.optInt("templateIndex", 0).coerceIn(0, BlankTemplate.values().lastIndex)
            marginPt = safeFloat(obj, "marginPt", 44f).coerceIn(24f, 84f)
            pageSettingsExpanded = obj.optBoolean("pageSettingsExpanded", false)
            val arr = obj.optJSONArray("blocks")
            if (arr != null) {
                val loaded = ArrayList<DocBlock>()
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { parseBlock(it) }?.let { loaded.add(it) }
                }
                if (loaded.isNotEmpty()) {
                    blocks.clear()
                    blocks.addAll(loaded)
                }
            }
        }
    }

    // ------------------------------------------------------------------ Text to PDF

    @Stable
    class TextPdfSession {
        var text by mutableStateOf("")
        var fontIndex by mutableIntStateOf(0)
        var sizePt by mutableFloatStateOf(12f)
        var sizeIndex by mutableIntStateOf(0)
        var landscape by mutableStateOf(false)
        var margin by mutableFloatStateOf(54f)
        var clipImageUri by mutableStateOf<Uri?>(null)
        var notice by mutableStateOf<String?>(null)

        fun reset() {
            text = ""; fontIndex = 0; sizePt = 12f; sizeIndex = 0
            landscape = false; margin = 54f; clipImageUri = null; notice = null
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("text", text)
            put("fontIndex", fontIndex)
            put("sizePt", sizePt.toDouble())
            put("sizeIndex", sizeIndex)
            put("landscape", landscape)
            put("margin", margin.toDouble())
            put("clipImageUri", clipImageUri?.toString() ?: JSONObject.NULL)
            put("notice", notice ?: JSONObject.NULL)
        }

        fun fromJson(obj: JSONObject) {
            text = obj.optString("text", "")
            fontIndex = obj.optInt("fontIndex", 0).coerceIn(0, 2)
            sizePt = safeFloat(obj, "sizePt", 12f).coerceIn(8f, 28f)
            sizeIndex = obj.optInt("sizeIndex", 0).coerceIn(0, 3)
            landscape = obj.optBoolean("landscape", false)
            margin = safeFloat(obj, "margin", 54f).coerceIn(18f, 96f)
            clipImageUri = if (obj.isNull("clipImageUri")) null else safeUri(obj.optString("clipImageUri"))
            notice = if (obj.isNull("notice")) null else obj.optString("notice").takeIf { it.isNotBlank() }
        }
    }

    // ------------------------------------------------------------------ Scan to PDF

    data class ScanPageRecord(val id: Int, val uri: Uri, val rotation: Int, val filter: ScanFilter)

    @Stable
    class ScanSession {
        val pages = mutableStateListOf<ScanPageRecord>()
        var nextId by mutableIntStateOf(1)
        var filterIndex by mutableIntStateOf(1)
        var sizeIndex by mutableIntStateOf(0)
        var qualityIndex by mutableIntStateOf(0)
        var pendingFilePath by mutableStateOf<String?>(null)

        fun reset() {
            pages.clear(); nextId = 1; filterIndex = 1; sizeIndex = 0; qualityIndex = 0
            pendingFilePath = null
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("nextId", nextId)
            put("filterIndex", filterIndex)
            put("sizeIndex", sizeIndex)
            put("qualityIndex", qualityIndex)
            put("pendingFilePath", pendingFilePath ?: JSONObject.NULL)
            put("pages", JSONArray().apply {
                pages.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("uri", p.uri.toString())
                        put("rotation", p.rotation)
                        put("filter", p.filter.name)
                    })
                }
            })
        }

        fun fromJson(obj: JSONObject, fileExists: (String) -> Boolean) {
            pages.clear()
            nextId = obj.optInt("nextId", 1).coerceAtLeast(1)
            filterIndex = obj.optInt("filterIndex", 1).coerceIn(0, ScanFilter.values().lastIndex)
            sizeIndex = obj.optInt("sizeIndex", 0).coerceIn(0, 2)
            qualityIndex = obj.optInt("qualityIndex", 0).coerceIn(0, 2)
            pendingFilePath = if (obj.isNull("pendingFilePath")) null else obj.optString("pendingFilePath").takeIf { it.isNotBlank() }
            val arr = obj.optJSONArray("pages")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val uri = safeUri(o.optString("uri")) ?: continue
                    // Drop file:// scan photos that no longer exist on disk
                    if (uri.scheme == "file") {
                        val path = uri.path
                        if (path.isNullOrBlank() || !fileExists(path)) continue
                    }
                    val id = o.optInt("id", nextId)
                    if (id >= nextId) nextId = id + 1
                    pages.add(
                        ScanPageRecord(
                            id = id,
                            uri = uri,
                            rotation = (((o.optInt("rotation", 0)) % 360) + 360) % 360,
                            filter = parseEnum(o.optString("filter"), ScanFilter.ENHANCED)
                        )
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------------ Batch

    @Stable
    class BatchSession {
        var opIndex by mutableIntStateOf(0)
        val files = mutableStateListOf<Pair<Uri, String>>()
        var levelIndex by mutableIntStateOf(1)
        var wmText by mutableStateOf("CONFIDENTIAL")
        var wmOpacity by mutableFloatStateOf(30f)
        var hfIndex by mutableIntStateOf(0)
        var hfCustom by mutableStateOf("{name}  -  page {page}")
        var rotateIndex by mutableIntStateOf(0)
        var pngImages by mutableIntStateOf(0)

        fun reset() {
            opIndex = 0; files.clear(); levelIndex = 1
            wmText = "CONFIDENTIAL"; wmOpacity = 30f
            hfIndex = 0; hfCustom = "{name}  -  page {page}"
            rotateIndex = 0; pngImages = 0
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("opIndex", opIndex)
            put("levelIndex", levelIndex)
            put("wmText", wmText)
            put("wmOpacity", wmOpacity.toDouble())
            put("hfIndex", hfIndex)
            put("hfCustom", hfCustom)
            put("rotateIndex", rotateIndex)
            put("pngImages", pngImages)
            put("files", JSONArray().apply {
                files.forEach { (uri, name) ->
                    put(JSONObject().apply {
                        put("uri", uri.toString())
                        put("name", name)
                    })
                }
            })
        }

        fun fromJson(obj: JSONObject) {
            opIndex = obj.optInt("opIndex", 0).coerceAtLeast(0)
            levelIndex = obj.optInt("levelIndex", 1).coerceIn(0, CompressionLevel.values().lastIndex)
            wmText = obj.optString("wmText", "CONFIDENTIAL")
            wmOpacity = safeFloat(obj, "wmOpacity", 30f).coerceIn(5f, 100f)
            hfIndex = obj.optInt("hfIndex", 0).coerceIn(0, 3)
            hfCustom = obj.optString("hfCustom", "{name}  -  page {page}")
            rotateIndex = obj.optInt("rotateIndex", 0).coerceIn(0, 2)
            pngImages = obj.optInt("pngImages", 0).coerceIn(0, 1)
            files.clear()
            val arr = obj.optJSONArray("files")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val uri = safeUri(o.optString("uri")) ?: continue
                    files.add(Pair(uri, o.optString("name", "")))
                }
            }
        }
    }

    // ------------------------------------------------------------------ Multi-Search

    data class MultiSearchHitRecord(val page: Int, val snippet: String)

    @Stable
    class MultiSearchFileSession(val uri: Uri, startName: String) {
        var name by mutableStateOf(startName)
        var status by mutableStateOf("Waiting")
        val hits = mutableStateListOf<MultiSearchHitRecord>()
    }

    @Stable
    class MultiSearchSession {
        val files = mutableStateListOf<MultiSearchFileSession>()
        var query by mutableStateOf("")
        var searched by mutableStateOf("")

        fun reset() {
            files.clear(); query = ""; searched = ""
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("query", query)
            put("searched", searched)
            put("files", JSONArray().apply {
                files.forEach { f ->
                    put(JSONObject().apply {
                        put("uri", f.uri.toString())
                        put("name", f.name)
                        put("status", f.status)
                        put("hits", JSONArray().apply {
                            f.hits.forEach { h ->
                                put(JSONObject().apply {
                                    put("page", h.page)
                                    put("snippet", h.snippet)
                                })
                            }
                        })
                    })
                }
            })
        }

        fun fromJson(obj: JSONObject) {
            query = obj.optString("query", "")
            searched = obj.optString("searched", "")
            files.clear()
            val arr = obj.optJSONArray("files")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val uri = safeUri(o.optString("uri")) ?: continue
                    val entry = MultiSearchFileSession(uri, o.optString("name", ""))
                    entry.status = o.optString("status", "Waiting")
                    val hitsArr = o.optJSONArray("hits")
                    if (hitsArr != null) {
                        for (j in 0 until hitsArr.length()) {
                            val h = hitsArr.optJSONObject(j) ?: continue
                            entry.hits.add(
                                MultiSearchHitRecord(
                                    page = h.optInt("page", 0).coerceAtLeast(0),
                                    snippet = h.optString("snippet", "")
                                )
                            )
                        }
                    }
                    files.add(entry)
                }
            }
        }
    }
}
