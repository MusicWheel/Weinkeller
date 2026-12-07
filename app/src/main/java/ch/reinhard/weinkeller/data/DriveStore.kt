package ch.reinhard.weinkeller.data

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ConflictException : Exception("Die Datei wurde inzwischen von jemand anderem geändert.")
class NotLinkedException : Exception("Google Drive ist nicht eingerichtet. Bitte in den Einstellungen Web-App-URL und Passwort eintragen.")

/**
 * Google Drive über das Apps Script (google-apps-script/Code.gs), das im Google-Konto des
 * Besitzers als Web-App läuft. Die App braucht dadurch keine Google-Anmeldung.
 * Pfade sind relativ zum Drive-Ordner "Weinkeller", z.B. "Weinkeller.xlsx" oder "fotos/x.jpg".
 * Alle Methoden blockieren → nur aus Dispatchers.IO aufrufen.
 */
class DriveStore(private val settings: Settings) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)          // Apps Script antwortet mit Weiterleitung auf googleusercontent.com
        .followSslRedirects(true)
        .build()

    val isLinked: Boolean get() = settings.driveUrl.startsWith("https://") && settings.drivePassword.isNotBlank()

    /** Häufiger Fehler: Test-URL (/dev) statt Bereitstellungs-URL (/exec). */
    val urlLooksWrong: Boolean get() = settings.driveUrl.trimEnd('/').endsWith("/dev")

    private fun call(action: String, fill: JSONObject.() -> Unit = {}): JSONObject {
        if (!isLinked) throw NotLinkedException()
        if (urlLooksWrong) throw IllegalStateException("Die URL endet auf /dev (Test-URL). Bitte die Bereitstellungs-URL verwenden, die auf /exec endet.")
        val body = JSONObject().put("action", action).put("secret", settings.drivePassword).apply(fill)
        val req = Request.Builder()
            .url(settings.driveUrl)
            .post(body.toString().toRequestBody("text/plain; charset=utf-8".toMediaType()))
            .build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException(
                when {
                    resp.code == 401 || resp.code == 403 ->
                        "Google verlangt eine Anmeldung (Fehler ${resp.code}). Im Script unter Bereitstellen → Bereitstellungen verwalten " +
                            "den Zugriff auf „Jeder“ stellen (nicht „Jeder mit Google-Konto“) und als neue Version bereitstellen. " +
                            "Die URL muss auf /exec enden, nicht auf /dev."
                    resp.code == 404 -> "Web-App nicht gefunden (Fehler 404). URL prüfen – sie muss auf /exec enden."
                    else -> "Google Drive antwortet mit Fehler ${resp.code}. URL der Web-App prüfen."
                }
            )
            val json = try { JSONObject(text) } catch (_: Exception) {
                throw IllegalStateException(
                    if (text.contains("<html", true)) "Keine gültige Antwort vom Script. Ist die Web-App mit Zugriff „Jeder“ bereitgestellt?"
                    else "Ungültige Antwort von Google Drive."
                )
            }
            if (json.optBoolean("conflict")) throw ConflictException()
            if (!json.optBoolean("ok")) {
                val what = when (action) { "put" -> "Speichern"; "get" -> "Laden"; "delete" -> "Löschen"; else -> "Verbinden" }
                val path = body.optString("path").ifBlank { null }?.let { " ($it)" } ?: ""
                throw IllegalStateException("Google Drive – $what$path:\n" + json.optString("error").ifBlank { "Unbekannter Fehler." })
            }
            return json
        }
    }

    /** Prüft die Verbindung; liefert das Google-Konto, in dem die Daten liegen. */
    fun accountName(): String = call("ping").optString("owner")

    /** Lädt eine Datei. null, wenn sie nicht existiert. */
    fun download(path: String): Pair<ByteArray, String>? {
        val j = call("get") { put("path", path) }
        if (!j.optBoolean("exists")) return null
        return Base64.decode(j.getString("data"), Base64.DEFAULT) to j.getString("rev")
    }

    /**
     * Lädt hoch. Mit [rev] nur, wenn die Datei noch genau diese Version hat (sonst [ConflictException]).
     * Ohne rev: nur neu anlegen. Liefert die neue Version.
     */
    fun upload(path: String, bytes: ByteArray, rev: String?): String {
        val j = call("put") {
            put("path", path)
            put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
            put("rev", rev ?: JSONObject.NULL)
        }
        return j.getString("rev")
    }

    fun overwrite(path: String, bytes: ByteArray) {
        upload(path, bytes, "*")
    }

    fun delete(path: String) {
        call("delete") { put("path", path) }
    }
}
