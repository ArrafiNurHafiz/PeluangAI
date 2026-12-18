package id.peluang

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
    throw IllegalArgumentException("Periksa tanggal dan waktu WIB. Contoh: 2027-01-31 14:30.")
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
fun Block(title: String, content: @Composable () -> Unit) {
    HorizontalDivider()
    Heading(title)
    content()
}

@Composable
fun Action(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = enabled && !LocalBusy.current) { Text(text) }
}

@Composable
fun Field(label: String, value: String, numeric: Boolean = false, secret: Boolean = false, onChange: (String) -> Unit) {
    val type = when {
        secret -> KeyboardType.Password
        numeric -> KeyboardType.Number
        else -> KeyboardType.Text
    }
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), enabled = !LocalBusy.current,
        label = { Text(label) }, singleLine = numeric || secret,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
}

@Composable
fun Choice(label: String, value: String, options: List<Pair<String, String>>, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.first == value }?.second
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(),
            enabled = options.isNotEmpty() && !LocalBusy.current) {
            Text("$label: ${selected ?: if (options.isEmpty()) "Tidak tersedia" else "Pilih"}")
        }
        DropdownMenu(expanded, { expanded = false }) {
            options.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { expanded = false; onChange(id) })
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
