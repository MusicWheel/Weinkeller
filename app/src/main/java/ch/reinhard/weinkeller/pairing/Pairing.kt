package ch.reinhard.weinkeller.pairing

import ch.reinhard.weinkeller.model.Maturity
import ch.reinhard.weinkeller.model.Wine
import ch.reinhard.weinkeller.model.WineType
import kotlin.math.abs
import kotlin.math.roundToInt

// ------------------------------------------------------------------ Filter

enum class MainIngredient(val label: String) {
    AUTO("automatisch erkennen"), FISCH("Fisch"), MEERESFRUECHTE("Meeresfrüchte"), GEFLUEGEL("Geflügel"),
    SCHWEIN("Schwein"), KALB("Kalb"), RIND("Rind"), LAMM("Lamm"), WILD("Wild"), PASTA("Pasta / Risotto"),
    PIZZA("Pizza / Flammkuchen"), KAESE("Käse / Fondue / Raclette"), VEGI("Vegetarisch / Gemüse"),
    ASIATISCH("Asiatisch / Curry"), DESSERT("Dessert"), APERO("Apéro / Snacks")
}

enum class Preparation(val label: String) {
    AUTO("automatisch"), ROH("roh / kalt"), GEDAEMPFT("gedämpft / pochiert"), GEBRATEN("gebraten"),
    GRILLIERT("grilliert"), GESCHMORT("geschmort / Ragout"), FRITTIERT("frittiert / paniert"), UEBERBACKEN("überbacken / Gratin")
}

enum class Sauce(val label: String) {
    AUTO("automatisch"), NEUTRAL("keine / neutral"), RAHM("Rahm / Butter"), TOMATE("Tomate"), ZITRUS("Zitrus / Kräuter"),
    JUS("dunkle Jus / Rotweinsauce"), SCHARF("scharf / pikant"), SUESSSAUER("süss-sauer"), PILZE("Pilze / Trüffel")
}

enum class Intensity(val label: String) { AUTO("automatisch"), LEICHT("leicht"), MITTEL("mittel"), KRAEFTIG("kräftig") }

enum class Occasion(val label: String) { ALLTAG("Alltag"), GAESTE("Gäste"), FEST("Festlich") }

data class DishInput(
    val text: String = "",
    val ingredient: MainIngredient = MainIngredient.AUTO,
    val preparation: Preparation = Preparation.AUTO,
    val sauce: Sauce = Sauce.AUTO,
    val intensity: Intensity = Intensity.AUTO,
)

/** Harte Filter auf die Weine im Keller. */
data class WineFilter(
    val types: Set<WineType> = emptySet(),        // leer = alle
    val maxSweetness: Int = 5,                    // 1 = nur trockene
    val minBody: Int = 0,
    val maxBody: Int = 5,
    val maxPrice: Double? = null,
    val country: String = "",
    val grape: String = "",
    val onlyReady: Boolean = false,               // nur trinkreife
    val onlyInStock: Boolean = true,
    val occasion: Occasion = Occasion.ALLTAG,
)

data class Recommendation(val wine: Wine, val score: Int, val reasons: List<String>)

/** Was die Regeln aus dem Essen ableiten (wird auch an die KI weitergegeben). */
data class DishProfile(
    val ingredient: MainIngredient,
    val preparation: Preparation,
    val sauce: Sauce,
    val intensity: Intensity,
    val typeWeights: Map<WineType, Double>,
    val body: Double,
    val acidity: Double,
    val maxTannin: Int,
    val sweetness: Int,
)

// ------------------------------------------------------------------ Regelwerk

object PairingEngine {

    private val ingredientWords: Map<MainIngredient, List<String>> = mapOf(
        MainIngredient.ASIATISCH to listOf("curry", "^thai", "sushi", "asiatisch", "chinesisch", "indisch", "^wok", "ramen", "^pho", "teriyaki", "dim sum", "pad thai", "tikka", "sashimi", "^bao", "japanisch", "koreanisch", "vietnamesisch"),
        MainIngredient.MEERESFRUECHTE to listOf("crevette", "garnele", "scampi", "muschel", "auster", "hummer", "languste", "tintenfisch", "calamar", "krabbe", "jakobsmuschel", "meeresfrücht", "vongole", "oktopus", "pulpo"),
        MainIngredient.FISCH to listOf("fisch", "lachs", "forelle", "egli", "zander", "dorade", "wolfsbarsch", "loup de mer", "thunfisch", "kabeljau", "felchen", "saibling", "seezunge", "^sole", "^hecht", "barsch", "heilbutt", "steinbutt", "sardine", "makrele", "rotbarsch", "fischstäbchen"),
        MainIngredient.GEFLUEGEL to listOf("^huhn", "poulet", "hähnchen", "hühner", "^ente", "^gans", "truthahn", "trute", "perlhuhn", "geflügel", "chicken", "^pute", "wachtel", "coq au vin"),
        MainIngredient.KALB to listOf("kalb", "geschnetzeltes", "zürcher", "saltimbocca", "ossobuco", "vitello", "wiener schnitzel"),
        MainIngredient.LAMM to listOf("lamm", "gigot", "lammrack", "lammkotelett"),
        MainIngredient.WILD to listOf("^reh", "hirsch", "wildschwein", "gams", "^hase", "fasan", "wildpfeffer", "rehrücken", "^wild"),
        MainIngredient.RIND to listOf("^rind", "steak", "entrecôte", "entrecote", "rindsfilet", "burger", "siedfleisch", "tatar", "roastbeef", "gulasch", "boeuf", "bœuf", "côte de boeuf", "hackfleisch", "rumpsteak", "tomahawk", "short rib"),
        MainIngredient.SCHWEIN to listOf("schwein", "kotelett", "speck", "bratwurst", "wurst", "schinken", "spareribs", "cervelat", "fleischkäse", "leberkäse", "pulled pork", "kassler", "rippli", "salsiz", "salami", "chorizo"),
        MainIngredient.PIZZA to listOf("pizza", "flammkuchen", "focaccia"),
        MainIngredient.PASTA to listOf("pasta", "spaghetti", "nudel", "lasagne", "risotto", "gnocchi", "ravioli", "tortellini", "penne", "tagliatelle", "älplermagronen", "spätzli", "maccheroni"),
        MainIngredient.KAESE to listOf("käse", "fondue", "raclette", "gruyère", "gruyere", "brie", "camembert", "gorgonzola", "roquefort", "vacherin", "^tomme", "appenzeller", "parmesan", "ziegenkäse", "chäs"),
        MainIngredient.DESSERT to listOf("dessert", "kuchen", "torte", "schokolade", "tiramisu", "crème brûlée", "creme brulee", "mousse", "glace", "^eis", "tarte", "meringue", "panna cotta", "strudel", "vermicelles", "sorbet", "biskuit", "^cake"),
        MainIngredient.APERO to listOf("apéro", "apero", "aperitif", "apéritif", "häppchen", "chips", "nüsse", "tapas", "oliven", "antipasti", "canapé", "blinis", "gougères"),
        MainIngredient.VEGI to listOf("gemüse", "vegetarisch", "vegan", "tofu", "salat", "spargel", "kürbis", "linsen", "falafel", "aubergine", "zucchetti", "zucchini", "ratatouille", "quiche", "rösti", "kartoffel"),
    )

    private val preparationWords = mapOf(
        Preparation.ROH to listOf("^roh", "tatar", "carpaccio", "sushi", "sashimi", "ceviche", "^kalt", "tartare"),
        Preparation.GEDAEMPFT to listOf("gedämpft", "pochiert", "gedünstet", "gekocht", "dampf"),
        Preparation.GRILLIERT to listOf("grill", "gegrillt", "barbecue", "bbq", "plancha", "smoker", "geräuchert"),
        Preparation.GEBRATEN to listOf("gebraten", "angebraten", "kurzgebraten", "pfanne", "sautiert", "^rosa"),
        Preparation.GESCHMORT to listOf("geschmort", "schmor", "ragout", "gulasch", "braten", "ossobuco", "civet", "coq au vin", "eintopf", "bourguignon", "brasato", "short rib"),
        Preparation.FRITTIERT to listOf("frittiert", "paniert", "schnitzel", "fish and chips", "tempura", "knusprig", "frites", "nuggets"),
        Preparation.UEBERBACKEN to listOf("überbacken", "gratin", "gratiniert", "lasagne", "auflauf", "moussaka"),
    )

    private val sauceWords = mapOf(
        Sauce.SCHARF to listOf("scharf", "chili", "pikant", "curry", "harissa", "jalapeño", "sriracha", "arrabbiata", "vindaloo"),
        Sauce.SUESSSAUER to listOf("süss-sauer", "süßsauer", "süsssauer", "teriyaki", "sweet", "honig", "glasiert", "orangensauce", "chutney"),
        Sauce.PILZE to listOf("pilz", "steinpilz", "trüffel", "morchel", "champignon", "eierschwämm", "funghi"),
        Sauce.JUS to listOf("^jus", "rotweinsauce", "bratensauce", "demi-glace", "sauce bordelaise", "portweinsauce", "pfeffersauce", "rotwein"),
        Sauce.RAHM to listOf("rahm", "sahne", "butter", "carbonara", "alfredo", "hollandaise", "béarnaise", "beurre", "crème", "käsesauce", "beurre blanc"),
        Sauce.TOMATE to listOf("tomate", "bolognese", "napoli", "pomodoro", "puttanesca", "ketchup", "marinara"),
        Sauce.ZITRUS to listOf("zitrone", "limette", "kräuter", "pesto", "salsa verde", "^dill", "gremolata", "vinaigrette", "zitrus"),
    )

    /** Stichwort-Treffer; "^wort" = nur am Wortanfang (verhindert z.B. "eis" in "Fleisch"). */
    private fun matches(t: String, word: String): Boolean =
        if (word.startsWith("^")) Regex("(^|[^\\p{L}])" + Regex.escape(word.substring(1))).containsMatchIn(t)
        else t.contains(word)

    private fun detect(text: String, map: Map<*, List<String>>): Any? {
        val t = text.lowercase()
        return map.entries.firstOrNull { (_, words) -> words.any { matches(t, it) } }?.key
    }

    fun profile(d: DishInput): DishProfile {
        val ingredient = if (d.ingredient != MainIngredient.AUTO) d.ingredient
            else detect(d.text, ingredientWords) as MainIngredient? ?: MainIngredient.VEGI
        val prep = if (d.preparation != Preparation.AUTO) d.preparation
            else detect(d.text, preparationWords) as Preparation? ?: Preparation.AUTO
        val sauce = if (d.sauce != Sauce.AUTO) d.sauce else detect(d.text, sauceWords) as Sauce? ?: Sauce.NEUTRAL

        val w = HashMap<WineType, Double>()
        var body: Double
        var acid: Double
        var maxTannin: Int
        var sweet = 1
        fun types(vararg p: Pair<WineType, Double>) = p.forEach { (k, v) -> w[k] = v }

        when (ingredient) {
            MainIngredient.FISCH -> { types(WineType.WEISS to 1.0, WineType.SCHAUM to .8, WineType.ROSE to .7, WineType.ROT to .2); body = 2.0; acid = 4.0; maxTannin = 2 }
            MainIngredient.MEERESFRUECHTE -> { types(WineType.WEISS to 1.0, WineType.SCHAUM to 1.0, WineType.ROSE to .6, WineType.ROT to .05); body = 2.0; acid = 4.5; maxTannin = 1 }
            MainIngredient.GEFLUEGEL -> { types(WineType.WEISS to .9, WineType.ROT to .75, WineType.ROSE to .7, WineType.SCHAUM to .5); body = 3.0; acid = 3.0; maxTannin = 3 }
            MainIngredient.SCHWEIN -> { types(WineType.ROT to .8, WineType.WEISS to .75, WineType.ROSE to .7, WineType.SCHAUM to .4); body = 3.0; acid = 3.0; maxTannin = 3 }
            MainIngredient.KALB -> { types(WineType.WEISS to .85, WineType.ROT to .8, WineType.ROSE to .5, WineType.SCHAUM to .4); body = 3.0; acid = 3.0; maxTannin = 3 }
            MainIngredient.RIND -> { types(WineType.ROT to 1.0, WineType.ROSE to .3, WineType.WEISS to .15); body = 4.0; acid = 3.0; maxTannin = 5 }
            MainIngredient.LAMM -> { types(WineType.ROT to 1.0, WineType.ROSE to .4, WineType.WEISS to .1); body = 4.0; acid = 3.0; maxTannin = 5 }
            MainIngredient.WILD -> { types(WineType.ROT to 1.0, WineType.ROSE to .15); body = 4.5; acid = 3.0; maxTannin = 5 }
            MainIngredient.PASTA -> { types(WineType.ROT to .8, WineType.WEISS to .75, WineType.ROSE to .65, WineType.SCHAUM to .3); body = 3.0; acid = 3.5; maxTannin = 3 }
            MainIngredient.PIZZA -> { types(WineType.ROT to .9, WineType.ROSE to .65, WineType.WEISS to .45, WineType.SCHAUM to .4); body = 3.0; acid = 4.0; maxTannin = 3 }
            MainIngredient.KAESE -> { types(WineType.WEISS to .9, WineType.ROT to .65, WineType.SUESS to .6, WineType.LIKOER to .5, WineType.SCHAUM to .4); body = 3.0; acid = 3.5; maxTannin = 3 }
            MainIngredient.VEGI -> { types(WineType.WEISS to .9, WineType.ROSE to .8, WineType.ROT to .55, WineType.SCHAUM to .55); body = 2.5; acid = 3.5; maxTannin = 2 }
            MainIngredient.ASIATISCH -> { types(WineType.WEISS to .95, WineType.ROSE to .75, WineType.SCHAUM to .6, WineType.ROT to .2); body = 2.5; acid = 3.5; maxTannin = 1; sweet = 2 }
            MainIngredient.DESSERT -> { types(WineType.SUESS to 1.0, WineType.LIKOER to .8, WineType.SCHAUM to .55); body = 3.0; acid = 3.5; maxTannin = 2; sweet = 4 }
            MainIngredient.APERO -> { types(WineType.SCHAUM to 1.0, WineType.WEISS to .85, WineType.ROSE to .75, WineType.ROT to .3); body = 2.0; acid = 4.0; maxTannin = 2 }
            MainIngredient.AUTO -> { types(WineType.WEISS to .7, WineType.ROT to .7, WineType.ROSE to .7); body = 3.0; acid = 3.0; maxTannin = 3 }
        }
        fun add(t: WineType, v: Double) { w[t] = ((w[t] ?: 0.0) + v).coerceIn(0.0, 1.0) }

        when (prep) {
            Preparation.ROH -> { body -= 1; acid += .5 }
            Preparation.GEDAEMPFT -> { body -= .7 }
            Preparation.GRILLIERT -> { body += .7; add(WineType.ROT, .15); maxTannin += 1 }
            Preparation.GESCHMORT -> { body += 1; add(WineType.ROT, .1); maxTannin += 1 }
            Preparation.FRITTIERT -> { acid += 1; add(WineType.SCHAUM, .3) }
            Preparation.UEBERBACKEN -> { body += .5 }
            else -> {}
        }
        when (sauce) {
            Sauce.RAHM -> { add(WineType.WEISS, .15); body += .5; acid = acid.coerceAtLeast(3.0) }
            Sauce.TOMATE -> { acid = acid.coerceAtLeast(4.0); add(WineType.ROT, .1) }
            Sauce.ZITRUS -> { acid = 4.5; add(WineType.WEISS, .15) }
            Sauce.JUS -> { add(WineType.ROT, .3); body += .8; maxTannin += 1 }
            Sauce.SCHARF -> { maxTannin = minOf(maxTannin, 2); sweet = maxOf(sweet, 2); add(WineType.ROT, -.2) }
            Sauce.SUESSSAUER -> { sweet = maxOf(sweet, 2) }
            Sauce.PILZE -> { add(WineType.ROT, .2); body = body.coerceAtLeast(3.0) }
            else -> {}
        }
        val intensity = if (d.intensity != Intensity.AUTO) d.intensity else when {
            body < 2.6 -> Intensity.LEICHT
            body > 3.6 -> Intensity.KRAEFTIG
            else -> Intensity.MITTEL
        }
        if (d.intensity == Intensity.LEICHT) body -= 1
        if (d.intensity == Intensity.KRAEFTIG) body += 1

        return DishProfile(ingredient, prep, sauce, intensity, w, body.coerceIn(1.0, 5.0), acid.coerceIn(1.0, 5.0), maxTannin.coerceIn(1, 5), sweet)
    }

    fun passes(w: Wine, f: WineFilter): Boolean {
        if (f.onlyInStock && w.quantity <= 0) return false
        if (f.types.isNotEmpty() && w.type !in f.types) return false
        if (w.sweetness > 0 && w.sweetness > f.maxSweetness) return false
        if (w.body > 0 && (w.body < f.minBody || w.body > f.maxBody)) return false
        if (f.maxPrice != null && w.price != null && w.price > f.maxPrice) return false
        if (f.country.isNotBlank() && !w.country.contains(f.country.trim(), true) && !w.region.contains(f.country.trim(), true)) return false
        if (f.grape.isNotBlank() && !w.grapes.contains(f.grape.trim(), true) && !w.name.contains(f.grape.trim(), true)) return false
        if (f.onlyReady && w.maturity !in setOf(Maturity.TRINKREIF, Maturity.BALD_TRINKEN, Maturity.UNBEKANNT)) return false
        return true
    }

    fun recommend(wines: List<Wine>, dish: DishInput, filter: WineFilter): Pair<DishProfile, List<Recommendation>> {
        val p = profile(dish)
        val dishWords = dish.text.lowercase().split(Regex("[^\\p{L}]+")).filter { it.length >= 4 }
        val ingredientLabel = p.ingredient.label.substringBefore(" ").lowercase()

        val recs = wines.filter { passes(it, filter) }.map { w ->
            val reasons = ArrayList<String>()
            var s = 0.0

            // Weinart (max 40)
            val tw = p.typeWeights[w.type] ?: if (w.type == WineType.UNBEKANNT) 0.4 else 0.0
            s += tw * 40
            if (tw >= .8) reasons += "${w.type.label} passt klassisch zu ${p.ingredient.label}"

            // Körper (max 20)
            if (w.body > 0) {
                val diff = abs(w.body - p.body)
                s += 20 * (1 - diff / 4).coerceAtLeast(0.0)
                if (diff <= .75) reasons += "Gewicht von Wein und Essen sind ausgewogen"
                else if (w.body > p.body + 1.5) reasons += "eher zu wuchtig für das Gericht"
                else if (w.body < p.body - 1.5) reasons += "eher zu leicht für das Gericht"
            } else s += 10

            // Säure (max 10)
            if (w.acidity > 0) {
                val diff = abs(w.acidity - p.acidity)
                s += 10 * (1 - diff / 4).coerceAtLeast(0.0)
                if (diff <= .75 && p.acidity >= 4) reasons += "frische Säure passt zu ${if (p.sauce == Sauce.TOMATE) "Tomate" else "diesem Gericht"}"
            } else s += 5

            // Tannin (Abzug)
            if (w.tannin > p.maxTannin) {
                s -= (w.tannin - p.maxTannin) * 8
                reasons += if (p.sauce == Sauce.SCHARF) "Gerbstoff verstärkt die Schärfe" else "Gerbstoff könnte das Essen dominieren"
            } else if (w.tannin >= 4 && p.body >= 4) {
                s += 5; reasons += "kräftiges Tannin harmoniert mit dem Fleisch"
            }

            // Süsse (max 10)
            if (p.sweetness >= 4) {
                if (w.sweetness >= p.sweetness) { s += 10; reasons += "Wein ist mindestens so süss wie das Dessert" }
                else if (w.sweetness in 1..2) { s -= 15; reasons += "zu trocken fürs Dessert" }
            } else if (p.sweetness == 2) {
                if (w.sweetness == 2) { s += 10; reasons += "Restsüsse mildert Schärfe/Süss-Sauer" } else if (w.sweetness == 1) s += 5
            } else {
                if (w.sweetness in 0..1) s += 10 else if (w.sweetness >= 3) s -= 10
            }

            // Hinweise aus der Websuche ("Passt zu") (max 20)
            val pairText = (w.pairings + " " + w.enjoyment).lowercase()
            val hits = dishWords.filter { pairText.contains(it.removeSuffix("en").removeSuffix("n")) }
            when {
                hits.isNotEmpty() -> { s += 20; reasons += "Empfehlung des Weins nennt „${hits.first()}“" }
                pairText.contains(ingredientLabel) -> { s += 12; reasons += "Empfehlung des Weins nennt ${p.ingredient.label}" }
            }

            // Trinkreife
            when (w.maturity) {
                Maturity.TRINKREIF -> s += 5
                Maturity.BALD_TRINKEN -> { s += 7; reasons += "sollte bald getrunken werden" }
                Maturity.ZU_JUNG -> { s -= 10; reasons += "noch jung – besser noch lagern" }
                Maturity.UEBER_ZENIT -> { s -= 5; reasons += "möglicherweise über dem Höhepunkt" }
                Maturity.UNBEKANNT -> {}
            }

            // Anlass
            val price = w.price
            if (price != null) when (filter.occasion) {
                Occasion.ALLTAG -> if (price > 40) s -= 5
                Occasion.GAESTE -> if (price in 20.0..80.0) s += 4
                Occasion.FEST -> if (price >= 40) { s += 8; reasons += "festlicher Wein für den Anlass" }
            }

            Recommendation(w, s.roundToInt().coerceIn(0, 100), reasons.distinct().take(4))
        }.sortedByDescending { it.score }
        return p to recs
    }
}
