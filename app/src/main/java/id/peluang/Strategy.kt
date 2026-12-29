package id.peluang

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.json.JSONObject

private val strategyNames = mapOf(
    "cheapest" to "Hemat",
    "fewest" to "Dapur paling sedikit",
    "reserve" to "Cadangan",
)

@Composable
internal fun StrategyChooser(model: AppModel, id: Long, onCreated: (JSONObject) -> Unit) {
    var comparison by remember(id, model.revision) { mutableStateOf<JSONObject?>(null) }
    var selected by remember(id, model.revision) { mutableStateOf("cheapest") }
    var simulating by remember { mutableStateOf(false) }
    val preview = comparison
    Block("Pembagian pekerjaan") {
        Hint("Bandingkan tiga strategi tanpa mengubah usulan aktif atau persetujuan.")
        Secondary(if (simulating) "Menghitung simulasi…" else if (preview == null) "Simulasikan" else "Simulasikan ulang") {
            model.submit(refresh = false) { api ->
                simulating = true
                try {
                    comparison = api.get("requests/$id/strategies")
                } finally {
                    simulating = false
                }
            }
        }
        if (preview != null) {
            val options = remember(preview) { preview.rows("strategies") }
            if (options.none { it.getInt("provider_count") > 0 }) {
                Notice("Belum ada dapur berminat yang memenuhi syarat. Seluruh ${preview.getLong("quantity")} ${preview.text("unit")} masih kurang. Simulasikan ulang setelah ada penawaran.")
                return@Block
            }
            Fact("Anggaran", rupiah(preview.getLong("budget_idr")))
            Hint(if (preview.getBoolean("splittable")) "Cadangan mengutamakan kapasitas tersisa di luar dapur terpilih."
                 else "Harus dalam satu slot. Cadangan mengutamakan slot terbesar di dapur lain.")
            Hint("Kapasitas alternatif belum dipesan atau dijamin. Biaya hanya untuk bagian teralokasi.")
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(gap)) {
                options.forEach { option ->
                    val key = option.getString("strategy")
                    val unit = preview.text("unit")
                    val shortage = option.getLong("shortage")
                    val over = option.getLong("over_budget_idr")
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .selectable(selected == key, !model.busy, Role.RadioButton) { selected = key },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                        RadioButton(selected == key, onClick = null, enabled = !model.busy)
                        Heading(strategyNames.getValue(key))
                    }
                    Fact("Teralokasi", "${preview.getLong("quantity") - shortage} $unit · ${option.getInt("provider_count")} dapur")
                    Fact("Biaya", rupiah(option.getLong("total_idr")))
                    Fact("Kekurangan", "$shortage $unit")
                    Fact("Alternatif", "${option.getLong("alternative_capacity")} $unit")
                    if (over > 0) Notice("Melebihi anggaran ${rupiah(over)}.")
                }
            }
            Hint("Usulan yang masih kurang atau melebihi anggaran tidak bisa dikonfirmasi.")
        }
        Notice("Usulan baru dihitung dari data terbaru dan menggantikan usulan aktif. Semua pihak perlu menyetujui ulang.")
        Action("Buat usulan · ${strategyNames.getValue(selected)}") {
            model.submit("Usulan dibuat.") { api ->
                onCreated(api.post("requests/$id/proposals?strategy=$selected"))
            }
        }
    }
}
