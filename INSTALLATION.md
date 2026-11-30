# Weinkeller – Installation auf Android (Schritt für Schritt)

Dauer: ca. 30 Minuten, einmalig. Du brauchst: GitHub-Konto, Dropbox-Konto, PC, die Android-Handys.

---

## Schritt 1 – Dropbox App-Key holen (5 Min.)
1. <https://www.dropbox.com/developers/apps> → **Create app**
2. **Scoped access** → **Full Dropbox** → Name z.B. `Weinkeller-Reinhard` → **Create app**
3. Tab **Permissions**: ankreuzen `account_info.read`, `files.metadata.read`, `files.content.read`, `files.content.write` → unten **Submit**
4. Tab **Settings**:
   * **App key** kopieren und notieren (z.B. `abc123xyz456`). Das App secret wird nicht gebraucht.
   * Bei „Development users“ auf **Enable additional users** klicken, damit sich auch die anderen Personen anmelden können

## Schritt 2 – Code zu GitHub (10 Min.)
1. Auf <https://github.com/new> ein **privates** Repository namens `Weinkeller` anlegen (leer lassen, kein README)
2. ZIP entpacken, im Ordner `Weinkeller` ein Terminal öffnen (Git ist im ZIP schon vorbereitet):
   ```
   git remote add origin https://github.com/DEIN-NAME/Weinkeller.git
   git push -u origin main
   ```
   *Ohne Git:* im neuen Repository „uploading an existing file“ wählen und **den Inhalt** des Ordners hineinziehen. Achtung: Der versteckte Ordner `.github` muss mit (unter Windows/Mac ggf. sichtbar machen), sonst wird nichts gebaut.
3. Im Repository: **Settings → Secrets and variables → Actions → New repository secret**
   * Name: `DROPBOX_APP_KEY`
   * Secret: der App key aus Schritt 1

## Schritt 3 – APK bauen lassen (ca. 5–8 Min. warten)
1. Tab **Actions** → links „Android APK bauen“ → **Run workflow** (oder läuft nach dem Push schon)
2. Wenn der Lauf grün ✓ ist: Lauf anklicken → unten bei **Artifacts** → `Weinkeller-apk` herunterladen
3. Die ZIP-Datei entpacken → darin liegt `Weinkeller-1.0.X.apk`
   *Rot ✗?* Lauf öffnen, Fehlermeldung kopieren und mir schicken – ich korrigiere den Code.

## Schritt 4 – Auf den Handys installieren
1. APK aufs Handy bringen (z.B. in die Dropbox legen, per E-Mail oder WhatsApp an sich selbst schicken)
2. Auf dem Handy die APK antippen
3. Android fragt nach **„Installation aus unbekannten Quellen“** → für die App, mit der du die Datei geöffnet hast (Dropbox, Dateien, Chrome …), **erlauben**
4. **Installieren** → Play Protect kann warnen, weil die App nicht aus dem Play Store kommt → **Trotzdem installieren**

## Schritt 5 – Gratis-KI-Schlüssel (Mistral, 5 Min.)
1. <https://console.mistral.ai> → Konto anlegen → **Subscription** → Plan **„Experiment“** (gratis) aktivieren
2. **API Keys** → **Create new key** → Schlüssel kopieren (wird nur einmal angezeigt; am besten in die Notizen legen, damit ihn die anderen Personen auch eintragen können)

## Schritt 6 – App einrichten (auf jedem Handy)
1. App öffnen → **Einstellungen**
2. **Dein Name** eintragen
3. **Mit Dropbox verbinden** → im Browser/der Dropbox-App anmelden und erlauben → zurück in der App steht „Verbunden“
4. Bei **mehreren Dropbox-Konten**: Die erste Person startet die App einmal, dann entsteht in ihrer Dropbox der Ordner `Weinkeller`. Diesen Ordner in Dropbox mit den anderen **teilen**. Bei den anderen in der App unter „Ordner in der Dropbox“ den Namen eintragen, unter dem der geteilte Ordner bei ihnen erscheint (meist auch `/Weinkeller`) → **Ordner übernehmen**
5. **Anbieter: Mistral (gratis)** → Schlüssel einfügen → **Verbindung testen** → „Mistral antwortet: Prost“

Fertig! → Weinregal → **＋ Flasche** → Foto → Etikett wird erkannt → „Im Browser suchen“ → Seiten übernehmen → Auswerten → Speichern.

---

## Updates
Wenn ich am Code etwas ändere: neue Dateien ins Repository (`git pull`/`push` oder hochladen) → Actions baut automatisch eine neue APK mit höherer Versionsnummer → einfach über die alte installieren. Die Daten bleiben erhalten (liegen ja in der Dropbox).

## Hinweise
* Der Signaturschlüssel (`app/weinkeller.keystore`) liegt im Repository. Das ist für eine private Familien-App in einem **privaten** Repository in Ordnung. Repository also nicht öffentlich machen.
* Den Dropbox App-Key kann man nicht nachträglich in der App ändern; er ist in die APK eingebaut. Ändert er sich, Secret anpassen und neu bauen lassen.
