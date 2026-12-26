package com.jubersaleem.proglass.core

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.jubersaleem.proglass.model.GlassLine
import com.jubersaleem.proglass.model.Inquiry
import com.jubersaleem.proglass.model.ProformaInvoice
import com.jubersaleem.proglass.optimize.OptResult
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// ═══════════════════════════════════════════════════════════════════════════
//  File engine — 100% free / framework-only:
//   • Excel (.xlsx) written as minimal OOXML (ZIP + XML) and read back with
//     the platform XmlPullParser. No Apache POI, no licence cost.
//   • CSV read/write with a small standards-compliant parser.
//   • PDF drawn with android.graphics.pdf.PdfDocument (platform API).
//  No third-party document SDK is used anywhere in this app.
// ═══════════════════════════════════════════════════════════════════════════

object CsvIo {
    fun write(rows: List<List<Any?>>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF') // BOM so Excel opens UTF-8 correctly
        for (row in rows) {
            row.joinTo(sb, ",") { cell ->
                val t = cell?.toString().orEmpty()
                if (t.contains(',') || t.contains('"') || t.contains('\n')) "\"" + t.replace("\"", "\"\"") + "\"" else t
            }
            sb.append("\r\n")
        }
        return sb.toString()
    }

    fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        val s = text.removePrefix("\uFEFF")
        while (i < s.length) {
            val ch = s[i]
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < s.length && s[i + 1] == '"') { cell.append('"'); i++ } else quoted = false
                } else cell.append(ch)
            } else when (ch) {
                '"' -> if (cell.isEmpty()) quoted = true else cell.append(ch)
                ',' -> { row.add(cell.toString()); cell.clear() }
                '\r' -> { /* handled by \n */ }
                '\n' -> {
                    row.add(cell.toString()); cell.clear()
                    if (row.any { it.isNotBlank() }) rows.add(row)
                    row = mutableListOf()
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row.add(cell.toString())
            if (row.any { it.isNotBlank() }) rows.add(row)
        }
        return rows
    }
}

object XlsxIo {
    data class Sheet(val name: String, val rows: List<List<Any?>>)

    private fun esc(s: String): String = s
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun colLetter(index: Int): String {
        var i = index + 1
        val sb = StringBuilder()
        while (i > 0) {
            val m = (i - 1) % 26
            sb.insert(0, ('A' + m).code.toChar())
            i = (i - 1) / 26
        }
        return sb.toString()
    }

    private fun sheetXml(sheet: Sheet): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        sb.append("<sheetViews><sheetView workbookViewId=\"0\"/></sheetViews><sheetFormatPr defaultRowHeight=\"15\"/>")
        sb.append("<cols><col min=\"1\" max=\"1\" width=\"14\" customWidth=\"1\"/></cols><sheetData>")
        sheet.rows.forEachIndexed { rIdx, row ->
            sb.append("<row r=\"").append(rIdx + 1).append("\">")
            row.forEachIndexed { cIdx, cell ->
                val ref = colLetter(cIdx) + (rIdx + 1)
                when (cell) {
                    null -> {}
                    is Number -> sb.append("<c r=\"").append(ref).append("\"><v>").append(cell.toString()).append("</v></c>")
                    else -> {
                        val style = if (rIdx == 0) " s=\"1\"" else ""
                        sb.append("<c r=\"").append(ref).append("\"").append(style)
                            .append(" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                            .append(esc(cell.toString())).append("</t></is></c>")
                    }
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    fun write(sheets: List<Sheet>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            val sheetNames = sheets.mapIndexed { i, s ->
                s.name.replace(Regex("[\\[\\]:*?/\\\\]"), " ").take(31).ifBlank { "Sheet${i + 1}" }
            }
            val contentTypes = StringBuilder()
                .append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
                .append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
                .append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
                .append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
                .append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
            sheetNames.forEachIndexed { i, _ ->
                contentTypes.append("<Override PartName=\"/xl/worksheets/sheet${i + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
            }
            contentTypes.append("</Types>")
            entry("[Content_Types].xml", contentTypes.toString())
            entry(
                "_rels/.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                    "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                    "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
                    "</Relationships>"
            )
            val workbook = StringBuilder()
                .append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>")
            sheetNames.forEachIndexed { i, name ->
                workbook.append("<sheet name=\"").append(esc(name)).append("\" sheetId=\"")
                    .append(i + 1).append("\" r:id=\"rId").append(i + 1).append("\"/>")
            }
            workbook.append("</sheets></workbook>")
            entry("xl/workbook.xml", workbook.toString())
            val rels = StringBuilder()
                .append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
            sheetNames.forEachIndexed { i, _ ->
                rels.append("<Relationship Id=\"rId").append(i + 1)
                    .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet")
                    .append(i + 1).append(".xml\"/>")
            }
            rels.append("<Relationship Id=\"rIdStyles\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>")
            rels.append("</Relationships>")
            entry("xl/_rels/workbook.xml.rels", rels.toString())
            entry(
                "xl/styles.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                    "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
                    "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
                    "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>" +
                    "<fills count=\"1\"><fill><patternFill patternType=\"none\"/></fill></fills>" +
                    "<borders count=\"1\"><border/></borders>" +
                    "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
                    "<cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
                    "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/></cellXfs>" +
                    "</styleSheet>"
            )
            sheets.forEachIndexed { i, sheet -> entry("xl/worksheets/sheet${i + 1}.xml", sheetXml(sheet)) }
        }
        return out.toByteArray()
    }

    /** Reads the first worksheet of an .xlsx file into string rows. */
    fun readFirstSheet(bytes: ByteArray): List<List<String>> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                if (!e.isDirectory) entries[e.name] = zip.readBytes()
                e = zip.nextEntry
            }
        }
        val shared = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetPath = firstSheetPath(entries) ?: "xl/worksheets/sheet1.xml"
        val sheetBytes = entries[sheetPath] ?: entries["xl/worksheets/sheet1.xml"] ?: return emptyList()
        return parseSheet(sheetBytes, shared)
    }

    private fun newParser(bytes: ByteArray): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), null)
        return parser
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val out = mutableListOf<String>()
        val parser = newParser(bytes)
        var event = parser.eventType
        val current = StringBuilder()
        var inSi = false
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (parser.name == "si") { inSi = true; current.clear() }
                XmlPullParser.TEXT -> if (inSi) current.append(parser.text)
                XmlPullParser.END_TAG -> if (parser.name == "si") { inSi = false; out += current.toString() }
            }
            event = parser.next()
        }
        return out
    }

    private fun firstSheetPath(entries: Map<String, ByteArray>): String? {
        // Resolve workbook.xml.rels: first sheet r:id -> target path.
        val relsBytes = entries["xl/_rels/workbook.xml.rels"] ?: return null
        val byId = mutableMapOf<String, String>()
        val rp = newParser(relsBytes)
        var ev = rp.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && rp.name == "Relationship") {
                val id = rp.getAttributeValue(null, "Id")
                val target = rp.getAttributeValue(null, "Target")
                if (id != null && target != null) byId[id] = target
            }
            ev = rp.next()
        }
        val wbBytes = entries["xl/workbook.xml"] ?: return null
        val wp = newParser(wbBytes)
        var ev2 = wp.eventType
        while (ev2 != XmlPullParser.END_DOCUMENT) {
            if (ev2 == XmlPullParser.START_TAG && wp.name == "sheet") {
                val rid = wp.getAttributeValue("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id")
                    ?: wp.getAttributeValue(null, "r:id")
                val target = rid?.let { byId[it] }
                if (target != null) return if (target.startsWith("/")) target.trimStart('/') else "xl/$target"
            }
            ev2 = wp.next()
        }
        return null
    }

    private fun colIndex(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch.isLetter()) col = col * 26 + (ch.uppercaseChar() - 'A' + 1) else break
        }
        return col - 1
    }

    private fun parseSheet(bytes: ByteArray, shared: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = newParser(bytes)
        var event = parser.eventType
        var currentRow: MutableMap<Int, String>? = null
        var cellIndex = -1
        var cellType: String? = null
        val cellText = StringBuilder()
        var inInline = false
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> currentRow = mutableMapOf()
                    "c" -> {
                        val ref = parser.getAttributeValue(null, "r").orEmpty()
                        cellIndex = if (ref.isNotBlank()) colIndex(ref) else (currentRow?.size ?: 0)
                        cellType = parser.getAttributeValue(null, "t")
                        cellText.clear()
                    }
                    "is" -> inInline = true
                }
                XmlPullParser.TEXT -> if (currentRow != null && (cellIndex >= 0)) {
                    if (inInline) cellText.append(parser.text) else cellText.append(parser.text)
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "is" -> inInline = false
                    "c" -> {
                        val row = currentRow
                        if (row != null && cellIndex >= 0) {
                            val raw = cellText.toString().trim()
                            val value = if (cellType == "s") shared.getOrNull(raw.toIntOrNull() ?: -1).orEmpty() else raw
                            if (value.isNotEmpty()) row[cellIndex] = value
                        }
                        cellIndex = -1; cellType = null
                    }
                    "row" -> {
                        val row = currentRow
                        if (row != null) {
                            val maxC = row.keys.maxOrNull() ?: -1
                            val cells = (0..maxC).map { row[it].orEmpty() }
                            if (cells.any { it.isNotBlank() }) rows.add(cells)
                        }
                        currentRow = null
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }
}

/** Import result for glass line rows (shared by Inquiry & Proforma import). */
data class LineImportResult(val lines: List<GlassLine>, val imported: Int, val skipped: Int)

object LineImport {
    /**
     * Parses imported rows. Only GlassRef, W1, H1, W2, H2, Qty are read —
     * SQM / Total SQM columns in the file are ignored and always
     * re-derived by [SqmCalc], exactly like manually entered rows.
     * A header row (any known alias) is detected and skipped.
     */
    fun fromRows(rows: List<List<String>>, groupIndex: Int = 0): LineImportResult {
        if (rows.isEmpty()) return LineImportResult(emptyList(), 0, 0)
        fun norm(s: String) = s.lowercase(Locale.US).replace(" ", "").replace("_", "").replace("-", "")
        val aliases = mapOf(
            "glassref" to 0, "ref" to 0, "reference" to 0, "glassreference" to 0,
            "w1" to 1, "width" to 1, "width1" to 1, "widthmm" to 1,
            "h1" to 2, "height" to 2, "height1" to 2, "heightmm" to 2,
            "w2" to 3, "width2" to 3, "w2mm" to 3,
            "h2" to 4, "height2" to 4, "h2mm" to 4,
            "qty" to 5, "quantity" to 5, "nos" to 5, "pcs" to 5, "pieces" to 5,
        )
        var colMap: Map<Int, Int> = (0..5).associateWith { it } // field -> column
        var startRow = 0
        val first = rows[0]
        val detected = mutableMapOf<Int, Int>()
        first.forEachIndexed { _, _ -> }
        first.forEachIndexed { colIdx, cell ->
            aliases[norm(cell)]?.let { detected[it] = colIdx }
        }
        if (detected.size >= 3) {
            colMap = detected
            startRow = 1
        }

        fun cell(row: List<String>, field: Int): String =
            colMap[field]?.let { row.getOrNull(it) }.orEmpty().trim()

        fun parseInt(s: String): Int {
            val cleaned = s.replace(",", "").replace(" ", "").trim()
            val d = cleaned.toDoubleOrNull() ?: return 0
            return d.toInt()
        }

        val lines = mutableListOf<GlassLine>()
        var skipped = 0
        for (r in startRow until rows.size) {
            val row = rows[r]
            if (row.all { it.isBlank() }) continue
            val glassRef = cell(row, 0)
            val w1 = parseInt(cell(row, 1)); val h1 = parseInt(cell(row, 2))
            val w2 = parseInt(cell(row, 3)); val h2 = parseInt(cell(row, 4))
            val qty = parseInt(cell(row, 5)).let { if (it <= 0) 1 else it }
            if (w1 <= 0 || h1 <= 0 || qty <= 0 ||
                w1 > 20_000 || h1 > 20_000 || w2 > 20_000 || h2 > 20_000
            ) {
                skipped++
                continue
            }
            lines += GlassLine(
                glassRef = glassRef, w1 = w1, h1 = h1, w2 = w2, h2 = h2,
                qty = qty, groupIndex = groupIndex, sort = lines.size,
            )
        }
        return LineImportResult(lines, lines.size, skipped)
    }
}

// ── Export row builders ─────────────────────────────────────────────────────

/** Inquiry export columns (exactly): GlassRef, W1, H1, W2, H2, Qty, SQM, Total SQM. */
fun inquiryExportRows(inq: Inquiry): List<List<Any?>> {
    val rows = mutableListOf<List<Any?>>(
        listOf("GlassRef", "W1", "H1", "W2", "H2", "Qty", "SQM", "Total SQM")
    )
    var totalSqm = 0.0
    inq.lines.filter { it.isValid }.forEach { l ->
        val sqm = SqmCalc.panel(l.w1, l.h1)
        val tot = SqmCalc.total(l.w1, l.h1, l.qty)
        totalSqm += tot
        rows += listOf(l.glassRef, l.w1, l.h1, l.w2, l.h2, l.qty, sqm, tot)
    }
    rows += listOf("TOTAL", "", "", "", "", inq.lines.sumOf { if (it.isValid) it.qty else 0 }, "", SqmCalc.round3(totalSqm))
    return rows
}

fun proformaLinesRows(pi: ProformaInvoice): List<List<Any?>> {
    val rows = mutableListOf<List<Any?>>(
        listOf("S.No", "Spec Group", "GlassRef", "W1", "H1", "W2", "H2", "Qty", "SQM", "Total SQM", "SQM2", "Total SQM2", "Rate", "Value")
    )
    pi.lines.filter { it.isValid }.forEachIndexed { i, l ->
        val sec = PiCalc.sectionOf(pi, l.groupIndex)
        val m = LineCalc.metrics(l, sec.perimeterFactor)
        rows += listOf(
            i + 1, sec.name, l.glassRef, l.w1, l.h1, l.w2, l.h2, l.qty,
            m.sqm1, m.totalSqm, m.sqm2, m.totalSqm2,
            PricingCalc.effectiveRate(l, sec), PricingCalc.lineValue(l, sec),
        )
    }
    return rows
}

fun proformaSummaryRows(pi: ProformaInvoice): List<List<Any?>> {
    val t = PiCalc.totals(pi)
    return listOf(
        listOf("Glass / fabrication value", t.glassValue),
        listOf("Other charges (Step 6)", t.otherCharges),
        listOf("Subtotal", t.subtotal),
        listOf("Discount (${pi.discountPercent}%)", -t.discountAmount),
        listOf("Taxable amount", t.taxable),
        listOf("Tax ${pi.currency} (${pi.taxPercent}%)", t.taxAmount),
        listOf("GRAND TOTAL (${pi.currency})", t.grandTotal),
    )
}

fun proformaChargesRows(pi: ProformaInvoice): List<List<Any?>> {
    val metrics = PiCalc.metrics(pi)
    val rows = mutableListOf<List<Any?>>(listOf("Charge", "Unit", "Qty / Metric", "Rate", "Amount"))
    val templates = com.jubersaleem.proglass.model.ChargeTemplates.ALL.associateBy { it.key }
    pi.charges.filter { it.enabled }.forEach { c ->
        val t = templates[c.key]
        rows += listOf(
            t?.name ?: c.key, t?.unit?.name ?: "",
            PiCalc.chargeQty(c, metrics), c.rate, PiCalc.chargeAmount(c, metrics),
        )
    }
    pi.customCharges.forEach { c -> rows += listOf(c.name, "CUSTOM", 1, c.amount, c.amount) }
    return rows
}

fun optimizationRows(result: OptResult, pieceLabels: Map<Int, String>): List<List<Any?>> {
    val rows = mutableListOf<List<Any?>>(
        listOf("Sheet", "Stock", "Piece", "X (mm)", "Y (mm)", "Width (mm)", "Height (mm)", "Rotated", "Sheet utilisation %")
    )
    result.sheets.forEach { sheet ->
        sheet.placed.forEach { p ->
            rows += listOf(
                sheet.index + 1, sheet.stockLabel, pieceLabels[p.pieceIndex] ?: p.label,
                p.x, p.y, p.widthMm, p.heightMm, if (p.rotated) "Yes" else "No",
                String.format(Locale.US, "%.2f", sheet.utilization * 100),
            )
        }
    }
    return rows
}

fun optimizationCutsRows(result: OptResult): List<List<Any?>> {
    val rows = mutableListOf<List<Any?>>(
        listOf("Sheet", "Seq", "Stage", "Axis", "At (mm)", "From (mm)", "To (mm)")
    )
    result.sheets.forEach { sheet ->
        sheet.cutSteps.forEach { c ->
            rows += listOf(sheet.index + 1, c.seq, c.stage, c.axis.name, c.atMm, c.fromMm, c.toMm)
        }
    }
    return rows
}

// ── File destinations: cache export + share, or SAF "save as" ──────────────

fun exportFile(context: Context, fileName: String, bytes: () -> ByteArray): File {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val safe = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
    val f = File(dir, safe)
    f.writeBytes(bytes())
    return f
}

fun shareFile(context: Context, file: File, mime: String) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, file.name)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = android.content.ClipData.newUri(context.contentResolver, "export", uri)
    }
    context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
}

fun copyToUri(context: Context, uri: Uri, file: File): Boolean = runCatching {
    context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
    true
}.getOrDefault(false)

// ── PDF export (android.graphics.pdf.PdfDocument) ───────────────────────────

class PdfBuilder(private val title: String, private val subtitleLines: List<String>) {
    private val document = PdfDocument()
    private val pageWidth = 595 // A4 portrait at 72pt
    private val pageHeight = 842
    private val margin = 36f
    private var pageNumber = 1
    private var page: PdfDocument.Page? = null
    private var canvas: android.graphics.Canvas? = null
    private var y = 0f

    private val navy = Color.rgb(11, 34, 57)
    private val teal = Color.rgb(25, 184, 166)
    private val ink = Color.rgb(24, 32, 40)
    private val grey = Color.rgb(240, 244, 248)

    private fun newPage() {
        page?.let { document.finishPage(it) }
        val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        page = document.startPage(info)
        canvas = page!!.canvas
        y = margin
        val band = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navy }
        canvas!!.drawRect(0f, 0f, pageWidth.toFloat(), 64f, band)
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = teal }
        canvas!!.drawRect(0f, 64f, pageWidth.toFloat(), 67f, accent)
        canvas!!.drawText("ProGlass", margin, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 20f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        })
        y = 92f
        pageNumber++
    }

    fun finish(): ByteArray {
        ensureHeader()
        page?.let { document.finishPage(it) }
        val out = ByteArrayOutputStream()
        document.writeTo(out)
        document.close()
        return out.toByteArray()
    }

    private var headerDrawn = false
    private fun ensureHeader() { if (!headerDrawn) headerBlock() }
    private fun headerBlock() {
        if (headerDrawn) return
        headerDrawn = true
        newPage()
        val c = canvas!!
        c.drawText(title, margin, y + 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink; textSize = 17f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        })
        y += 30f
        subtitleLines.forEach { line ->
            c.drawText(line, margin, y, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 10.5f })
            y += 15f
        }
        y += 8f
    }

    private fun ensureSpace(height: Float) {
        if (y + height > pageHeight - margin) newPage()
    }

    fun section(text: String) {
        ensureHeader()
        ensureSpace(30f)
        canvas!!.drawText(text, margin, y, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navy; textSize = 13f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        })
        y += 20f
    }

    fun paragraph(text: String) {
        ensureHeader()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 10.5f }
        val maxWidth = pageWidth - 2 * margin
        var remaining = text
        while (remaining.isNotEmpty()) {
            ensureSpace(16f)
            val count = paint.breakText(remaining, true, maxWidth, null)
            val line = remaining.substring(0, count)
            canvas!!.drawText(line, margin, y, paint)
            y += 15f
            remaining = remaining.substring(count).trimStart()
        }
        y += 4f
    }

    fun table(headers: List<String>, rows: List<List<String>>, colWidths: List<Float>, rightAlignCols: Set<Int> = emptySet()) {
        ensureHeader()
        val totalW = colWidths.sum()
        val scale = (pageWidth - 2 * margin) / totalW
        val widths = colWidths.map { it * scale }
        fun drawRow(cells: List<String>, header: Boolean) {
            ensureSpace(22f)
            val c = canvas!!
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (header) navy else grey }
            if (!header) {
                // alternating handled by caller parity via header flag reuse: rows drawn light
            }
            if (header) c.drawRect(margin, y - 13f, pageWidth - margin, y + 5f, bg)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (header) Color.WHITE else ink
                textSize = 9.5f
                if (header) typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            var x = margin
            cells.forEachIndexed { i, cell ->
                val w = widths.getOrElse(i) { 60f }
                val tx = if (i in rightAlignCols) x + w - paint.measureText(cell) - 4f else x + 4f
                c.drawText(cell.take(48), tx, y, paint)
                x += w
            }
            y += 18f
        }
        drawRow(headers, true)
        rows.forEach { drawRow(it, false) }
        y += 8f
    }

    fun totalsLine(label: String, value: String, bold: Boolean = false) {
        ensureHeader()
        ensureSpace(20f)
        val c = canvas!!
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink; textSize = 11f
            if (bold) typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        c.drawText(label, margin, y, paint)
        val vw = paint.measureText(value)
        c.drawText(value, pageWidth - margin - vw, y, paint)
        y += 18f
    }
}

fun num(v: Double): String = String.format(Locale.US, "%,.2f", v)
fun num3(v: Double): String = String.format(Locale.US, "%.3f", v)

fun inquiryPdfBytes(inq: Inquiry): ByteArray {
    val meta = listOf(
        "Inquiry No : ${inq.number}",
        "Customer   : ${inq.customerName}   Location: ${inq.customerLocation}",
        "Project    : ${inq.projectName}",
        "Received   : ${inq.receivedAt}   Status: ${inq.status}   Priority: ${inq.priority}",
    )
    val b = PdfBuilder("Inquiry ${inq.number}", meta)
    b.section("Scope of supply — glass sizes (no pricing)")
    val rows = inq.lines.filter { it.isValid }.map { l ->
        listOf(l.glassRef, l.w1.toString(), l.h1.toString(), l.w2.toString(), l.h2.toString(), l.qty.toString(),
            num3(SqmCalc.panel(l.w1, l.h1)), num3(SqmCalc.total(l.w1, l.h1, l.qty)))
    }
    b.table(listOf("GlassRef", "W1", "H1", "W2", "H2", "Qty", "SQM", "Total SQM"), rows,
        listOf(90f, 55f, 55f, 55f, 55f, 45f, 70f, 85f), setOf(1, 2, 3, 4, 5, 6, 7))
    val (s1, _, pieces) = PiCalc.inquirySqm(inq.lines)
    b.totalsLine("Total pieces", pieces.toString())
    b.totalsLine("Total SQM (pane 1, billed)", num3(s1), bold = true)
    if (inq.projectDescription.isNotBlank()) { b.section("Project description"); b.paragraph(inq.projectDescription) }
    if (inq.notes.isNotBlank()) { b.section("Notes"); b.paragraph(inq.notes) }
    return b.finish()
}

fun proformaPdfBytes(pi: ProformaInvoice): ByteArray {
    val t = PiCalc.totals(pi)
    val meta = listOf(
        "Proforma No: ${pi.number}   Date: ${pi.date}   Validity: ${pi.validityDays} days   Status: ${pi.status}",
        "Customer   : ${pi.customerName}   Location: ${pi.customerLocation}",
        "Project    : ${pi.projectName}",
        if (pi.inquiryNumber.isNotBlank()) "Linked inquiry: ${pi.inquiryNumber}" else "Currency: ${pi.currency}",
    )
    val b = PdfBuilder("Proforma Invoice ${pi.number}", meta)
    b.section("Glass items")
    val rows = pi.lines.filter { it.isValid }.map { l ->
        val sec = PiCalc.sectionOf(pi, l.groupIndex)
        val m = LineCalc.metrics(l, sec.perimeterFactor)
        listOf(
            sec.name, l.glassRef, l.w1.toString(), l.h1.toString(), l.w2.toString(), l.h2.toString(), l.qty.toString(),
            num3(m.totalSqm), num(PricingCalc.effectiveRate(l, sec)), num(PricingCalc.lineValue(l, sec)),
        )
    }
    b.table(listOf("Spec", "GlassRef", "W1", "H1", "W2", "H2", "Qty", "Total SQM", "Rate", "Value"), rows,
        listOf(62f, 80f, 45f, 45f, 45f, 45f, 42f, 72f, 72f, 92f), setOf(2, 3, 4, 5, 6, 7, 8, 9))
    // pricing basis (Step 4) summary
    b.section("Pricing basis (Step 4 estimates)")
    pi.sections.forEach { s ->
        b.paragraph("${s.name} · ${s.glassType} · ${s.thicknessLabel}: basis ${num(PricingCalc.basis(s))} · est. rate ${num(PricingCalc.estimatedRate(s))} ${pi.currency}/sqm (yield ${s.yieldFactor}, margin ${s.marginPercent}%)")
    }
    val enabled = pi.charges.filter { it.enabled }
    if (enabled.isNotEmpty() || pi.customCharges.isNotEmpty()) {
        b.section("Other charges (Step 6)")
        val crows = enabled.map { c ->
            val tpl = com.jubersaleem.proglass.model.ChargeTemplates.byKey(c.key)
            listOf(tpl.name, num3(PiCalc.chargeQty(c, t.metrics)), num(c.rate), num(PiCalc.chargeAmount(c, t.metrics)))
        } + pi.customCharges.map { listOf(it.name, "1.000", num(it.amount), num(it.amount)) }
        b.table(listOf("Charge", "Qty / Metric", "Rate", "Amount"), crows, listOf(240f, 120f, 110f, 130f), setOf(1, 2, 3))
    }
    b.section("Summary")
    b.totalsLine("Glass value", num(t.glassValue))
    b.totalsLine("Other charges", num(t.otherCharges))
    b.totalsLine("Subtotal", num(t.subtotal))
    if (pi.discountPercent > 0) b.totalsLine("Discount (${pi.discountPercent}%)", "(${num(t.discountAmount)})")
    b.totalsLine("Tax (${pi.taxPercent}%)", num(t.taxAmount))
    b.totalsLine("GRAND TOTAL (${pi.currency})", num(t.grandTotal), bold = true)
    if (pi.notes.isNotBlank()) { b.section("Notes"); b.paragraph(pi.notes) }
    if (pi.terms.isNotBlank()) { b.section("Terms"); b.paragraph(pi.terms) }
    return b.finish()
}

fun optimizationPdfBytes(result: OptResult, stocksSummary: String, settingsSummary: String): ByteArray {
    val b = PdfBuilder("Cutting optimization result", listOf(stocksSummary, settingsSummary))
    b.section("Summary")
    b.totalsLine("Sheets used", result.newSheets.size.toString())
    b.totalsLine("Remnant sheets reused", result.remnantSheets.size.toString())
    b.totalsLine("Overall utilisation", String.format(Locale.US, "%.2f%%", result.overallUtilization * 100))
    b.totalsLine("Stock area (sqm)", num3(result.totalStockSqm))
    b.totalsLine("Waste (sqm)", num3(result.wasteSqm))
    b.totalsLine("Unplaced pieces", result.unplacedCount.toString(), bold = result.unplacedCount > 0)
    result.sheets.forEach { sheet ->
        b.section("Sheet ${sheet.index + 1} — ${sheet.stockLabel}${if (sheet.isRemnant) " (remnant)" else ""} · ${String.format(Locale.US, "%.1f%%", sheet.utilization * 100)} utilised")
        val rows = sheet.placed.map { p ->
            listOf(p.label, p.widthMm.toString(), p.heightMm.toString(), if (p.rotated) "Yes" else "No", p.x.toString(), p.y.toString())
        }
        b.table(listOf("Piece", "Width", "Height", "Rotated", "X", "Y"), rows, listOf(180f, 80f, 80f, 80f, 80f, 80f), setOf(1, 2, 4, 5))
        if (sheet.cutSteps.isNotEmpty()) {
            b.paragraph("Cut sequence: " + sheet.cutSteps.joinToString(" · ") { c ->
                "#${c.seq} ${c.axis.name.lowercase()} @${c.atMm} (${c.fromMm}-${c.toMm})"
            })
        }
    }
    if (result.unplaced.isNotEmpty()) {
        b.section("Unplaced pieces — check stock sizes / quantities")
        b.table(listOf("Piece", "Size (mm)", "Remaining qty"),
            result.unplaced.map { listOf(it.piece.label, "${it.piece.widthMm}x${it.piece.heightMm}", it.remainingQty.toString()) },
            listOf(220f, 160f, 140f), setOf(2))
    }
    return b.finish()
}
