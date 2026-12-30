package id.peluang

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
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
private fun StrategyOption(
    option: JSONObject, quantity: Long, unit: String, selected: Boolean, enabled: Boolean, choose: () -> Unit,
) {
    val shortage = option.getLong("shortage")
    val over = option.getLong("over_budget_idr")
    val count = option.getInt("provider_count")
    Column(Modifier.fillMaxWidth().selectable(selected, enabled, Role.RadioButton, choose)
        .padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RadioButton(selected, onClick = null, enabled = enabled)
            Text(strategyNames.getValue(option.getString("strategy")), Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        }
        Text(rupiah(option.getLong("total_idr")), style = MaterialTheme.typography.titleLarge)
        Fact("Terpenuhi", "${quantity - shortage} $unit · $count dapur")
        Fact("Alternatif", "${option.getLong("alternative_capacity")} $unit")
        if (shortage > 0) {
            Text("Kurang $shortage $unit", color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelMedium)
        }
        if (over > 0) {
            Text("Melebihi anggaran ${rupiah(over)}", color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun StrategyChooser(model: AppModel, id: Long, onCreated: (JSONObject) -> Unit) {
    var comparison by remember(id, model.revision) { mutableStateOf<JSONObject?>(null) }
    var selected by remember(id, model.revision) { mutableStateOf("cheapest") }
    var simulating by remember { mutableStateOf(false) }
    val preview = comparison
    Block("Pembagian pekerjaan") {
        Hint("Bandingkan biaya, jumlah dapur, dan cadangan tanpa mengubah usulan atau persetujuan.")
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
            val quantity = preview.getLong("quantity")
            val unit = preview.text("unit")
            Fact("Kebutuhan", "$quantity $unit")
            Fact("Anggaran", rupiah(preview.getLong("budget_idr")))
            Heading("Pilih strategi")
            Hint("Biaya hanya untuk jumlah yang terpenuhi.")
            Column(Modifier.selectableGroup()) {
                options.forEach { option ->
                    val key = option.getString("strategy")
                    HorizontalDivider()
                    StrategyOption(option, quantity, unit, selected == key, !model.busy) { selected = key }
                }
                HorizontalDivider()
            }
            Hint(if (preview.getBoolean("splittable")) "Cadangan menyisakan sebanyak mungkin kapasitas di dapur lain."
                 else "Pesanan harus dalam satu slot. Cadangan mengutamakan slot terbesar di dapur lain.")
            Hint("Kapasitas alternatif belum dipesan atau dijamin.")
            if (options.any { it.getLong("shortage") > 0 || it.getLong("over_budget_idr") > 0 }) {
                Hint("Usulan yang masih kurang atau melebihi anggaran tidak bisa dikonfirmasi.")
            }
        }
        Notice("Usulan baru memakai data terbaru dan menggantikan usulan aktif. Semua pihak perlu menyetujui ulang.")
        Action("Buat usulan · ${strategyNames.getValue(selected)}") {
            model.submit("Usulan dibuat.") { api ->
                onCreated(api.post("requests/$id/proposals?strategy=$selected"))
            }
        }
    }
}
