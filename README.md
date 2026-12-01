# Weinkeller – Android-App

Virtuelles Weinregal für den eigenen Keller. Flasche fotografieren, Menge eintragen – die App liest das Etikett, sucht den Wein (im Web bzw. im Wissen der KI) und speichert Beschreibung, Genussempfehlung, Trinkfenster und Speiseempfehlungen. Zu einem Essen findet sie mit den üblichen Pairing-Filtern den passenden Wein aus dem eigenen Bestand.
Die Datenbank ist eine **Excel-Datei in Google Drive**. Mehrere Personen können sie nutzen, wenn auch nicht gleichzeitig.

## Funktionen

| Bereich | Was die App macht |
|---|---|
| **Weinregal** | Flaschen als Regal mit Holzbrettern, Foto, Menge, Trinkreife-Badge (noch lagern / trinkreif / bald trinken / über dem Zenit). Suche, Filter nach Weinart, Sortierung, „Ausgetrunkene anzeigen“, Pull-to-refresh |
| **Flasche erfassen** | Foto (Kamera oder Galerie), Menge, Lagerort → **Etikett erkennen & im Web suchen**. Füllt Name, Weingut, Jahrgang, Region, Rebsorten, Profil (Körper/Süsse/Säure/Tannin), Trinkfenster, Temperatur, Dekantieren, Aromen, **Beschreibung**, **Genussempfehlung**, „Passt zu“, Bewertung, Richtpreis und Quellen. Alles bleibt editierbar |
| **Websuche im Browser** | Beim Erfassen „Im Browser suchen“: In der App öffnet sich der Browser des Handys (Chrome-Engine) mit der Suche nach Weingut + Name + Jahrgang (Google, DuckDuckGo, Vivino oder Wine-Searcher). Passende Seiten öffnen → **Seite übernehmen** (bis 5 Seiten) → **Auswerten**: Die KI überträgt Beschreibung, Genussempfehlung, Trinkfenster, Speisen usw. aus dem Seitentext in die Felder und speichert die Seiten als Quellen. Leere Felder werden ergänzt, bisherige Angaben überschrieben, wenn die Seiten etwas dazu enthalten. Knopf oben rechts: Seite in Chrome öffnen |
| **Detail** | Alle Infos, „Flasche entnehmen“ (−1) bzw. +1, Bearbeiten, Löschen, Quellen-Links |
| **Essen & Wein** | Essen eintippen, z.B. *„Rindsfilet vom Grill mit Rotweinsauce“*. Filter **zum Essen**: Hauptzutat, Zubereitung, Sauce/Würze, Intensität (werden auch automatisch aus dem Text erkannt). Filter **zum Wein**: Weinart, Süsse, Körper, max. Preis, Land/Region, Rebsorte, Anlass, nur trinkreife, nur vorrätige. Ergebnis: Rangliste 0–100 mit Begründungen, optional verfeinert durch den KI-Sommelier, plus Tipp |
| **Mehrbenutzer** | Name pro Gerät. Jede Änderung wird mit „Erfasst/Geändert von“ und im Blatt **Verlauf** protokolliert |

## Wie die Excel-Datenbank funktioniert

* Google Drive, Ordner `Weinkeller`: Datei `Weinkeller.xlsx`, Fotos in `fotos/`. Die Datei wird beim ersten Start automatisch angelegt (leere Vorlage auch unter `vorlage/`).
* Die App spricht mit Drive über ein **Google-Apps-Script** (`google-apps-script/Code.gs`), das im Google-Konto des Besitzers als Web-App läuft. Die App selbst braucht deshalb keine Google-Anmeldung und keine Google-Cloud-Konfiguration; alle Geräte nutzen dieselbe Web-App-URL und dasselbe Passwort.
* Blatt **Weine**: eine Zeile pro Wein (34 Spalten, Kopfzeile fixiert, Autofilter). Blatt **Verlauf**: wer wann was entnommen, hinzugefügt oder geändert hat.
* **Am PC in Excel bearbeiten geht.** Spalten werden über die Überschrift erkannt (Reihenfolge egal), eigene Zusatzspalten bleiben erhalten, neue Zeilen ohne ID bekommen automatisch eine. Überschriften nicht umbenennen.
* **Schutz bei mehreren Personen:** Vor jeder Änderung lädt die App den neuesten Stand und speichert mit Versionsprüfung (MD5 des Inhalts, geprüft im Script unter Sperre). Hat jemand anders dazwischen gespeichert, wird automatisch neu geladen und die Änderung nochmals angewendet.
* Anschauen geht auch offline (lokale Kopie), Speichern braucht Internet.

---

## Einrichtung

Siehe **[INSTALLATION.md](INSTALLATION.md)** (Google-Drive-Script, APK, Mistral-Schlüssel, App einrichten).

---

## Projektstruktur

```
google-apps-script/Code.gs   Server-Teil in Google Drive (Web-App)
app/src/main/java/ch/reinhard/weinkeller/
├── MainActivity.kt          Navigation (Weinregal · Essen & Wein · Einstellungen)
├── WineViewModel.kt         App-Zustand, Abläufe
├── model/Wine.kt            Datenmodell, Skalen, Excel-Spaltendefinition
├── data/XlsxCodec.kt        eigener schlanker .xlsx-Leser/-Schreiber (ohne Apache POI)
├── data/WineWorkbook.kt     Excel ↔ Weine (Spalten über Überschrift, Zusatzspalten erhalten)
├── data/WineRepository.kt   Laden/Speichern mit Versionsprüfung, Verlauf, Fotos, Offline-Kopie
├── data/DriveStore.kt       Google Drive über das Apps Script (Download/Upload mit Versionsprüfung)
├── data/Settings.kt         Geräte-Einstellungen
├── ai/WineAi.kt             gemeinsame Prompts/Auswertung für die KI-Anbieter
├── ai/MistralClient.kt      Mistral (gratis): Etikett → Websuche bzw. Modellwissen → JSON; KI-Rangliste
├── ai/ClaudeClient.kt       Claude (optional, kostenpflichtig)
├── pairing/Pairing.kt       Filter + regelbasiertes Pairing (funktioniert offline)
├── ui/WebLookupScreen.kt    Websuche im App-Browser, Seiten übernehmen
└── ui/                      übrige Compose-Screens
```

Getestet wurden hier der Excel-Codec (inkl. Dateien, die mit Excel-kompatibler Software bearbeitet wurden, Zusatzspalten, Zeilen ohne ID) und die Pairing-Regeln. Die Android-Oberfläche wurde ohne Android-SDK geschrieben. Beim ersten Build können kleine Anpassungen nötig sein. Fehlermeldungen aus dem Build einfach zurückmelden.

## Ideen für später
* Barcode-Scan zusätzlich zum Etikett
* Trinkreife-Erinnerung (Push, wenn ein Wein „bald trinken“ wird)
* Statistik: Bestand nach Region/Jahrgang, Wert des Kellers
* Umstieg von Excel auf eine echte Datenbank, falls der Keller wächst (Datenmodell bleibt gleich)
