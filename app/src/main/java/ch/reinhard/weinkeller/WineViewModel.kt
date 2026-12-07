package ch.reinhard.weinkeller

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ch.reinhard.weinkeller.ai.AiException
import ch.reinhard.weinkeller.ai.ClaudeClient
import ch.reinhard.weinkeller.ai.LabelResult
import ch.reinhard.weinkeller.ai.MistralClient
import ch.reinhard.weinkeller.ai.WineAi
import ch.reinhard.weinkeller.ai.WebPage
import ch.reinhard.weinkeller.data.ConflictException
import ch.reinhard.weinkeller.data.DriveStore
import ch.reinhard.weinkeller.data.NotLinkedException
import ch.reinhard.weinkeller.data.Settings
import ch.reinhard.weinkeller.data.WineDb
import ch.reinhard.weinkeller.data.WineRepository
import ch.reinhard.weinkeller.model.Wine
import ch.reinhard.weinkeller.pairing.DishInput
import ch.reinhard.weinkeller.pairing.DishProfile
import ch.reinhard.weinkeller.pairing.PairingEngine
import ch.reinhard.weinkeller.pairing.Recommendation
import ch.reinhard.weinkeller.pairing.WineFilter
import ch.reinhard.weinkeller.ui.ImageUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.UnknownHostException

data class PairingState(
    val dish: DishInput = DishInput(),
    val filter: WineFilter = WineFilter(),
    val useAi: Boolean = true,
    val running: Boolean = false,
    val profile: DishProfile? = null,
    val results: List<Recommendation> = emptyList(),
    val aiTip: String = "",
    val usedAi: Boolean = false,
    val searched: Boolean = false,
)

/** Entwurf beim Erfassen/Bearbeiten (überlebt Drehen des Handys). */
data class Draft(
    val wine: Wine = Wine(),
    val photo: ByteArray? = null,     // neu aufgenommenes Foto (noch nicht hochgeladen)
    val isNew: Boolean = true,
    val analyzing: Boolean = false,
    val labelInfo: String = "",
    val webPages: List<WebPage> = emptyList(),   // im App-Browser übernommene Seiten
)

class WineViewModel(app: Application) : AndroidViewModel(app) {

    val settings = Settings(app)
    private val drive = DriveStore(settings)
    private val repo = WineRepository(app, settings, drive)
    private val mistral = MistralClient(settings)
    private val claudeClient = ClaudeClient(settings)
    /** Aktuell gewählter KI-Anbieter (Einstellungen). */
    private val ai: WineAi get() = if (settings.aiProvider == Settings.PROVIDER_CLAUDE) claudeClient else mistral

    val db: StateFlow<WineDb> = repo.db

    val busy = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)
    /** Fehler – werden in einem Fenster mit vollem Text angezeigt (kopierbar). */
    val error = MutableStateFlow<String?>(null)
    val pairing = MutableStateFlow(PairingState())
    val draft = MutableStateFlow(Draft())
    val linked = MutableStateFlow(drive.isLinked)
    val account = MutableStateFlow("")

    val aiConfigured get() = ai.isConfigured
    val aiName get() = ai.name

    private fun explain(e: Throwable): String = when (e) {
        is NotLinkedException, is AiException, is ConflictException -> e.message ?: "Fehler"
        is UnknownHostException -> "Keine Internetverbindung."
        is IllegalStateException, is IllegalArgumentException -> e.message ?: "Fehler"
        else -> "Fehler: ${e.message ?: e.javaClass.simpleName}"
    }

    private fun launchBusy(block: suspend () -> Unit) {
        viewModelScope.launch {
            busy.value = true
            try { block() } catch (e: Throwable) { error.value = explain(e) } finally { busy.value = false }
        }
    }

    // ------------------------------------------------------------ Google Drive

    fun onResume() {
        if (drive.isLinked) refresh(silent = true)
    }

    /** Speichert URL + Passwort und prüft die Verbindung. */
    fun connectDrive(url: String, password: String) {
        settings.driveUrl = url
        settings.drivePassword = password
        linked.value = drive.isLinked
        if (!drive.isLinked) { message.value = "Bitte die Web-App-URL (https://…/exec) und das Passwort eintragen."; return }
        viewModelScope.launch {
            busy.value = true
            try {
                account.value = withContext(Dispatchers.IO) { drive.accountName() }
                message.value = "Google Drive verbunden (${account.value})."
                repo.refresh()
            } catch (e: Throwable) {
                error.value = explain(e)
            } finally { busy.value = false }
        }
    }

    fun disconnectDrive() {
        settings.drivePassword = ""
        linked.value = false
        account.value = ""
    }

    fun refresh(silent: Boolean = false) {
        if (!drive.isLinked) return
        viewModelScope.launch {
            busy.value = true
            try {
                repo.refresh()
                if (account.value.isBlank()) account.value = withContext(Dispatchers.IO) { runCatching { drive.accountName() }.getOrDefault("") }
            } catch (e: Throwable) {
                if (e is NotLinkedException) linked.value = false
                if (!silent || e is NotLinkedException) error.value = explain(e)
                else message.value = "Offline – zeige gespeicherte Daten."
            } finally { busy.value = false }
        }
    }

    // ------------------------------------------------------------ Erfassen / Bearbeiten

    fun startNewDraft() { draft.value = Draft() }

    fun startEditDraft(id: String) {
        val w = db.value.wines.firstOrNull { it.id == id } ?: return
        draft.value = Draft(wine = w, isNew = false)
    }

    fun updateDraft(transform: (Wine) -> Wine) { draft.value = draft.value.copy(wine = transform(draft.value.wine)) }

    fun setDraftPhoto(uri: Uri) {
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { ImageUtil.loadScaledJpeg(getApplication(), uri) }
                draft.value = draft.value.copy(photo = bytes)
            } catch (e: Throwable) { error.value = explain(e) }
        }
    }

    /** Etikett erkennen + Websuche. Übernimmt gefundene Daten, behält Menge/Lagerort/Notizen/Foto. */
    fun analyzeDraft(hint: String = "") {
        val d = draft.value
        viewModelScope.launch {
            draft.value = d.copy(analyzing = true, labelInfo = "")
            try {
                val bytes = d.photo ?: d.wine.photo.takeIf { it.isNotBlank() }?.let { repo.photoFile(it)?.readBytes() }
                    ?: throw IllegalStateException("Bitte zuerst ein Foto der Flasche machen.")
                val r: LabelResult = ai.analyzeLabel(bytes, hint)
                val cur = draft.value.wine
                val merged = r.wine.copy(
                    id = cur.id, quantity = cur.quantity, location = cur.location, notes = cur.notes, photo = cur.photo,
                    price = r.wine.price ?: cur.price,
                    createdBy = cur.createdBy, createdAt = cur.createdAt,
                )
                val info = buildString {
                    if (r.confidence.isNotBlank()) append("Erkennung: ${r.confidence}. ")
                    if (!r.webSearched) append("Daten aus dem Wissen der KI (ohne Websuche) – bitte kurz prüfen. ")
                    append(r.hint)
                }.trim()
                draft.value = draft.value.copy(wine = merged, analyzing = false, labelInfo = info)
            } catch (e: Throwable) {
                draft.value = draft.value.copy(analyzing = false)
                error.value = explain(e)
            }
        }
    }

    // ------------------------------------------------------------ Websuche im App-Browser

    fun addWebPage(url: String, title: String, text: String) {
        val clean = text.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n\\s*\\n+"), "\n").trim()
        if (clean.length < 80) { message.value = "Auf dieser Seite wurde kein Text gefunden."; return }
        val d = draft.value
        val pages = d.webPages.filter { it.url != url } + WebPage(url, title, clean.take(20_000))
        draft.value = d.copy(webPages = pages.takeLast(5))
        message.value = "Seite übernommen (${draft.value.webPages.size})."
    }

    fun clearWebPages() { draft.value = draft.value.copy(webPages = emptyList()) }

    /** Übernommene Seiten von der KI auswerten und in den Entwurf mischen. */
    fun enrichFromWeb() {
        val d = draft.value
        if (d.webPages.isEmpty()) return
        if (!ai.isConfigured) { message.value = "Zum Auswerten der Seiten einen KI-Schlüssel hinterlegen (Einstellungen)."; return }
        viewModelScope.launch {
            draft.value = d.copy(analyzing = true)
            try {
                val r = ai.extractFromPages(d.wine, d.webPages)
                val merged = draft.value.wine.mergeFrom(r.wine)
                val info = "Daten aus ${d.webPages.size} Webseite(n) übernommen. ${r.hint}".trim()
                draft.value = draft.value.copy(wine = merged, analyzing = false, labelInfo = info, webPages = emptyList())
            } catch (e: Throwable) {
                draft.value = draft.value.copy(analyzing = false)
                error.value = explain(e)
            }
        }
    }

    fun saveDraft(onDone: (String) -> Unit) {
        val d = draft.value
        if (settings.userName.isBlank()) { message.value = "Bitte zuerst in den Einstellungen deinen Namen eintragen."; return }
        launchBusy {
            var wine = d.wine
            if (d.photo != null) {
                val name = wine.id + "_" + System.currentTimeMillis() / 1000 + ".jpg"
                repo.uploadPhoto(name, d.photo)
                wine = wine.copy(photo = name)
            }
            if (d.isNew) repo.addWine(wine) else repo.updateWine(wine)
            message.value = if (d.isNew) "Im Weinregal gespeichert." else "Gespeichert."
            draft.value = Draft()
            onDone(wine.id)
        }
    }

    fun changeQuantity(id: String, delta: Int) = launchBusy {
        repo.changeQuantity(id, delta)
        if (delta < 0) message.value = "Zum Wohl! Bestand aktualisiert."
    }

    fun delete(id: String, onDone: () -> Unit) = launchBusy {
        repo.deleteWine(id)
        message.value = "Wein gelöscht."
        onDone()
    }

    suspend fun photoFile(name: String): File? = repo.photoFile(name)

    // ------------------------------------------------------------ Essen & Wein

    fun updatePairing(transform: (PairingState) -> PairingState) { pairing.value = transform(pairing.value) }

    fun findWine() {
        val st = pairing.value
        if (st.dish.text.isBlank()) { message.value = "Bitte ein Essen eingeben."; return }
        viewModelScope.launch {
            pairing.value = st.copy(running = true, results = emptyList(), aiTip = "", usedAi = false)
            val (profile, local) = withContext(Dispatchers.Default) { PairingEngine.recommend(db.value.wines, st.dish, st.filter) }
            var results = local.take(10)
            var tip = ""
            var usedAi = false
            if (st.useAi && ai.isConfigured && local.isNotEmpty()) {
                try {
                    val res = ai.recommend(st.dish.text, profile, st.filter, local)
                    if (res.ranked.isNotEmpty()) {
                        results = res.ranked
                        usedAi = true
                    }
                    tip = res.tip
                } catch (e: Throwable) {
                    message.value = explain(e) + " – zeige Empfehlung nach Regeln."  // kein Fenster: Ergebnis kommt trotzdem
                }
            }
            pairing.value = pairing.value.copy(running = false, profile = profile, results = results, aiTip = tip, usedAi = usedAi, searched = true)
        }
    }

    // ------------------------------------------------------------ Einstellungen

    fun testAi() = launchBusy { message.value = "${ai.name} antwortet: " + ai.test() }
}
