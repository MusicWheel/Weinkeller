# Weinkeller – Android-App

Virtuelles Weinregal für den eigenen Keller. Flasche fotografieren, Menge eintragen – die App liest das Etikett, sucht den Wein (im Web bzw. im Wissen der KI) und speichert Beschreibung, Genussempfehlung, Trinkfenster und Speiseempfehlungen. Zu einem Essen findet sie mit den üblichen Pairing-Filtern den passenden Wein aus dem eigenen Bestand.
Die Datenbank ist eine **Excel-Datei in der Dropbox**. Mehrere Personen können sie nutzen, wenn auch nicht gleichzeitig.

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

* Datei: `/Weinkeller/Weinkeller.xlsx`, Fotos: `/Weinkeller/fotos/`. Wird beim ersten Start automatisch angelegt (eine leere Vorlage liegt auch unter `vorlage/`).
* Blatt **Weine**: eine Zeile pro Wein (34 Spalten, Kopfzeile fixiert, Autofilter). Blatt **Verlauf**: wer wann was entnommen, hinzugefügt oder geändert hat.
* **Am PC in Excel bearbeiten geht.** Spalten werden über die Überschrift erkannt (Reihenfolge egal). Eigene Zusatzspalten bleiben erhalten. Neue Zeilen ohne ID bekommen automatisch eine. Die Überschriften selbst bitte nicht umbenennen.
* **Schutz bei mehreren Personen:** Vor jeder Änderung lädt die App den neuesten Stand und speichert mit Dropbox-Versionsprüfung. Hat jemand anders dazwischen gespeichert, lädt sie automatisch neu und wendet die Änderung nochmals an. „Flasche entnehmen“ zieht deshalb immer vom aktuellen Bestand ab, nie von einem veralteten.
* Anschauen geht auch offline (lokale Kopie). Speichern braucht Internet.
* Bitte die Datei in Excel am PC **schliessen**, bevor jemand in der App speichert. Sonst kann Excel beim Speichern eine „Konfliktkopie“ erzeugen.

---

## Einrichtung (einmalig, ca. 15 Minuten)

### 1. Dropbox-App anlegen (für den App-Key)
1. <https://www.dropbox.com/developers/apps> → **Create app**
2. **Scoped access** → Zugriffsart wählen:
   * **Full Dropbox**, wenn mehrere Personen mit **eigenen** Dropbox-Konten über einen **geteilten Ordner** arbeiten sollen (empfohlen)
   * **App folder** reicht, wenn alle Geräte mit **demselben** Dropbox-Konto angemeldet werden
3. Name z.B. `Weinkeller-Reinhard` → Create
4. Tab **Permissions**: `account_info.read`, `files.metadata.read`, `files.content.read`, `files.content.write` ankreuzen → **Submit**
5. Tab **Settings**: den **App key** kopieren. Das App secret wird **nicht** gebraucht.
6. Solange die App im Status „Development“ ist, müssen sich weitere Personen ggf. erst freischalten lassen: unter Settings „Development users“ prüfen bzw. „Enable additional users“ anklicken.

### 2. KI-Schlüssel – gratis mit Mistral (für Etikett-Erkennung und KI-Sommelier)
1. <https://console.mistral.ai> → Konto anlegen → unter **Subscription** den Gratis-Plan **„Experiment“** aktivieren (keine Kreditkarte nötig)
2. **API Keys** → Schlüssel erstellen → in der App unter Einstellungen → Anbieter **Mistral (gratis)** eintragen → „Verbindung testen“
3. Modell: `mistral-small-latest` (kann Bilder lesen). Bei Bedarf in den Einstellungen änderbar.
4. **Websuche:** Am zuverlässigsten (und gratis) ist der Knopf **„Im Browser suchen“** beim Erfassen. Dafür braucht die KI keine eigene Websuche, sie wertet nur den Text der übernommenen Seiten aus. Zusätzlich versucht die automatische Etikett-Erkennung Mistrals eingebaute Websuche. Ist sie im Gratis-Plan nicht freigeschaltet, wechselt die App automatisch: Die KI liest dann das Etikett und ergänzt Beschreibung, Genussempfehlung usw. **aus ihrem Wissen**. Beim Erfassen steht in diesem Fall ein Hinweis. Bei bekannten Weinen ist das sehr gut, bei kleinen Weingütern bitte kurz prüfen.
5. Gut zu wissen: Im Gratis-Plan darf Mistral die Anfragen (Etikettfotos, Essen) zum Training verwenden. Für einen Weinkeller ist das unkritisch.
6. Für den Haushalt reicht das Gratis-Kontingent locker. Bei zu vielen Anfragen kurz hintereinander meldet die App „Rate-Limit erreicht“ – dann einen Moment warten.

*Optional:* Unter Einstellungen → Anbieter **Claude** lässt sich stattdessen die (kostenpflichtige) Claude API mit garantierter Websuche nutzen (Schlüssel auf <https://platform.claude.com>).

*Warum nicht Google Gemini?* Gemini hat zwar ein Gratis-Kontingent, laut Nutzungsbedingungen dürfen Apps für Nutzer in der Schweiz aber nur die bezahlte Variante verwenden.

Ohne jeden Schlüssel läuft die App auch: Daten von Hand erfassen, Empfehlung nach den eingebauten Pairing-Regeln.

### 3. App bauen
**Variante A – GitHub Actions (wie bei SportSync):**
1. Neues privates Repository anlegen und diesen Ordner pushen
2. Settings → Secrets and variables → Actions → **New repository secret**: Name `DROPBOX_APP_KEY`, Wert = App key aus Schritt 1
3. Bei jedem Push auf `main` (oder manuell über „Run workflow“) baut die Action die APK. Download unter Actions → Lauf → Artifacts → `Weinkeller-apk`

**Variante B – Android Studio:**
1. Ordner öffnen. Gradle synchronisiert selbständig, und vorgeschlagene Versions-Updates kann man annehmen.
2. In `local.properties` die Zeile `DROPBOX_APP_KEY=dein_app_key` ergänzen
3. Run ▶ auf ein Handy oder `Build → Build APK(s)`

### 4. Auf den Handys
1. APK installieren (Installation aus unbekannten Quellen erlauben)
2. **Einstellungen** → Name eintragen → **Mit Dropbox verbinden** → Claude-Schlüssel eintragen → „Verbindung testen“
3. Bei geteiltem Ordner: Der Ordner heisst bei jeder Person evtl. etwas anders, z.B. `/Weinkeller (1)`. Dann unter „Ordner in der Dropbox“ den eigenen Namen eintragen. Alle müssen auf **dieselbe** Datei zeigen.

---

## Projektstruktur

```
app/src/main/java/ch/reinhard/weinkeller/
├── MainActivity.kt          Navigation (Weinregal · Essen & Wein · Einstellungen)
├── WineViewModel.kt         App-Zustand, Abläufe
├── model/Wine.kt            Datenmodell, Skalen, Excel-Spaltendefinition
├── data/XlsxCodec.kt        eigener schlanker .xlsx-Leser/-Schreiber (ohne Apache POI)
├── data/WineWorkbook.kt     Excel ↔ Weine (Spalten über Überschrift, Zusatzspalten erhalten)
├── data/WineRepository.kt   Laden/Speichern mit Versionsprüfung, Verlauf, Fotos, Offline-Kopie
├── data/DropboxStore.kt     Dropbox-SDK (OAuth PKCE, Download/Upload mit rev)
├── data/Settings.kt         Geräte-Einstellungen
├── ai/WineAi.kt             gemeinsame Prompts/Auswertung für die KI-Anbieter
├── ai/MistralClient.kt      Mistral (gratis): Etikett → Websuche bzw. Modellwissen → JSON; KI-Rangliste
├── ai/ClaudeClient.kt       Claude (optional, kostenpflichtig)
├── pairing/Pairing.kt       Filter + regelbasiertes Pairing (funktioniert offline)
└── ui/                      Compose-Screens
```

Getestet wurden hier der Excel-Codec (inkl. Dateien, die mit Excel-kompatibler Software bearbeitet wurden, Zusatzspalten, Zeilen ohne ID) und die Pairing-Regeln. Die Android-Oberfläche wurde ohne Android-SDK geschrieben. Beim ersten Build können kleine Anpassungen nötig sein. Fehlermeldungen aus dem Build einfach zurückmelden.

## Ideen für später
* Barcode-Scan zusätzlich zum Etikett
* Trinkreife-Erinnerung (Push, wenn ein Wein „bald trinken“ wird)
* Statistik: Bestand nach Region/Jahrgang, Wert des Kellers
* Umstieg von Excel auf eine echte Datenbank, falls der Keller wächst (Datenmodell bleibt gleich)
