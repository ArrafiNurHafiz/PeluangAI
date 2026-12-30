package id.peluang

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.json.JSONObject

private val criteria = listOf("Menu", "Porsi", "Kemasan", "Acuan foto", "Halal", "Alergi", "Serah terima")

internal class QualityDraft(initial: String) {
    val fields = mutableStateMapOf<String, String>()
    var notes by mutableStateOf("")

    init {
        // Only unpack our own line format. Preserve imported terms and line breaks verbatim.
        if (initial.isNotBlank()) {
            for (line in initial.lines()) {
                val label = line.substringBefore(": ")
                if (label in criteria) fields[label] = line.substringAfter(": ")
            }
            if (value() != initial) {
                fields.clear()
                notes = initial
            }
        }
    }

    fun value() = buildList {
        for (label in criteria) {
            val value = fields[label]?.trim().orEmpty()
            if (value.isNotBlank()) add("$label: $value")
        }
        if (notes.isNotBlank()) add(notes.trim())
    }.joinToString("\n")
}

@Composable
internal fun QualityFields(draft: QualityDraft) {
    var expanded by remember(draft) { mutableStateOf(draft.value().isNotEmpty()) }
    Block("Standar mutu dan serah terima") {
        Hint("Standar ini akan dilihat penyedia dan diperiksa saat hasil diterima.")
        if (expanded) {
            for (label in criteria) {
                val title = when (label) {
                    "Porsi" -> "Ukuran per porsi"
                    "Acuan foto" -> "Acuan foto produk (opsional)"
                    "Halal" -> "Ketentuan halal"
                    "Alergi" -> "Alergi dan pantangan"
                    "Serah terima" -> "Ketentuan serah terima"
                    else -> label
                }
                Field(title, draft.fields[label].orEmpty()) { draft.fields[label] = it }
                if (label == "Acuan foto") Hint("Tulis kode katalog atau tautan foto produk tanpa data pribadi.")
            }
            Field("Ketentuan lain", draft.notes) { draft.notes = it }
            val text = draft.value()
            Hint("${text.codePointCount(0, text.length)} / 4.000 karakter termasuk label")
            Secondary("Ringkas standar") { expanded = false }
        } else {
            val value = draft.value()
            if (value.isNotBlank()) Text(value)
            Secondary(if (value.isBlank()) "Tambahkan standar" else "Ubah standar") { expanded = true }
        }
    }
}

@Composable
internal fun QualityTerms(record: JSONObject) {
    val standard = record.text("quality_standard")
    if (standard.isBlank()) return
    Heading("Standar mutu dan serah terima")
    SelectionContainer { Text(standard) }
    Hint("Pemeriksaan ini bukan sertifikasi keamanan pangan.")
}

private val stages = listOf("ingredients", "cooking", "packing", "ready", "in_transit")

private fun stageLabel(stage: String) = when (stage) {
    "ingredients" -> "Bahan disiapkan"
    "cooking" -> "Produksi"
    "packing" -> "Pengemasan"
    "ready" -> "Siap kirim"
    "in_transit" -> "Dalam perjalanan"
    else -> "Belum ada laporan tahap"
}

@Composable
internal fun ProductionProgress(model: AppModel, order: JSONObject, task: JSONObject, update: (JSONObject) -> Unit) {
    val stage = task.text("stage")
    val status = task.text("status")
    val active = status == "assigned" || status == "revision"
    val deadline = "${wib(order.text("ends_at"))} WIB"
    val warning = when (task.text("warning")) {
        "unreported" -> "Jadwal sudah dimulai. Belum ada laporan dari dapur. Tenggat $deadline."
        "overdue_unreported" -> "Tenggat $deadline sudah lewat tanpa laporan. Hubungi dapur untuk memastikan keadaan. Tugas belum dibatalkan."
        "due_soon" -> "Tenggat $deadline tinggal 30 menit atau kurang. Periksa kesiapan serah terima."
        "overdue" -> "Terlambat menyerahkan hasil. Tenggat $deadline sudah lewat."
        "submitted_late" -> "Hasil diserahkan setelah tenggat $deadline."
        else -> null
    }
    if (warning != null) Notice(warning)
    val reported = stages.indexOf(stage) + 1
    if (reported > 0) {
        Fact("Tahap $reported dari ${stages.size}", stageLabel(stage))
    } else if (active) Hint(stageLabel(stage))
    val checkpoints = task.rows("checkpoints")
    if (checkpoints.isNotEmpty()) {
        Heading("Riwayat progres (${checkpoints.size})")
        for (item in checkpoints) {
            Fact(stageLabel(item.text("stage")), "${wib(item.text("recorded_at"))} WIB")
        }
    }
    if (!task.isNull("submitted_at")) Fact("Diserahkan", "${wib(task.text("submitted_at"))} WIB")
    if (!task.isNull("accepted_at")) Fact("Diterima", "${wib(task.text("accepted_at"))} WIB")
    if (!order.getBoolean("is_owner") && active && !task.getBoolean("has_open_incident")) {
        val next = stages.getOrNull(reported) ?: return
        Secondary("Catat tahap: ${stageLabel(next)}") {
            model.submit("Tahap produksi dicatat.", refresh = false) { api ->
                update(api.post("tasks/${task.getLong("id")}/progress", json("stage" to next)))
            }
        }
    }
}

private val outcomes = listOf("true" to "Sesuai", "false" to "Tidak sesuai")

@Composable
private fun InspectionChoice(label: String, value: String, onChange: (String) -> Unit) {
    Text(label, style = MaterialTheme.typography.titleSmall)
    val enabled = !LocalBusy.current
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(gap)) {
        for ((key, name) in outcomes) {
            val selected = key == value
            Row(Modifier.weight(if (key == "true") 0.42f else 0.58f).heightIn(min = 48.dp)
                .selectable(selected, enabled, Role.RadioButton) { onChange(key) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                RadioButton(selected, onClick = null, enabled = enabled)
                Text(name, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
internal fun HandoffInspection(order: JSONObject, task: JSONObject, decision: @Composable (Boolean, JSONObject) -> Unit) {
    val submittedAt = task.text("submitted_at")
    var amount by remember(submittedAt) { mutableStateOf("") }
    var packaging by remember(submittedAt) { mutableStateOf("") }
    var standard by remember(submittedAt) { mutableStateOf("") }
    var note by remember(submittedAt) { mutableStateOf("") }
    val expected = task.getInt("quantity")
    val unit = order.text("unit")
    HorizontalDivider()
    Heading("Periksa hasil")
    QualityTerms(order)
    Field("Jumlah diterima dari $expected $unit", amount, numeric = true) { amount = it }
    InspectionChoice("Kemasan", packaging) { packaging = it }
    InspectionChoice("Menu, porsi, dan ketentuan lainnya", standard) { standard = it }
    Field("Catatan untuk penyedia (opsional)", note) { note = it }
    val received = amount.trim().toIntOrNull()
    when {
        received == null || received !in 0..100_000 -> Hint("Isi jumlah aktual dari 0 sampai 100.000 $unit.")
        packaging.isEmpty() || standard.isEmpty() -> Hint("Pilih hasil kedua pemeriksaan sebelum melanjutkan.")
        note.codePointCount(0, note.length) > 500 || '\u0000' in note -> Hint("Catatan maksimal 500 karakter tanpa NUL.")
        else -> {
            val passed = received == expected && packaging.toBoolean() && standard.toBoolean()
            when {
                received != expected -> Notice("Jumlah diterima $received $unit, seharusnya $expected $unit. Minta revisi sebelum menerima hasil.")
                !passed -> Notice("Hasil belum sesuai. Minta penyedia memperbaikinya sebelum diterima.")
                else -> Fact("Pemeriksaan", "Sesuai")
            }
            decision(passed, json(
                "submitted_at" to task.opt("submitted_at"), "received_quantity" to received,
                "packaging_ok" to packaging.toBoolean(), "standard_ok" to standard.toBoolean(), "note" to note.trim(),
            ))
        }
    }
}

@Composable
internal fun InspectionHistory(task: JSONObject, unit: String) {
    val inspections = task.rows("inspections")
    if (inspections.isEmpty()) return
    HorizontalDivider()
    Heading("Riwayat pemeriksaan (${inspections.size})")
    for ((index, item) in inspections.asReversed().withIndex()) {
        if (index > 0) HorizontalDivider()
        val result = if (item.getBoolean("passed")) "Diterima" else "Revisi diminta"
        Fact(result, "${wib(item.text("inspected_at"))} WIB")
        Fact("Jumlah", "${item.getInt("received_quantity")} dari ${item.getInt("expected_quantity")} $unit")
        Fact("Kemasan", if (item.getBoolean("packaging_ok")) "Sesuai" else "Tidak sesuai")
        Fact("Ketentuan lain", if (item.getBoolean("standard_ok")) "Sesuai" else "Tidak sesuai")
        if (item.text("note").isNotBlank()) Text("Catatan: ${item.text("note")}")
    }
    Hint("Catatan per bagian ini bukan sertifikasi keamanan pangan.")
}
