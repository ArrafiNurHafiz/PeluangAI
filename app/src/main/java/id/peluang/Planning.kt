package id.peluang

import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.json.JSONObject

private fun JSONObject.statusLabel() = when (val status = text("status")) {
    "active" -> "Aktif"
    "invalid" -> "Tidak berlaku"
    "expired" -> "Kedaluwarsa"
    "confirmed" -> "Dikonfirmasi"
    "completed" -> "Selesai"
    "assigned" -> "Ditugaskan"
    "submitted" -> "Menunggu pemeriksaan"
    "revision" -> "Perlu revisi"
    "accepted" -> "Diterima"
    "cancelled" -> "Dibatalkan"
    "open" -> "Terbuka"
    "resolved" -> "Ditutup"
    else -> status
}

@Composable
private fun PlanningList(model: AppModel, proposals: Boolean, open: (Long) -> Unit) {
    val name = if (proposals) "usulan" else "pesanan"
    var records by remember { mutableStateOf<List<JSONObject>?>(null) }
    Load(model) { api -> records = api.list(if (proposals) "proposals" else "orders") }
    val rows = records ?: return
    if (rows.isEmpty()) Text("Belum ada $name untuk Anda.")
    for (item in rows) key(item.getLong("id")) {
        val id = item.getLong("id")
        val owner = item.getBoolean("is_owner")
        Block("${item.text("category")} · ${item.text("region")}") {
            val role = if (owner) "Pemesan" else "Penyedia"
            Text("${item.statusLabel()} · $role · Permintaan #${item.getLong("request_id")} versi ${item.getLong("version")}")
            if (proposals) {
                Text("${item.getLong("quantity")} ${item.text("unit")} · Berlaku hingga ${wib(item.text("expires_at"))} WIB")
                if (owner) Text("Total alokasi ${rupiah(item.getLong("total_idr"))}")
                if (item.getBoolean("can_confirm")) Text("Siap dikonfirmasi")
            } else {
                val tasks = item.rows("tasks")
                Text("${tasks.size} tugas · ${tasks.count { it.getBoolean("has_open_incident") }} insiden terbuka")
                if (item.text("unit").equals("hari", ignoreCase = true)) {
                    val pending = tasks.count { it.isNull("returned_at") }
                    if (pending > 0) Text("$pending aset belum kembali")
                }
            }
            Action("Lihat $name #$id") { open(id) }
        }
    }
}

@Composable
private fun WorkTerms(record: JSONObject) {
    val role = if (record.getBoolean("is_owner")) "Pemesan" else "Penyedia"
    Block("${record.text("category")} · ${record.text("region")}") {
        Text("${record.statusLabel()} · Anda sebagai $role")
        Text("Permintaan #${record.getLong("request_id")} · Pemesan #${record.getLong("owner_id")}")
        Text(record.text("specification"))
        Text("Jadwal: ${wib(record.text("starts_at"))} sampai ${wib(record.text("ends_at"))} WIB")
        Text("Dibuat ${wib(record.text("created_at"))} WIB")
    }
}

@Composable
private fun ConfirmAction(label: String, explanation: String, perform: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    Action(label) { asking = true }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("$label?") },
        text = { Text(explanation) },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Batal") } },
        confirmButton = {
            TextButton(onClick = {
                asking = false
                perform()
            }) { Text(label) }
        },
    )
}

@Composable
private fun ShortageDraft(model: AppModel, record: JSONObject, shortage: Long) {
    if (!record.getBoolean("is_owner") || shortage == 0L) return
    Block("Kekurangan $shortage ${record.text("unit")}") {
        Text("Draf baru tidak mengubah permintaan semula. Periksa kembali anggaran dan jadwalnya.")
        Action("Buat draf untuk kekurangan") {
            model.submit(refresh = false) { api ->
                val draft = api.get("requests/${record.getLong("request_id")}")
                draft.remove("id")
                draft.put("quantity", shortage)
                model.newRequest(draft)
            }
        }
    }
}

@Composable
fun Proposals(model: AppModel) {
    var selected by remember { mutableStateOf<Long?>(null) }
    val id = selected
    if (id == null) {
        PlanningList(model, proposals = true) { selected = it }
        return
    }
    BackHandler(enabled = !model.busy) { selected = null }
    Action("Daftar usulan") { selected = null }
    key(id) {
        var detail by remember { mutableStateOf<JSONObject?>(null) }
        Load(model) { api -> detail = api.get("proposals/$id") }
        detail?.let { plan -> ProposalDetail(model, plan) { selected = it } }
    }
}

@Composable
private fun ProposalDetail(model: AppModel, plan: JSONObject, newVersion: (Long) -> Unit) {
    val id = plan.getLong("id")
    val owner = plan.getBoolean("is_owner")
    val active = plan.text("status") == "active"
    val unit = plan.text("unit")
    val shortage = plan.getLong("shortage")
    val allocations = plan.rows("allocations")
    Heading("Usulan #$id · Versi ${plan.getLong("version")}")
    WorkTerms(plan)
    Block("Kebutuhan ${plan.getLong("quantity")} $unit") {
        Text(if (plan.getBoolean("splittable")) "Dapat dibagi ke beberapa slot" else "Harus terpenuhi dalam satu slot")
        Text("Tenggat permintaan: ${wib(plan.text("deadline"))} WIB")
        Text("Batas konfirmasi: ${wib(plan.text("expires_at"))} WIB")
        if (shortage > 0) Text("Masih kurang $shortage $unit. Usulan ini tidak dapat dikonfirmasi.")
    }
    if (owner) {
        val total = plan.getLong("total_idr")
        val budget = plan.getLong("budget_idr")
        val savings = plan.getLong("savings_idr")
        val excess = plan.getLong("over_budget_idr")
        Block("Total alokasi ${rupiah(total)}") {
            if (savings > 0) {
                Text("Sebelum penawaran khusus: ${rupiah(total + savings)}")
                Text("Penghematan: ${rupiah(savings)}")
            }
            Text("Anggaran: ${rupiah(budget)}")
            Text(if (excess > 0) "Melebihi anggaran ${rupiah(excess)}" else "Sisa anggaran ${rupiah(budget - total)}")
        }
        ShortageDraft(model, plan, shortage)
    } else {
        Text("Hanya alokasi dan keputusan Anda yang ditampilkan.")
    }
    if (allocations.isEmpty()) Text("Belum ada slot yang dialokasikan.")
    for (part in allocations) key(part.getLong("slot_id")) {
        val rate = part.getLong("rate_idr")
        val quantity = part.getLong("quantity")
        Block("Slot #${part.getLong("slot_id")} · Penyedia #${part.getLong("provider_id")}") {
            Text("$quantity $unit × ${rupiah(rate)} = ${rupiah(quantity * rate)}")
            if (!part.isNull("profile_rate_idr")) {
                val original = part.getLong("profile_rate_idr")
                Text("Tarif profil: ${rupiah(original)} per $unit. Hemat ${rupiah((original - rate) * quantity)}.")
            }
            if (part.text("note").isNotEmpty()) Text("Catatan: ${part.text("note")}")
            if (!owner && active && rate > 0) PriceOffer(model, id, part, unit, newVersion)
        }
    }
    ProposalDecisions(model, plan, allocations)
}

@Composable
private fun PriceOffer(model: AppModel, proposalId: Long, part: JSONObject, unit: String, newVersion: (Long) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Action(if (expanded) "Tutup penawaran" else "Tawarkan harga lebih rendah") { expanded = !expanded }
    if (!expanded) return
    var price by remember { mutableStateOf("") }
    var note by remember { mutableStateOf(part.text("note")) }
    val current = part.getLong("rate_idr")
    val amount = price.toLongOrNull()
    val validPrice = amount != null && amount in 0L until current
    Field("Tarif baru per $unit (Rp)", price, numeric = true) { price = it }
    if (amount != null && validPrice) {
        val quantity = part.getLong("quantity")
        Text("Subtotal ${rupiah(amount * quantity)} · Tambahan penghematan ${rupiah((current - amount) * quantity)}")
    } else if (price.isNotBlank()) Text("Masukkan bilangan bulat dari 0 sampai ${current - 1}.")
    Field("Catatan (opsional, maksimal 300 karakter)", note) { note = it }
    val validNote = note.trim().validText(300)
    if (!validNote) Text("Periksa catatan. Gunakan maksimal 300 karakter tanpa karakter NUL.")
    Text("Penawaran membuat versi baru dengan alokasi yang sama. Semua pihak harus menyetujui lagi.")
    Action("Kirim penawaran", enabled = validPrice && validNote) {
        model.submit("Penawaran terkirim. Tinjau versi baru.") { api ->
            val updated = api.post("proposals/$proposalId/offers", json(
                "slot_id" to part.getLong("slot_id"), "rate_idr" to amount, "note" to note.trim(),
            ))
            newVersion(updated.getLong("id"))
        }
    }
}

private fun String.validText(limit: Int) = '\u0000' !in this && codePointCount(0, length) <= limit

@Composable
private fun ProposalDecisions(model: AppModel, plan: JSONObject, allocations: List<JSONObject>) {
    val id = plan.getLong("id")
    val owner = plan.getBoolean("is_owner")
    val ownerId = plan.getLong("owner_id")
    val decisions = plan.rows("decisions").associateBy { it.getLong("user_id") }
    val participants = linkedSetOf<Long>()
    if (owner) participants.add(ownerId)
    for (part in allocations) participants.add(part.getLong("provider_id"))
    val myId = if (owner) ownerId else participants.first()
    var orderId by remember { mutableStateOf<Long?>(null) }
    Block("Keputusan versi ${plan.getLong("version")}") {
        for (participant in participants) key(participant) {
            val who = when (participant) {
                myId -> "Anda"
                ownerId -> "Pemesan"
                else -> "Penyedia #$participant"
            }
            val decision = decisions[participant]
            if (decision == null) Text("$who: belum memutuskan")
            else {
                val result = if (decision.getBoolean("approved")) "setuju" else "menolak"
                Text("$who: $result · ${wib(decision.text("decided_at"))} WIB")
            }
        }
        if (orderId != null) {
            Text("Pesanan #$orderId dibuat. Buka menu Pesanan untuk melihat tugas.")
        } else if (plan.text("status") == "active") {
            if (decisions[myId] == null) {
                Action("Setujui usulan") {
                    model.submit("Usulan disetujui.") { api -> api.post("proposals/$id/decision", json("approved" to true)) }
                }
            }
            ConfirmAction("Tolak usulan", "Versi ini tidak akan berlaku lagi bagi semua pihak.") {
                model.submit("Usulan ditolak.") { api -> api.post("proposals/$id/decision", json("approved" to false)) }
            }
            if (owner && plan.getBoolean("can_confirm")) {
                ConfirmAction("Konfirmasi pesanan", "Pesan semua alokasi senilai ${rupiah(plan.getLong("total_idr"))}? Kuota slot akan dicadangkan.") {
                    model.submit("Pesanan dikonfirmasi.") { api -> orderId = api.confirm(id).getLong("order_id") }
                }
            } else if (owner) Text("Konfirmasi memerlukan jumlah lengkap, biaya sesuai anggaran, dan persetujuan semua pihak.")
        }
    }
}

@Composable
fun Orders(model: AppModel) {
    var selected by remember { mutableStateOf<Long?>(null) }
    var selectedTask by remember { mutableStateOf<Long?>(null) }
    val id = selected
    val taskId = selectedTask
    if (id == null) {
        PlanningList(model, proposals = false) { selected = it }
        return
    }
    val back = { if (taskId != null) selectedTask = null else selected = null }
    BackHandler(enabled = !model.busy, onBack = back)
    Action(if (taskId == null) "Daftar pesanan" else "Kembali ke pesanan #$id", onClick = back)
    key(id, taskId) {
        var detail by remember { mutableStateOf<JSONObject?>(null) }
        var incidents by remember { mutableStateOf<List<JSONObject>?>(null) }
        Load(model) { api ->
            detail = api.get("orders/$id")
            if (taskId != null) incidents = api.list("tasks/$taskId/incidents")
        }
        detail?.let { order ->
            val tasks = order.rows("tasks")
            if (taskId == null) {
                Heading("Pesanan #$id · Usulan #${order.getLong("proposal_id")} versi ${order.getLong("version")}")
                WorkTerms(order)
                ShortageDraft(model, order, tasks.sumOf { it.getLong("released") })
                for (task in tasks) key(task.getLong("id")) {
                    OrderTask(model, order, task, { detail = it }) { selectedTask = task.getLong("id") }
                }
            } else {
                val task = tasks.first { it.getLong("id") == taskId }
                Heading("Insiden tugas #$taskId · ${task.statusLabel()}")
                incidents?.let { TaskIncidents(model, order, task, it) }
            }
        }
    }
}

@Composable
private fun OrderTask(
    model: AppModel, order: JSONObject, task: JSONObject, updateOrder: (JSONObject) -> Unit, viewIncidents: () -> Unit,
) {
    val id = task.getLong("id")
    val owner = order.getBoolean("is_owner")
    val status = task.text("status")
    val unit = order.text("unit")
    val open = task.getBoolean("has_open_incident")
    val original = task.getLong("original_quantity")
    val released = task.getLong("released")
    val quantity = original - released
    fun transition(action: String, message: String) {
        model.submit(message) { api -> api.post("tasks/$id/transition", json("action" to action)) }
    }
    Block("Tugas #$id · ${task.statusLabel()}") {
        Text("Penyedia #${task.getLong("provider_id")} · Slot #${task.getLong("slot_id")}")
        Text("Alokasi saat ini: $quantity $unit")
        if (released > 0) Text("Semula $original $unit, dilepas $released $unit.")
        when {
            open -> Text("Selesaikan insiden sebelum melanjutkan tugas.")
            !owner && (status == "assigned" || status == "revision") -> {
                Action("Serahkan hasil") { transition("submit", "Hasil diserahkan untuk diperiksa.") }
            }
            owner && status == "submitted" -> {
                ConfirmAction("Terima hasil", "Terima $quantity $unit untuk tugas #$id? Hasil tidak dapat direvisi setelah diterima.") {
                    transition("accept", "Hasil diterima.")
                }
                Action("Minta revisi") { transition("revise", "Revisi diminta.") }
            }
        }
        if (unit.equals("hari", ignoreCase = true)) {
            if (!task.isNull("returned_at")) {
                Text("Dikembalikan ${wib(task.text("returned_at"))} WIB")
            } else {
                Text("Pengembalian belum tercatat.")
                if (!owner && !open) {
                    // The server checks the start time; the phone clock may be wrong.
                    ConfirmAction("Catat pengembalian",
                        "Pastikan aset tugas #$id sudah Anda terima kembali. Aset akan tersedia untuk disewa lagi dan insiden baru tidak dapat dibuat.") {
                        model.submit("Pengembalian dicatat.", refresh = false) { api ->
                            updateOrder(api.post("tasks/$id/return"))
                        }
                    }
                }
            }
        }
        val label = when {
            open -> "Tinjau insiden"
            status == "accepted" || status == "cancelled" || !task.isNull("returned_at") -> "Riwayat insiden"
            else -> "Lihat atau laporkan insiden"
        }
        Action(label, onClick = viewIncidents)
    }
}

@Composable
private fun TaskIncidents(model: AppModel, order: JSONObject, task: JSONObject, incidents: List<JSONObject>) {
    val owner = order.getBoolean("is_owner")
    val unit = order.text("unit")
    val quantity = task.getLong("quantity")
    if (incidents.isEmpty()) Text("Belum ada insiden pada tugas ini.")
    for (incident in incidents.asReversed()) key(incident.getLong("id")) {
        val id = incident.getLong("id")
        val requesterApproved = incident.getBoolean("requester_approved")
        val providerApproved = incident.getBoolean("provider_approved")
        val completed = incident.getLong("completed_quantity")
        val reporter = if (incident.getLong("created_by") == order.getLong("owner_id")) "pemesan" else "penyedia"
        Block("Insiden #$id · ${incident.statusLabel()}") {
            Text("Dilaporkan $reporter pada ${wib(incident.text("created_at"))} WIB")
            Text(incident.text("description"))
            Text("Hasil selesai: $completed $unit")
            Text("Penyelesaian: ${incident.text("resolution")}")
            Text("Pemesan: ${if (requesterApproved) "setuju" else "belum setuju"}")
            Text("Penyedia: ${if (providerApproved) "setuju" else "belum setuju"}")
            if (incident.text("status") == "open") {
                val outcome = if (completed == 0L) "Tugas akan dibatalkan." else "Hasil $completed $unit akan diserahkan untuk diperiksa."
                val effect = "$outcome Kuota yang akan dilepas: ${quantity - completed} $unit."
                Text(effect)
                val approved = if (owner) requesterApproved else providerApproved
                if (!approved) {
                    ConfirmAction("Setujui penyelesaian", effect) {
                        model.submit("Penyelesaian disetujui.") { api -> api.post("incidents/$id/approve") }
                    }
                } else if (owner && providerApproved) {
                    ConfirmAction("Tutup insiden", effect) {
                        model.submit("Insiden ditutup.") { api -> api.post("incidents/$id/resolve") }
                    }
                } else Text("Pemesan dapat menutup insiden setelah kedua pihak setuju.")
            }
        }
    }
    if (task.isNull("returned_at") && task.text("status") != "accepted" && task.text("status") != "cancelled" &&
        incidents.none { it.text("status") == "open" }) {
        IncidentForm(model, task.getLong("id"), quantity, unit)
    }
}

@Composable
private fun IncidentForm(model: AppModel, taskId: Long, quantity: Long, unit: String) {
    var description by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var resolution by remember { mutableStateOf("") }
    val completed = amount.toLongOrNull()
    val validAmount = completed != null && completed in 0L..quantity
    val validText = description.trim().validText(4000) && resolution.trim().validText(4000)
    Block("Laporkan insiden") {
        Field("Uraian insiden", description) { description = it }
        Field("Jumlah selesai ($unit, 0–$quantity)", amount, numeric = true) { amount = it }
        if (amount.isNotEmpty() && !validAmount) Text("Isi bilangan bulat dari 0 sampai $quantity.")
        Field("Usulan penyelesaian", resolution) { resolution = it }
        if (!validText) Text("Gunakan maksimal 4.000 karakter per kolom teks tanpa karakter NUL.")
        Text("Tugas akan ditangguhkan sampai kedua pihak setuju dan pemesan menutup insiden.")
        Action("Kirim laporan", enabled = description.isNotBlank() && resolution.isNotBlank() && validAmount && validText) {
            model.submit("Insiden dilaporkan. Kedua pihak perlu menyetujui penyelesaian.") { api ->
                api.post("tasks/$taskId/incidents", json(
                    "description" to description.trim(), "completed_quantity" to completed, "resolution" to resolution.trim(),
                ))
            }
        }
    }
}
