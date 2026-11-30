package ch.reinhard.weinkeller.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.reinhard.weinkeller.WineViewModel
import ch.reinhard.weinkeller.model.WineType
import ch.reinhard.weinkeller.pairing.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PairingScreen(vm: WineViewModel, onOpen: (String) -> Unit) {
    val st by vm.pairing.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    var showDish by rememberSaveable { mutableStateOf(false) }
    var showWine by rememberSaveable { mutableStateOf(false) }
    val f = st.filter
    val dish = st.dish

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Essen & Wein", fontWeight = FontWeight.Bold) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = BurgundDark, titleContentColor = Color.White)
        )
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = dish.text,
                onValueChange = { t -> vm.updatePairing { it.copy(dish = it.dish.copy(text = t)) } },
                label = { Text("Was gibt es zu essen?") },
                placeholder = { Text("z.B. Rindsfilet vom Grill mit Rotweinsauce") },
                leadingIcon = { Icon(Icons.Default.Restaurant, null) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); vm.findWine() }),
                modifier = Modifier.fillMaxWidth()
            )

            // ------------------------------------------------ Filter zum Essen
            Expander("Essen genauer beschreiben", summary(dish), showDish) { showDish = !showDish }
            if (showDish) Section("Zum Essen") {
                Dropdown("Hauptzutat", dish.ingredient, MainIngredient.entries, { it.label },
                    { v -> vm.updatePairing { it.copy(dish = it.dish.copy(ingredient = v)) } }, Modifier.fillMaxWidth())
                Dropdown("Zubereitung", dish.preparation, Preparation.entries, { it.label },
                    { v -> vm.updatePairing { it.copy(dish = it.dish.copy(preparation = v)) } }, Modifier.fillMaxWidth())
                Dropdown("Sauce / Würze", dish.sauce, Sauce.entries, { it.label },
                    { v -> vm.updatePairing { it.copy(dish = it.dish.copy(sauce = v)) } }, Modifier.fillMaxWidth())
                Text("Intensität des Gerichts", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Intensity.entries.forEachIndexed { i, v ->
                        SegmentedButton(selected = dish.intensity == v, onClick = { vm.updatePairing { it.copy(dish = it.dish.copy(intensity = v)) } },
                            shape = SegmentedButtonDefaults.itemShape(i, Intensity.entries.size)) { Text(if (v == Intensity.AUTO) "auto" else v.label) }
                    }
                }
            }

            // ------------------------------------------------ Filter zum Wein
            Expander("Weinfilter", wineSummary(f), showWine) { showWine = !showWine }
            if (showWine) Section("Zum Wein") {
                Text("Weinart", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WineType.selectable.forEach { t ->
                        FilterChip(selected = t in f.types, onClick = {
                            vm.updatePairing { it.copy(filter = it.filter.copy(types = if (t in it.filter.types) it.filter.types - t else it.filter.types + t)) }
                        }, label = { Text(t.label) })
                    }
                }
                Text("Süsse", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val opts = listOf(1 to "trocken", 2 to "bis halbtr.", 5 to "alle")
                    opts.forEachIndexed { i, (v, l) ->
                        SegmentedButton(selected = f.maxSweetness == v, onClick = { vm.updatePairing { it.copy(filter = it.filter.copy(maxSweetness = v)) } },
                            shape = SegmentedButtonDefaults.itemShape(i, opts.size)) { Text(l) }
                    }
                }
                Text("Körper: ${bodyLabel(f.minBody, f.maxBody)}", style = MaterialTheme.typography.labelLarge)
                RangeSlider(
                    value = f.minBody.coerceAtLeast(1).toFloat()..f.maxBody.toFloat(),
                    onValueChange = { r -> vm.updatePairing { it.copy(filter = it.filter.copy(minBody = r.start.toInt(), maxBody = r.endInclusive.toInt())) } },
                    valueRange = 1f..5f, steps = 3
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    var priceText by rememberSaveable { mutableStateOf(f.maxPrice?.toInt()?.toString() ?: "") }
                    OutlinedTextField(priceText, { t ->
                        priceText = t.filter(Char::isDigit)
                        vm.updatePairing { it.copy(filter = it.filter.copy(maxPrice = priceText.toDoubleOrNull())) }
                    }, label = { Text("max. CHF") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(f.country, { t -> vm.updatePairing { it.copy(filter = it.filter.copy(country = t)) } },
                        label = { Text("Land/Region") }, singleLine = true, modifier = Modifier.weight(1.3f))
                }
                OutlinedTextField(f.grape, { t -> vm.updatePairing { it.copy(filter = it.filter.copy(grape = t)) } },
                    label = { Text("Rebsorte") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Anlass", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Occasion.entries.forEachIndexed { i, o ->
                        SegmentedButton(selected = f.occasion == o, onClick = { vm.updatePairing { it.copy(filter = it.filter.copy(occasion = o)) } },
                            shape = SegmentedButtonDefaults.itemShape(i, Occasion.entries.size)) { Text(o.label) }
                    }
                }
                SwitchRow("Nur trinkreife Weine", f.onlyReady) { v -> vm.updatePairing { it.copy(filter = it.filter.copy(onlyReady = v)) } }
                SwitchRow("Nur vorrätige Weine (Menge > 0)", f.onlyInStock) { v -> vm.updatePairing { it.copy(filter = it.filter.copy(onlyInStock = v)) } }
                TextButton(onClick = { vm.updatePairing { it.copy(filter = WineFilter()) } }) { Text("Filter zurücksetzen") }
            }

            if (vm.aiConfigured) SwitchRow("Mit KI-Sommelier verfeinern", st.useAi) { v -> vm.updatePairing { it.copy(useAi = v) } }

            Button(onClick = { focus.clearFocus(); vm.findWine() }, enabled = !st.running, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                if (st.running) { CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                Text("Passenden Wein finden")
            }

            // ------------------------------------------------ Ergebnis
            st.profile?.let { p ->
                Text(
                    "Erkannt: ${p.ingredient.label} · ${if (p.preparation == Preparation.AUTO) "Zubereitung offen" else p.preparation.label} · ${p.sauce.label} · ${p.intensity.label}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (st.searched && !st.running && st.results.isEmpty()) {
                Text("Kein Wein im Keller erfüllt diese Filter. Filter lockern oder „Nur vorrätige“ ausschalten.", color = MaterialTheme.colorScheme.error)
            }
            st.results.forEachIndexed { i, r -> ResultCard(vm, i + 1, r) { onOpen(r.wine.id) } }
            if (st.aiTip.isNotBlank()) Section("Tipp vom Sommelier") { Text(st.aiTip) }
            if (st.searched && st.results.isNotEmpty())
                Text(if (st.usedAi) "Rangliste: KI-Sommelier auf Basis eurer Kellerdaten" else "Rangliste: Pairing-Regeln (offline)",
                    style = MaterialTheme.typography.labelSmall, color = Color.Gray)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ResultCard(vm: WineViewModel, rank: Int, r: Recommendation, onClick: () -> Unit) {
    val w = r.wine
    ElevatedCard(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.elevatedCardColors(containerColor = Color.White)) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WinePhoto(vm, w.photo, w.type, Modifier.width(64.dp).aspectRatio(0.72f))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$rank. ", fontWeight = FontWeight.Bold, color = Burgund)
                    Text(w.displayName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("${r.score}", fontWeight = FontWeight.Bold, color = Burgund)
                }
                Text(listOfNotNull(w.vintage?.toString(), w.type.label.ifBlank { null }, w.region.ifBlank { null }, "${w.quantity}× im Keller",
                    w.location.ifBlank { null }).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(progress = { r.score / 100f }, modifier = Modifier.fillMaxWidth().height(6.dp), color = Burgund, trackColor = Color(0xFFEDE3D8))
                r.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun Expander(title: String, summary: String, open: Boolean, toggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = toggle).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
    }
}

@Composable
private fun SwitchRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, onChange)
    }
}

private fun summary(d: DishInput): String = listOfNotNull(
    d.ingredient.takeIf { it != MainIngredient.AUTO }?.label,
    d.preparation.takeIf { it != Preparation.AUTO }?.label,
    d.sauce.takeIf { it != Sauce.AUTO }?.label,
    d.intensity.takeIf { it != Intensity.AUTO }?.label,
).joinToString(" · ").ifBlank { "automatisch aus dem Text erkannt" }

private fun wineSummary(f: WineFilter): String = listOfNotNull(
    f.types.takeIf { it.isNotEmpty() }?.joinToString("/") { it.label },
    when (f.maxSweetness) { 1 -> "trocken"; 2 -> "bis halbtrocken"; else -> null },
    if (f.minBody > 1 || f.maxBody < 5) "Körper ${bodyLabel(f.minBody, f.maxBody)}" else null,
    f.maxPrice?.let { "≤ CHF ${it.toInt()}" },
    f.country.ifBlank { null }, f.grape.ifBlank { null },
    if (f.onlyReady) "trinkreif" else null,
    f.occasion.label,
).joinToString(" · ")

private fun bodyLabel(min: Int, max: Int): String {
    val n = listOf("", "sehr leicht", "leicht", "mittel", "kräftig", "sehr kräftig")
    val a = min.coerceIn(1, 5); val b = max.coerceIn(1, 5)
    return if (a == 1 && b == 5) "alle" else if (a == b) n[a] else "${n[a]} – ${n[b]}"
}
