package ch.reinhard.weinkeller.model

import java.time.LocalDate
import java.util.UUID

/** Weinart – die übliche Grobeinteilung für Empfehlungen. */
enum class WineType(val label: String) {
    ROT("Rot"), WEISS("Weiss"), ROSE("Rosé"), SCHAUM("Schaumwein"), SUESS("Süsswein"), LIKOER("Likörwein"), UNBEKANNT("");

    companion object {
        fun parse(s: String?): WineType {
            val v = s?.trim()?.lowercase() ?: return UNBEKANNT
            return when {
                v.isEmpty() -> UNBEKANNT
                v.startsWith("rot") || v == "red" -> ROT
                v.startsWith("weis") || v.startsWith("weiß") || v == "white" -> WEISS
                v.startsWith("ros") -> ROSE
                v.startsWith("schaum") || v.contains("sekt") || v.contains("champ") || v.contains("spark") || v.contains("prosecco") || v.contains("cava") || v.contains("crémant") -> SCHAUM
                v.startsWith("süss") || v.startsWith("süß") || v.contains("dessert") || v.contains("sweet") -> SUESS
                v.startsWith("lik") || v.contains("port") || v.contains("sherry") || v.contains("fortified") -> LIKOER
                else -> UNBEKANNT
            }
        }
        val selectable = entries.filter { it != UNBEKANNT }
    }
}

/** Skalen 1–5, 0 = unbekannt. */
object Scales {
    val body = listOf("unbekannt", "sehr leicht", "leicht", "mittel", "kräftig", "sehr kräftig")
    val sweetness = listOf("unbekannt", "trocken", "halbtrocken", "lieblich", "süss", "edelsüss")
    val acidity = listOf("unbekannt", "sehr mild", "mild", "mittel", "frisch", "sehr frisch")
    val tannin = listOf("unbekannt", "keine/sehr sanft", "sanft", "mittel", "kräftig", "sehr kräftig")
    fun label(scale: List<String>, v: Int) = scale.getOrElse(v.coerceIn(0, 5)) { "unbekannt" }
}

data class Wine(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String = "",
    val producer: String = "",
    val vintage: Int? = null,
    val type: WineType = WineType.UNBEKANNT,
    val country: String = "",
    val region: String = "",
    val appellation: String = "",
    val grapes: String = "",
    val alcohol: String = "",
    val bottleSize: String = "0.75 l",
    val quantity: Int = 1,
    val location: String = "",
    val price: Double? = null,
    val body: Int = 0,
    val sweetness: Int = 0,
    val acidity: Int = 0,
    val tannin: Int = 0,
    val drinkFrom: Int? = null,
    val drinkUntil: Int? = null,
    val servingTemp: String = "",
    val decant: String = "",
    val aromas: String = "",
    val description: String = "",
    val enjoyment: String = "",       // Genussempfehlung (wann/wie trinken)
    val pairings: String = "",        // passt zu (Speisen, kommagetrennt)
    val rating: String = "",
    val notes: String = "",
    val photo: String = "",           // Dateiname im Drive-Ordner Weinkeller/fotos
    val sources: String = "",
    val createdBy: String = "",
    val createdAt: String = "",
    val updatedBy: String = "",
    val updatedAt: String = "",
) {
    val displayName: String get() = listOf(producer, name).filter { it.isNotBlank() }.distinct().joinToString(" – ").ifBlank { "Unbenannter Wein" }

    /** Übernimmt alle gefüllten Felder von [o]; leere Felder lassen den bisherigen Wert stehen. */
    fun mergeFrom(o: Wine): Wine = copy(
        name = o.name.ifBlank { name }, producer = o.producer.ifBlank { producer }, vintage = o.vintage ?: vintage,
        type = if (o.type != WineType.UNBEKANNT) o.type else type,
        country = o.country.ifBlank { country }, region = o.region.ifBlank { region }, appellation = o.appellation.ifBlank { appellation },
        grapes = o.grapes.ifBlank { grapes }, alcohol = o.alcohol.ifBlank { alcohol },
        bottleSize = bottleSize.ifBlank { o.bottleSize },
        body = if (o.body > 0) o.body else body, sweetness = if (o.sweetness > 0) o.sweetness else sweetness,
        acidity = if (o.acidity > 0) o.acidity else acidity, tannin = if (o.tannin > 0) o.tannin else tannin,
        drinkFrom = o.drinkFrom ?: drinkFrom, drinkUntil = o.drinkUntil ?: drinkUntil,
        servingTemp = o.servingTemp.ifBlank { servingTemp }, decant = o.decant.ifBlank { decant }, aromas = o.aromas.ifBlank { aromas },
        description = o.description.ifBlank { description }, enjoyment = o.enjoyment.ifBlank { enjoyment },
        pairings = o.pairings.ifBlank { pairings }, rating = o.rating.ifBlank { rating }, price = o.price ?: price,
        sources = (sources.split(" ") + o.sources.split(" ")).filter { it.startsWith("http") }.distinct().take(8).joinToString(" "),
    )

    /** Suchbegriff für die Websuche. */
    val searchQuery: String
        get() = listOf(producer, name, vintage?.toString() ?: "").filter { it.isNotBlank() }.distinct().joinToString(" ")

    /** Trinkreife relativ zum aktuellen Jahr. */
    val maturity: Maturity
        get() {
            val y = LocalDate.now().year
            return when {
                drinkFrom == null && drinkUntil == null -> Maturity.UNBEKANNT
                drinkFrom != null && y < drinkFrom -> Maturity.ZU_JUNG
                drinkUntil != null && y > drinkUntil -> Maturity.UEBER_ZENIT
                drinkUntil != null && y >= drinkUntil - 1 -> Maturity.BALD_TRINKEN
                else -> Maturity.TRINKREIF
            }
        }
}

enum class Maturity(val label: String) {
    ZU_JUNG("noch lagern"), TRINKREIF("trinkreif"), BALD_TRINKEN("bald trinken"), UEBER_ZENIT("über dem Zenit"), UNBEKANNT("")
}

/** Spaltendefinition der Excel-Tabelle "Weine". Reihenfolge = Spaltenreihenfolge. */
object WineColumns {
    data class Col(val header: String, val numeric: Boolean, val width: Int, val get: (Wine) -> Any?, val set: (Wine, String) -> Wine)

    private fun String.toIntOrNullLoose(): Int? = trim().replace(",", ".").toDoubleOrNull()?.toInt()
    private fun String.toDoubleOrNullLoose(): Double? = trim().replace("'", "").replace(",", ".").toDoubleOrNull()
    private fun scale(s: String) = (s.toIntOrNullLoose() ?: 0).coerceIn(0, 5)

    val all: List<Col> = listOf(
        Col("ID", false, 10, { it.id }, { w, v -> w.copy(id = v.trim()) }),
        Col("Name", false, 28, { it.name }, { w, v -> w.copy(name = v) }),
        Col("Weingut", false, 24, { it.producer }, { w, v -> w.copy(producer = v) }),
        Col("Jahrgang", true, 9, { it.vintage }, { w, v -> w.copy(vintage = v.toIntOrNullLoose()) }),
        Col("Weinart", false, 11, { it.type.label }, { w, v -> w.copy(type = WineType.parse(v)) }),
        Col("Land", false, 12, { it.country }, { w, v -> w.copy(country = v) }),
        Col("Region", false, 16, { it.region }, { w, v -> w.copy(region = v) }),
        Col("Appellation", false, 18, { it.appellation }, { w, v -> w.copy(appellation = v) }),
        Col("Rebsorten", false, 22, { it.grapes }, { w, v -> w.copy(grapes = v) }),
        Col("Alkohol", false, 8, { it.alcohol }, { w, v -> w.copy(alcohol = v) }),
        Col("Flaschengrösse", false, 10, { it.bottleSize }, { w, v -> w.copy(bottleSize = v) }),
        Col("Menge", true, 7, { it.quantity }, { w, v -> w.copy(quantity = v.toIntOrNullLoose() ?: 0) }),
        Col("Lagerort", false, 14, { it.location }, { w, v -> w.copy(location = v) }),
        Col("Preis CHF", true, 9, { it.price }, { w, v -> w.copy(price = v.toDoubleOrNullLoose()) }),
        Col("Körper (1-5)", true, 8, { it.body }, { w, v -> w.copy(body = scale(v)) }),
        Col("Süsse (1-5)", true, 8, { it.sweetness }, { w, v -> w.copy(sweetness = scale(v)) }),
        Col("Säure (1-5)", true, 8, { it.acidity }, { w, v -> w.copy(acidity = scale(v)) }),
        Col("Tannin (1-5)", true, 8, { it.tannin }, { w, v -> w.copy(tannin = scale(v)) }),
        Col("Trinkreif ab", true, 9, { it.drinkFrom }, { w, v -> w.copy(drinkFrom = v.toIntOrNullLoose()) }),
        Col("Trinkreif bis", true, 9, { it.drinkUntil }, { w, v -> w.copy(drinkUntil = v.toIntOrNullLoose()) }),
        Col("Trinktemperatur", false, 12, { it.servingTemp }, { w, v -> w.copy(servingTemp = v) }),
        Col("Dekantieren", false, 14, { it.decant }, { w, v -> w.copy(decant = v) }),
        Col("Aromen", false, 30, { it.aromas }, { w, v -> w.copy(aromas = v) }),
        Col("Beschreibung", false, 50, { it.description }, { w, v -> w.copy(description = v) }),
        Col("Genussempfehlung", false, 50, { it.enjoyment }, { w, v -> w.copy(enjoyment = v) }),
        Col("Passt zu", false, 40, { it.pairings }, { w, v -> w.copy(pairings = v) }),
        Col("Bewertung", false, 18, { it.rating }, { w, v -> w.copy(rating = v) }),
        Col("Notizen", false, 30, { it.notes }, { w, v -> w.copy(notes = v) }),
        Col("Foto", false, 16, { it.photo }, { w, v -> w.copy(photo = v.trim()) }),
        Col("Quellen", false, 40, { it.sources }, { w, v -> w.copy(sources = v) }),
        Col("Erfasst von", false, 12, { it.createdBy }, { w, v -> w.copy(createdBy = v) }),
        Col("Erfasst am", false, 17, { it.createdAt }, { w, v -> w.copy(createdAt = v) }),
        Col("Geändert von", false, 12, { it.updatedBy }, { w, v -> w.copy(updatedBy = v) }),
        Col("Geändert am", false, 17, { it.updatedAt }, { w, v -> w.copy(updatedAt = v) }),
    )

    val headers = all.map { it.header }
}

/** Eintrag im Verlauf (zweites Tabellenblatt). */
data class LogEntry(val timestamp: String, val user: String, val action: String, val wineId: String, val wine: String, val delta: Int)
