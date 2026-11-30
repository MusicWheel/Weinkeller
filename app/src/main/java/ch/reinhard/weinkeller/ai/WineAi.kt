package ch.reinhard.weinkeller.ai

import ch.reinhard.weinkeller.model.Wine
import ch.reinhard.weinkeller.model.WineType
import ch.reinhard.weinkeller.pairing.DishProfile
import ch.reinhard.weinkeller.pairing.Recommendation
import ch.reinhard.weinkeller.pairing.WineFilter
import org.json.JSONArray
import org.json.JSONObject

class AiException(msg: String) : Exception(msg)

/** Ergebnis der Etikett-Erkennung. */
data class LabelResult(val wine: Wine, val confidence: String, val hint: String, val webSearched: Boolean)

data class WebPage(val url: String, val title: String, val text: String)

data class AiRecommendation(val ranked: List<Recommendation>, val tip: String)

/** Gemeinsame Schnittstelle für die KI-Anbieter (Mistral = gratis, Claude = optional). */
interface WineAi {
    val name: String
    val isConfigured: Boolean
    suspend fun analyzeLabel(jpeg: ByteArray, extraHint: String = ""): LabelResult
    /** Webseiten aus dem App-Browser → strukturierte Weindaten. */
    suspend fun extractFromPages(known: Wine, pages: List<WebPage>): LabelResult
    suspend fun recommend(dish: String, profile: DishProfile, filter: WineFilter, candidates: List<Recommendation>): AiRecommendation
    suspend fun test(): String
}

/** Prompts und Auswertung – für alle Anbieter gleich. */
object WinePrompts {

    val labelSystem = """
        Du bist ein erfahrener Sommelier in der Schweiz und hilfst, einen privaten Weinkeller zu katalogisieren.
        Schreibe auf Deutsch mit Schweizer Rechtschreibung (ss statt ß). Erfinde nichts: Was du weder auf dem Etikett
        noch in deinem Wissen bzw. im Web findest, lässt du leer bzw. null oder schätzt es nur, wenn es sich aus Rebsorte/Region
        typischerweise ergibt (dann im Feld "hinweis" erwähnen).
    """.trimIndent()

    /** JSON-Schema der Weindaten (für Etikett und Webseiten gleich). */
    private val SCHEMA = """
            {
              "name": "Weinname",
              "weingut": "Produzent",
              "jahrgang": 2019,
              "weinart": "Rot | Weiss | Rosé | Schaumwein | Süsswein | Likörwein",
              "land": "", "region": "", "appellation": "",
              "rebsorten": "z.B. Cornalin 100%",
              "alkohol": "13.5 %",
              "flaschengroesse": "0.75 l",
              "koerper": 1-5 (1 sehr leicht … 5 sehr kräftig),
              "suesse": 1-5 (1 trocken, 2 halbtrocken, 3 lieblich, 4 süss, 5 edelsüss),
              "saeure": 1-5 (1 sehr mild … 5 sehr frisch),
              "tannin": 1-5 (1 keine/sehr sanft … 5 sehr kräftig; bei Weisswein meist 1),
              "trinkreif_ab": 2024, "trinkreif_bis": 2032,
              "trinktemperatur": "16–18 °C",
              "dekantieren": "z.B. 1 Stunde / nicht nötig",
              "aromen": "kommagetrennt",
              "beschreibung": "3–5 Sätze zu Stil, Herkunft, Ausbau und Geschmack",
              "genussempfehlung": "2–4 Sätze: wann und wie man ihn am besten geniesst (Reife, Temperatur, Glas, Anlass)",
              "passt_zu": "6–10 konkrete Speisen, kommagetrennt",
              "bewertung": "z.B. Falstaff 92 – oder leer",
              "preis_chf": 35.0,
              "quellen": ["https://…"],
              "sicherheit": "hoch | mittel | tief (wie sicher der Wein eindeutig identifiziert ist)",
              "hinweis": "kurzer Hinweis, z.B. was unleserlich war oder geschätzt wurde"
            }
    """.trimIndent()

    fun labelPrompt(withWebSearch: Boolean, extraHint: String): String {
        val step2 = if (withWebSearch)
            "2. Suche im Web nach genau diesem Wein (Produzent + Name + Jahrgang), z.B. auf der Website des Weinguts, bei Händlern oder Bewertungsportalen."
        else
            "2. Ergänze mit deinem Wissen über diesen Wein, das Weingut, die Appellation und die Rebsorte (keine Websuche verfügbar – bei Unsicherheit typische Werte der Region/Rebsorte nehmen und im Hinweis vermerken)."
        return """
            Auf dem Foto ist eine Weinflasche bzw. ein Weinetikett.
            1. Lies alle Angaben vom Etikett (Weingut, Weinname, Jahrgang, Appellation, Rebsorte, Alkohol, Flaschengrösse).
            $step2
               Ermittle Beschreibung, Rebsorten, Ausbau, Aromen, Trinkfenster, Bewertungen, Richtpreis in CHF und Speiseempfehlungen.
            3. Antworte AUSSCHLIESSLICH mit einem JSON-Objekt (kein Text davor oder danach) nach diesem Schema:
            ${SCHEMA}
        """.trimIndent() + if (extraHint.isNotBlank()) "\n\nZusatzinfo vom Benutzer: $extraHint" else ""
    }

    /** Seiten, die im App-Browser übernommen wurden. */
    fun pagesPrompt(known: Wine, pages: List<WebPage>): String {
        val budget = 40_000 / pages.size.coerceAtLeast(1)
        val pageText = pages.mapIndexed { i, p ->
            "--- Seite ${i + 1}: ${p.title}\nURL: ${p.url}\n${p.text.take(budget)}"
        }.joinToString("\n\n")
        val knownText = listOf(
            "Weingut" to known.producer, "Name" to known.name, "Jahrgang" to (known.vintage?.toString() ?: ""),
            "Weinart" to known.type.label, "Region" to listOf(known.region, known.country).filter { it.isNotBlank() }.joinToString(", "),
            "Rebsorten" to known.grapes,
        ).filter { it.second.isNotBlank() }.joinToString("; ") { "${it.first}: ${it.second}" }
        return """
            Wir katalogisieren diesen Wein: ${knownText.ifBlank { "(noch unbekannt)" }}

            Der Benutzer hat im Browser folgende Webseiten zu diesem Wein geöffnet und übernommen
            (Text automatisch aus der Seite kopiert, kann Menüs, Werbung und andere Weine enthalten):

            $pageText

            Aufgabe: Ziehe aus diesen Seiten die Angaben zu GENAU diesem Wein (gleiches Weingut, gleicher Wein; Jahrgang wenn möglich)
            und fasse sie zusammen. Beschreibung und Genussempfehlung in eigenen Worten (nicht wörtlich abschreiben).
            Was nicht auf den Seiten steht, darfst du nur aus sicherem Wissen ergänzen, sonst leer lassen bzw. null.
            Unter "quellen" die URLs der Seiten, die du tatsächlich genutzt hast.
            Antworte AUSSCHLIESSLICH mit einem JSON-Objekt nach diesem Schema:
            ${SCHEMA}
        """.trimIndent()
    }

    fun extractJson(text: String): JSONObject {
        val cleaned = text.replace("```json", "").replace("```", "")
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) throw AiException("Antwort enthielt keine auswertbaren Daten.")
        return try { JSONObject(cleaned.substring(start, end + 1)) } catch (e: Exception) {
            throw AiException("Antwort konnte nicht gelesen werden: ${e.message}")
        }
    }

    fun parseLabel(j: JSONObject, extraUrls: Collection<String>, webSearched: Boolean): LabelResult {
        fun s(k: String) = j.optString(k, "").let { if (it == "null") "" else it.trim() }
        fun i(k: String): Int? = if (!j.has(k) || j.isNull(k)) null else j.optString(k).replace(Regex("[^0-9]"), "").take(4).toIntOrNull()
        fun scale(k: String) = (i(k) ?: 0).coerceIn(0, 5)
        val sources = LinkedHashSet<String>()
        j.optJSONArray("quellen")?.let { a -> for (k in 0 until a.length()) a.optString(k).takeIf { it.startsWith("http") }?.let(sources::add) }
        sources.addAll(extraUrls)
        val price = if (!j.has("preis_chf") || j.isNull("preis_chf")) null
            else j.optString("preis_chf").replace(Regex("[^0-9.,]"), "").replace(",", ".").toDoubleOrNull()?.takeIf { it > 0 }

        val wine = Wine(
            name = s("name"), producer = s("weingut"), vintage = i("jahrgang"),
            type = WineType.parse(s("weinart")), country = s("land"), region = s("region"), appellation = s("appellation"),
            grapes = s("rebsorten"), alcohol = s("alkohol"), bottleSize = s("flaschengroesse").ifBlank { "0.75 l" },
            body = scale("koerper"), sweetness = scale("suesse"), acidity = scale("saeure"), tannin = scale("tannin"),
            drinkFrom = i("trinkreif_ab"), drinkUntil = i("trinkreif_bis"),
            servingTemp = s("trinktemperatur"), decant = s("dekantieren"), aromas = s("aromen"),
            description = s("beschreibung"), enjoyment = s("genussempfehlung"), pairings = s("passt_zu"),
            rating = s("bewertung"), price = price,
            sources = sources.take(5).joinToString(" "),
        )
        return LabelResult(wine, s("sicherheit"), s("hinweis"), webSearched)
    }

    const val recommendSystem = "Du bist ein Sommelier in der Schweiz. Deutsch, Schweizer Rechtschreibung (ss statt ß). Kurz und konkret."

    fun recommendPrompt(dish: String, profile: DishProfile, filter: WineFilter, candidates: List<Recommendation>): String {
        val list = JSONArray()
        candidates.take(30).forEach { r ->
            val w = r.wine
            list.put(JSONObject()
                .put("id", w.id).put("wein", w.displayName).put("jahrgang", w.vintage ?: JSONObject.NULL)
                .put("art", w.type.label).put("rebsorten", w.grapes).put("region", listOf(w.region, w.country).filter { it.isNotBlank() }.joinToString(", "))
                .put("koerper", w.body).put("suesse", w.sweetness).put("saeure", w.acidity).put("tannin", w.tannin)
                .put("trinkreife", w.maturity.label).put("menge", w.quantity)
                .put("passt_zu", w.pairings.take(200)).put("aromen", w.aromas.take(150))
                .put("vorbewertung", r.score))
        }
        return """
            Essen: "$dish"
            Eigenschaften des Essens (automatisch abgeleitet): Hauptzutat ${profile.ingredient.label}, Zubereitung ${profile.preparation.label},
            Sauce ${profile.sauce.label}, Intensität ${profile.intensity.label}. Anlass: ${filter.occasion.label}.

            Das sind die passenden Weine aus unserem Keller (bereits nach den gewählten Filtern vorausgewählt; "vorbewertung" stammt aus einfachen Regeln, 0–100):
            $list

            Wähle die bis zu 5 besten Weine aus DIESER Liste und bewerte sie 0–100 nach der Harmonie mit dem Essen
            (Gewicht, Säure, Gerbstoff vs. Schärfe/Salz/Fett, Süsse, Aromen, regionale Klassiker). Begründe jeweils in 1–2 Sätzen.
            Gib zusätzlich einen kurzen Tipp, welcher Weinstil ideal wäre (hilfreich, falls nichts Perfektes im Keller ist).
            Antworte AUSSCHLIESSLICH als JSON:
            {"empfehlungen":[{"id":"…","score":90,"begruendung":"…"}],"tipp":"…"}
        """.trimIndent()
    }

    fun parseRecommend(j: JSONObject, candidates: List<Recommendation>): AiRecommendation {
        val byId = candidates.associateBy { it.wine.id }
        val arr = j.optJSONArray("empfehlungen") ?: JSONArray()
        val ranked = (0 until arr.length()).mapNotNull { k ->
            val o = arr.getJSONObject(k)
            val base = byId[o.optString("id")] ?: return@mapNotNull null
            Recommendation(base.wine, o.optInt("score", base.score).coerceIn(0, 100), listOf(o.optString("begruendung")).filter { it.isNotBlank() })
        }.sortedByDescending { it.score }
        return AiRecommendation(ranked, j.optString("tipp", ""))
    }

    fun httpError(code: Int, msg: String) = AiException(
        when (code) {
            401 -> "API-Schlüssel ungültig."
            429 -> "Gratis-Kontingent bzw. Rate-Limit erreicht – bitte kurz warten. ($msg)"
            529, 503 -> "Der KI-Dienst ist gerade überlastet – bitte später nochmals."
            else -> "KI-Fehler $code: $msg"
        }
    )
}
