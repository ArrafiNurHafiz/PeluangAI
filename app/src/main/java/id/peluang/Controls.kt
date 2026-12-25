package id.peluang

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

private val jakarta = ZoneId.of("Asia/Jakarta")
private val dateFormat = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)
private val indonesia = Locale.forLanguageTag("id-ID")
fun rupiah(value: Long) = "Rp" + NumberFormat.getIntegerInstance(indonesia).format(value)
fun wib(iso: String) = if (iso.isBlank()) "" else OffsetDateTime.parse(iso).atZoneSameInstant(jakarta).format(dateFormat)
fun instant(input: String): String = try {
    LocalDateTime.parse(input.trim(), dateFormat).atZone(jakarta).toInstant().toString()
} catch (_: DateTimeParseException) {
    throw IllegalArgumentException("Pilih tanggal di kalender atau ketik waktu WIB dengan format 2027-01-31 14:30.")
}

val LocalBusy = compositionLocalOf { false }
val gap = 8.dp

@Composable
fun Load(model: AppModel, block: suspend (Api) -> Unit) {
    LaunchedEffect(model, model.revision) { model.load(block) }
}

@Composable
fun Heading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Fact(label: String, value: String) {
    val stacked = LocalDensity.current.fontScale > 1.25f
    if (stacked) {
        Column {
            Hint(label)
            Text(value, fontWeight = FontWeight.SemiBold)
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(0.4f)) { Hint(label) }
            Text(value, Modifier.weight(0.6f), textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun Notice(text: String) {
    Surface(shape = controlShape, color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            Glyph(Mark.Info, size = 19.dp)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun StatusTag(text: String) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun EmptyMessage(title: String, detail: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap)) {
        Glyph(Mark.Box, MaterialTheme.colorScheme.primary, 36.dp)
        Text(title, Modifier.semantics { heading() }, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium)
        Text(detail, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Block(title: String, content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = sheetShape, shadowElevation = 1.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Heading(title)
            content()
        }
    }
}

@Composable
fun Action(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val active = enabled && !LocalBusy.current
    val gradient = active && MaterialTheme.colorScheme.onPrimary == Color.White
    val shape = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    Button(onClick, if (gradient) shape.background(buttonInk, CircleShape) else shape, shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (gradient) Color.Transparent else MaterialTheme.colorScheme.primary,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ), enabled = active) { Text(text, textAlign = TextAlign.Center) }
}

@Composable
internal fun Secondary(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = CircleShape,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
        enabled = enabled && !LocalBusy.current) { Text(text, textAlign = TextAlign.Center) }
}

@Composable
fun Field(label: String, value: String, numeric: Boolean = false, secret: Boolean = false, onChange: (String) -> Unit) {
    val type = when {
        secret -> KeyboardType.Password
        numeric -> KeyboardType.Number
        else -> KeyboardType.Text
    }
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), enabled = !LocalBusy.current,
        label = { Text(label) }, singleLine = numeric || secret, shape = controlShape,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        trailingIcon = if (!secret) null else ({
            val description = if (visible) "Sembunyikan sandi" else "Tampilkan sandi"
            IconButton({ visible = !visible }, Modifier.semantics { contentDescription = description },
                enabled = !LocalBusy.current) { Glyph(if (visible) Mark.Hide else Mark.Eye) }
        }),
        visualTransformation = if (secret && !visible) PasswordVisualTransformation() else VisualTransformation.None)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeField(label: String, value: String, onChange: (String) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), enabled = !LocalBusy.current,
        label = { Text(label) }, placeholder = { Text("YYYY-MM-DD HH:mm") }, singleLine = true,
        shape = controlShape, trailingIcon = {
            IconButton({ picking = true }, Modifier.semantics { contentDescription = "Pilih tanggal dan jam: $label" },
                enabled = !LocalBusy.current) { Glyph(Mark.Calendar) }
        })
    if (!picking) return
    val initial = remember {
        try { LocalDateTime.parse(value.trim(), dateFormat) }
        catch (_: DateTimeParseException) { LocalDateTime.now(jakarta) }
    }
    // Material dates encode a calendar day at UTC midnight, not an instant in the phone's zone.
    val date = rememberDatePickerState(initialSelectedDateMillis = initial.takeIf { it.year in DatePickerDefaults.YearRange }
        ?.toLocalDate()?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toEpochMilli())
    var timeStep by remember { mutableStateOf(false) }
    if (!timeStep) {
        DatePickerDialog(onDismissRequest = { picking = false }, confirmButton = {
            TextButton({ timeStep = true }, enabled = date.selectedDateMillis != null) { Text("Lanjut") }
        }, dismissButton = { TextButton({ picking = false }) { Text("Batal") } }) {
            DatePicker(date, title = null, headline = null, showModeToggle = false)
        }
    } else {
        val time = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
        AlertDialog(onDismissRequest = { picking = false }, title = { Text("$label · WIB") },
            text = { TimeInput(time) }, dismissButton = { TextButton({ timeStep = false }) { Text("Kembali") } },
            confirmButton = {
                TextButton({
                    val day = Instant.ofEpochMilli(requireNotNull(date.selectedDateMillis)).atOffset(ZoneOffset.UTC).toLocalDate()
                    onChange(day.atTime(time.hour, time.minute).format(dateFormat))
                    picking = false
                }) { Text("Pilih") }
            })
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun Choice(label: String, value: String, options: List<Pair<String, String>>, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.first == value }?.second
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            shape = controlShape, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            enabled = options.isNotEmpty() && !LocalBusy.current) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium)
                Text(selected ?: if (options.isEmpty()) "Tidak tersedia" else "Pilih",
                    color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
            }
            Glyph(Mark.Down)
        }
        if (expanded) ModalBottomSheet(onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.background) {
            Text(label, Modifier.fillMaxWidth().padding(horizontal = 16.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleLarge)
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(options) { (id, name) ->
                    val selectedOption = id == value
                    Surface(onClick = { expanded = false; onChange(id) }, shape = controlShape,
                        enabled = !LocalBusy.current, border = BorderStroke(1.5.dp,
                            if (selectedOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(15.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                            RadioButton(selectedOption, onClick = null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, !LocalBusy.current, Role.Checkbox, onChange),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
        Checkbox(checked, onCheckedChange = null, enabled = !LocalBusy.current)
        Text(label)
    }
}
