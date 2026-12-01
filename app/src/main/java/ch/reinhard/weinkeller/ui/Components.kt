package ch.reinhard.weinkeller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WineBar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.reinhard.weinkeller.WineViewModel
import ch.reinhard.weinkeller.model.Maturity
import ch.reinhard.weinkeller.model.WineType
import coil.compose.AsyncImage
import java.io.File

// ------------------------------------------------------------------ Theme

val Burgund = Color(0xFF7B2234)
val BurgundDark = Color(0xFF5B1A2A)
val Gold = Color(0xFFC9A24B)
val Cream = Color(0xFFFBF7F2)
val WoodLight = Color(0xFFB07A4A)
val WoodDark = Color(0xFF7A4E2A)

private val scheme = lightColorScheme(
    primary = Burgund, onPrimary = Color.White,
    primaryContainer = Color(0xFFF4DCE1), onPrimaryContainer = BurgundDark,
    secondary = Gold, onSecondary = Color(0xFF2B2000),
    secondaryContainer = Color(0xFFF6E7C1), onSecondaryContainer = Color(0xFF3D2E00),
    background = Cream, surface = Cream, surfaceVariant = Color(0xFFF1E9E0),
)

@Composable
fun WeinkellerTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme, content = content)

fun typeColor(t: WineType): Color = when (t) {
    WineType.ROT -> Color(0xFF8E1F35)
    WineType.WEISS -> Color(0xFFE3D27A)
    WineType.ROSE -> Color(0xFFF0A3B0)
    WineType.SCHAUM -> Color(0xFFEADFA8)
    WineType.SUESS -> Color(0xFFD9A33A)
    WineType.LIKOER -> Color(0xFF6B2E1E)
    WineType.UNBEKANNT -> Color(0xFF9E9E9E)
}

fun maturityColor(m: Maturity): Color = when (m) {
    Maturity.ZU_JUNG -> Color(0xFF5C7FA8)
    Maturity.TRINKREIF -> Color(0xFF3E8E41)
    Maturity.BALD_TRINKEN -> Color(0xFFE08A00)
    Maturity.UEBER_ZENIT -> Color(0xFFB3261E)
    Maturity.UNBEKANNT -> Color.Transparent
}

// ------------------------------------------------------------------ Foto

/** Zeigt ein frisch aufgenommenes Foto (bytes) oder lädt das gespeicherte aus Google Drive. */
@Composable
fun WinePhoto(vm: WineViewModel, photoName: String, type: WineType, modifier: Modifier = Modifier, bytes: ByteArray? = null) {
    var file by remember(photoName) { mutableStateOf<File?>(null) }
    LaunchedEffect(photoName, bytes) {
        if (bytes == null && photoName.isNotBlank()) file = vm.photoFile(photoName)
    }
    Box(
        modifier.clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFFEFE6DA), Color(0xFFDCCFBE)))),
        contentAlignment = Alignment.Center
    ) {
        val model: Any? = bytes ?: file
        if (model != null) {
            AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Default.WineBar, contentDescription = null, tint = typeColor(type), modifier = Modifier.size(48.dp))
        }
    }
}

// ------------------------------------------------------------------ Eingaben

@Composable
fun QuantityStepper(value: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = { onChange((value - 1).coerceAtLeast(0)) }) { Icon(Icons.Default.Remove, "weniger") }
        Text("$value", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 44.dp).padding(horizontal = 8.dp))
        FilledTonalIconButton(onClick = { onChange(value + 1) }) { Icon(Icons.Default.Add, "mehr") }
    }
}

@Composable
fun ScaleSlider(label: String, value: Int, scale: List<String>, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(scale.getOrElse(value) { "" }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value.toFloat(), onValueChange = { onChange(it.toInt()) }, valueRange = 0f..5f, steps = 4)
    }
}

@Composable
fun <T> Dropdown(label: String, current: T, options: List<T>, text: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall)
                Text(text(current), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            }
            Icon(Icons.Default.ArrowDropDown, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(text = { Text(text(o)) }, onClick = { onSelect(o); open = false })
            }
        }
    }
}

@Composable
fun Section(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(modifier.fillMaxWidth(), colors = CardDefaults.elevatedCardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

/** Balken 0–5 für die Detailansicht. */
@Composable
fun ScaleBar(label: String, value: Int, scale: List<String>) {
    if (value <= 0) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, Modifier.width(72.dp), style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.weight(1f)) {
            (1..5).forEach { i ->
                Box(
                    Modifier.weight(1f).height(10.dp).padding(horizontal = 2.dp).clip(RoundedCornerShape(4.dp))
                        .background(if (i <= value) Burgund else Color(0xFFE6DCD2))
                )
            }
        }
        Text(scale.getOrElse(value) { "" }, Modifier.width(100.dp).padding(start = 8.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun LabeledValue(label: String, value: String) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.width(120.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
