package ch.reinhard.weinkeller.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.reinhard.weinkeller.BuildConfig
import ch.reinhard.weinkeller.WineViewModel
import ch.reinhard.weinkeller.data.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: WineViewModel) {
    val s = vm.settings
    val linked by vm.linked.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val db by vm.db.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

    var name by rememberSaveable { mutableStateOf(s.userName) }
    var driveUrl by rememberSaveable { mutableStateOf(s.driveUrl) }
    var drivePw by rememberSaveable { mutableStateOf(s.drivePassword) }
    var key by rememberSaveable { mutableStateOf(s.claudeApiKey) }
    var model by rememberSaveable { mutableStateOf(s.claudeModel) }
    var provider by rememberSaveable { mutableStateOf(s.aiProvider) }
    var mKey by rememberSaveable { mutableStateOf(s.mistralApiKey) }
    var mModel by rememberSaveable { mutableStateOf(s.mistralModel) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Einstellungen", fontWeight = FontWeight.Bold) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = BurgundDark, titleContentColor = Color.White)
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

            Section("Wer bedient die App?") {
                OutlinedTextField(name, { name = it; s.userName = it }, label = { Text("Dein Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Erscheint im Verlauf und bei „Erfasst von / Geändert von“ in der Excel-Datei.", style = MaterialTheme.typography.bodySmall)
            }

            Section("Google Drive (Datenbank)") {
                Text(if (linked) "Eingerichtet${if (account.isNotBlank()) " – Daten im Drive von $account" else ""}" else "Nicht eingerichtet",
                    fontWeight = FontWeight.Bold, color = if (linked) Color(0xFF3E8E41) else MaterialTheme.colorScheme.error)
                OutlinedTextField(driveUrl, { driveUrl = it.trim() }, label = { Text("Web-App-URL (https://script.google.com/…/exec)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(drivePw, { drivePw = it }, label = { Text("Passwort aus dem Script") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Alle Personen tragen dieselbe URL und dasselbe Passwort ein. Ein Google-Konto auf dem Handy ist nicht nötig.") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.connectDrive(driveUrl, drivePw) }, enabled = !busy) { Text(if (linked) "Speichern & testen" else "Verbinden") }
                    if (linked) OutlinedButton(onClick = { vm.disconnectDrive(); drivePw = "" }) { Text("Trennen") }
                }
                Text("Datei: Google Drive → Weinkeller/Weinkeller.xlsx  ·  Fotos: Weinkeller/fotos/", style = MaterialTheme.typography.bodySmall)
                if (s.lastSync > 0) Text("Letzte Synchronisation: " + SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMAN).format(Date(s.lastSync)) +
                        " · ${db.wines.size} Weine", style = MaterialTheme.typography.bodySmall)
                if (linked) OutlinedButton(onClick = { vm.refresh() }, enabled = !busy) { Text("Jetzt synchronisieren") }
            }

            Section("Weinerkennung & KI-Sommelier") {
                Text("Anbieter", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = provider == Settings.PROVIDER_MISTRAL, onClick = { provider = Settings.PROVIDER_MISTRAL; s.aiProvider = provider },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Mistral (gratis)") }
                    SegmentedButton(selected = provider == Settings.PROVIDER_CLAUDE, onClick = { provider = Settings.PROVIDER_CLAUDE; s.aiProvider = provider },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Claude") }
                }
                if (provider == Settings.PROVIDER_MISTRAL) {
                    OutlinedTextField(mKey, { mKey = it; s.mistralApiKey = it }, label = { Text("Mistral API-Schlüssel") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                        supportingText = { Text("Gratis: console.mistral.ai → Plan „Experiment“ → API Keys. Wird nur auf diesem Gerät gespeichert.") })
                    OutlinedTextField(mModel, { mModel = it; s.mistralModel = it }, label = { Text("Modell") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        supportingText = { Text("Standard: ${Settings.DEFAULT_MISTRAL_MODEL} (muss Bilder lesen können)") })
                    Text("Die App versucht zuerst eine Websuche. Ist sie im Gratis-Plan nicht freigeschaltet, ergänzt die KI die Daten aus ihrem Wissen – das wird beim Erfassen angezeigt.",
                        style = MaterialTheme.typography.bodySmall)
                } else {
                    OutlinedTextField(key, { key = it; s.claudeApiKey = it }, label = { Text("Claude API-Schlüssel") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                        supportingText = { Text("Kostenpflichtig, mit Websuche. platform.claude.com → API Keys.") })
                    OutlinedTextField(model, { model = it; s.claudeModel = it }, label = { Text("Modell") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        supportingText = { Text("Standard: ${Settings.DEFAULT_MODEL}") })
                }
                val hasKey = if (provider == Settings.PROVIDER_MISTRAL) mKey.isNotBlank() else key.isNotBlank()
                OutlinedButton(onClick = { vm.testAi() }, enabled = hasKey && !busy) { Text("Verbindung testen") }
                Text("Ohne Schlüssel funktioniert die App weiterhin: Daten von Hand erfassen, Weinempfehlung nach eingebauten Pairing-Regeln.",
                    style = MaterialTheme.typography.bodySmall)
            }

            Section("So funktioniert das Teilen") {
                Text(
                    "Die Excel-Datei ist die Datenbank. Vor jeder Änderung lädt die App den neuesten Stand und speichert mit Versionsprüfung. " +
                        "Hat jemand anders zwischenzeitlich gespeichert, wird automatisch neu geladen und die Änderung nochmals angewendet – " +
                        "es geht nichts verloren. Die Datei kann auch am PC in Excel bearbeitet werden (Spaltennamen nicht ändern; eigene Zusatzspalten bleiben erhalten). " +
                        "Bitte die Datei in Excel schliessen, bevor in der App gespeichert wird. Tipp: In Google Tabellen nur anschauen – „Als Google Tabelle speichern“ erzeugt eine Kopie, die die App nicht liest.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Section("Über die App") {
                Text("Weinkeller Version ${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.Bold)
                Text("Build ${BuildConfig.VERSION_CODE} · Updates: github.com/MusicWheel/Weinkeller/releases",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
