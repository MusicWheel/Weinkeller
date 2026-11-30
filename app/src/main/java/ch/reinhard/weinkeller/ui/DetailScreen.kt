package ch.reinhard.weinkeller.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.reinhard.weinkeller.WineViewModel
import ch.reinhard.weinkeller.model.Maturity
import ch.reinhard.weinkeller.model.Scales

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(vm: WineViewModel, id: String, onBack: () -> Unit, onEdit: (String) -> Unit) {
    val db by vm.db.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val w = db.wines.firstOrNull { it.id == id }
    var confirmDelete by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(w?.let { it.name.ifBlank { it.displayName } } ?: "Wein", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BurgundDark, titleContentColor = Color.White, navigationIconContentColor = Color.White, actionIconContentColor = Color.White),
                actions = {
                    if (w != null) {
                        IconButton(onClick = { onEdit(w.id) }) { Icon(Icons.Default.Edit, "Bearbeiten") }
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Löschen") }
                    }
                }
            )
        }
    ) { pad ->
        if (w == null) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { Text("Dieser Wein existiert nicht mehr.") }
            return@Scaffold
        }
        Column(
            Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                WinePhoto(vm, w.photo, w.type, Modifier.width(150.dp).aspectRatio(0.72f))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(w.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(listOfNotNull(w.vintage?.toString(), w.type.label.ifBlank { null }, w.region.ifBlank { null }, w.country.ifBlank { null }).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium)
                    if (w.appellation.isNotBlank()) Text(w.appellation, style = MaterialTheme.typography.bodySmall)
                    if (w.maturity != Maturity.UNBEKANNT) {
                        AssistChip(onClick = {}, label = {
                            Text(w.maturity.label + (if (w.drinkFrom != null || w.drinkUntil != null) " (${w.drinkFrom ?: "?"}–${w.drinkUntil ?: "?"})" else ""))
                        }, colors = AssistChipDefaults.assistChipColors(labelColor = maturityColor(w.maturity)))
                    }
                    if (w.location.isNotBlank()) Text("Lagerort: ${w.location}", style = MaterialTheme.typography.bodyMedium)
                    if (w.price != null) Text("CHF %.2f".format(w.price), style = MaterialTheme.typography.bodyMedium)
                }
            }

            Section("Bestand") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${w.quantity} Flasche${if (w.quantity == 1) "" else "n"}", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { vm.changeQuantity(w.id, +1) }, enabled = !busy) { Text("+1") }
                }
                Button(onClick = { vm.changeQuantity(w.id, -1) }, enabled = !busy && w.quantity > 0, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.LocalBar, null); Spacer(Modifier.width(6.dp)); Text("Flasche entnehmen")
                }
            }

            if (w.description.isNotBlank()) Section("Beschreibung") { Text(w.description) }
            if (w.enjoyment.isNotBlank() || w.servingTemp.isNotBlank() || w.decant.isNotBlank()) Section("Genussempfehlung") {
                if (w.enjoyment.isNotBlank()) Text(w.enjoyment)
                LabeledValue("Temperatur", w.servingTemp)
                LabeledValue("Dekantieren", w.decant)
            }
            if (w.pairings.isNotBlank()) Section("Passt zu") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    w.pairings.split(",", ";").map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                        SuggestionChip(onClick = {}, label = { Text(it) })
                    }
                }
            }
            if (w.body + w.sweetness + w.acidity + w.tannin > 0 || w.aromas.isNotBlank()) Section("Profil") {
                ScaleBar("Körper", w.body, Scales.body)
                ScaleBar("Süsse", w.sweetness, Scales.sweetness)
                ScaleBar("Säure", w.acidity, Scales.acidity)
                ScaleBar("Tannin", w.tannin, Scales.tannin)
                LabeledValue("Aromen", w.aromas)
            }
            Section("Details") {
                LabeledValue("Rebsorten", w.grapes)
                LabeledValue("Alkohol", w.alcohol)
                LabeledValue("Flasche", w.bottleSize)
                LabeledValue("Bewertung", w.rating)
                LabeledValue("Erfasst", listOf(w.createdBy, w.createdAt).filter { it.isNotBlank() }.joinToString(", "))
                LabeledValue("Geändert", listOf(w.updatedBy, w.updatedAt).filter { it.isNotBlank() }.joinToString(", "))
            }
            if (w.notes.isNotBlank()) Section("Notizen") { Text(w.notes) }
            if (w.sources.isNotBlank()) Section("Quellen") {
                w.sources.split(" ").filter { it.startsWith("http") }.forEach { url ->
                    TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }) {
                        Text(Uri.parse(url).host ?: url, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete && w != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Wein löschen?") },
            text = { Text("„${w.displayName}“ wird mit Foto aus dem Weinregal und der Excel-Datei entfernt. Tipp: Ausgetrunkene Weine kann man auch mit Menge 0 behalten.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete(w.id, onBack) }) { Text("Löschen", color = Color(0xFFB3261E)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } }
        )
    }
}
