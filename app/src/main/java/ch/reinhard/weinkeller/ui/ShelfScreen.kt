package ch.reinhard.weinkeller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.reinhard.weinkeller.BuildConfig
import ch.reinhard.weinkeller.WineViewModel
import ch.reinhard.weinkeller.model.Maturity
import ch.reinhard.weinkeller.model.Wine
import ch.reinhard.weinkeller.model.WineType

private enum class SortBy(val label: String) {
    NAME("Name"), VINTAGE("Jahrgang"), QTY("Menge"), MATURITY("Trinkreife zuerst"), TYPE("Weinart"), RECENT("Zuletzt erfasst")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfScreen(vm: WineViewModel, onOpen: (String) -> Unit, onSettings: () -> Unit) {
    val db by vm.db.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val linked by vm.linked.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var types by remember { mutableStateOf(setOf<WineType>()) }
    var showEmpty by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(SortBy.TYPE) }
    var sortMenu by remember { mutableStateOf(false) }

    val list = remember(db, query, types, showEmpty, sort) {
        val q = query.trim().lowercase()
        db.wines.asSequence()
            .filter { showEmpty || it.quantity > 0 }
            .filter { types.isEmpty() || it.type in types }
            .filter {
                q.isEmpty() || listOf(it.name, it.producer, it.region, it.country, it.grapes, it.location, it.vintage?.toString() ?: "", it.pairings)
                    .any { f -> f.lowercase().contains(q) }
            }
            .sortedWith(
                when (sort) {
                    SortBy.NAME -> compareBy<Wine> { it.displayName.lowercase() }
                    SortBy.VINTAGE -> compareBy<Wine> { it.vintage ?: 9999 }.thenBy { it.displayName }
                    SortBy.QTY -> compareByDescending<Wine> { it.quantity }.thenBy { it.displayName }
                    SortBy.MATURITY -> compareBy<Wine> {
                        when (it.maturity) { Maturity.UEBER_ZENIT -> 0; Maturity.BALD_TRINKEN -> 1; Maturity.TRINKREIF -> 2; Maturity.UNBEKANNT -> 3; Maturity.ZU_JUNG -> 4 }
                    }.thenBy { it.drinkUntil ?: 9999 }
                    SortBy.TYPE -> compareBy<Wine> { it.type.ordinal }.thenBy { it.displayName.lowercase() }
                    SortBy.RECENT -> compareByDescending<Wine> { it.createdAt }
                }
            ).toList()
    }
    val bottles = db.wines.sumOf { it.quantity.coerceAtLeast(0) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Weinregal", fontWeight = FontWeight.Bold)
                    Text("$bottles Flaschen · ${db.wines.count { it.quantity > 0 }} Weine · v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
                }
            },
            actions = {
                IconButton(onClick = { vm.refresh() }) { Icon(Icons.Default.Sync, "Synchronisieren") }
                Box {
                    IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sortieren") }
                    DropdownMenu(sortMenu, { sortMenu = false }) {
                        SortBy.entries.forEach { s ->
                            DropdownMenuItem(text = { Text((if (s == sort) "✓ " else "   ") + s.label) }, onClick = { sort = s; sortMenu = false })
                        }
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text((if (showEmpty) "✓ " else "   ") + "Ausgetrunkene anzeigen") }, onClick = { showEmpty = !showEmpty; sortMenu = false })
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = BurgundDark, titleContentColor = Color.White, actionIconContentColor = Color.White)
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (!linked || vm.settings.userName.isBlank()) {
            Card(
                Modifier.fillMaxWidth().padding(12.dp).clickable { onSettings() },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Text(
                    if (!linked) "Google Drive ist noch nicht eingerichtet – hier tippen, um die App einzurichten."
                    else "Bitte in den Einstellungen deinen Namen eintragen (für den Verlauf).",
                    Modifier.padding(16.dp)
                )
            }
        }

        OutlinedTextField(
            value = query, onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text("Suchen: Name, Region, Rebsorte, Lagerort …") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(WineType.ROT, WineType.WEISS, WineType.ROSE, WineType.SCHAUM, WineType.SUESS).forEach { t ->
                FilterChip(
                    selected = t in types,
                    onClick = { types = if (t in types) types - t else types + t },
                    label = { Text(if (t == WineType.SCHAUM) "Schaum" else if (t == WineType.SUESS) "Süss" else t.label) },
                    leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(typeColor(t))) }
                )
            }
        }

        PullToRefreshBox(isRefreshing = busy, onRefresh = { vm.refresh() }, modifier = Modifier.fillMaxSize()) {
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (db.wines.isEmpty()) "Das Regal ist noch leer.\nMit ＋ die erste Flasche erfassen."
                        else "Keine Weine für diese Auswahl.",
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(list.chunked(3)) { row ->
                        ShelfRow(vm, row, onOpen)
                    }
                }
            }
        }
    }
}

/** Ein Regalbrett mit bis zu drei Flaschen. */
@Composable
private fun ShelfRow(vm: WineViewModel, wines: List<Wine>, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            wines.forEach { w -> BottleCard(vm, w, Modifier.weight(1f)) { onOpen(w.id) } }
            repeat(3 - wines.size) { Spacer(Modifier.weight(1f)) }
        }
        // Holzbrett
        Box(
            Modifier.fillMaxWidth().height(14.dp).shadow(4.dp)
                .background(Brush.verticalGradient(listOf(WoodLight, WoodDark)))
        )
    }
}

@Composable
private fun BottleCard(vm: WineViewModel, w: Wine, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick)) {
        Box {
            WinePhoto(vm, w.photo, w.type, Modifier.fillMaxWidth().aspectRatio(0.72f))
            // Mengen-Badge
            Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (w.quantity > 0) BurgundDark else Color.Gray).padding(horizontal = 8.dp, vertical = 2.dp)
            ) { Text("${w.quantity}×", color = Color.White, style = MaterialTheme.typography.labelMedium) }
            if (w.maturity != Maturity.UNBEKANNT) {
                Box(
                    Modifier.align(Alignment.BottomStart).padding(4.dp).clip(RoundedCornerShape(6.dp))
                        .background(maturityColor(w.maturity).copy(alpha = 0.9f)).padding(horizontal = 6.dp, vertical = 1.dp)
                ) { Text(w.maturity.label, color = Color.White, style = MaterialTheme.typography.labelSmall) }
            }
            Box(Modifier.align(Alignment.TopStart).padding(6.dp).size(12.dp).clip(CircleShape).background(typeColor(w.type)))
        }
        Text(
            w.name.ifBlank { w.displayName }, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp)
        )
        Text(
            listOfNotNull(w.vintage?.toString(), w.producer.takeIf { it.isNotBlank() && w.name.isNotBlank() }).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 4.dp)
        )
    }
}
