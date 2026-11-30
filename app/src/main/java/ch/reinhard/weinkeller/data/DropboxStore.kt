package ch.reinhard.weinkeller.data

import android.content.Context
import ch.reinhard.weinkeller.BuildConfig
import com.dropbox.core.DbxRequestConfig
import com.dropbox.core.InvalidAccessTokenException
import com.dropbox.core.android.Auth
import com.dropbox.core.oauth.DbxCredential
import com.dropbox.core.v2.DbxClientV2
import com.dropbox.core.v2.files.DeleteErrorException
import com.dropbox.core.v2.files.DownloadErrorException
import com.dropbox.core.v2.files.UploadErrorException
import com.dropbox.core.v2.files.WriteMode
import java.io.ByteArrayOutputStream

class ConflictException : Exception("Die Datei wurde inzwischen von jemand anderem geändert.")
class NotLinkedException : Exception("Dropbox ist nicht verbunden. Bitte in den Einstellungen anmelden.")

/** Dünne Hülle um das Dropbox-SDK. Alle Methoden blockieren → nur aus Dispatchers.IO aufrufen. */
class DropboxStore(private val context: Context, private val settings: Settings) {

    private val config = DbxRequestConfig.newBuilder("Weinkeller-Android/1.0").build()
    private var cachedClient: DbxClientV2? = null

    val appKeyConfigured: Boolean get() = BuildConfig.DROPBOX_APP_KEY.isNotBlank() && BuildConfig.DROPBOX_APP_KEY != "MISSING_APP_KEY"
    val isLinked: Boolean get() = settings.dropboxCredential != null

    /** [activity] = aktuelle Activity (die Anmeldung öffnet die Dropbox-App bzw. den Browser). */
    fun startLogin(activity: Context) {
        settings.dropboxLoginPending = true
        Auth.startOAuth2PKCE(
            activity, BuildConfig.DROPBOX_APP_KEY, config,
            listOf("account_info.read", "files.metadata.read", "files.content.read", "files.content.write")
        )
    }

    /** In onResume aufrufen: übernimmt das Ergebnis der Anmeldung. */
    fun finishLoginIfPending(): Boolean {
        if (!settings.dropboxLoginPending) return false
        val cred = Auth.getDbxCredential() ?: return false
        settings.dropboxLoginPending = false
        settings.dropboxCredential = DbxCredential.Writer.writeToString(cred)
        cachedClient = null
        return true
    }

    fun logout() {
        settings.dropboxCredential = null
        settings.dropboxLoginPending = false
        settings.cachedRev = null
        cachedClient = null
    }

    private fun client(): DbxClientV2 {
        cachedClient?.let { return it }
        val json = settings.dropboxCredential ?: throw NotLinkedException()
        // Der Client erneuert das Access-Token mit dem Refresh-Token selbständig.
        val c = DbxClientV2(config, DbxCredential.Reader.readFully(json))
        cachedClient = c
        return c
    }

    private inline fun <T> guarded(block: (DbxClientV2) -> T): T = try {
        block(client())
    } catch (e: InvalidAccessTokenException) {
        logout()
        throw NotLinkedException()
    }

    fun accountName(): String = guarded { it.users().currentAccount.name.displayName }

    /** Lädt eine Datei. null, wenn sie nicht existiert. */
    fun download(path: String): Pair<ByteArray, String>? = guarded { c ->
        try {
            val out = ByteArrayOutputStream()
            val meta = c.files().download(path).download(out)
            out.toByteArray() to meta.rev
        } catch (e: DownloadErrorException) {
            if (e.errorValue.isPath && e.errorValue.pathValue.isNotFound) null else throw e
        }
    }

    /**
     * Lädt hoch. Mit [rev] nur, wenn die Datei in der Dropbox noch genau diese Version hat
     * (Schutz, falls jemand anders zwischenzeitlich gespeichert hat). Ohne rev: neue Datei.
     * Liefert die neue rev.
     */
    fun upload(path: String, bytes: ByteArray, rev: String?): String = guarded { c ->
        try {
            val mode = if (rev == null) WriteMode.ADD else WriteMode.update(rev)
            c.files().uploadBuilder(path).withMode(mode).withAutorename(false).withMute(true)
                .uploadAndFinish(bytes.inputStream()).rev
        } catch (e: UploadErrorException) {
            if (e.errorValue.isPath && e.errorValue.pathValue.reason.isConflict) throw ConflictException() else throw e
        }
    }

    fun overwrite(path: String, bytes: ByteArray) = guarded { c ->
        c.files().uploadBuilder(path).withMode(WriteMode.OVERWRITE).withMute(true).uploadAndFinish(bytes.inputStream())
        Unit
    }

    fun delete(path: String) = guarded { c ->
        try {
            c.files().deleteV2(path)
        } catch (_: DeleteErrorException) {
            // existiert nicht mehr – egal
        }
        Unit
    }
}
