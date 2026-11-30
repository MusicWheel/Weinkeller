package ch.reinhard.weinkeller.data

import android.content.Context
import ch.reinhard.weinkeller.model.LogEntry
import ch.reinhard.weinkeller.model.Wine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Datenbank = eine Excel-Datei in der Dropbox.
 *
 * Mehrbenutzer-Strategie ("optimistisches Sperren"):
 * Vor jeder Änderung wird die aktuelle Datei geladen, die Änderung angewendet und mit der
 * Dropbox-Revision zurückgeschrieben. Hat jemand anders dazwischen gespeichert, lehnt Dropbox
 * ab – dann wird automatisch neu geladen und die Änderung erneut angewendet. So geht keine
 * Änderung verloren, auch wenn zwei Personen kurz nacheinander speichern.
 *
 * Eine lokale Kopie erlaubt das Anschauen des Weinregals auch ohne Internet.
 */
class WineRepository(context: Context, private val settings: Settings, val dropbox: DropboxStore) {

    private val cacheFile = File(context.filesDir, "weinkeller-cache.xlsx")
    private val photoDir = File(context.filesDir, "photos").apply { mkdirs() }
    private val mutex = Mutex()

    private val _db = MutableStateFlow(loadCache())
    val db: StateFlow<WineDb> = _db

    private val workbookPath get() = settings.dropboxFolder + "/Weinkeller.xlsx"
    private fun photoPath(name: String) = settings.dropboxFolder + "/fotos/" + name

    private fun loadCache(): WineDb = try {
        if (cacheFile.exists()) WineWorkbook.decode(cacheFile.readBytes()) else WineDb()
    } catch (_: Exception) { WineDb() }

    private fun storeCache(bytes: ByteArray, rev: String, db: WineDb) {
        cacheFile.writeBytes(bytes)
        settings.cachedRev = rev
        settings.lastSync = System.currentTimeMillis()
        _db.value = db
    }

    /** Neueste Version aus der Dropbox holen (legt die Datei beim ersten Mal an). */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        mutex.withLock { fetchLatest() }
    }

    private fun fetchLatest(): Pair<WineDb, String> {
        val remote = dropbox.download(workbookPath)
        if (remote == null) {
            val empty = WineDb()
            val bytes = WineWorkbook.encode(empty)
            val rev = try {
                dropbox.upload(workbookPath, bytes, null)
            } catch (e: ConflictException) {
                // jemand anders hat sie gerade angelegt
                return fetchLatest()
            }
            storeCache(bytes, rev, empty)
            return empty to rev
        }
        val (bytes, rev) = remote
        val db = WineWorkbook.decode(bytes)
        storeCache(bytes, rev, db)
        return db to rev
    }

    /** Änderung sicher anwenden (siehe Klassenbeschreibung). */
    suspend fun mutate(change: (WineDb) -> WineDb): WineDb = withContext(Dispatchers.IO) {
        mutex.withLock {
            var lastError: Exception? = null
            repeat(4) {
                val (current, rev) = fetchLatest()
                val updated = change(current)
                val bytes = WineWorkbook.encode(updated)
                try {
                    val newRev = dropbox.upload(workbookPath, bytes, rev)
                    storeCache(bytes, newRev, updated)
                    return@withContext updated
                } catch (e: ConflictException) {
                    lastError = e
                }
            }
            throw lastError ?: IllegalStateException("Speichern fehlgeschlagen")
        }
    }

    // ------------------------------------------------------------ Wein-Operationen

    private fun now() = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    private val user get() = settings.userName.ifBlank { "unbekannt" }

    private fun WineDb.withLog(action: String, w: Wine, delta: Int) =
        copy(log = log + LogEntry(now(), user, action, w.id, w.displayName + (w.vintage?.let { " $it" } ?: ""), delta))

    suspend fun addWine(wine: Wine): Wine {
        val stamped = wine.copy(createdBy = user, createdAt = now(), updatedBy = user, updatedAt = now())
        mutate { db -> db.copy(wines = db.wines + stamped).withLog("Neu erfasst", stamped, stamped.quantity) }
        return stamped
    }

    suspend fun updateWine(wine: Wine) {
        mutate { db ->
            val old = db.wines.firstOrNull { it.id == wine.id } ?: throw IllegalStateException("Wein wurde inzwischen gelöscht.")
            val stamped = wine.copy(updatedBy = user, updatedAt = now())
            val delta = stamped.quantity - old.quantity
            val d = db.copy(wines = db.wines.map { if (it.id == wine.id) stamped else it })
            if (delta != 0) d.withLog("Menge angepasst", stamped, delta) else d.withLog("Bearbeitet", stamped, 0)
        }
    }

    /** Menge relativ ändern (z.B. −1 = Flasche getrunken). Arbeitet auf dem neuesten Stand der Datei. */
    suspend fun changeQuantity(id: String, delta: Int) {
        mutate { db ->
            val old = db.wines.firstOrNull { it.id == id } ?: throw IllegalStateException("Wein wurde inzwischen gelöscht.")
            val updated = old.copy(quantity = (old.quantity + delta).coerceAtLeast(0), updatedBy = user, updatedAt = now())
            db.copy(wines = db.wines.map { if (it.id == id) updated else it })
                .withLog(if (delta < 0) "Entnommen" else "Hinzugefügt", updated, updated.quantity - old.quantity)
        }
    }

    suspend fun deleteWine(id: String) {
        var photo: String? = null
        mutate { db ->
            val old = db.wines.firstOrNull { it.id == id } ?: return@mutate db
            photo = old.photo
            db.copy(wines = db.wines.filter { it.id != id }, extras = db.extras - id).withLog("Gelöscht", old, -old.quantity)
        }
        photo?.takeIf { it.isNotBlank() }?.let { name ->
            withContext(Dispatchers.IO) {
                runCatching { dropbox.delete(photoPath(name)) }
                File(photoDir, name).delete()
            }
        }
    }

    // ------------------------------------------------------------ Fotos

    suspend fun uploadPhoto(name: String, jpeg: ByteArray) = withContext(Dispatchers.IO) {
        File(photoDir, name).writeBytes(jpeg)
        dropbox.overwrite(photoPath(name), jpeg)
    }

    /** Lokale Datei des Fotos; lädt es bei Bedarf aus der Dropbox. */
    suspend fun photoFile(name: String): File? = withContext(Dispatchers.IO) {
        if (name.isBlank()) return@withContext null
        val f = File(photoDir, name)
        if (f.exists() && f.length() > 0) return@withContext f
        try {
            dropbox.download(photoPath(name))?.let { (bytes, _) -> f.writeBytes(bytes); f }
        } catch (_: Exception) { null }
    }
}
