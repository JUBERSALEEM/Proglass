package proglass.core

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import proglass.model.GlassLine
import proglass.model.Inquiry
import proglass.model.LocalPurchaseOrder
import proglass.model.LPO_DEFAULT_TERMS
import proglass.model.ProformaInvoice
import proglass.optimize.OptResult
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.time.LocalDate
import java.time.format.DateTimeFormatter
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
            // DA-03: blank/0/negative qty stays 0 here and is then skipped
            // explicitly (counted below) — never silently fabricated as 1.
            val qty = InputSafety.qtyOnLoad(parseInt(cell(row, 5)))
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
        listOf("S.No", "Spec Group", "GlassRef", "W1", "H1", "W2", "H2", "Qty", "SQM", "Total SQM", "Price", "Total Price")
    )
    pi.lines.filter { it.isValid }.forEachIndexed { i, l ->
        val sec = PiCalc.sectionOf(pi, l.groupIndex)
        val m = LineCalc.metrics(l, sec.perimeterFactor)
        rows += listOf(
            i + 1, sec.name, l.glassRef, l.w1, l.h1, l.w2, l.h2, l.qty,
            m.sqm1, m.totalSqm, l.price, ManualPricing.lineValue(l),
        )
    }
    return rows
}

fun proformaSummaryRows(pi: ProformaInvoice): List<List<Any?>> {
    val t = PiCalc.totals(pi)
    return listOf(
        listOf("Glass Materials Total", t.glassValue),
        listOf("Other Processing/Delivery Total", t.otherCharges),
        listOf("Estimated Net Subtotal", t.taxable),
        listOf("Discount", -t.discountAmount),
        listOf("Standard VAT (${pi.taxPercent}%)", t.taxAmount),
        listOf("Total Est Value (VAT Inc)", t.grandTotal),
    )
}

fun proformaChargesRows(pi: ProformaInvoice): List<List<Any?>> {
    val metrics = PiCalc.metrics(pi)
    val rows = mutableListOf<List<Any?>>(listOf("Charge", "Unit", "Qty / Metric", "Rate", "Amount"))
    val templates = proglass.model.ChargeTemplates.ALL.associateBy { it.key }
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

// ── PDF export — professional A4 document layout ────────────────────────────
// Pattern ported deeply from the reference desktop PDF layouts (the five
// *PdfLayout implementations share the PdfChrome/PdfTheme system; the
// Proforma document itself is rendered by PiPreviewParityRenderer, the
// WYSIWYG Step-7 paper). Reproduced here with the platform PdfDocument:
//   letterhead (company identity + bordered reference box + accent rule)
//   → CLIENT / BILL TO + PROJECT ESTIMATE METRIC cards
//   → per-spec accent banner + themed table header (zebra rows) + SPEC
//     SUB-TOTAL row aligned under QTY / TOTAL SQM / VALUE
//   → GRAND SPEC TOTAL accent band
//   → SUPPLEMENTARY / FABRICATION OTHER CHARGES panel + subtotal
//   → right-aligned financial waterfall ending in the accent grand-total bar
//   → TERMS & CONDITIONS panel → disclaimer → signature cards
//   → footer: "{ref} · Printed {date}        Page n / total" (two-pass).
// Theme tokens = reference default PdfTheme: accent/table-header #0B1F3A,
// surface #F4F6F8, border #E5E7EB, muted #6B7280, success #047857,
// danger #B91C1C. Page: A4 portrait, 15 mm margins.

data class PdfChargeRow(val name: String, val qtyLabel: String, val rateLabel: String, val amountText: String)

class PdfBuilder(
    private val docTitle: String,
    private val docId: String,
    private val companyName: String,
    private val totalPagesKnown: Int = 0,
) {
    enum class Align { LEFT, CENTER, RIGHT }
    data class Cell(val text: String, val align: Align = Align.LEFT, val bold: Boolean = false, val color: Int = 0)

    private val document = PdfDocument()
    private val pageWidth = 595f
    private val pageHeight = 842f
    private val margin = 42f
    private val contentWidth = pageWidth - 2 * margin
    private val bottomLimit = pageHeight - margin - 34f

    private val ACCENT = Color.parseColor("#0B1F3A")
    private val ACCENT_SOFT = Color.parseColor("#C5D0DE")
    private val TEXT_C = Color.parseColor("#111827")
    private val MUTED = Color.parseColor("#6B7280")
    private val BORDER = Color.parseColor("#E5E7EB")
    private val BORDER_STRONG = Color.parseColor("#B9C6D8")
    private val SURFACE = Color.parseColor("#F4F6F8")
    private val SURFACE_ALT = Color.parseColor("#EEF2F8")
    private val SUCCESS = Color.parseColor("#047857")
    private val DANGER = Color.parseColor("#B91C1C")

    private var page: PdfDocument.Page? = null
    private var canvas: android.graphics.Canvas? = null
    private var y = margin
    private var currentPage = 0
    var pagesStarted = 0
        private set

    private fun paint(size: Float, color: Int, bold: Boolean = false, italic: Boolean = false): Paint {
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = Typeface.create(Typeface.SANS_SERIF, style)
        }
    }

    private fun ready(): android.graphics.Canvas {
        if (page == null) newPage(true)
        return canvas!!
    }

    private fun fillRectF(c: android.graphics.Canvas, l: Float, t: Float, r: Float, b: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        c.drawRect(RectF(l, t, r, b), p)
    }

    private fun strokeRectF(c: android.graphics.Canvas, l: Float, t: Float, r: Float, b: Float, color: Int, w: Float = 1f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = w
        }
        c.drawRect(RectF(l, t, r, b), p)
    }

    private fun alignedX(text: String, p: Paint, align: Align, x: Float, width: Float): Float = when (align) {
        Align.LEFT -> x
        Align.CENTER -> x + (width - p.measureText(text)) / 2f
        Align.RIGHT -> x + width - p.measureText(text)
    }

    private fun truncate(text: String, p: Paint, maxW: Float): String {
        if (maxW <= 0f || p.measureText(text) <= maxW) return text
        var end = text.length
        while (end > 1 && p.measureText(text.take(end - 1) + "…") > maxW) end--
        return text.take(end - 1) + "…"
    }

    private fun wrapLines(text: String, p: Paint, maxW: Float): List<String> {
        if (text.isBlank()) return listOf("")
        val out = mutableListOf<String>()
        var rest = text
        var guard = 0
        while (rest.isNotEmpty() && guard++ < 40) {
            val count = p.breakText(rest, true, maxW, null)
            if (count <= 0) { out += rest.take(1); rest = rest.drop(1).trimStart(); continue }
            val line = rest.substring(0, count)
            out += line
            rest = rest.substring(count).trimStart()
        }
        return out
    }

    private fun newPage(first: Boolean) {
        page?.let { document.finishPage(it) }
        currentPage++
        pagesStarted++
        val info = PdfDocument.PageInfo.Builder(pageWidth.toInt(), pageHeight.toInt(), currentPage).create()
        page = document.startPage(info)
        canvas = page!!.canvas
        drawFooter()
        y = margin
        if (!first) continuationStrip()
    }

    private fun drawFooter() {
        val c = canvas!!
        val lineY = pageHeight - margin - 22f
        fillRectF(c, margin, lineY, pageWidth - margin, lineY + 1.4f, ACCENT)
        val printed = java.text.SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US).format(java.util.Date())
        val left = listOfNotNull(docId.ifBlank { null }, "Printed $printed").joinToString("  ·  ")
        val p = paint(7f, MUTED)
        c.drawText(truncate(left, p, 340f), margin, lineY + 12f, p)
        val right = if (totalPagesKnown > 0) "Page $currentPage / $totalPagesKnown" else "Page $currentPage"
        val rp = paint(7f, MUTED, bold = true)
        c.drawText(right, pageWidth - margin - rp.measureText(right), lineY + 12f, rp)
    }

    private fun continuationStrip() {
        val c = canvas!!
        val lp = paint(9f, ACCENT, bold = true)
        c.drawText(truncate(companyName, lp, 300f), margin, y + 2f, lp)
        val right = listOfNotNull(docTitle, docId.ifBlank { null }).joinToString("  ·  ")
        val rp = paint(8.5f, MUTED)
        c.drawText(right, pageWidth - margin - rp.measureText(right), y + 2f, rp)
        fillRectF(c, margin, y + 8f, pageWidth - margin, y + 8f + 0.75f, BORDER)
        y += 22f
    }

    private fun ensureSpace(h: Float) {
        ready()
        if (y + h > bottomLimit) newPage(false)
    }

    fun spacer(h: Float) { ready(); y += h }

    fun hairline() {
        ready(); ensureSpace(10f)
        fillRectF(canvas!!, margin, y, margin + contentWidth, y + 0.9f, BORDER)
        y += 9f
    }

    fun text(text: String, size: Float = 9f, color: Int = TEXT_C, bold: Boolean = false, italic: Boolean = false, align: Align = Align.LEFT) {
        val c = ready(); ensureSpace(size + 7f)
        val p = paint(size, color, bold, italic)
        val t = truncate(text, p, contentWidth)
        c.drawText(t, alignedX(t, p, align, margin, contentWidth), y, p)
        y += size + 5f
    }

    fun paragraph(text: String, size: Float = 9f, color: Int = TEXT_C, italic: Boolean = false) {
        val c = ready()
        val p = paint(size, color, italic = italic)
        val lh = size + 3.5f
        for (line in wrapLines(text, p, contentWidth)) {
            ensureSpace(lh)
            c.drawText(line, margin, y, p)
            y += lh
        }
        y += 2f
    }

    /** Accent section banner (Specification N / OTHER CHARGES / TERMS …). */
    fun banner(text: String) {
        val c = ready(); ensureSpace(27f)
        fillRectF(c, margin, y - 11f, margin + contentWidth, y + 7f, ACCENT)
        val p = paint(10f, Color.WHITE, bold = true)
        c.drawText(truncate(text, p, contentWidth - 20f), margin + 10f, y + 2f, p)
        y += 26f
    }

    fun bannerBottomOffset(): Float = 19f // banner() advances y by 26; rect bottom is at y-19 from new y

    /** Page-1 letterhead: company identity left, bordered reference box right, accent rule below. */
    fun letterhead(companyLocation: String, companyTrn: String, dateText: String) {
        val c = ready(); ensureSpace(86f)
        val startY = y
        var ly = y + 6f
        val nameP = paint(15f, ACCENT, bold = true)
        c.drawText(truncate(companyName.ifBlank { "ProGlass" }, nameP, 330f), margin, ly, nameP)
        ly += 15f
        val tagP = paint(8.5f, MUTED)
        c.drawText(truncate("Premium Glass Glazing, High-Yield Manufacturing & Logistics Spec", tagP, 330f), margin, ly, tagP)
        ly += 12f
        val locLine = if (companyLocation.isBlank()) "• www.proglass-automation.com" else "$companyLocation • www.proglass-automation.com"
        c.drawText(truncate(locLine, tagP, 330f), margin, ly, tagP)
        ly += 12f
        val trnLabel = paint(8.5f, MUTED, bold = true)
        c.drawText("TRN:", margin, ly, trnLabel)
        val trnVal = paint(8.5f, TEXT_C, bold = true)
        val trnText = companyTrn.ifBlank { "—" }
        c.drawText(truncate(trnText, trnVal, 290f), margin + 34f, ly, trnVal)
        ly += 6f

        // Reference box (right)
        val boxW = 176f
        val boxX = margin + contentWidth - boxW
        val boxTop = startY - 8f
        val boxH = 60f
        fillRectF(c, boxX, boxTop, boxX + boxW, boxTop + boxH, SURFACE)
        strokeRectF(c, boxX, boxTop, boxX + boxW, boxTop + boxH, BORDER_STRONG, 1f)
        val titleP = paint(10.5f, TEXT_C, bold = true)
        val title = truncate(docTitle, titleP, boxW - 16f)
        c.drawText(title, boxX + (boxW - titleP.measureText(title)) / 2f, boxTop + 16f, titleP)
        fillRectF(c, boxX + 10f, boxTop + 22f, boxX + boxW - 10f, boxTop + 22f + 0.75f, BORDER_STRONG)
        val lblP = paint(8f, MUTED)
        val valP = paint(9f, TEXT_C, bold = true)
        c.drawText("Ref No:", boxX + 12f, boxTop + 36f, lblP)
        c.drawText(truncate(docId.ifBlank { "—" }, valP, boxW - 76f), boxX + 62f, boxTop + 36f, valP)
        c.drawText("Date:", boxX + 12f, boxTop + 50f, lblP)
        c.drawText(truncate(dateText.ifBlank { "—" }, valP, boxW - 76f), boxX + 62f, boxTop + 50f, valP)

        y = maxOf(ly, boxTop + boxH) + 8f
        fillRectF(c, margin, y, margin + contentWidth, y + 2f, ACCENT)
        y += 12f
    }

    /** Two bordered cards with inset accent title banners (CLIENT / PROJECT). */
    fun infoCards(leftTitle: String, leftRows: List<Pair<String, String>>, rightTitle: String, rightRows: List<Pair<String, String>>) {
        val c = ready()
        val gap = 12f
        val cardW = (contentWidth - gap) / 2f
        val pad = 8f
        val labelW = 104f
        val valP = paint(8.5f, TEXT_C, bold = true)
        fun cardHeight(rows: List<Pair<String, String>>): Float {
            var h = 32f
            for ((_, v) in rows) h += wrapLines(v.ifBlank { "—" }, valP, cardW - 2 * pad - labelW).size * 11f + 3f
            return h + 4f
        }
        val hL = cardHeight(leftRows); val hR = cardHeight(rightRows)
        val h = maxOf(hL, hR)
        ensureSpace(h + 6f)
        fun drawCard(x: Float, title: String, rows: List<Pair<String, String>>, height: Float) {
            fillRectF(c, x, y, x + cardW, y + height, Color.WHITE)
            strokeRectF(c, x, y, x + cardW, y + height, BORDER, 1f)
            fillRectF(c, x + 6f, y + 6f, x + cardW - 6f, y + 24f, ACCENT)
            val tp = paint(8.5f, Color.WHITE, bold = true)
            c.drawText(truncate(title, tp, cardW - 28f), x + 14f, y + 19f, tp)
            var ry = y + 38f
            val lp = paint(7.5f, MUTED)
            for ((label, value) in rows) {
                c.drawText(truncate(label, lp, labelW - 4f), x + pad, ry, lp)
                for (line in wrapLines(value.ifBlank { "—" }, valP, cardW - 2 * pad - labelW)) {
                    c.drawText(line, x + pad + labelW, ry, valP)
                    ry += 11f
                }
                ry += 3f
            }
        }
        drawCard(margin, leftTitle, leftRows, h)
        drawCard(margin + cardW + gap, rightTitle, rightRows, h)
        y += h + 12f
    }

    fun table(
        weights: List<Float>,
        aligns: List<Align>,
        headers: List<String>,
        rows: List<List<Cell>>,
        subtotalLabel: String? = null,
        subtotalCells: Map<Int, Cell> = emptyMap(),
    ) {
        val c = ready()
        val totalW = weights.sum()
        val colW = weights.map { it / totalW * contentWidth }
        val colX = mutableListOf<Float>()
        var acc = margin
        for (w in colW) { colX += acc; acc += w }

        fun drawHeader() {
            ensureSpace(22f)
            fillRectF(c, margin, y - 11f, margin + contentWidth, y + 7f, ACCENT)
            val hp = paint(7.5f, Color.WHITE, bold = true)
            headers.forEachIndexed { i, h ->
                val t = truncate(h, hp, colW.getOrElse(i) { 60f } - 6f)
                val tx = alignedX(t, hp, aligns.getOrElse(i) { Align.LEFT }, colX.getOrElse(i) { margin }, colW.getOrElse(i) { 60f } - if (aligns.getOrElse(i) { Align.LEFT } == Align.RIGHT) 10f else 0f)
                c.drawText(t, if (aligns.getOrElse(i) { Align.LEFT } == Align.LEFT) tx + 4f else tx, y + 2f, hp)
            }
            y += 20f
        }

        drawHeader()
        rows.forEachIndexed { rIdx, row ->
            if (y + 21f > bottomLimit) { newPage(false); drawHeader() }
            val bg = if (rIdx % 2 == 1) SURFACE else Color.WHITE
            fillRectF(c, margin, y - 11f, margin + contentWidth, y + 7f, bg)
            row.forEachIndexed { i, cell ->
                val col = if (cell.color == 0) TEXT_C else cell.color
                val p = paint(8.5f, col, bold = cell.bold)
                val w = colW.getOrElse(i) { 60f }
                val t = truncate(cell.text, p, w - 8f)
                val align = aligns.getOrElse(i) { Align.LEFT }
                val tx = alignedX(t, p, align, colX.getOrElse(i) { margin }, w)
                c.drawText(t, if (align == Align.LEFT) tx + 4f else if (align == Align.RIGHT) tx - 4f else tx, y + 2f, p)
            }
            fillRectF(c, margin, y + 7f, margin + contentWidth, y + 7f + 0.75f, BORDER)
            y += 21f
        }
        if (subtotalLabel != null) {
            if (y + 23f > bottomLimit) { newPage(false); drawHeader() }
            fillRectF(c, margin, y - 11f, margin + contentWidth, y + 8f, SURFACE)
            fillRectF(c, margin, y - 11f, margin + contentWidth, y - 11f + 1f, BORDER_STRONG)
            val lp = paint(8.5f, ACCENT, bold = true)
            c.drawText(truncate(subtotalLabel, lp, contentWidth * 0.5f), margin + 4f, y + 3f, lp)
            subtotalCells.forEach { (i, cell) ->
                val col = if (cell.color == 0) TEXT_C else cell.color
                val p = paint(8.5f, col, bold = true)
                val w = colW.getOrElse(i) { 60f }
                val t = truncate(cell.text, p, w - 8f)
                val align = aligns.getOrElse(i) { Align.LEFT }
                val tx = alignedX(t, p, align, colX.getOrElse(i) { margin }, w)
                c.drawText(t, if (align == Align.RIGHT) tx - 4f else tx, y + 3f, p)
            }
            fillRectF(c, margin, y + 8f, margin + contentWidth, y + 8f + 0.75f, BORDER)
            y += 23f
        }
        y += 6f
    }

    /** Accent grand-total band (GRAND SPEC TOTAL … VALUE). */
    fun grandBand(leftText: String, rightLabel: String, rightValue: String) {
        val c = ready(); ensureSpace(40f)
        fillRectF(c, margin, y - 12f, margin + contentWidth, y + 16f, ACCENT)
        val rightX = margin + contentWidth - 10f
        val vp = paint(12.5f, Color.WHITE, bold = true)
        val lp = paint(10f, ACCENT_SOFT, bold = true)
        val valueW = if (rightValue.isBlank()) 0f else vp.measureText(rightValue)
        val labelW = if (rightLabel.isBlank()) 0f else lp.measureText(rightLabel) + 8f
        val lp2 = paint(10f, Color.WHITE, bold = true)
        val leftAvail = contentWidth - 20f - valueW - labelW
        c.drawText(truncate(leftText, lp2, leftAvail), margin + 10f, y + 3f, lp2)
        if (rightValue.isNotBlank()) {
            if (rightLabel.isNotBlank()) {
                val lt = truncate(rightLabel, lp, 140f)
                c.drawText(lt, rightX - valueW - 8f - lp.measureText(lt), y + 3f, lp)
            }
            c.drawText(rightValue, rightX - valueW, y + 3f, vp)
        }
        y += 38f
    }

    /** Supplementary charges panel: banner + surface panel + aligned rows + subtotal. */
    fun chargesPanel(title: String, rows: List<PdfChargeRow>, subtotalLabel: String, subtotalText: String) {
        val c = ready()
        val panelH = rows.size * 20f + 36f
        ensureSpace(26f + panelH)
        val bannerBottom = y + 7f
        val panelBottom = bannerBottom + panelH
        fillRectF(c, margin, bannerBottom, margin + contentWidth, panelBottom, SURFACE_ALT)
        fillRectF(c, margin, y - 11f, margin + contentWidth, bannerBottom, ACCENT)
        val tp = paint(10f, Color.WHITE, bold = true)
        c.drawText(truncate(title, tp, contentWidth - 20f), margin + 10f, y + 2f, tp)
        strokeRectF(c, margin, bannerBottom, margin + contentWidth, panelBottom, BORDER, 1f)
        var ry = bannerBottom + 17f
        val nameP = paint(9f, TEXT_C, bold = true)
        val lblP = paint(8f, MUTED)
        val valP = paint(8.5f, TEXT_C, bold = true)
        val amtP = paint(10f, TEXT_C, bold = true)
        val right = margin + contentWidth
        for (r in rows) {
            c.drawText(truncate(r.name, nameP, 168f), margin + 10f, ry, nameP)
            c.drawText("Qty", margin + 184f, ry, lblP)
            c.drawText(truncate(r.qtyLabel, valP, 92f), margin + 208f, ry, valP)
            c.drawText("Rate:", margin + 306f, ry, lblP)
            c.drawText(truncate(r.rateLabel, valP, 84f), margin + 336f, ry, valP)
            val at = truncate(r.amountText, amtP, 92f)
            c.drawText(at, right - 10f - amtP.measureText(at), ry, amtP)
            ry += 20f
        }
        fillRectF(c, margin + 10f, ry - 7f, right - 10f, ry - 6f, BORDER_STRONG)
        val slp = paint(9f, ACCENT, bold = true)
        c.drawText(truncate(subtotalLabel, slp, 300f), margin + 10f, ry + 9f, slp)
        val sap = paint(11f, SUCCESS, bold = true)
        val st = truncate(subtotalText, sap, 160f)
        c.drawText(st, right - 10f - sap.measureText(st), ry + 9f, sap)
        y = panelBottom + 12f
    }

    /** Right-aligned financial summary waterfall ending in the accent grand bar. */
    fun summaryWaterfall(
        topRows: List<Pair<String, String>>,
        netLabel: String, netValue: String,
        discountText: String?,
        taxLabel: String?, taxValue: String,
        grandLabel: String, grandValue: String,
    ) {
        val c = ready()
        val colW = contentWidth * 0.47f
        val x0 = margin + contentWidth - colW
        val estH = topRows.size * 18f + 16f + 18f + (if (discountText != null) 18f else 0f) + (if (taxLabel != null) 18f else 0f) + 34f + 10f
        ensureSpace(estH)
        fun row(label: String, value: String, bold: Boolean, color: Int, size: Float = 9f) {
            val lp = paint(size, color, bold = bold)
            val vp = paint(size, color, bold = bold)
            c.drawText(truncate(label, lp, colW * 0.62f), x0, y, lp)
            val vt = truncate(value, vp, colW * 0.38f)
            c.drawText(vt, x0 + colW - vp.measureText(vt), y, vp)
            y += if (bold && size > 9.5f) 20f else 18f
        }
        for ((l, v) in topRows) row(l, v, bold = false, color = TEXT_C)
        fillRectF(c, x0, y - 4f, x0 + colW, y - 4f + 0.9f, BORDER)
        y += 8f
        row(netLabel, netValue, bold = true, color = TEXT_C, size = 10f)
        if (discountText != null) row("DISCOUNT", discountText, bold = false, color = DANGER)
        if (taxLabel != null) row(taxLabel, taxValue, bold = false, color = TEXT_C)
        y += 4f
        fillRectF(c, x0, y - 11f, x0 + colW, y + 15f, ACCENT)
        val lp = paint(10.5f, Color.WHITE, bold = true)
        val vp = paint(11f, Color.WHITE, bold = true)
        c.drawText(truncate(grandLabel, lp, colW * 0.6f), x0 + 10f, y + 3f, lp)
        val vt = truncate(grandValue, vp, colW * 0.4f)
        c.drawText(vt, x0 + colW - 10f - vp.measureText(vt), y + 3f, vp)
        y += 30f
    }

    /** Terms / notes panel with accent banner and bordered surface body. */
    fun termsPanel(title: String, bodyText: String, emptyText: String) {
        val c = ready()
        val bodyP = paint(9f, TEXT_C)
        val paras = bodyText.split("\n")
        var est = 12f
        if (bodyText.isBlank()) {
            est += 16f
        } else {
            for (para in paras) {
                if (para.isBlank()) est += 6f
                else est += wrapLines(para, bodyP, contentWidth - 24f).size * 12.5f + 2f
            }
        }
        ensureSpace(26f + est + 6f)
        val bannerBottom = y + 7f
        val panelBottom = bannerBottom + est
        fillRectF(c, margin, bannerBottom, margin + contentWidth, panelBottom, SURFACE_ALT)
        fillRectF(c, margin, y - 11f, margin + contentWidth, bannerBottom, ACCENT)
        val tp = paint(10f, Color.WHITE, bold = true)
        c.drawText(truncate(title, tp, contentWidth - 20f), margin + 10f, y + 2f, tp)
        strokeRectF(c, margin, bannerBottom, margin + contentWidth, panelBottom, BORDER, 1f)
        var ry = bannerBottom + 16f
        if (bodyText.isBlank()) {
            val ep = paint(8.5f, MUTED, italic = true)
            val t = truncate(emptyText, ep, contentWidth - 24f)
            c.drawText(t, margin + (contentWidth - ep.measureText(t)) / 2f, ry + 2f, ep)
        } else {
            for (para in paras) {
                if (para.isBlank()) { ry += 6f; continue }
                for (line in wrapLines(para, bodyP, contentWidth - 24f)) {
                    c.drawText(line, margin + 12f, ry, bodyP)
                    ry += 12.5f
                }
                ry += 2f
            }
        }
        y = panelBottom + 12f
    }

    /** Two signature cards (Prepared By | Client Approval). */
    fun signatureSection(
        preparedName: String, preparedDept: String, statusText: String, statusColor: Int,
        rightTitle: String = "CLIENT APPROVAL SIGN & MOB NUMBER",
        rightCaption: String = "Authorized Name & Stamp",
    ) {
        val c = ready()
        val gap = 12f
        val cardW = (contentWidth - gap) / 2f
        val cardH = 78f
        ensureSpace(cardH + 8f)
        fun card(x: Float, title: String) {
            fillRectF(c, x, y, x + cardW, y + cardH, Color.WHITE)
            strokeRectF(c, x, y, x + cardW, y + cardH, BORDER, 1f)
            fillRectF(c, x + 6f, y + 6f, x + cardW - 6f, y + 24f, ACCENT)
            val tp = paint(8.5f, Color.WHITE, bold = true)
            c.drawText(truncate(title, tp, cardW - 28f), x + 14f, y + 19f, tp)
        }
        // Left: prepared by
        card(margin, "PREPARED BY (ERP AUTHENTICATED)")
        var ry = y + 40f
        val np = paint(10f, TEXT_C, bold = true)
        c.drawText(truncate(preparedName.ifBlank { "—" }, np, cardW - 16f), margin + 8f, ry, np)
        ry += 13f
        if (preparedDept.isNotBlank()) {
            val dp = paint(8.5f, MUTED)
            c.drawText(truncate(preparedDept, dp, cardW - 16f), margin + 8f, ry, dp)
            ry += 13f
        }
        val sp = paint(8.5f, MUTED)
        c.drawText("Status:", margin + 8f, ry, sp)
        val sv = paint(8.5f, statusColor, bold = true)
        c.drawText(truncate(statusText.ifBlank { "Draft" }, sv, cardW - 70f), margin + 42f, ry, sv)
        // Right: client approval
        val x2 = margin + cardW + gap
        card(x2, rightTitle)
        fun signLine(label: String, baseY: Float, x: Float) {
            val lp = paint(8.5f, MUTED)
            c.drawText(label, x + 8f, baseY, lp)
            val sx = x + 8f + lp.measureText(label) + 6f
            fillRectF(c, sx, baseY + 2f, x + cardW - 8f, baseY + 2f + 0.9f, BORDER_STRONG)
        }
        signLine("Approval Sign:", y + 40f, x2)
        signLine("Mobile Number:", y + 56f, x2)
        val ip = paint(8f, MUTED, italic = true)
        c.drawText(rightCaption, x2 + 8f, y + 70f, ip)
        y += cardH + 14f
    }

    fun finish(): ByteArray {
        ready()
        page?.let { document.finishPage(it) }
        page = null
        val out = ByteArrayOutputStream()
        document.writeTo(out)
        document.close()
        return out.toByteArray()
    }
}

fun num(v: Double): String = String.format(Locale.US, "%,.2f", v)
fun num3(v: Double): String = String.format(Locale.US, "%.3f", v)

private fun fmtDocDate(iso: String): String {
    if (iso.isBlank()) return ""
    return try {
        LocalDate.parse(iso.trim()).format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US))
    } catch (e: Exception) { iso }
}

private fun docDatePlus(iso: String, days: Int): String {
    return try {
        LocalDate.parse(iso.trim()).plusDays(days.toLong())
            .format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US))
    } catch (e: Exception) { fmtDocDate(iso) }
}

private fun fmtPct(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString()
    else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

private fun fmtQty(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString()
    else num3(v).trimEnd('0').trimEnd('.')

private fun docStatusColor(status: String): Int = when (status.trim().lowercase()) {
    "approved", "confirmed" -> Color.parseColor("#047857")
    "sent" -> Color.parseColor("#0B1F3A")
    "rejected" -> Color.parseColor("#B91C1C")
    "expired" -> Color.parseColor("#9A6B00")
    else -> Color.parseColor("#6B7280")
}

/** A4 professional inquiry document (reference letterhead/cards/table pattern, no pricing). */
fun inquiryPdfBytes(inq: Inquiry, companyName: String = "", companyLocation: String = "", companyTrn: String = "", companyLabel: String = ""): ByteArray {
    fun render(totalPages: Int): Pair<ByteArray, Int> {
        val b = PdfBuilder("Inquiry", inq.number, companyName.ifBlank { "ProGlass" }, totalPages)
        b.letterhead(companyLocation, companyTrn, fmtDocDate(inq.receivedAt))
        b.infoCards(
            "CLIENT / BILL TO",
            listOf(
                "CUSTOMER NAME" to inq.customerName,
                "CUSTOMER LOCATION" to inq.customerLocation,
                "PREPARED BY" to inq.preparedBy,
                "REFERENCE" to inq.reference,
                "COMPANY" to companyLabel,
            ),
            "PROJECT ESTIMATE METRIC",
            listOf(
                "PROJECT NAME" to inq.projectName,
                "PROJECT DESCRIPTION" to inq.projectDescription,
                "ASSIGNED SALESMAN" to inq.salesmanName,
                "RECEIVED" to fmtDocDate(inq.receivedAt),
                "STATUS" to "${inq.status} • ${inq.priority}",
            ),
        )
        b.hairline()
        val specs = inq.specs.ifEmpty { listOf(proglass.model.SpecSection()) }
        var grandQty = 0
        var grandSqm = 0.0
        specs.forEachIndexed { gi, sec ->
            val groupLines = inq.lines.filter { it.isValid && it.groupIndex == gi }
            val gQty = groupLines.sumOf { it.qty }
            val gSqm = groupLines.sumOf { SqmCalc.total(it.w1, it.h1, it.qty) }
            grandQty += gQty; grandSqm += gSqm
            val heading = sec.displaySpecLabel.ifBlank { sec.name }
            b.banner("Specification ${gi + 1}: ${heading.ifBlank { inq.projectName.ifBlank { "Scope of Supply" } }}")
            val rows = groupLines.mapIndexed { i, l ->
                listOf(
                    PdfBuilder.Cell((i + 1).toString(), PdfBuilder.Align.CENTER),
                    PdfBuilder.Cell(l.glassRef.ifBlank { "—" }),
                    PdfBuilder.Cell(l.w1.toString(), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(l.h1.toString(), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(l.w2.toString(), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(l.h2.toString(), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(l.qty.toString(), PdfBuilder.Align.CENTER),
                    PdfBuilder.Cell(num3(SqmCalc.panel(l.w1, l.h1)), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(num3(SqmCalc.total(l.w1, l.h1, l.qty)), PdfBuilder.Align.RIGHT, bold = true),
                )
            }
            b.table(
                weights = listOf(7f, 34f, 11f, 11f, 11f, 11f, 12f, 13f, 16f),
                aligns = listOf(PdfBuilder.Align.CENTER, PdfBuilder.Align.LEFT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.CENTER, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT),
                headers = listOf("#", "GLASS REF / DESCRIPTION", "W1", "H1", "W2", "H2", "QTY", "SQM", "TOTAL SQM"),
                rows = rows,
                subtotalLabel = "SPEC SUB-TOTAL",
                subtotalCells = mapOf(
                    6 to PdfBuilder.Cell(gQty.toString(), PdfBuilder.Align.CENTER, bold = true),
                    8 to PdfBuilder.Cell(num3(SqmCalc.round3(gSqm)), PdfBuilder.Align.RIGHT, bold = true),
                ),
            )
        }
        val pieces = grandQty
        val s1 = SqmCalc.round3(grandSqm)
        b.grandBand("TOTAL SCOPE   •   QTY: $pieces   •   TOTAL SQM: ${num3(s1)}", "", "")
        if (inq.notes.isNotBlank()) b.termsPanel("NOTES", inq.notes, "")
        if (inq.convertedPiNumber.isNotBlank()) {
            b.paragraph("Converted to proforma ${inq.convertedPiNumber}", size = 8.5f, italic = true)
        }
        b.signatureSection(
            preparedName = inq.preparedBy,
            preparedDept = if (inq.salesmanName.isBlank()) "" else "Salesman: ${inq.salesmanName}",
            statusText = inq.status,
            statusColor = docStatusColor(inq.status),
        )
        val bytes = b.finish()
        return bytes to b.pagesStarted
    }
    val (_, count) = render(0)
    val (bytes, _) = render(count)
    return bytes
}

/** A4 professional proforma invoice (exact reference PiPreviewParityRenderer pattern). */
fun proformaPdfBytes(pi: ProformaInvoice, companyName: String = "", companyLocation: String = "", companyTrn: String = ""): ByteArray {
    fun render(totalPages: Int): Pair<ByteArray, Int> {
        val b = PdfBuilder("Proforma Invoice", pi.number, companyName.ifBlank { "ProGlass" }, totalPages)
        val cur = pi.currency.ifBlank { "AED" }
        b.letterhead(companyLocation, companyTrn, fmtDocDate(pi.date))
        b.infoCards(
            "CLIENT / BILL TO",
            listOf(
                "CUSTOMER NAME" to pi.customerName,
                "TRN/VAT Number:" to "",
                "ATTENTION NAME" to "",
                "CONTACT PHONE" to "",
                "BILLING ADDRESS" to pi.customerLocation,
                "CLIENT REFERENCE" to pi.inquiryNumber,
            ),
            "PROJECT ESTIMATE METRIC",
            listOf(
                "PROJECT NAME" to pi.projectName,
                "PROJECT DESCRIPTION" to pi.projectDescription,
                "PROJECT REFERENCE" to pi.inquiryNumber,
                "SITE DELIVERY" to pi.customerLocation,
                "ASSIGNED SALESMAN" to pi.salesmanName,
                "VALID UNTIL" to "${docDatePlus(pi.date, pi.validityDays)} • ${pi.status}",
            ),
        )
        b.hairline()

        val metrics = PiCalc.metrics(pi)
        val totals = PiCalc.totals(pi)
        var grandQty = 0
        var grandSqm = 0.0
        var grandValue = 0.0
        pi.sections.forEachIndexed { gi, sec ->
            val groupLines = pi.lines.filter { it.isValid && it.groupIndex == gi }
            b.banner("Specification ${gi + 1}: ${sec.displaySpecLabel.ifBlank { sec.name }}")
            val rows = groupLines.mapIndexed { i, l ->
                val tot = ManualPricing.lineValue(l)
                listOf(
                    PdfBuilder.Cell((i + 1).toString(), PdfBuilder.Align.CENTER),
                    PdfBuilder.Cell(l.glassRef.ifBlank { "—" }),
                    PdfBuilder.Cell(l.w1.toString(), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(l.h1.toString(), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(l.w2.toString(), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(l.h2.toString(), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(l.qty.toString(), PdfBuilder.Align.CENTER),
                    PdfBuilder.Cell(num3(SqmCalc.panel(l.w1, l.h1)), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(num3(SqmCalc.total(l.w1, l.h1, l.qty)), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(num(l.price), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(num(tot), PdfBuilder.Align.RIGHT, bold = true),
                )
            }
            val gQty = groupLines.sumOf { it.qty }
            val gSqm = groupLines.sumOf { SqmCalc.total(it.w1, it.h1, it.qty) }
            val gVal = groupLines.sumOf { ManualPricing.lineValue(it) }
            grandQty += gQty; grandSqm += gSqm; grandValue += gVal
            b.table(
                weights = listOf(7f, 32f, 10f, 10f, 10f, 10f, 11f, 12f, 15f, 14f, 16f),
                aligns = listOf(PdfBuilder.Align.CENTER, PdfBuilder.Align.LEFT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.CENTER, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT),
                headers = listOf("#", "GLASS REF / DESCRIPTION", "W1", "H1", "W2", "H2", "QTY", "SQM", "TOTAL SQM", "RATE ($cur)", "VALUE ($cur)"),
                rows = rows,
                subtotalLabel = "SPEC SUB-TOTAL",
                subtotalCells = mapOf(
                    6 to PdfBuilder.Cell(gQty.toString(), PdfBuilder.Align.CENTER, bold = true),
                    8 to PdfBuilder.Cell(num3(SqmCalc.round3(gSqm)), PdfBuilder.Align.RIGHT, bold = true),
                    10 to PdfBuilder.Cell(num(Money.round(gVal)), PdfBuilder.Align.RIGHT, bold = true, color = Color.parseColor("#047857")),
                ),
            )
        }
        b.grandBand(
            "GRAND SPEC TOTAL   •   ${pi.sections.size} Specs   •   QTY: $grandQty   •   TOTAL SQM: ${num3(SqmCalc.round3(grandSqm))}",
            "VALUE: $cur",
            num(Money.round(grandValue)),
        )

        // Other charges panel (manual rates; quantities from Step 5 metrics)
        val chargeRows = mutableListOf<PdfChargeRow>()
        pi.charges.filter { it.enabled }.forEach { c ->
            val tpl = proglass.model.ChargeTemplates.byKey(c.key)
            val qty = PiCalc.chargeQty(c, metrics)
            val qtyLabel = when {
                c.key == "DELIVERY" -> "1 TRIP"
                c.key == "WASTAGE" -> "${fmtPct(c.rate)}%"
                else -> "${fmtQty(qty)} ${tpl.unit.name}"
            }
            val rateLabel = if (c.key == "WASTAGE") "—" else num(c.rate)
            chargeRows += PdfChargeRow(tpl.name, qtyLabel, rateLabel, num(PiCalc.chargeAmount(c, metrics)))
        }
        pi.customCharges.forEach { c -> chargeRows += PdfChargeRow(c.name, "1", num(c.amount), num(c.amount)) }
        if (chargeRows.isNotEmpty()) {
            b.chargesPanel(
                "SUPPLEMENTARY / FABRICATION OTHER CHARGES",
                chargeRows,
                "OTHER CHARGES SUBTOTAL",
                "${num(totals.otherCharges)} $cur",
            )
        }

        b.summaryWaterfall(
            topRows = listOf(
                "Glass Materials Total:" to "${num(totals.glassValue)} $cur",
                "Other Processing/Delivery Total:" to "${num(totals.otherCharges)} $cur",
            ),
            netLabel = "Estimated Net Subtotal:",
            netValue = "${num(totals.taxable)} $cur",
            discountText = if (totals.discountAmount > 0) "- ${num(totals.discountAmount)} $cur" else null,
            taxLabel = if (pi.taxPercent > 0) "Standard VAT (${fmtPct(pi.taxPercent)}%):" else null,
            taxValue = "${num(totals.taxAmount)} $cur",
            grandLabel = if (pi.taxPercent > 0) "TOTAL EST VALUE (VAT INC):" else "TOTAL EST VALUE:",
            grandValue = "${num(totals.grandTotal)} $cur",
        )

        b.termsPanel("TERMS & CONDITIONS", pi.terms, "No terms configured. Add clauses in the Terms editor above.")
        if (pi.notes.isNotBlank()) {
            b.paragraph(pi.notes, size = 8.5f, color = Color.parseColor("#6B7280"), italic = true)
        }
        b.signatureSection(
            preparedName = pi.salesmanName,
            preparedDept = "",
            statusText = pi.status,
            statusColor = docStatusColor(pi.status),
        )
        val bytes = b.finish()
        return bytes to b.pagesStarted
    }
    val (_, count) = render(0)
    val (bytes, _) = render(count)
    return bytes
}


/** A4 professional Local Purchase Order (raised from a confirmed PI). */
fun lpoPdfBytes(
    lpo: LocalPurchaseOrder,
    companyName: String = "",
    companyLocation: String = "",
    companyTrn: String = "",
): ByteArray {
    fun render(totalPages: Int): Pair<ByteArray, Int> {
        val b = PdfBuilder("Local Purchase Order", lpo.number, companyName.ifBlank { "ProGlass" }, totalPages)
        val cur = lpo.currency.ifBlank { "AED" }
        b.letterhead(companyLocation, companyTrn, fmtDocDate(lpo.date))
        b.infoCards(
            "SUPPLIER",
            listOf(
                "COMPANY NAME" to lpo.supplierName,
                "LOCATION" to lpo.supplierLocation,
                "ATTENTION" to lpo.supplierContact,
                "TRN/VAT Number:" to lpo.supplierTrn,
            ),
            "BUYER",
            listOf(
                "COMPANY NAME" to lpo.buyerCompany,
                "BUYER NAME" to lpo.buyerName,
                "CONTACT PHONE" to lpo.buyerPhone,
                "EMAIL" to lpo.buyerEmail,
                "TRN/VAT Number:" to lpo.buyerTrn,
            ),
        )
        b.hairline()

        val pi = LpoCalc.asPi(lpo)
        val metrics = PiCalc.metrics(pi)
        val totals = PiCalc.totals(pi)
        var grandQty = 0
        var grandSqm = 0.0
        var grandValue = 0.0
        lpo.sections.forEachIndexed { gi, sec ->
            val groupLines = lpo.lines.filter { it.isValid && it.groupIndex == gi }
            b.banner("Specification ${gi + 1}: ${sec.displaySpecLabel.ifBlank { sec.name }}")
            val rows = groupLines.mapIndexed { i, l ->
                val tot = ManualPricing.lineValue(l)
                listOf(
                    PdfBuilder.Cell((i + 1).toString(), PdfBuilder.Align.CENTER),
                    PdfBuilder.Cell(l.glassRef.ifBlank { "—" }),
                    PdfBuilder.Cell(l.w1.toString(), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(l.h1.toString(), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(l.w2.toString(), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(l.h2.toString(), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(l.qty.toString(), PdfBuilder.Align.CENTER),
                    PdfBuilder.Cell(num3(SqmCalc.panel(l.w1, l.h1)), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(num3(SqmCalc.total(l.w1, l.h1, l.qty)), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(num(l.price), PdfBuilder.Align.RIGHT),
                    PdfBuilder.Cell(num(tot), PdfBuilder.Align.RIGHT, bold = true),
                )
            }
            val gQty = groupLines.sumOf { it.qty }
            val gSqm = groupLines.sumOf { SqmCalc.total(it.w1, it.h1, it.qty) }
            val gVal = groupLines.sumOf { ManualPricing.lineValue(it) }
            grandQty += gQty; grandSqm += gSqm; grandValue += gVal
            b.table(
                weights = listOf(7f, 32f, 10f, 10f, 10f, 10f, 11f, 12f, 15f, 14f, 16f),
                aligns = listOf(PdfBuilder.Align.CENTER, PdfBuilder.Align.LEFT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.CENTER, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT),
                headers = listOf("#", "GLASS REF / DESCRIPTION", "W1", "H1", "W2", "H2", "QTY", "SQM", "TOTAL SQM", "RATE ($cur)", "VALUE ($cur)"),
                rows = rows,
                subtotalLabel = "SPEC SUB-TOTAL",
                subtotalCells = mapOf(
                    6 to PdfBuilder.Cell(gQty.toString(), PdfBuilder.Align.CENTER, bold = true),
                    8 to PdfBuilder.Cell(num3(SqmCalc.round3(gSqm)), PdfBuilder.Align.RIGHT, bold = true),
                    10 to PdfBuilder.Cell(num(Money.round(gVal)), PdfBuilder.Align.RIGHT, bold = true, color = Color.parseColor("#047857")),
                ),
            )
        }
        b.grandBand(
            "GRAND SPEC TOTAL   •   ${lpo.sections.size} Specs   •   QTY: $grandQty   •   TOTAL SQM: ${num3(SqmCalc.round3(grandSqm))}",
            "VALUE: $cur",
            num(Money.round(grandValue)),
        )

        val chargeRows = mutableListOf<PdfChargeRow>()
        lpo.charges.filter { it.enabled }.forEach { c ->
            val tpl = proglass.model.ChargeTemplates.byKey(c.key)
            val qty = PiCalc.chargeQty(c, metrics)
            val qtyLabel = when {
                c.key == "DELIVERY" -> "1 TRIP"
                c.key == "WASTAGE" -> "${fmtPct(c.rate)}%"
                else -> "${fmtQty(qty)} ${tpl.unit.name}"
            }
            val rateLabel = if (c.key == "WASTAGE") "—" else num(c.rate)
            chargeRows += PdfChargeRow(tpl.name, qtyLabel, rateLabel, num(PiCalc.chargeAmount(c, metrics)))
        }
        lpo.customCharges.forEach { c -> chargeRows += PdfChargeRow(c.name, "1", num(c.amount), num(c.amount)) }
        if (chargeRows.isNotEmpty()) {
            b.chargesPanel(
                "SUPPLEMENTARY / FABRICATION OTHER CHARGES",
                chargeRows,
                "OTHER CHARGES SUBTOTAL",
                "${num(totals.otherCharges)} $cur",
            )
        }

        b.summaryWaterfall(
            topRows = listOf(
                "Glass Materials Total:" to "${num(totals.glassValue)} $cur",
                "Other Processing/Delivery Total:" to "${num(totals.otherCharges)} $cur",
            ),
            netLabel = "Estimated Net Subtotal:",
            netValue = "${num(totals.taxable)} $cur",
            discountText = if (totals.discountAmount > 0) "- ${num(totals.discountAmount)} $cur" else null,
            taxLabel = if (lpo.taxPercent > 0) "Standard VAT (${fmtPct(lpo.taxPercent)}%):" else null,
            taxValue = "${num(totals.taxAmount)} $cur",
            grandLabel = if (lpo.taxPercent > 0) "TOTAL EST VALUE (VAT INC):" else "TOTAL EST VALUE:",
            grandValue = "${num(totals.grandTotal)} $cur",
        )

        val refLine = listOfNotNull(
            lpo.piNumber.ifBlank { null }?.let { "Against proforma $it" },
            lpo.inquiryNumber.ifBlank { null }?.let { "Inquiry $it" },
            lpo.projectName.ifBlank { null },
        ).joinToString("  ·  ")
        if (refLine.isNotBlank()) b.paragraph(refLine, size = 8.5f, italic = true)
        b.termsPanel("TERMS & CONDITIONS", lpo.terms.ifBlank { LPO_DEFAULT_TERMS }, "No terms configured.")
        if (lpo.notes.isNotBlank()) {
            b.paragraph(lpo.notes, size = 8.5f, color = Color.parseColor("#6B7280"), italic = true)
        }
        b.signatureSection(
            preparedName = lpo.preparedBy.ifBlank { lpo.buyerName },
            preparedDept = lpo.buyerCompany,
            statusText = lpo.status,
            statusColor = docStatusColor(lpo.status),
            rightTitle = "SUPPLIER ACKNOWLEDGEMENT",
            rightCaption = "Company Stamp & Signature",
        )
        val bytes = b.finish()
        return bytes to b.pagesStarted
    }
    val (_, count) = render(0)
    val (bytes, _) = render(count)
    return bytes
}

/** A4 cutting-optimization report using the same document components. */
fun optimizationPdfBytes(result: OptResult, stocksSummary: String, settingsSummary: String, companyName: String = ""): ByteArray {
    fun render(totalPages: Int): Pair<ByteArray, Int> {
        val b = PdfBuilder("Cutting Optimization", "", companyName.ifBlank { "ProGlass" }, totalPages)
        b.letterhead("", "", fmtDocDate(todayStr()))
        b.banner("SUMMARY")
        b.table(
            weights = listOf(55f, 45f),
            aligns = listOf(PdfBuilder.Align.LEFT, PdfBuilder.Align.RIGHT),
            headers = listOf("Item", "Value"),
            rows = listOf(
                listOf(PdfBuilder.Cell("Sheets used (new stock)"), PdfBuilder.Cell(result.newSheets.size.toString(), PdfBuilder.Align.RIGHT, bold = true)),
                listOf(PdfBuilder.Cell("Remnant sheets reused"), PdfBuilder.Cell(result.remnantSheets.size.toString(), PdfBuilder.Align.RIGHT)),
                listOf(PdfBuilder.Cell("Overall utilisation"), PdfBuilder.Cell(String.format(Locale.US, "%.2f%%", result.overallUtilization * 100), PdfBuilder.Align.RIGHT, bold = true)),
                listOf(PdfBuilder.Cell("Stock area (sqm)"), PdfBuilder.Cell(num3(result.totalStockSqm), PdfBuilder.Align.RIGHT)),
                listOf(PdfBuilder.Cell("Waste (sqm)"), PdfBuilder.Cell(num3(result.wasteSqm), PdfBuilder.Align.RIGHT)),
                listOf(PdfBuilder.Cell("Unplaced pieces"), PdfBuilder.Cell(result.unplacedCount.toString(), PdfBuilder.Align.RIGHT, bold = result.unplacedCount > 0)),
            ),
        )
        if (stocksSummary.isNotBlank()) b.paragraph(stocksSummary, size = 8.5f, color = Color.parseColor("#6B7280"))
        if (settingsSummary.isNotBlank()) b.paragraph(settingsSummary, size = 8.5f, color = Color.parseColor("#6B7280"))
        result.sheets.forEach { sheet ->
            b.banner("Sheet ${sheet.index + 1} — ${sheet.stockLabel}${if (sheet.isRemnant) " (remnant)" else ""} · ${String.format(Locale.US, "%.1f%%", sheet.utilization * 100)} utilised")
            b.table(
                weights = listOf(34f, 14f, 14f, 14f, 12f, 12f),
                aligns = listOf(PdfBuilder.Align.LEFT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT, PdfBuilder.Align.CENTER, PdfBuilder.Align.RIGHT, PdfBuilder.Align.RIGHT),
                headers = listOf("Piece", "Width", "Height", "Rotated", "X", "Y"),
                rows = sheet.placed.map { p ->
                    listOf(
                        PdfBuilder.Cell(p.label),
                        PdfBuilder.Cell(p.widthMm.toString(), PdfBuilder.Align.RIGHT),
                        PdfBuilder.Cell(p.heightMm.toString(), PdfBuilder.Align.RIGHT),
                        PdfBuilder.Cell(if (p.rotated) "Yes" else "No", PdfBuilder.Align.CENTER),
                        PdfBuilder.Cell(p.x.toString(), PdfBuilder.Align.RIGHT),
                        PdfBuilder.Cell(p.y.toString(), PdfBuilder.Align.RIGHT),
                    )
                },
            )
            if (sheet.cutSteps.isNotEmpty()) {
                b.paragraph("Cut sequence: " + sheet.cutSteps.joinToString(" · ") { c ->
                    "#${c.seq} ${c.axis.name.lowercase()} @${c.atMm} (${c.fromMm}-${c.toMm})"
                }, size = 8.5f, color = Color.parseColor("#6B7280"), italic = true)
            }
        }
        if (result.unplaced.isNotEmpty()) {
            b.banner("UNPLACED PIECES — CHECK STOCK SIZES / QUANTITIES")
            b.table(
                weights = listOf(45f, 30f, 25f),
                aligns = listOf(PdfBuilder.Align.LEFT, PdfBuilder.Align.LEFT, PdfBuilder.Align.RIGHT),
                headers = listOf("Piece", "Size (mm)", "Remaining qty"),
                rows = result.unplaced.map { u ->
                    listOf(
                        PdfBuilder.Cell(u.piece.label),
                        PdfBuilder.Cell("${u.piece.widthMm}x${u.piece.heightMm}"),
                        PdfBuilder.Cell(u.remainingQty.toString(), PdfBuilder.Align.RIGHT),
                    )
                },
            )
        }
        val bytes = b.finish()
        return bytes to b.pagesStarted
    }
    val (_, count) = render(0)
    val (bytes, _) = render(count)
    return bytes
}
