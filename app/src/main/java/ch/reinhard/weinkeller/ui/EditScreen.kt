package ch.reinhard.weinkeller.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.reinhard.weinkeller.WineViewModel
import ch.reinhard.weinkeller.model.Scales
import ch.reinhard.weinkeller.model.WineType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(vm: WineViewModel, onBack: () -> Unit, onSaved: (String) -> Unit, onWebLookup: () -> Unit) {
    val d by vm.draft.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val w = d.wine
    val ctx = LocalContext.current
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    var hint by rememberSaveable { mutableStateOf("") }
    var autoAnalyze by rememberSaveable { mutableStateOf(true) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = cameraUri
        if (ok && u != null) {
            vm.setDraftPhoto(Uri.parse(u))
        }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setDraftPhoto(uri)
    }
    // Nach einem neuen Foto bei neuen Weinen automatisch das Etikett erkennen
    LaunchedEffect(d.photo) {
        if (d.photo != null && d.isNew && autoAnalyze && vm.aiConfigured && w.name.isBlank() && !d.analyzing) vm.analyzeDraft(hint)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (d.isNew) "Flasche erfassen" else "Bearbeiten") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BurgundDark, titleContentColor = Color.White, navigationIconContentColor = Color.White, actionIconContentColor = Color.White),
                actions = {
                    TextButton(onClick = { vm.saveDraft(onSaved) }, enabled = !busy && !d.analyzing, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) {
                        Icon(Icons.Default.Check, null); Spacer(Modifier.width(4.dp)); Text("Speichern")
                    }
                }
            )
        }
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

            // ---------------------------------------------------- Foto + Menge
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WinePhoto(vm, w.photo, w.type, Modifier.width(140.dp).aspectRatio(0.72f), bytes = d.photo)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val u = ImageUtil.newCameraUri(ctx)
                        cameraUri = u.toString()
                        takePicture.launch(u)
                    }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.PhotoCamera, null); Spacer(Modifier.width(6.dp)); Text("Foto")
                    }
                    OutlinedButton(onClick = {
                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.PhotoLibrary, null); Spacer(Modifier.width(6.dp)); Text("Galerie")
                    }
                    Text("Menge (Flaschen)", style = MaterialTheme.typography.labelLarge)
                    QuantityStepper(w.quantity, { q -> vm.updateDraft { it.copy(quantity = q) } })
                }
            }
            OutlinedTextField(w.location, { v -> vm.updateDraft { it.copy(location = v) } }, label = { Text("Lagerort (z.B. Keller, Regal B3)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())

            // ---------------------------------------------------- KI
            Section("Etikett & Websuche") {
                if (!vm.aiConfigured) {
                    Text("Für die automatische Erkennung in den Einstellungen einen (gratis) Mistral-API-Schlüssel hinterlegen. Felder können auch von Hand ausgefüllt werden.",
                        style = MaterialTheme.typography.bodySmall)
                } else {
                    OutlinedTextField(hint, { hint = it }, label = { Text("Zusatzinfo (optional, z.B. „Rückseite: Grand Cru“)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(autoAnalyze, { autoAnalyze = it })
                        Text("Nach dem Foto automatisch suchen", style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = { vm.analyzeDraft(hint) }, enabled = !d.analyzing && (d.photo != null || w.photo.isNotBlank()),
                        modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(6.dp))
                        Text(if (w.name.isBlank()) "Etikett erkennen" else "Etikett neu erkennen (überschreibt Felder)")
                    }
                }
                if (d.analyzing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("${vm.aiName} liest das Etikett und sucht die Daten … (bis ca. 1 Minute)", style = MaterialTheme.typography.bodySmall)
                    }
                }
                OutlinedButton(onClick = onWebLookup, enabled = !d.analyzing, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.TravelExplore, null); Spacer(Modifier.width(6.dp))
                    Text(if (w.searchQuery.isBlank()) "Im Browser suchen" else "Im Browser suchen: ${w.searchQuery}", maxLines = 1)
                }
                Text("Im Browser passende Seiten öffnen und übernehmen – die KI überträgt die Angaben dann in die Felder.",
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                if (d.labelInfo.isNotBlank()) Text(d.labelInfo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            // ---------------------------------------------------- Stammdaten
            Section("Wein") {
                Field("Name", w.name) { v -> vm.updateDraft { it.copy(name = v) } }
                Field("Weingut / Produzent", w.producer) { v -> vm.updateDraft { it.copy(producer = v) } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Jahrgang", w.vintage?.toString() ?: "", Modifier.weight(1f), number = true) { v ->
                        vm.updateDraft { it.copy(vintage = v.filter(Char::isDigit).take(4).toIntOrNull()) }
                    }
                    Dropdown("Weinart", w.type, WineType.selectable + WineType.UNBEKANNT, { it.label.ifBlank { "–" } },
                        { t -> vm.updateDraft { it.copy(type = t) } }, Modifier.weight(1f).padding(top = 8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Land", w.country, Modifier.weight(1f)) { v -> vm.updateDraft { it.copy(country = v) } }
                    Field("Region", w.region, Modifier.weight(1f)) { v -> vm.updateDraft { it.copy(region = v) } }
                }
                Field("Appellation", w.appellation) { v -> vm.updateDraft { it.copy(appellation = v) } }
                Field("Rebsorten", w.grapes) { v -> vm.updateDraft { it.copy(grapes = v) } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Alkohol", w.alcohol, Modifier.weight(1f)) { v -> vm.updateDraft { it.copy(alcohol = v) } }
                    Field("Flasche", w.bottleSize, Modifier.weight(1f)) { v -> vm.updateDraft { it.copy(bottleSize = v) } }
                    var priceText by remember(w.id) { mutableStateOf(fmtPrice(w.price)) }
                    LaunchedEffect(w.price) { if (priceText.replace(",", ".").toDoubleOrNull() != w.price) priceText = fmtPrice(w.price) }
                    Field("Preis CHF", priceText, Modifier.weight(1f), number = true) { v ->
                        priceText = v
                        vm.updateDraft { it.copy(price = v.replace(",", ".").toDoubleOrNull()) }
                    }
                }
            }

            Section("Geschmacksprofil") {
                ScaleSlider("Körper", w.body, Scales.body) { v -> vm.updateDraft { it.copy(body = v) } }
                ScaleSlider("Süsse", w.sweetness, Scales.sweetness) { v -> vm.updateDraft { it.copy(sweetness = v) } }
                ScaleSlider("Säure", w.acidity, Scales.acidity) { v -> vm.updateDraft { it.copy(acidity = v) } }
                ScaleSlider("Tannin", w.tannin, Scales.tannin) { v -> vm.updateDraft { it.copy(tannin = v) } }
                Field("Aromen", w.aromas) { v -> vm.updateDraft { it.copy(aromas = v) } }
            }

            Section("Genuss") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Trinkreif ab", w.drinkFrom?.toString() ?: "", Modifier.weight(1f), number = true) { v ->
                        vm.updateDraft { it.copy(drinkFrom = v.filter(Char::isDigit).take(4).toIntOrNull()) }
                    }
                    Field("Trinkreif bis", w.drinkUntil?.toString() ?: "", Modifier.weight(1f), number = true) { v ->
                        vm.updateDraft { it.copy(drinkUntil = v.filter(Char::isDigit).take(4).toIntOrNull()) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Trinktemperatur", w.servingTemp, Modifier.weight(1f)) { v -> vm.updateDraft { it.copy(servingTemp = v) } }
                    Field("Dekantieren", w.decant, Modifier.weight(1f)) { v -> vm.updateDraft { it.copy(decant = v) } }
                }
                Field("Beschreibung", w.description, lines = 4) { v -> vm.updateDraft { it.copy(description = v) } }
                Field("Genussempfehlung", w.enjoyment, lines = 3) { v -> vm.updateDraft { it.copy(enjoyment = v) } }
                Field("Passt zu (kommagetrennt)", w.pairings, lines = 2) { v -> vm.updateDraft { it.copy(pairings = v) } }
                Field("Bewertung", w.rating) { v -> vm.updateDraft { it.copy(rating = v) } }
            }

            Section("Eigene Notizen") {
                Field("Notizen", w.notes, lines = 3) { v -> vm.updateDraft { it.copy(notes = v) } }
                if (w.sources.isNotBlank()) Text("Quellen: " + w.sources.split(" ").size + " Link(s) gespeichert", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }

            Button(onClick = { vm.saveDraft(onSaved) }, enabled = !busy && !d.analyzing, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (d.isNew) "Ins Weinregal stellen" else "Änderungen speichern")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Field(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), number: Boolean = false, lines: Int = 1, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else 12,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        modifier = modifier
    )
}

private fun fmtPrice(p: Double?): String = p?.let { if (it % 1.0 == 0.0) it.toInt().toString() else "%.2f".format(it) } ?: ""
