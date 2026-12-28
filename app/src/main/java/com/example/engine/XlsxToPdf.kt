package com.example.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Converts an .xlsx workbook to PDF. Every visible sheet becomes one or more landscape pages with
 * gridlines, column widths, bold/italic/underline/coloured text, cell fills, merged headers,
 * wrapped long text, and common number/date formats (including 1904 date systems and currencies).
 * Charts, images and conditional formatting are not drawn.
 */
internal object XlsxToPdf {

    private const val MAX_ROWS = 4000
    internal const val MAX_COLS = 256

    internal class Xf(val numFmtId: Int, val fontId: Int, val fillId: Int) {
        var halign: String? = null
        var valign: String? = null
        var wrapText: Boolean = false
    }

    internal class FontStyle {
        var bold: Boolean = false
        var italic: Boolean = false
        var underline: Boolean = false
        var color: Int? = null
    }

    internal class Styles {
        val numFmts = HashMap<Int, String>()
        val xfs = ArrayList<Xf>()
        val fonts = HashMap<Int, FontStyle>()
        val fills = HashMap<Int, Int>()
    }

    internal class XCell(val col: Int, val text: String, val numeric: Boolean, val style: Int)

    internal class XRow(val index: Int, val height: Float?, val cells: List<XCell>)

    internal class Sheet(val name: String) {
        val rows = ArrayList<XRow>()
        val colWidths = HashMap<Int, Float>()
        var defaultColWidth = 48f
        var defaultRowHeight = 15f
        val merges = HashMap<Long, IntArray>()
        var truncated = false
        var colsTruncated = false
    }

    internal class SheetRef(val name: String, val rid: String, val hidden: Boolean)

    internal class WorkbookInfo(val sheets: List<SheetRef>, val date1904: Boolean)

    private class Seg(val col: Int, val span: Int, val x: Float, val w: Float)

    private class Paints {
        val normal = TextPaint(Paint.ANTI_ALIAS_FLAG)
        val bold = TextPaint(Paint.ANTI_ALIAS_FLAG)
        val title = TextPaint(Paint.ANTI_ALIAS_FLAG)
        val sub = TextPaint(Paint.ANTI_ALIAS_FLAG)
        val grid = Paint()
        val fill = Paint()

        init {
            normal.textSize = 9f
            normal.color = Color.BLACK
            bold.textSize = 9f
            bold.color = Color.BLACK
            bold.typeface = Typeface.DEFAULT_BOLD
            title.textSize = 13f
            title.color = Color.BLACK
            title.typeface = Typeface.DEFAULT_BOLD
            sub.textSize = 8f
            sub.color = Color.GRAY
            grid.style = Paint.Style.STROKE
            grid.strokeWidth = 0.4f
            grid.color = Color.rgb(205, 205, 205)
            fill.style = Paint.Style.FILL
        }
    }

    private class PageWriter(val pdf: PdfDocument) {
        val pageW = 842
        val pageH = 595
        val margin = 28f
        private var page: PdfDocument.Page? = null
        private var count = 0

        fun newPage(): Canvas {
            finish()
            count++
            val fresh = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, count).create())
            page = fresh
            return fresh.canvas
        }

        fun finish() {
            val pg = page
            if (pg != null) pdf.finishPage(pg)
            page = null
        }

        val pages: Int
            get() = count
    }

    // ---------------------------------------------------------------- entry point

    fun convert(input: File, output: File): List<String> {
        val warnings = ArrayList<String>()
        OoxmlPackage(input).use { pkg ->
            if (!pkg.has("xl/workbook.xml")) {
                throw IOException("This file is not a valid .xlsx workbook.")
            }
            val shared = parseSharedStrings(pkg)
            val styles = parseStyles(pkg)
            val wb = parseWorkbookInfo(pkg)
            val rels = Ooxml.relationships(pkg, "xl/_rels/workbook.xml.rels")
            val pdf = PdfDocument()
            try {
                val writer = PageWriter(pdf)
                val paints = Paints()
                for (ref in wb.sheets) {
                    if (ref.hidden) continue
                    val target = rels[ref.rid] ?: continue
                    val path = Ooxml.resolve("xl/workbook.xml", target)
                    val sheet = parseSheet(pkg, path, ref.name, shared, styles, wb.date1904)
                    if (sheet.colsTruncated) {
                        warnings.add("Sheet \"${sheet.name}\" had columns beyond ${colName(MAX_COLS - 1)} that were omitted.")
                    }
                    if (sheet.truncated) {
                        warnings.add("Sheet \"${sheet.name}\" exceeded $MAX_ROWS rows; extra rows were omitted.")
                    }
                    if (sheet.rows.isEmpty()) continue
                    renderSheet(writer, sheet, styles, paints)
                }
                if (writer.pages == 0) {
                    val canvas = writer.newPage()
                    canvas.drawText("This workbook has no data to show.", writer.margin, writer.margin + 20f, paints.normal)
                }
                writer.finish()
                FileOutputStream(output).use { pdf.writeTo(it) }
            } finally {
                pdf.close()
            }
        }
        return warnings
    }

    // ---------------------------------------------------------------- parsing

    internal fun parseWorkbookInfo(pkg: OoxmlPackage): WorkbookInfo {
        val list = ArrayList<SheetRef>()
        var date1904 = false
        val stream = pkg.open("xl/workbook.xml") ?: return WorkbookInfo(list, false)
        stream.use { s ->
            val p = Ooxml.parser(s)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    when (p.name) {
                        "workbookPr" -> {
                            val d = Ooxml.attr(p, "date1904")
                            if (d == "1" || d.equals("true", ignoreCase = true)) date1904 = true
                        }
                        "sheet" -> {
                            val name = Ooxml.attr(p, "name") ?: "Sheet"
                            val rid = Ooxml.attr(p, "r:id")
                            val state = Ooxml.attr(p, "state")
                            if (rid != null) {
                                list.add(SheetRef(name, rid, state == "hidden" || state == "veryHidden"))
                            }
                        }
                    }
                }
                ev = p.next()
            }
        }
        return WorkbookInfo(list, date1904)
    }

    internal fun parseSharedStrings(pkg: OoxmlPackage): List<String> {
        val list = ArrayList<String>()
        val stream = pkg.open("xl/sharedStrings.xml") ?: return list
        stream.use { s ->
            val p = Ooxml.parser(s)
            var inSi = false
            var inPhonetic = false
            val sb = StringBuilder()
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    val name = p.name
                    if (name == "si") {
                        inSi = true
                        sb.setLength(0)
                    } else if (name == "rPh") {
                        inPhonetic = true
                    } else if (name == "t" && inSi && !inPhonetic) {
                        sb.append(p.nextText())
                    }
                } else if (ev == XmlPullParser.END_TAG) {
                    val name = p.name
                    if (name == "rPh") {
                        inPhonetic = false
                    } else if (name == "si") {
                        list.add(sb.toString())
                        inSi = false
                    }
                }
                ev = p.next()
            }
        }
        return list
    }

    internal fun parseStyles(pkg: OoxmlPackage): Styles {
        val st = Styles()
        val stream = pkg.open("xl/styles.xml") ?: return st
        stream.use { s ->
            val p = Ooxml.parser(s)
            var section = ""
            var fontIndex = -1
            var fillIndex = -1
            var pattern: String? = null
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    when (p.name) {
                        "numFmts" -> section = "numFmts"
                        "fonts" -> section = "fonts"
                        "fills" -> section = "fills"
                        "cellXfs" -> section = "cellXfs"
                        "cellStyleXfs", "borders", "cellStyles", "dxfs" -> section = "other"
                        "numFmt" -> {
                            if (section == "numFmts") {
                                val id = Ooxml.intAttr(p, "numFmtId")
                                val code = Ooxml.attr(p, "formatCode")
                                if (id != null && code != null) st.numFmts[id] = code
                            }
                        }
                        "font" -> {
                            if (section == "fonts") {
                                fontIndex++
                                st.fonts[fontIndex] = FontStyle()
                            }
                        }
                        "b" -> {
                            if (section == "fonts" && fontIndex >= 0) {
                                val v = Ooxml.attr(p, "val")
                                if (v == null || v == "1" || v == "true") st.fonts[fontIndex]?.bold = true
                            }
                        }
                        "i" -> {
                            if (section == "fonts" && fontIndex >= 0) {
                                val v = Ooxml.attr(p, "val")
                                if (v == null || v == "1" || v == "true") st.fonts[fontIndex]?.italic = true
                            }
                        }
                        "u" -> {
                            if (section == "fonts" && fontIndex >= 0) {
                                val v = Ooxml.attr(p, "val")
                                if (v == null || (v != "none" && v != "0" && v != "false")) {
                                    st.fonts[fontIndex]?.underline = true
                                }
                            }
                        }
                        "color" -> {
                            if (section == "fonts" && fontIndex >= 0) {
                                val rgb = Ooxml.hexColor(Ooxml.attr(p, "rgb"))
                                if (rgb != null) st.fonts[fontIndex]?.color = rgb
                            }
                        }
                        "fill" -> {
                            if (section == "fills") {
                                fillIndex++
                                pattern = null
                            }
                        }
                        "patternFill" -> {
                            if (section == "fills") pattern = Ooxml.attr(p, "patternType")
                        }
                        "fgColor" -> {
                            if (section == "fills" && fillIndex >= 0 && pattern == "solid") {
                                val rgb = Ooxml.hexColor(Ooxml.attr(p, "rgb"))
                                if (rgb != null) st.fills[fillIndex] = rgb
                            }
                        }
                        "xf" -> {
                            if (section == "cellXfs") {
                                st.xfs.add(
                                    Xf(
                                        Ooxml.intAttr(p, "numFmtId") ?: 0,
                                        Ooxml.intAttr(p, "fontId") ?: 0,
                                        Ooxml.intAttr(p, "fillId") ?: 0
                                    )
                                )
                            }
                        }
                        "alignment" -> {
                            if (section == "cellXfs" && st.xfs.isNotEmpty()) {
                                val xf = st.xfs[st.xfs.size - 1]
                                xf.halign = Ooxml.attr(p, "horizontal")
                                xf.valign = Ooxml.attr(p, "vertical")
                                val wrap = Ooxml.attr(p, "wrapText")
                                if (wrap == "1" || wrap.equals("true", ignoreCase = true)) xf.wrapText = true
                            }
                        }
                    }
                }
                ev = p.next()
            }
        }
        return st
    }

    internal fun parseSheet(
        pkg: OoxmlPackage,
        path: String,
        name: String,
        shared: List<String>,
        styles: Styles,
        date1904: Boolean = false
    ): Sheet {
        val sheet = Sheet(name)
        val stream = pkg.open(path) ?: return sheet
        stream.use { s ->
            val p = Ooxml.parser(s)
            var rowIndex = 0
            var rowHeight: Float? = null
            var cells = ArrayList<XCell>()
            var inRow = false
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    when (p.name) {
                        "sheetFormatPr" -> {
                            val dcw = Ooxml.floatAttr(p, "defaultColWidth")
                            val drh = Ooxml.floatAttr(p, "defaultRowHeight")
                            if (dcw != null && dcw > 0f) sheet.defaultColWidth = charsToPt(dcw)
                            if (drh != null && drh > 0f) sheet.defaultRowHeight = drh
                        }
                        "col" -> {
                            val min = Ooxml.intAttr(p, "min") ?: 1
                            val max = (Ooxml.intAttr(p, "max") ?: min).coerceAtMost(MAX_COLS)
                            val width = Ooxml.floatAttr(p, "width")
                            val hidden = Ooxml.attr(p, "hidden") == "1"
                            for (i in min..max) {
                                if (hidden) {
                                    sheet.colWidths[i - 1] = 0f
                                } else if (width != null) {
                                    sheet.colWidths[i - 1] = charsToPt(width)
                                }
                            }
                        }
                        "row" -> {
                            rowIndex = Ooxml.intAttr(p, "r") ?: (rowIndex + 1)
                            rowHeight = Ooxml.floatAttr(p, "ht")
                            cells = ArrayList()
                            val hidden = Ooxml.attr(p, "hidden") == "1"
                            if (sheet.rows.size >= MAX_ROWS) {
                                sheet.truncated = true
                                Ooxml.skip(p)
                            } else if (hidden) {
                                Ooxml.skip(p)
                            } else {
                                inRow = true
                            }
                        }
                        "c" -> {
                            if (inRow) {
                                val cell = parseCell(p, shared, styles, cells.size, date1904, sheet)
                                if (cell != null) cells.add(cell)
                            }
                        }
                        "mergeCell" -> parseMerge(p, sheet)
                    }
                } else if (ev == XmlPullParser.END_TAG && p.name == "row" && inRow) {
                    sheet.rows.add(XRow(rowIndex, rowHeight, cells))
                    inRow = false
                }
                ev = p.next()
            }
        }
        return sheet
    }

    private fun charsToPt(chars: Float): Float = (chars * 7f + 5f) * 0.75f

    private fun mergeKey(row: Int, col: Int): Long = row.toLong() * 100000L + col

    private fun parseMerge(p: XmlPullParser, sheet: Sheet) {
        val ref = Ooxml.attr(p, "ref") ?: return
        val parts = ref.split(':')
        if (parts.size != 2) return
        val a = splitRef(parts[0]) ?: return
        val b = splitRef(parts[1]) ?: return
        val rowSpan = b.second - a.second + 1
        val colSpan = b.first - a.first + 1
        if (rowSpan > 1 || colSpan > 1) {
            sheet.merges[mergeKey(a.second, a.first)] = intArrayOf(rowSpan, colSpan)
        }
    }

    /** "B12" -> (col 1, row 12) */
    private fun splitRef(ref: String): Pair<Int, Int>? {
        var i = 0
        var col = 0
        while (i < ref.length && ref[i].isLetter()) {
            col = col * 26 + (ref[i].uppercaseChar() - 'A' + 1)
            i++
        }
        val row = ref.substring(i).toIntOrNull() ?: return null
        if (col == 0) return null
        return Pair(col - 1, row)
    }

    private fun parseCell(
        p: XmlPullParser,
        shared: List<String>,
        styles: Styles,
        fallbackCol: Int,
        date1904: Boolean,
        sheet: Sheet
    ): XCell? {
        val ref = Ooxml.attr(p, "r")
        val type = Ooxml.attr(p, "t")
        val styleIdx = Ooxml.intAttr(p, "s") ?: 0
        val col = if (ref != null) (splitRef(ref)?.first ?: fallbackCol) else fallbackCol
        val depth = p.depth
        var v: String? = null
        var inline: String? = null
        while (true) {
            val ev = p.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            if (ev == XmlPullParser.END_TAG && p.depth == depth) break
            if (ev != XmlPullParser.START_TAG) continue
            when (p.name) {
                "v" -> v = p.nextText()
                "is" -> inline = readInlineString(p)
                "f" -> Ooxml.skip(p)
            }
        }
        if (col >= MAX_COLS) {
            sheet.colsTruncated = true
            return null
        }
        val xf = styles.xfs.getOrNull(styleIdx)
        var numeric = false
        val text: String = when (type) {
            "s" -> {
                val idx = v?.trim()?.toIntOrNull()
                if (idx != null && idx >= 0 && idx < shared.size) shared[idx] else ""
            }
            "str", "inlineStr" -> inline ?: (v ?: "")
            "b" -> if (v == "1") "TRUE" else "FALSE"
            "e", "d" -> v ?: ""
            else -> {
                numeric = true
                val raw = v
                if (raw == null || raw.isBlank()) "" else formatNumeric(raw.trim(), xf, styles, date1904)
            }
        }
        val hasFill = xf != null && styles.fills.containsKey(xf.fillId)
        if (text.isEmpty() && !hasFill) return null
        return XCell(col, text, numeric, styleIdx)
    }

    private fun readInlineString(p: XmlPullParser): String {
        val depth = p.depth
        val sb = StringBuilder()
        var inPhonetic = false
        while (true) {
            val ev = p.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            if (ev == XmlPullParser.END_TAG && p.depth == depth) break
            if (ev == XmlPullParser.START_TAG) {
                if (p.name == "rPh") {
                    inPhonetic = true
                } else if (p.name == "t" && !inPhonetic) {
                    sb.append(p.nextText())
                }
            } else if (ev == XmlPullParser.END_TAG && p.name == "rPh") {
                inPhonetic = false
            }
        }
        return sb.toString()
    }

    // ---------------------------------------------------------------- number formatting

    /**
     * Preserves the full stored numeric representation from the XML cell value without rounding to
     * 10 significant digits. Note: Excel itself stores IEEE-754 doubles (15 significant digits),
     * while exact decimal/integer strings stored in XML are preserved verbatim here.
     */
    internal fun general(raw: String): String {
        val trimmed = raw.trim()
        return try {
            val bd = BigDecimal(trimmed)
            val stripped = if (bd.signum() == 0) BigDecimal.ZERO else bd.stripTrailingZeros()
            stripped.toPlainString()
        } catch (e: NumberFormatException) {
            trimmed
        }
    }

    internal fun formatNumeric(raw: String, xf: Xf?, styles: Styles, date1904: Boolean = false): String {
        val trimmed = raw.trim()
        val id = xf?.numFmtId ?: 0
        val code = styles.numFmts[id]
        if (isDateFormat(id, code)) {
            val value = trimmed.toDoubleOrNull() ?: return trimmed
            return formatDate(value, id, code, date1904)
        }
        if (code != null && code.equals("general", ignoreCase = true)) return general(trimmed)
        if (id == 0 && code == null) return general(trimmed)
        val percent = id == 9 || id == 10 || (code != null && code.contains('%'))
        val decimals = decimalsFor(id, code)
        if (decimals < 0 && !percent) return general(trimmed)
        val thousands = id == 3 || id == 4 ||
            (code != null && (code.contains("#,#") || code.contains("#,0") || code.contains("0,0")))
        val bd = try {
            BigDecimal(trimmed)
        } catch (e: NumberFormatException) {
            return trimmed
        }
        val scaled = if (percent) bd.multiply(BigDecimal(100)) else bd
        val d = if (decimals < 0) 0 else decimals
        val rounded = scaled.setScale(d, RoundingMode.HALF_UP)
        val pattern = StringBuilder(if (thousands) "#,##0" else "0")
        if (d > 0) {
            pattern.append('.')
            for (k in 0 until d) pattern.append('0')
        }
        val fmt = DecimalFormat(pattern.toString(), DecimalFormatSymbols(Locale.US))
        fmt.isParseBigDecimal = true
        var text = fmt.format(rounded)
        if (percent) text += "%"
        val (prefix, suffix) = currencyAffixes(code)
        return prefix + text + suffix
    }

    private fun currencyAffixes(code: String?): Pair<String, String> {
        if (code == null) return Pair("", "")
        val section = code.substringBefore(';')
        val bracketMatch = Regex("\\[\\$([^\\]-]+)(?:-[^\\]]*)?\\]").find(section)
        if (bracketMatch != null) {
            val sym = bracketMatch.groupValues[1]
            if (sym.isNotEmpty()) {
                val afterNum = section.indexOf('0') >= 0 && bracketMatch.range.first > section.indexOf('0')
                return if (afterNum) Pair("", " $sym") else Pair(sym, "")
            }
        }
        val quotedMatch = Regex("\"([^\"]+)\"").find(section)
        if (quotedMatch != null) {
            val lit = quotedMatch.groupValues[1]
            if (lit.isNotBlank()) {
                val afterNum = section.indexOf('0') >= 0 && quotedMatch.range.first > section.indexOf('0')
                return if (afterNum) {
                    val spaced = if (lit.startsWith(" ")) lit else " $lit"
                    Pair("", spaced)
                } else {
                    Pair(lit, "")
                }
            }
        }
        val symbols = "$\u20AC\u00A3\u00A5\u20B9\u00A2\u20A9\u20BD\u20BA\u20AB\u0E3F\u20B4\u20AA\u20A6\u20B1"
        for (idx in section.indices) {
            val ch = section[idx]
            if (symbols.indexOf(ch) >= 0) {
                val afterNum = section.indexOf('0') >= 0 && idx > section.indexOf('0')
                return if (afterNum) Pair("", " $ch") else Pair(ch.toString(), "")
            }
        }
        return Pair("", "")
    }

    private fun decimalsFor(id: Int, code: String?): Int {
        when (id) {
            1, 3, 9, 37, 38 -> return 0
            2, 4, 10, 39, 40 -> return 2
        }
        if (code == null) return -1
        val first = code.substringBefore(';')
        val cleaned = first.replace(Regex("\"[^\"]*\""), "").replace(Regex("\\[[^\\]]*\\]"), "")
        val dot = cleaned.indexOf('.')
        if (dot < 0) {
            return if (cleaned.contains('0') || cleaned.contains('#')) 0 else -1
        }
        var n = 0
        var i = dot + 1
        while (i < cleaned.length && (cleaned[i] == '0' || cleaned[i] == '#')) {
            n++
            i++
        }
        return n
    }

    private fun isDateFormat(id: Int, code: String?): Boolean {
        if (id in 14..22 || id in 45..47) return true
        if (code == null) return false
        val cleaned = code
            .replace(Regex("\"[^\"]*\""), "")
            .replace(Regex("\\[[^\\]]*\\]"), "")
            .replace(Regex("\\\\."), "")
            .lowercase()
        if (cleaned.contains("general")) return false
        return cleaned.contains("yy") || cleaned.contains("dd") || cleaned.contains("hh") ||
            cleaned.contains("h:") || cleaned.contains("ss") ||
            (cleaned.contains("d") && cleaned.contains("m") && !cleaned.contains("0"))
    }

    internal fun formatDate(serial: Double, id: Int, code: String?, date1904: Boolean = false): String {
        val pattern = when (id) {
            14 -> "M/d/yyyy"
            15 -> "d-MMM-yy"
            16 -> "d-MMM"
            17 -> "MMM-yy"
            18 -> "h:mm a"
            19 -> "h:mm:ss a"
            20 -> "H:mm"
            21 -> "H:mm:ss"
            22 -> "M/d/yyyy H:mm"
            else -> if (code != null) excelToJavaPattern(code) else "yyyy-MM-dd"
        }
        val epochOffset = if (date1904) 24107.0 else 25569.0
        val millis = Math.round((serial - epochOffset) * 86400000.0)
        return try {
            val f = SimpleDateFormat(pattern, Locale.US)
            f.timeZone = TimeZone.getTimeZone("UTC")
            f.format(Date(millis))
        } catch (e: IllegalArgumentException) {
            general(serial.toString())
        }
    }

    private fun excelToJavaPattern(code: String): String {
        val first = code.substringBefore(';').replace(Regex("\\[[^\\]]*\\]"), "")
        val twelveHour = first.contains("am/pm", true) || first.contains("a/p", true)
        val sb = StringBuilder()
        var i = 0
        var lastWasHour = false
        while (i < first.length) {
            val ch = first[i]
            if (ch == '"') {
                val end = first.indexOf('"', i + 1)
                val literal = if (end > i) first.substring(i + 1, end) else ""
                if (literal.isNotEmpty()) {
                    sb.append('\'').append(literal.replace("'", "''")).append('\'')
                }
                i = if (end > i) end + 1 else first.length
                continue
            }
            if (ch == '\\' && i + 1 < first.length) {
                sb.append('\'').append(first[i + 1]).append('\'')
                i += 2
                continue
            }
            if (first.regionMatches(i, "AM/PM", 0, 5, true)) {
                sb.append('a')
                i += 5
                continue
            }
            if (first.regionMatches(i, "A/P", 0, 3, true)) {
                sb.append('a')
                i += 3
                continue
            }
            val lower = ch.lowercaseChar()
            var n = 1
            while (i + n < first.length && first[i + n].lowercaseChar() == lower) n++
            if (lower == 'y') {
                sb.append(if (n >= 3) "yyyy" else "yy")
                lastWasHour = false
            } else if (lower == 'm') {
                val after = first.substring(i + n).trimStart()
                val nextIsSeconds = after.startsWith(":") && after.drop(1).trimStart().firstOrNull()?.lowercaseChar() == 's'
                if (lastWasHour || nextIsSeconds) {
                    sb.append(if (n >= 2) "mm" else "m")
                } else {
                    sb.append(
                        when (n) {
                            1 -> "M"
                            2 -> "MM"
                            3 -> "MMM"
                            else -> "MMMM"
                        }
                    )
                }
                lastWasHour = false
            } else if (lower == 'd') {
                sb.append(
                    when (n) {
                        1 -> "d"
                        2 -> "dd"
                        3 -> "EEE"
                        else -> "EEEE"
                    }
                )
                lastWasHour = false
            } else if (lower == 'h') {
                if (twelveHour) {
                    sb.append(if (n >= 2) "hh" else "h")
                } else {
                    sb.append(if (n >= 2) "HH" else "H")
                }
                lastWasHour = true
            } else if (lower == 's') {
                sb.append(if (n >= 2) "ss" else "s")
                lastWasHour = false
            } else if (ch.isLetter()) {
                for (k in 0 until n) sb.append('\'').append(ch).append('\'')
            } else {
                sb.append(ch)
                n = 1
            }
            i += n
        }
        return sb.toString()
    }

    // ---------------------------------------------------------------- rendering

    private fun colName(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            n--
            sb.insert(0, 'A' + (n % 26))
            n /= 26
        }
        return sb.toString()
    }

    private fun renderSheet(w: PageWriter, sheet: Sheet, styles: Styles, paints: Paints) {
        var maxCol = 0
        for (row in sheet.rows) {
            for (c in row.cells) {
                if (c.col > maxCol) maxCol = c.col
            }
        }
        val colCount = (maxCol + 1).coerceAtMost(MAX_COLS)
        val widths = FloatArray(colCount)
        for (i in 0 until colCount) {
            widths[i] = sheet.colWidths[i] ?: sheet.defaultColWidth
        }
        val avail = w.pageW - 2f * w.margin
        val strips = ArrayList<IntArray>()
        var start = 0
        var acc = 0f
        for (i in 0 until colCount) {
            val cw = widths[i]
            if (i > start && acc + cw > avail) {
                strips.add(intArrayOf(start, i))
                start = i
                acc = 0f
            }
            acc += cw
        }
        strips.add(intArrayOf(start, colCount))
        for (strip in strips) {
            renderStrip(w, sheet, styles, paints, widths, strip[0], strip[1], strips.size > 1)
        }
    }

    private fun drawTitle(canvas: Canvas, w: PageWriter, paints: Paints, name: String, c0: Int, c1: Int, multi: Boolean): Float {
        var y = w.margin + 12f
        canvas.drawText(name, w.margin, y, paints.title)
        y += 10f
        if (multi) {
            canvas.drawText("Columns " + colName(c0) + " to " + colName(c1 - 1), w.margin, y + 2f, paints.sub)
            y += 8f
        }
        return y + 6f
    }

    private fun measureRowHeight(
        sheet: Sheet,
        styles: Styles,
        paints: Paints,
        row: XRow,
        widths: FloatArray,
        c0: Int,
        c1: Int
    ): Float {
        var h = row.height ?: sheet.defaultRowHeight
        val byCol = HashMap<Int, XCell>()
        for (c in row.cells) byCol[c.col] = c
        val segs = buildSegments(sheet, row, widths, c0, c1, 0f)
        for (idx in segs.indices) {
            val seg = segs[idx]
            val cell = byCol[seg.col] ?: continue
            if (cell.text.isEmpty()) continue
            val xf = styles.xfs.getOrNull(cell.style)
            val fStyle = if (xf != null) styles.fonts[xf.fontId] else null
            val paint = TextPaint(if (fStyle?.bold == true) paints.bold else paints.normal)
            val align = xf?.halign ?: (if (cell.numeric) "right" else "left")
            var room = seg.w
            if (align == "left" && !cell.numeric && xf?.wrapText != true) {
                var next = idx + 1
                while (next < segs.size) {
                    val nc = byCol[segs[next].col]
                    if (nc != null && nc.text.isNotEmpty()) break
                    room += segs[next].w
                    next++
                }
            }
            val innerW = (room - 6f).toInt().coerceAtLeast(10)
            val needsWrap = xf?.wrapText == true || cell.text.contains('\n') || paint.measureText(cell.text) > innerW
            if (needsWrap) {
                val layout = StaticLayout.Builder.obtain(cell.text, 0, cell.text.length, paint, innerW)
                    .setIncludePad(false)
                    .build()
                val needed = layout.height + 6f
                if (needed > h) h = needed
            }
        }
        return h.coerceAtMost(400f)
    }

    private fun buildSegments(
        sheet: Sheet,
        row: XRow,
        widths: FloatArray,
        c0: Int,
        c1: Int,
        left: Float
    ): List<Seg> {
        val segs = ArrayList<Seg>()
        var col = c0
        var x = left
        while (col < c1) {
            val merge = sheet.merges[mergeKey(row.index, col)]
            var span = if (merge != null) merge[1] else 1
            if (col + span > c1) span = c1 - col
            if (span < 1) span = 1
            var segW = 0f
            for (k in col until col + span) segW += widths[k]
            if (segW > 0f) segs.add(Seg(col, span, x, segW))
            x += segW
            col += span
        }
        return segs
    }

    private fun renderStrip(
        w: PageWriter,
        sheet: Sheet,
        styles: Styles,
        paints: Paints,
        widths: FloatArray,
        c0: Int,
        c1: Int,
        multi: Boolean
    ) {
        var canvas = w.newPage()
        var y = drawTitle(canvas, w, paints, sheet.name, c0, c1, multi)
        var prevRow = 0
        for (row in sheet.rows) {
            val gap = row.index - prevRow - 1
            if (gap > 0) y += gap.coerceAtMost(2) * sheet.defaultRowHeight
            prevRow = row.index
            val h = measureRowHeight(sheet, styles, paints, row, widths, c0, c1)
            if (y + h > w.pageH - w.margin) {
                canvas = w.newPage()
                y = drawTitle(canvas, w, paints, sheet.name, c0, c1, multi)
            }
            drawRow(canvas, sheet, styles, paints, row, widths, c0, c1, w.margin, y, h)
            y += h
        }
        if (sheet.truncated || sheet.colsTruncated) {
            if (y + 16f > w.pageH - w.margin) {
                canvas = w.newPage()
                y = w.margin + 12f
            }
            val note = buildString {
                if (sheet.truncated) append("Only the first $MAX_ROWS rows are shown. ")
                if (sheet.colsTruncated) append("Only columns A to ${colName(MAX_COLS - 1)} are shown.")
            }.trim()
            canvas.drawText(note, w.margin, y + 12f, paints.sub)
        }
    }

    private fun drawRow(
        canvas: Canvas,
        sheet: Sheet,
        styles: Styles,
        paints: Paints,
        row: XRow,
        widths: FloatArray,
        c0: Int,
        c1: Int,
        left: Float,
        y: Float,
        h: Float
    ) {
        val byCol = HashMap<Int, XCell>()
        for (c in row.cells) byCol[c.col] = c
        val segs = buildSegments(sheet, row, widths, c0, c1, left)

        for (seg in segs) {
            val cell = byCol[seg.col]
            val xf = if (cell != null) styles.xfs.getOrNull(cell.style) else null
            val fill = if (xf != null) styles.fills[xf.fillId] else null
            if (fill != null) {
                paints.fill.color = fill
                canvas.drawRect(seg.x, y, seg.x + seg.w, y + h, paints.fill)
            }
            canvas.drawRect(seg.x, y, seg.x + seg.w, y + h, paints.grid)
        }

        for (idx in segs.indices) {
            val seg = segs[idx]
            val cell = byCol[seg.col] ?: continue
            if (cell.text.isEmpty()) continue
            val xf = styles.xfs.getOrNull(cell.style)
            val fStyle = if (xf != null) styles.fonts[xf.fontId] else null
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
            paint.textSize = 9f
            paint.color = fStyle?.color ?: Color.BLACK
            val styleFlags = when {
                fStyle?.bold == true && fStyle.italic -> Typeface.BOLD_ITALIC
                fStyle?.bold == true -> Typeface.BOLD
                fStyle?.italic == true -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            if (styleFlags != Typeface.NORMAL) paint.typeface = Typeface.create(Typeface.DEFAULT, styleFlags)
            if (fStyle?.underline == true) paint.isUnderlineText = true

            val align = xf?.halign ?: (if (cell.numeric) "right" else "left")
            var room = seg.w
            if (align == "left" && !cell.numeric && xf?.wrapText != true) {
                var next = idx + 1
                while (next < segs.size) {
                    val nc = byCol[segs[next].col]
                    if (nc != null && nc.text.isNotEmpty()) break
                    room += segs[next].w
                    next++
                }
            }
            val innerW = (room - 6f).toInt().coerceAtLeast(10)
            val needsWrap = xf?.wrapText == true || cell.text.contains('\n') || paint.measureText(cell.text) > innerW
            if (needsWrap) {
                val layoutAlign = when (align) {
                    "center" -> Layout.Alignment.ALIGN_CENTER
                    "right" -> Layout.Alignment.ALIGN_OPPOSITE
                    else -> Layout.Alignment.ALIGN_NORMAL
                }
                val layout = StaticLayout.Builder.obtain(cell.text, 0, cell.text.length, paint, innerW)
                    .setAlignment(layoutAlign)
                    .setIncludePad(false)
                    .build()
                val ty = when (xf?.valign) {
                    "top" -> y + 3f
                    "bottom" -> (y + h - layout.height - 3f).coerceAtLeast(y + 1f)
                    else -> y + ((h - layout.height) / 2f).coerceAtLeast(1f)
                }
                canvas.save()
                canvas.clipRect(seg.x, y, seg.x + room, y + h)
                canvas.translate(seg.x + 3f, ty)
                layout.draw(canvas)
                canvas.restore()
            } else {
                val tw = paint.measureText(cell.text)
                val tx = when (align) {
                    "center" -> seg.x + (seg.w - tw) / 2f
                    "right" -> seg.x + seg.w - 3f - tw
                    else -> seg.x + 3f
                }
                val ty = when (xf?.valign) {
                    "top" -> y + paint.textSize + 2f
                    "bottom" -> y + h - 3f
                    else -> y + (h + paint.textSize) / 2f - 2f
                }
                canvas.drawText(cell.text, tx, ty, paint)
            }
        }
    }
}
