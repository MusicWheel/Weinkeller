package ch.reinhard.weinkeller.data

import ch.reinhard.weinkeller.model.LogEntry
import ch.reinhard.weinkeller.model.Wine
import ch.reinhard.weinkeller.model.WineColumns

/**
 * Inhalt der Excel-Datenbank.
 * Spalten werden über die Überschrift zugeordnet – Reihenfolge in Excel ist also egal.
 * Spalten, die jemand in Excel zusätzlich anlegt, bleiben beim Zurückschreiben erhalten.
 */
data class WineDb(
    val wines: List<Wine> = emptyList(),
    val log: List<LogEntry> = emptyList(),
    val extraHeaders: List<String> = emptyList(),
    val extras: Map<String, Map<String, String>> = emptyMap(),
)

object WineWorkbook {
    const val SHEET_WINES = "Weine"
    const val SHEET_LOG = "Verlauf"
    private val LOG_HEADERS = listOf("Zeitpunkt", "Person", "Aktion", "Wein-ID", "Wein", "Menge ±")
    private const val MAX_LOG = 2000

    fun decode(bytes: ByteArray): WineDb {
        val sheets = XlsxCodec.read(bytes)
        val wineRows = sheets[SHEET_WINES] ?: sheets.values.firstOrNull() ?: emptyList()
        val wines = ArrayList<Wine>()
        val extras = HashMap<String, Map<String, String>>()
        var extraHeaders = emptyList<String>()

        if (wineRows.isNotEmpty()) {
            val header = wineRows.first().map { it.trim() }
            val known = WineColumns.all.associateBy { normalize(it.header) }
            val colMap = header.mapIndexed { i, h -> i to known[normalize(h)] }
            extraHeaders = header.filterIndexed { i, h -> h.isNotEmpty() && colMap[i].second == null }
            val seenIds = HashSet<String>()
            for (row in wineRows.drop(1)) {
                if (row.all { it.isBlank() }) continue
                var w = Wine(quantity = 0, bottleSize = "")
                val extra = LinkedHashMap<String, String>()
                row.forEachIndexed { i, cell ->
                    val col = colMap.getOrNull(i)?.second
                    if (col != null) w = col.set(w, cell)
                    else header.getOrNull(i)?.takeIf { it.isNotEmpty() }?.let { if (cell.isNotEmpty()) extra[it] = cell }
                }
                // Zeilen, die von Hand in Excel ohne ID ergänzt wurden, bekommen eine stabile ID
                // (aus dem Zeileninhalt abgeleitet, damit sie bei jedem Lesen gleich bleibt)
                if (w.id.isBlank() || w.id in seenIds) {
                    var n = 0
                    var id: String
                    do {
                        id = "x" + Integer.toHexString((row.joinToString("|") + "#" + n).hashCode()).padStart(8, '0').take(7)
                        n++
                    } while (id in seenIds)
                    w = w.copy(id = id)
                }
                seenIds.add(w.id)
                wines.add(w)
                if (extra.isNotEmpty()) extras[w.id] = extra
            }
        }

        val log = (sheets[SHEET_LOG] ?: emptyList()).drop(1).filter { r -> r.any { it.isNotBlank() } }.map { r ->
            LogEntry(r.getOrElse(0) { "" }, r.getOrElse(1) { "" }, r.getOrElse(2) { "" }, r.getOrElse(3) { "" }, r.getOrElse(4) { "" },
                r.getOrElse(5) { "0" }.toDoubleOrNull()?.toInt() ?: 0)
        }
        return WineDb(wines, log, extraHeaders, extras)
    }

    fun encode(db: WineDb): ByteArray {
        val header: List<Any?> = WineColumns.headers + db.extraHeaders
        val rows = ArrayList<List<Any?>>()
        rows.add(header)
        db.wines.forEach { w ->
            val base = WineColumns.all.map { c ->
                val v = c.get(w)
                // Skalen mit 0 (= unbekannt) leer lassen, damit die Tabelle lesbar bleibt
                if (v is Int && v == 0 && c.header.contains("(1-5)")) null else v
            }
            val ex = db.extraHeaders.map { db.extras[w.id]?.get(it) }
            rows.add(base + ex)
        }
        val widths = WineColumns.all.map { it.width } + db.extraHeaders.map { 15 }

        val logRows = ArrayList<List<Any?>>()
        logRows.add(LOG_HEADERS)
        db.log.takeLast(MAX_LOG).forEach { logRows.add(listOf(it.timestamp, it.user, it.action, it.wineId, it.wine, it.delta)) }

        return XlsxCodec.write(
            listOf(
                XlsxCodec.Sheet(SHEET_WINES, rows, widths),
                XlsxCodec.Sheet(SHEET_LOG, logRows, listOf(17, 12, 16, 10, 40, 8)),
            )
        )
    }

    private fun normalize(h: String) = h.lowercase().replace(Regex("[^a-z0-9äöüé]"), "")
}
