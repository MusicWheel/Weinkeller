package ch.reinhard.weinkeller.data

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Schlanker .xlsx-Leser/-Schreiber ohne Apache POI (POI ist auf Android schwer und fehleranfällig).
 * Lesen: versteht Shared Strings, Inline-Strings, Zahlen, Booleans und Formel-Ergebnisse – also auch
 * Dateien, die in Excel bearbeitet und gespeichert wurden.
 * Schreiben: ein Blatt pro Tabelle, fette Kopfzeile, fixierte erste Zeile, Autofilter, Spaltenbreiten.
 */
object XlsxCodec {

    class Sheet(val name: String, val rows: List<List<Any?>>, val widths: List<Int> = emptyList())

    // ---------------------------------------------------------------- Lesen

    /** Liefert Blattname → Zeilen (Zellen als Text; leere Zellen = ""). */
    fun read(bytes: ByteArray): Map<String, List<List<String>>> {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (!e.isDirectory) files[e.name.removePrefix("/")] = zip.readBytes()
            }
        }
        val workbook = files["xl/workbook.xml"]?.let(::parse) ?: error("Keine gültige Excel-Datei (workbook.xml fehlt)")
        val rels = files["xl/_rels/workbook.xml.rels"]?.let(::parse)
        val relTargets = HashMap<String, String>()
        rels?.documentElement?.children("Relationship")?.forEach {
            val target = it.getAttribute("Target")
            relTargets[it.getAttribute("Id")] =
                if (target.startsWith("/")) target.removePrefix("/") else "xl/" + target.removePrefix("./")
        }
        val shared = files["xl/sharedStrings.xml"]?.let(::parse)?.documentElement
            ?.children("si")?.map { textOf(it) } ?: emptyList()

        val result = LinkedHashMap<String, List<List<String>>>()
        var index = 1
        workbook.documentElement.children("sheets").firstOrNull()?.children("sheet")?.forEach { sheetEl ->
            val name = sheetEl.getAttribute("name")
            val rid = sheetEl.attributes.let { attrs ->
                (0 until attrs.length).map { attrs.item(it) }.firstOrNull { it.localName == "id" || it.nodeName.endsWith(":id") }?.nodeValue
            }
            val path = rid?.let { relTargets[it] } ?: "xl/worksheets/sheet$index.xml"
            index++
            val data = files[path] ?: return@forEach
            result[name] = readSheet(parse(data).documentElement, shared)
        }
        return result
    }

    private fun readSheet(root: Element, shared: List<String>): List<List<String>> {
        val sheetData = root.children("sheetData").firstOrNull() ?: return emptyList()
        val rows = sortedMapOf<Int, MutableMap<Int, String>>()
        var implicitRow = 0
        sheetData.children("row").forEach { rowEl ->
            val r = rowEl.getAttribute("r").toIntOrNull() ?: (implicitRow + 1)
            implicitRow = r
            val cells = rows.getOrPut(r) { sortedMapOf() }
            var implicitCol = -1
            rowEl.children("c").forEach { c ->
                val ref = c.getAttribute("r")
                val col = if (ref.isNotEmpty()) columnIndex(ref) else implicitCol + 1
                implicitCol = col
                val t = c.getAttribute("t")
                val v = c.children("v").firstOrNull()?.textContent ?: ""
                val value = when (t) {
                    "s" -> v.trim().toIntOrNull()?.let { shared.getOrNull(it) } ?: ""
                    "inlineStr" -> c.children("is").firstOrNull()?.let { textOf(it) } ?: ""
                    "b" -> if (v == "1") "WAHR" else "FALSCH"
                    "str", "e" -> v
                    else -> formatNumber(v)
                }
                if (value.isNotEmpty()) cells[col] = value
            }
        }
        if (rows.isEmpty()) return emptyList()
        val maxRow = rows.lastKey()
        return (1..maxRow).map { r ->
            val cells = rows[r] ?: return@map emptyList<String>()
            if (cells.isEmpty()) emptyList() else (0..cells.keys.max()).map { cells[it] ?: "" }
        }
    }

    private fun formatNumber(v: String): String {
        if (v.isEmpty()) return ""
        val d = v.toDoubleOrNull() ?: return v
        return if (d == Math.floor(d) && !d.isInfinite() && Math.abs(d) < 1e15) d.toLong().toString() else d.toString()
    }

    /** "AB12" → 27 (0-basiert). */
    fun columnIndex(ref: String): Int {
        var n = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1)
            else if (ch in 'a'..'z') n = n * 26 + (ch - 'a' + 1)
            else break
        }
        return n - 1
    }

    fun columnName(index: Int): String {
        var i = index + 1
        val sb = StringBuilder()
        while (i > 0) {
            val rem = (i - 1) % 26
            sb.insert(0, ('A' + rem))
            i = (i - 1) / 26
        }
        return sb.toString()
    }

    /** Text eines <si>/<is>-Elements: alle <t> verketten, Lautschrift (<rPh>) ignorieren. */
    private fun textOf(el: Element): String {
        val sb = StringBuilder()
        fun walk(n: Node) {
            if (n is Element && n.localName == "rPh") return
            if (n is Element && n.localName == "t") { sb.append(n.textContent); return }
            val kids = n.childNodes
            for (i in 0 until kids.length) walk(kids.item(i))
        }
        walk(el)
        return sb.toString()
    }

    private fun parse(bytes: ByteArray) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isExpandEntityReferences = false
        try { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) } catch (_: Exception) {}
    }.newDocumentBuilder().parse(ByteArrayInputStream(bytes))

    private fun Element.children(localName: String): List<Element> {
        val out = ArrayList<Element>()
        val kids = childNodes
        for (i in 0 until kids.length) {
            val k = kids.item(i)
            if (k is Element && (k.localName ?: k.nodeName.substringAfter(':')) == localName) out.add(k)
        }
        return out
    }

    // ---------------------------------------------------------------- Schreiben

    fun write(sheets: List<Sheet>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", contentTypes(sheets.size))
            put("_rels/.rels", ROOT_RELS)
            put("docProps/app.xml", APP_XML)
            put("xl/workbook.xml", workbookXml(sheets))
            put("xl/_rels/workbook.xml.rels", workbookRels(sheets.size))
            put("xl/styles.xml", STYLES)
            sheets.forEachIndexed { i, s -> put("xl/worksheets/sheet${i + 1}.xml", sheetXml(s)) }
        }
        return out.toByteArray()
    }

    private fun sheetXml(sheet: Sheet): String {
        val maxCols = sheet.rows.maxOfOrNull { it.size } ?: 1
        val lastCol = columnName((maxCols - 1).coerceAtLeast(0))
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        sb.append("""<dimension ref="A1:$lastCol${sheet.rows.size.coerceAtLeast(1)}"/>""")
        sb.append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        sb.append("""<sheetFormatPr defaultRowHeight="15"/>""")
        if (sheet.widths.isNotEmpty()) {
            sb.append("<cols>")
            sheet.widths.forEachIndexed { i, w -> sb.append("""<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""") }
            sb.append("</cols>")
        }
        sb.append("<sheetData>")
        sheet.rows.forEachIndexed { r, row ->
            val rowNum = r + 1
            sb.append("""<row r="$rowNum">""")
            row.forEachIndexed { c, value ->
                val ref = columnName(c) + rowNum
                val style = if (r == 0) """ s="1"""" else ""
                when (value) {
                    null -> {}
                    is Number -> {
                        val d = value.toDouble()
                        if (!d.isNaN() && !d.isInfinite()) {
                            val txt = if (d == Math.floor(d) && Math.abs(d) < 1e15) d.toLong().toString() else d.toString()
                            sb.append("""<c r="$ref"$style><v>$txt</v></c>""")
                        }
                    }
                    else -> {
                        val s = value.toString()
                        if (s.isNotEmpty()) sb.append("""<c r="$ref" t="inlineStr"$style><is><t xml:space="preserve">${esc(s)}</t></is></c>""")
                    }
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData>")
        if (sheet.rows.isNotEmpty()) sb.append("""<autoFilter ref="A1:$lastCol${sheet.rows.size}"/>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun esc(s: String): String {
        val sb = StringBuilder(s.length + 16)
        for (ch in s) {
            when {
                ch == '&' -> sb.append("&amp;")
                ch == '<' -> sb.append("&lt;")
                ch == '>' -> sb.append("&gt;")
                ch == '"' -> sb.append("&quot;")
                ch == '\t' || ch == '\n' || ch == '\r' -> sb.append(ch)
                ch.code < 0x20 || ch == '￾' || ch == '￿' -> {} // in XML unzulässig
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun sheetNameEsc(name: String) = esc(name.take(31).replace(Regex("[\\\\/?*\\[\\]:]"), "_"))

    private fun workbookXml(sheets: List<Sheet>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        sb.append("<bookViews><workbookView/></bookViews><sheets>")
        sheets.forEachIndexed { i, s -> sb.append("""<sheet name="${sheetNameEsc(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""") }
        sb.append("</sheets><definedNames>")
        sheets.forEachIndexed { i, s ->
            if (s.rows.isNotEmpty()) {
                val lastCol = columnName(((s.rows.maxOf { it.size }) - 1).coerceAtLeast(0))
                val quoted = "'" + sheetNameEsc(s.name).replace("'", "''") + "'"
                sb.append("""<definedName name="_xlnm._FilterDatabase" localSheetId="$i" hidden="1">$quoted!${'$'}A${'$'}1:${'$'}$lastCol${'$'}${s.rows.size}</definedName>""")
            }
        }
        sb.append("</definedNames></workbook>")
        return sb.toString().replace("<definedNames></definedNames>", "")
    }

    private fun workbookRels(n: Int): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..n) sb.append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        sb.append("""<Relationship Id="rId${n + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        sb.append("</Relationships>")
        return sb.toString()
    }

    private fun contentTypes(n: Int): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        sb.append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>""")
        sb.append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        for (i in 1..n) sb.append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        sb.append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        sb.append("""<Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/>""")
        sb.append("</Types>")
        return sb.toString()
    }

    private const val ROOT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/></Relationships>"""

    private const val APP_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties"><Application>Weinkeller-App</Application></Properties>"""

    private const val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF5B1A2A"/><bgColor indexed="64"/></patternFill></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/></cellXfs><cellStyles count="1"><cellStyle name="Standard" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
}
