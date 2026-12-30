package id.peluang

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.json.JSONObject

internal fun JSONObject.isCateringOrder(): Boolean = when (text("category").lowercase()) {
    "katering", "catering", "makanan", "food" -> when (text("unit").lowercase()) {
        "hari", "sesi" -> false
        else -> true
    }
    else -> false
}

@Composable
internal fun RecoveryOptions(model: AppModel, tasks: List<JSONObject>, openIncident: (Long) -> Unit) {
    val released = remember(tasks) { tasks.filter { it.getLong("released") > 0L } }
    val active = remember(tasks) { tasks.filter { it.text("status") != "cancelled" && it.text("status") != "accepted" } }
    if (released.isEmpty() && active.isEmpty()) return
    Block("Pemulihan porsi") {
        for (task in released) {
            val id = task.getLong("id")
            MenuTile(Mark.Split, "Tinjau pemulihan tugas #$id", "${task.getLong("released")} porsi dilepas · Buka riwayat insiden") {
                openIncident(id)
            }
        }
        if (active.isNotEmpty()) {
            if (released.isNotEmpty()) HorizontalDivider()
            Hint("Pilih tugas untuk melihat dampaknya jika satu dapur berhenti. Simulasi tidak mengubah pesanan atau kuota.")
            var selected by remember { mutableStateOf("") }
            val options = remember(active) {
                active.map { task ->
                    task.getLong("id").toString() to
                        "Tugas #${task.getLong("id")} · Slot #${task.getLong("slot_id")} · ${task.getLong("quantity")} porsi"
                }
            }
            Choice("Tugas untuk simulasi", selected, options) { selected = it }
            val id = selected.toLongOrNull()
            if (id != null && active.any { it.getLong("id") == id }) key(id, tasks) {
                RecoveryReview(model, taskId = id)
            }
        }
    }
}

@Composable
private fun CostSummary(view: JSONObject, cost: Long, estimate: Boolean) {
    val changed = cost - view.getLong("incident_waived_idr")
    val balance = view.getLong("remaining_idr") - cost
    Heading("Biaya pengganti")
    Fact("Dana tersedia", rupiah(view.getLong("remaining_idr")))
    Fact(if (estimate) "Estimasi pengganti" else "Biaya usulan pengganti", rupiah(cost))
    Fact("Perubahan biaya", if (changed > 0) "+${rupiah(changed)}" else rupiah(changed))
    if (balance < 0) Notice("Kurang ${rupiah(-balance)}. Penggantian belum bisa dikonfirmasi.")
    else Fact("Sisa setelah penggantian", rupiah(balance))
    HorizontalDivider()
    Heading("Perhitungan dana tersedia")
    Fact("Anggaran awal", rupiah(view.getLong("budget_idr")))
    Fact("Seluruh biaya lama", rupiah(view.getLong("old_cost_idr")))
    Fact("Total dibebaskan", rupiah(view.getLong("waived_idr")))
    if (!view.getBoolean("simulation")) Fact("Bebas biaya di insiden ini", rupiah(view.getLong("incident_waived_idr")))
}

@Composable
private fun Candidates(view: JSONObject) {
    val unit = view.text("unit")
    HorizontalDivider()
    Heading("Calon pengganti")
    val candidates = view.rows("candidates")
    if (candidates.isEmpty()) {
        Hint("Belum ada slot pengganti yang cocok. Perbarui data setelah dapur menambah kapasitas.")
        return
    }
    Hint("Kuota belum dipesan. Hanya dapur yang menyatakan minat baru yang bisa masuk usulan.")
    for ((index, candidate) in candidates.withIndex()) {
        val amount = candidate.getLong("quantity")
        val rate = candidate.getLong("rate_idr")
        if (index > 0) HorizontalDivider()
        Text("Dapur #${candidate.getLong("asset_id")} · Slot #${candidate.getLong("slot_id")}",
            style = MaterialTheme.typography.titleSmall)
        Hint(if (candidate.getBoolean("interested")) "Berminat, belum dikonfirmasi" else "Belum menyatakan minat")
        Fact("Tersedia", "${candidate.getLong("capacity")} $unit")
        Fact("Tarif per $unit", rupiah(rate))
        if (amount > 0) Fact("Estimasi $amount $unit", rupiah(amount * rate))
    }
}

@Composable
internal fun RecoveryReview(
    model: AppModel, taskId: Long? = null, incidentId: Long? = null, openOrder: ((Long) -> Unit)? = null,
) {
    val path = if (taskId != null) "tasks/$taskId/recovery" else "incidents/$incidentId/recovery"
    var preview by remember(path, model.revision) { mutableStateOf<JSONObject?>(null) }
    var published by remember(path) { mutableStateOf<Long?>(null) }
    val view = preview
    fun calculate() = model.submit(refresh = false) { api -> preview = api.get(path) }
    if (view == null) {
        Secondary(if (taskId != null) "Simulasikan kehilangan dapur" else "Tinjau biaya dan pengganti", onClick = ::calculate)
        RecoveryAdvice(model, taskId, incidentId)
        return
    }
    if (!view.isNull("recovery_order_id")) {
        Notice("Pengganti dikonfirmasi di pesanan #${view.getLong("recovery_order_id")} untuk ${view.getLong("released_quantity")} ${view.text("unit")} senilai ${rupiah(view.getLong("estimated_idr"))}.")
        if (openOrder != null) Secondary("Buka pesanan pengganti") { openOrder(view.getLong("recovery_order_id")) }
        Secondary("Perbarui perhitungan", onClick = ::calculate)
        return
    }
    val unit = view.text("unit")
    val released = view.getLong("released_quantity")
    val shortage = view.getLong("shortage")
    val simulation = view.getBoolean("simulation")
    val result = if (shortage > 0) "Masih kurang $shortage $unit" else "Kapasitas cukup untuk $released $unit"
    Text(if (simulation) "Simulasi: ${result.replaceFirstChar { it.lowercaseChar() }}" else result,
        Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleLarge,
        color = if (shortage > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary)
    Fact(if (simulation) "Perlu diganti" else "Dilepas di insiden ini", "$released $unit")
    Fact("Tetap tercakup", "${view.getLong("retained_quantity")} $unit")
    Secondary("Perbarui perhitungan", onClick = ::calculate)
    if (!view.getBoolean("delivery_possible")) {
        Notice("Waktu mulai sudah lewat. Permintaan pengganti tidak dapat dipesan lagi.")
        return
    }
    Fact("Bisa diganti", "${released - shortage} dari $released $unit")
    if (!view.isNull("recovery_request_id")) {
        Fact("Belum ada yang bersedia", "${view.getLong("willing_shortage")} $unit")
    }
    if (simulation) Hint("Semua bagian dapur ini yang belum diterima ikut dihitung, termasuk pesanan pengganti. Biaya lama tetap berlaku.")
    if (shortage > 0) Hint("Estimasi biaya hanya untuk jumlah yang bisa diganti.")
    HorizontalDivider()
    CostSummary(view, view.getLong("estimated_idr"), estimate = true)
    Candidates(view)
    key(view, published) { RecoveryAdvice(model, taskId, incidentId) }
    val linked = published ?: if (view.isNull("recovery_request_id")) null else view.getLong("recovery_request_id")
    if (linked != null) {
        Notice("Permintaan pengganti #$linked sudah terbit. Tunggu minat baru, lalu susun usulan di Kebutuhan.")
        Action("Buka kebutuhan") { model.open(Page.Requests, linked) }
    } else if (view.getBoolean("can_publish")) {
        Hint("Terbitkan hanya porsi yang dilepas, dengan standar dan jadwal semula. Pemesan dan tiap pengganti harus menyetujui usulan baru sebelum pemesan mengonfirmasi.")
        Action("Terbitkan pemulihan ${view.getLong("released_quantity")} ${view.text("unit")}") {
            model.submit("Permintaan pengganti terbit.", refresh = false) { api ->
                published = api.post(path).getLong("request_id")
            }
        }
    }
}

/** Follow the signed version's actual rate, not the current listing estimate. */
@Composable
internal fun RecoveryBudget(model: AppModel, plan: JSONObject): Boolean {
    val incidentId = plan.getLong("recovery_incident_id")
    if (plan.text("status") != "active") {
        Hint("Pemulihan insiden #$incidentId")
        return false
    }
    var preview by remember(incidentId, model.revision) { mutableStateOf<JSONObject?>(null) }
    Load(model) { api -> preview = api.get("incidents/$incidentId/recovery") }
    val view = preview
    if (view == null) {
        if (model.busy) Hint("Memeriksa sisa anggaran pesanan…")
        else Secondary("Muat ulang anggaran pemulihan") { model.refresh() }
        return false
    }
    if (!view.isNull("recovery_order_id")) {
        Notice("Pengganti sudah dikonfirmasi. Perbarui usulan.")
        return false
    }
    val cost = plan.getLong("total_idr")
    Block("Pemulihan pesanan #${view.getLong("order_id")} · Insiden #$incidentId") {
        val unit = view.text("unit")
        Fact("Dilepas di insiden ini", "${view.getLong("released_quantity")} $unit")
        Fact("Tetap tercakup", "${view.getLong("retained_quantity")} $unit")
        CostSummary(view, cost, estimate = false)
    }
    return cost <= view.getLong("remaining_idr")
}
