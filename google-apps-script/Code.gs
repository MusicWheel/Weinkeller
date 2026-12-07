/**
 * Weinkeller – Google-Drive-Anbindung für die Android-App.
 *
 * Einrichtung (einmalig):
 *  1. https://script.google.com → Neues Projekt → diesen Code einfügen (alles ersetzen)
 *  2. Unten bei PASSWORT ein eigenes Passwort eintragen → Speichern
 *     (nur in der Zeile „const PASSWORT = …“, die Prüfung weiter unten NICHT ändern)
 *  3. Oben die Funktion „berechtigen“ wählen → Ausführen → alle Berechtigungen erlauben
 *  4. Bereitstellen → Neue Bereitstellung → Typ „Web-App“
 *       Ausführen als: Ich     Zugriff: Jeder
 *     → Bereitstellen → Zugriff autorisieren → URL der Web-App kopieren
 *  5. In der App unter Einstellungen → Google Drive: URL + Passwort eintragen
 *
 * Die Daten liegen in deinem Google Drive im Ordner „Weinkeller“:
 *   Weinkeller/Weinkeller.xlsx   (Datenbank, mit Excel oder Google Tabellen öffnen)
 *   Weinkeller/fotos/…jpg        (Etikettfotos)
 */

const PASSWORT = 'HIER-EIGENES-PASSWORT-EINTRAGEN';
const ORDNER = 'Weinkeller';

function doGet() {
  return out({ ok: true, info: 'Weinkeller-Server läuft. Die App spricht per POST mit diesem Script.' });
}

function doPost(e) {
  try {
    const req = JSON.parse(e.postData.contents);
    if (PASSWORT === 'HIER-EIGENES-PASSWORT-EINTRAGEN') return out({ ok: false, error: 'Im Script ist noch kein Passwort gesetzt.' });
    if (req.secret !== PASSWORT) return out({ ok: false, error: 'Falsches Passwort.' });
    switch (req.action) {
      case 'ping':   return out({ ok: true, owner: Session.getEffectiveUser().getEmail(), folder: rootFolder().getUrl() });
      case 'get':    return out(getFile(req.path));
      case 'put':    return out(putFile(req.path, req.data, req.rev));
      case 'delete': return out(deleteFile(req.path));
      default:       return out({ ok: false, error: 'Unbekannte Aktion: ' + req.action });
    }
  } catch (err) {
    return out({ ok: false, error: String(err && err.message || err) });
  }
}

// ------------------------------------------------------------------ Hilfsfunktionen

function out(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

function rootFolder() {
  const it = DriveApp.getRootFolder().getFoldersByName(ORDNER);
  return it.hasNext() ? it.next() : DriveApp.getRootFolder().createFolder(ORDNER);
}

/** "fotos/abc.jpg" → { folder: Weinkeller/fotos, name: "abc.jpg" } */
function resolve(path, create) {
  const parts = String(path || '').split('/').filter(function (p) { return p && p !== '..'; });
  if (parts.length === 0) throw new Error('Kein Dateipfad angegeben.');
  let folder = rootFolder();
  for (let i = 0; i < parts.length - 1; i++) {
    const it = folder.getFoldersByName(parts[i]);
    if (it.hasNext()) folder = it.next();
    else if (create) folder = folder.createFolder(parts[i]);
    else return null;
  }
  return { folder: folder, name: parts[parts.length - 1] };
}

function findFile(folder, name) {
  const it = folder.getFilesByName(name);
  return it.hasNext() ? it.next() : null;
}

/** Version = MD5 des Inhalts. Ändert sich bei jeder Änderung – auch wenn jemand die Datei in Excel speichert. */
function revOf(bytes) {
  return Utilities.computeDigest(Utilities.DigestAlgorithm.MD5, bytes)
    .map(function (b) { return ('0' + (b & 0xff).toString(16)).slice(-2); }).join('');
}

function mimeOf(name) {
  if (/\.jpe?g$/i.test(name)) return 'image/jpeg';
  if (/\.xlsx$/i.test(name)) return 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';
  return 'application/octet-stream';
}

// ------------------------------------------------------------------ Aktionen

function getFile(path) {
  const r = resolve(path, false);
  const f = r && findFile(r.folder, r.name);
  if (!f) return { ok: true, exists: false };
  const bytes = f.getBlob().getBytes();
  return { ok: true, exists: true, rev: revOf(bytes), data: Utilities.base64Encode(bytes) };
}

/**
 * Speichert eine Datei.
 * rev = null  → nur anlegen, wenn sie noch nicht existiert
 * rev = "*"   → immer überschreiben (Fotos)
 * rev = "…"   → nur überschreiben, wenn die Datei noch genau diese Version hat (sonst conflict)
 */
function putFile(path, data, rev) {
  const lock = LockService.getScriptLock();
  lock.waitLock(30000);
  try {
    const r = resolve(path, true);
    const bytes = Utilities.base64Decode(data);
    const mime = mimeOf(r.name);
    const f = findFile(r.folder, r.name);
    if (!f) {
      if (rev && rev !== '*') return { ok: false, conflict: true };
      r.folder.createFile(Utilities.newBlob(bytes, mime, r.name));
      return { ok: true, rev: revOf(bytes) };
    }
    if (rev !== '*' && rev !== revOf(f.getBlob().getBytes())) return { ok: false, conflict: true };

    // Neue Fassung anlegen, alte in den Papierkorb (dort 30 Tage als Sicherung wiederherstellbar).
    // Kommt ohne externe Google-Schnittstelle aus – nur der normale Drive-Zugriff wird gebraucht.
    r.folder.createFile(Utilities.newBlob(bytes, mime, r.name));
    f.setTrashed(true);
    return { ok: true, rev: revOf(bytes) };
  } finally {
    lock.releaseLock();
  }
}

function deleteFile(path) {
  const r = resolve(path, false);
  const f = r && findFile(r.folder, r.name);
  if (f) f.setTrashed(true);
  return { ok: true };
}

/**
 * Einmal im Editor ausführen (Auswahl „berechtigen“ → Ausführen): erteilt die Drive-Berechtigung
 * und legt den Ordner an.
 */
function berechtigen() {
  Logger.log('Berechtigungen ok, Ordner: ' + rootFolder().getUrl());
}

/** Alter Name, gleiche Funktion. */
function test() { berechtigen(); }

/** Fehlersuche: im Editor „diagnose“ wählen → Ausführen → Protokoll ansehen. */
function diagnose() {
  const log = [];
  try {
    const root = rootFolder(); log.push('1 Ordner ok: ' + root.getName());
    const r = resolve('fotos/diagnose-test.jpg', true); log.push('2 Unterordner fotos ok');
    const f = r.folder.createFile(Utilities.newBlob([1, 2, 3], 'image/jpeg', 'diagnose-test.jpg')); log.push('3 Foto anlegen ok');
    f.setTrashed(true); log.push('4 Foto löschen ok');
    const res = getFile('Weinkeller.xlsx'); log.push('5 Excel lesen ok, vorhanden: ' + res.exists);
    if (res.exists) {
      const p = putFile('Weinkeller.xlsx', res.data, res.rev); log.push('6 Excel schreiben: ' + JSON.stringify(p));
    }
  } catch (e) {
    log.push('FEHLER: ' + e.message);
  }
  Logger.log(log.join('\n'));
}
