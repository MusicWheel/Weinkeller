package ch.reinhard.weinkeller.data

import android.content.Context

/** Geräte-lokale Einstellungen (jede Person auf ihrem eigenen Handy). */
class Settings(context: Context) {
    private val p = context.getSharedPreferences("weinkeller", Context.MODE_PRIVATE)

    var userName: String
        get() = p.getString("userName", "") ?: ""
        set(v) = p.edit().putString("userName", v.trim()).apply()

    var dropboxCredential: String?
        get() = p.getString("dbxCredential", null)
        set(v) = p.edit().putString("dbxCredential", v).apply()

    var dropboxLoginPending: Boolean
        get() = p.getBoolean("dbxLoginPending", false)
        set(v) = p.edit().putBoolean("dbxLoginPending", v).apply()

    /** Ordner in der Dropbox, z.B. "/Weinkeller" (bei geteiltem Ordner ggf. anders benannt). */
    var dropboxFolder: String
        get() = p.getString("dbxFolder", DEFAULT_FOLDER) ?: DEFAULT_FOLDER
        set(v) {
            val clean = "/" + v.trim().trim('/').ifBlank { DEFAULT_FOLDER.trim('/') }
            p.edit().putString("dbxFolder", clean).apply()
        }

    var claudeApiKey: String
        get() = p.getString("claudeKey", "") ?: ""
        set(v) = p.edit().putString("claudeKey", v.trim()).apply()

    var claudeModel: String
        get() = p.getString("claudeModel", DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(v) = p.edit().putString("claudeModel", v.trim().ifBlank { DEFAULT_MODEL }).apply()

    /** "mistral" (gratis, Standard) oder "claude" (kostenpflichtig). */
    var aiProvider: String
        get() = p.getString("aiProvider", PROVIDER_MISTRAL) ?: PROVIDER_MISTRAL
        set(v) = p.edit().putString("aiProvider", v).apply()

    var mistralApiKey: String
        get() = p.getString("mistralKey", "") ?: ""
        set(v) = p.edit().putString("mistralKey", v.trim()).apply()

    var mistralModel: String
        get() = p.getString("mistralModel", DEFAULT_MISTRAL_MODEL) ?: DEFAULT_MISTRAL_MODEL
        set(v) = p.edit().putString("mistralModel", v.trim().ifBlank { DEFAULT_MISTRAL_MODEL }).apply()

    var cachedRev: String?
        get() = p.getString("cachedRev", null)
        set(v) = p.edit().putString("cachedRev", v).apply()

    var lastSync: Long
        get() = p.getLong("lastSync", 0)
        set(v) = p.edit().putLong("lastSync", v).apply()

    companion object {
        const val DEFAULT_FOLDER = "/Weinkeller"
        const val DEFAULT_MODEL = "claude-sonnet-5-5"
        const val DEFAULT_MISTRAL_MODEL = "mistral-small-latest"   // kann Bilder lesen, im Gratis-Plan enthalten
        const val PROVIDER_MISTRAL = "mistral"
        const val PROVIDER_CLAUDE = "claude"
    }
}
