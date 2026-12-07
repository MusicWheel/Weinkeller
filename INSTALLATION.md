# Weinkeller – Installation auf Android (Schritt für Schritt)

Du brauchst: dein Google-Konto (für Google Drive), die Android-Handys, ca. 20 Minuten.

---

## Schritt 1 – Google-Drive-Anbindung einrichten (einmalig, nur du, ca. 10 Min.)
Die App spricht über ein kleines Script mit deinem Google Drive. Das Script läuft in deinem Google-Konto; die Daten liegen in deinem Drive im Ordner **Weinkeller**.

1. Am PC <https://script.google.com> öffnen (mit deinem Google-Konto) → **Neues Projekt**
2. Oben links den Projektnamen auf **Weinkeller** ändern
3. Den gesamten Inhalt von `Code.gs` löschen und den Code aus der Datei **`google-apps-script/Code.gs`** (im Repository bzw. ZIP) einfügen
4. **Nur** in der Zeile `const PASSWORT = 'HIER-EIGENES-PASSWORT-EINTRAGEN';` ein eigenes Passwort eintragen (die Prüfzeile weiter unten mit demselben Platzhalter-Text unverändert lassen), z.B. `const PASSWORT = 'Cornalin-2026-xyz';` → **Speichern** (Disketten-Symbol)
5. Oben in der Auswahl die Funktion **berechtigen** wählen → **Ausführen** → Google fragt nach Berechtigungen:
   * **Berechtigungen prüfen** → dein Konto wählen
   * Bei „Google hat diese App nicht überprüft“: **Erweitert** → **Zu Weinkeller wechseln (unsicher)** – das ist normal, weil du das Script selbst geschrieben hast
   * **Zulassen**
   → Im Drive ist jetzt der Ordner **Weinkeller** angelegt
6. Oben rechts **Bereitstellen → Neue Bereitstellung**
   * Zahnrad bei „Typ auswählen“ → **Web-App**
   * Beschreibung: `Weinkeller`
   * **Ausführen als: Ich**
   * **Zugriff: Jeder**
   * **Bereitstellen** → die **URL der Web-App** kopieren (endet auf `/exec`)
7. URL und Passwort z.B. in deinen Notizen ablegen – die Familie braucht beides

> Wenn ich das Script später ändere: Code ersetzen → **Bereitstellen → Bereitstellungen verwalten → Bearbeiten (Stift) → Version: Neue Version → Bereitstellen**. Die URL bleibt gleich.

## Schritt 2 – App installieren (jedes Handy)
1. Auf dem Handy <https://github.com/MusicWheel/Weinkeller/releases> öffnen (bei GitHub angemeldet) und die neueste **Weinkeller-1.0.X.apk** herunterladen
   *Einfacher für die Familie:* Du lädst die APK einmal herunter und legst sie in Google Drive – von dort installieren alle.
2. APK antippen → „Installation aus unbekannten Quellen“ erlauben → **Installieren** (bei Play-Protect-Warnung: **Trotzdem installieren**)

## Schritt 3 – Gratis-KI-Schlüssel (Mistral, einmalig, ca. 5 Min.)
1. <https://console.mistral.ai> → Konto anlegen → **Subscription** → Plan **„Experiment“** (gratis)
2. **API Keys → Create new key** → Schlüssel kopieren (wird nur einmal angezeigt) und in die Notizen legen

## Schritt 4 – App einrichten (jedes Handy)
**Einstellungen** öffnen:
1. **Dein Name**
2. **Google Drive**: Web-App-URL und Passwort einfügen → **Verbinden** → „Google Drive verbunden (dein@gmail.com)“
3. **Mistral (gratis)**: Schlüssel einfügen → **Verbindung testen** → „Mistral antwortet: Prost“

Fertig! → Weinregal → **＋ Flasche** → Foto → Etikett wird erkannt → „Im Browser suchen“ → Seiten übernehmen → Auswerten → Speichern.

---

## Gut zu wissen
* **Sicherungen:** Bei jedem Speichern landet die vorherige Fassung der Excel-Datei im Drive-Papierkorb und ist dort 30 Tage wiederherstellbar.
* **Die Excel-Datei** liegt in deinem Drive unter `Weinkeller/Weinkeller.xlsx`. Du kannst sie herunterladen und in Excel bearbeiten und wieder hochladen (Datei ersetzen), oder in Google Drive mit Excel/Google Tabellen **anschauen**. Nicht „Als Google Tabelle speichern“ – das erzeugt eine Kopie, die die App nicht liest.
* **Mehrere Personen:** Alle nutzen dieselbe URL und dasselbe Passwort. Vor jedem Speichern lädt die App den neuesten Stand; hat jemand anders dazwischen gespeichert, wird automatisch neu geladen – es geht nichts verloren.
* **Sicherheit:** Wer URL **und** Passwort kennt, kann die Weinliste lesen und ändern. Beides also nur in der Familie teilen. Das Script hat nur Zugriff auf dein Drive, um den Ordner Weinkeller zu verwalten.
* **Updates der App:** neue APK über die alte installieren – die Daten bleiben (liegen im Drive). Die Versionsnummer steht im Weinregal oben und unter Einstellungen → Über die App.
