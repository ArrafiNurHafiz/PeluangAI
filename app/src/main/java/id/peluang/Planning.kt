package id.peluang

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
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

private class OrderProgress(order: JSONObject, tasks: List<JSONObject>) {
    val label: String
    val original: Long
    val released: Long
    val received: Long
    val attention: String

    init {
        val owner = order.getBoolean("is_owner")
        val rental = order.text("unit").equals("hari", ignoreCase = true)
        val needsAction = if (owner) "submitted" else "revision"
        var ordered = 0L
        var delivered = 0L
        var dropped = 0L
        var accepted = 0
        var incidents = 0
        var late = 0
        var soon = 0
        var unreported = 0
        var waiting = 0
        var pending = 0
        for (task in tasks) {
            ordered += task.getLong("original_quantity")
            dropped += task.getLong("released")
            val status = task.text("status")
            if (status == "accepted") {
                delivered += task.getLong("quantity")
                accepted++
            }
            if (task.getBoolean("has_open_incident")) incidents++
            else if (status == needsAction) waiting++
            if (rental && task.isNull("returned_at")) pending++
            // Use the server's risk assessment, not the device clock.
            when (task.text("warning")) {
                "overdue", "overdue_unreported", "submitted_late" -> late++
                "due_soon" -> soon++
                "unreported" -> unreported++
            }
        }
        original = ordered
        received = delivered
        released = dropped
        label = "$accepted dari ${tasks.size} tugas diterima"
        attention = buildList {
            if (incidents > 0) add("$incidents insiden terbuka")
            if (late > 0) add("$late tugas terlambat")
            if (soon > 0) add("$soon tugas jatuh tempo dalam 30 menit")
            if (unreported > 0) add("$unreported tugas belum dilaporkan")
            if (waiting > 0) add(if (owner) "$waiting hasil perlu diperiksa" else "$waiting tugas perlu direvisi")
            if (pending > 0) add("$pending aset belum tercatat kembali")
        }.joinToString(" · ")
    }
}

private data class PlanningEntry(val record: JSONObject, val summary: String, val attention: String)

private fun planningEntry(record: JSONObject, proposals: Boolean): PlanningEntry {
    val unit = record.text("unit")
    if (!proposals) {
        val progress = OrderProgress(record, record.rows("tasks"))
        return PlanningEntry(record, "${progress.received} dari ${progress.original} $unit diterima · ${progress.label}", progress.attention)
    }
    val owner = record.getBoolean("is_owner")
    val needed = record.getLong("quantity")
    val summary = if (owner) "$needed $unit · ${rupiah(record.getLong("total_idr"))}" else {
        val share = record.rows("allocations").sumOf { it.getLong("quantity") }
        "Bagian Anda: $share dari $needed $unit"
    }
    val attention = when {
        record.text("status") != "active" -> ""
        record.getBoolean("can_confirm") -> "Siap dikonfirmasi"
        record.getLong("shortage") > 0 -> "Kurang ${record.getLong("shortage")} $unit"
        owner && record.getLong("over_budget_idr") > 0 -> "Melebihi anggaran ${rupiah(record.getLong("over_budget_idr"))}"
        record.rows("decisions").none { !owner || it.getLong("user_id") == record.getLong("owner_id") } -> "Menunggu keputusan Anda"
        else -> ""
    }
    return PlanningEntry(record, summary, attention)
}

@Composable
private fun PlanningList(model: AppModel, proposals: Boolean, open: (Long) -> Unit) {
    val name = if (proposals) "usulan" else "pesanan"
    var records by remember { mutableStateOf<List<JSONObject>?>(null) }
    Load(model) { api -> records = api.list(if (proposals) "proposals" else "orders") }
    val rows = records ?: return
    if (rows.isEmpty()) {
        ScreenIntro("Belum ada $name untuk Anda.", if (proposals)
            "Hitung pembagian di Kebutuhan. Bagi penyedia, usulan muncul saat slot terpilih."
        else "Tugas muncul setelah semua pihak setuju dan pemesan mengonfirmasi usulan.")
        if (proposals) {
            MenuTile(Mark.Request, "Buka kebutuhan", "Hitung pembagian untuk permintaan Anda.") { model.open(Page.Requests) }
            MenuTile(Mark.Shop, "Cari peluang", "Temukan permintaan yang cocok dengan slot Anda.") { model.open(Page.Opportunities) }
        } else {
            MenuTile(Mark.Split, "Buka pembagian", "Periksa usulan dan persetujuan.") { model.open(Page.Proposals) }
        }
        return
    }
    val entries = remember(rows, proposals) {
        val queue = rows.mapTo(ArrayList<PlanningEntry>(rows.size)) { planningEntry(it, proposals) }
        queue.sortBy {
            when {
                it.attention.isNotEmpty() -> 0
                it.record.text("status") == "active" -> 1
                else -> 2
            }
        }
        queue
    }
    val flagged = entries.count { it.attention.isNotEmpty() }
    ScreenIntro(if (proposals) "Usulan pembagian" else "Pesanan Anda",
        if (flagged > 0) "$flagged dari ${rows.size} $name perlu ditinjau" else "${rows.size} $name")
    Column(Modifier.fillMaxWidth()) {
        for ((item, summary, attention) in entries) key(item.getLong("id")) {
            val id = item.getLong("id")
            val role = if (item.getBoolean("is_owner")) "Pemesan" else "Penyedia"
            val deadline = if (proposals) "Batas konfirmasi ${wib(item.text("expires_at"))} WIB"
                else "Selesai ${wib(item.text("ends_at"))} WIB"
            HorizontalDivider()
            Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = !LocalBusy.current, role = Role.Button) { open(id) }
                .padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Text("${item.text("category")} · ${item.text("region")}", Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge)
                    Glyph(Mark.Right, MaterialTheme.colorScheme.onSurfaceVariant, 18.dp)
                }
                Text(summary, style = MaterialTheme.typography.titleSmall)
                if (attention.isNotEmpty()) Text(attention, style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Glyph(Mark.Calendar, MaterialTheme.colorScheme.onSurfaceVariant, 17.dp)
                    Hint(deadline)
                }
                Hint("$role · ${item.statusLabel()} · Permintaan #${item.getLong("request_id")} · Versi ${item.getLong("version")}")
                Text("Lihat $name #$id", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

@Composable
private fun WorkTerms(record: JSONObject) {
    Block("Permintaan #${record.getLong("request_id")}") {
        Fact("Pemesan", "#${record.getLong("owner_id")}")
        if (!record.isNull("proposal_id")) Fact("Usulan", "#${record.getLong("proposal_id")} · Versi ${record.getLong("version")}")
        if (!record.isNull("created_at")) {
            val label = if (record.isNull("proposal_id")) "Usulan dibuat" else "Pesanan dibuat"
            Fact(label, "${wib(record.text("created_at"))} WIB")
        }
        if (!record.isNull("recovery_incident_id")) Fact("Pengganti untuk", "Insiden #${record.getLong("recovery_incident_id")}")
        if (record.text("specification").isNotBlank()) {
            Heading("Spesifikasi")
            SelectionContainer { Text(record.text("specification")) }
        }
        QualityTerms(record)
    }
}

@Composable
private fun ConfirmAction(label: String, explanation: String, primary: Boolean = true, perform: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    if (primary) Action(label) { asking = true }
    else Secondary(label) { asking = true }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("$label?") },
        text = { Text(explanation) },
        dismissButton = { TextButton(onClick = { asking = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Batal") } },
        confirmButton = {
            TextButton(modifier = Modifier.heightIn(min = 48.dp), enabled = !LocalBusy.current, onClick = {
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
        Hint("Permintaan awal tidak berubah. Periksa anggaran dan jadwal di draf baru.")
        Secondary("Buat draf untuk kekurangan") {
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
    var selected by remember { mutableStateOf(model.targetId) }
    val id = selected
    val scroll = LocalPageScroll.current
    LaunchedEffect(id) { scroll.scrollTo(0) }
    if (id == null) {
        PlanningList(model, proposals = true) { selected = it }
        return
    }
    BackHandler(enabled = !model.busy) { selected = null }
    key(id) {
        var detail by remember { mutableStateOf<JSONObject?>(null) }
        Load(model) { api -> detail = api.get("proposals/$id") }
        detail?.let { plan -> ProposalDetail(model, plan) { selected = it } }
    }
    Secondary("Daftar usulan") { selected = null }
}

@Composable
private fun ProposalDetail(model: AppModel, plan: JSONObject, newVersion: (Long) -> Unit) {
    val id = plan.getLong("id")
    val owner = plan.getBoolean("is_owner")
    val active = plan.text("status") == "active"
    val unit = plan.text("unit")
    val shortage = plan.getLong("shortage")
    val allocations = plan.rows("allocations")
    val needed = plan.getLong("quantity")
    val role = if (owner) "Pemesan" else "Penyedia"
    ScreenIntro("${plan.text("category")} · ${plan.text("region")}",
        "Usulan #$id · Versi ${plan.getLong("version")} · $role · ${plan.statusLabel()}")
    Fact("Batas konfirmasi", "${wib(plan.text("expires_at"))} WIB")
    val allocated = if (owner) needed - shortage else allocations.sumOf { it.getLong("quantity") }
    val title = if (owner) "Terbagi" else "Bagian Anda"
    Heading("$title: $allocated dari $needed $unit")
    StepTrack(allocated.toFloat() / needed)
    if (!owner) Hint("Hanya bagian dan keputusan Anda yang ditampilkan.")
    Hint(if (plan.getBoolean("splittable")) "Bisa dibagi ke beberapa slot." else "Seluruh kebutuhan harus dari satu slot.")
    if (shortage > 0) Notice("Masih kurang $shortage $unit. Usulan ini tidak dapat dikonfirmasi.")
    if (owner) {
        val total = plan.getLong("total_idr")
        val budget = plan.getLong("budget_idr")
        val savings = plan.getLong("savings_idr")
        val excess = plan.getLong("over_budget_idr")
        Block("Rincian biaya") {
            Fact("Anggaran", rupiah(budget))
            if (savings > 0) {
                Fact("Sebelum penawaran", rupiah(total + savings))
                Fact("Penghematan", rupiah(savings))
            }
            Fact("Total alokasi", rupiah(total))
            if (excess > 0) Notice("Biaya melebihi anggaran sebesar ${rupiah(excess)}.")
            else Fact("Sisa anggaran", rupiah(budget - total))
        }
    }
    if (plan.isNull("recovery_incident_id")) ShortageDraft(model, plan, shortage)
    val budgetReady = if (owner && active && !plan.isNull("recovery_incident_id")) RecoveryBudget(model, plan) else true
    Block("Jadwal") {
        Fact("Tenggat permintaan", "${wib(plan.text("deadline"))} WIB")
        Fact("Mulai", "${wib(plan.text("starts_at"))} WIB")
        Fact("Selesai", "${wib(plan.text("ends_at"))} WIB")
    }
    WorkTerms(plan)
    if (allocations.isEmpty()) {
        EmptyMessage("Belum ada slot yang dialokasikan.", "Periksa minat penyedia dan hitung kembali pembagian di Kebutuhan.")
    } else {
        Block(if (owner) "Rincian per slot" else "Slot Anda") {
            for ((index, part) in allocations.withIndex()) key(part.getLong("slot_id")) {
                if (index > 0) HorizontalDivider()
                Heading("Slot #${part.getLong("slot_id")} · Penyedia #${part.getLong("provider_id")}")
                val rate = part.getLong("rate_idr")
                val quantity = part.getLong("quantity")
                Fact("$quantity $unit × ${rupiah(rate)}", rupiah(quantity * rate))
                if (!part.isNull("profile_rate_idr")) {
                    val original = part.getLong("profile_rate_idr")
                    Fact("Tarif profil", "${rupiah(original)} per $unit")
                    Fact("Hemat", rupiah((original - rate) * quantity))
                }
                if (part.text("note").isNotEmpty()) Text("Catatan: ${part.text("note")}")
                if (owner && !unit.equals("hari", ignoreCase = true)) ProposalBusiness(model, part.getLong("provider_id"))
                if (!owner && active && rate > 0) PriceOffer(model, id, part, unit, newVersion)
            }
        }
    }
    ProposalDecisions(model, plan, allocations, budgetReady)
}

@Composable
private fun PriceOffer(model: AppModel, proposalId: Long, part: JSONObject, unit: String, newVersion: (Long) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Secondary(if (expanded) "Tutup penawaran" else "Tawarkan harga lebih rendah") { expanded = !expanded }
    if (!expanded) return
    var price by remember { mutableStateOf("") }
    var note by remember { mutableStateOf(part.text("note")) }
    val current = part.getLong("rate_idr")
    val amount = price.toLongOrNull()
    val validPrice = amount != null && amount in 0L until current
    Hint("Masukkan tarif di bawah ${rupiah(current)} per $unit, tanpa tanda titik.")
    Field("Tarif baru per $unit (Rp)", price, numeric = true) { price = it }
    if (amount != null && validPrice) {
        val quantity = part.getLong("quantity")
        Fact("Subtotal baru", rupiah(amount * quantity))
        Fact("Tambahan hemat", rupiah((current - amount) * quantity))
    } else if (price.isNotBlank()) {
        Text("Masukkan bilangan bulat dari 0 sampai ${current - 1}.", color = MaterialTheme.colorScheme.error)
    }
    Field("Catatan (opsional)", note) { note = it }
    val validNote = note.trim().validText(300)
    if (validNote) Hint("Maksimal 300 karakter.")
    else Text("Gunakan maksimal 300 karakter tanpa karakter NUL.", color = MaterialTheme.colorScheme.error)
    Notice("Penawaran membuat versi baru. Pembagian tetap sama, tetapi semua pihak harus menyetujui lagi.")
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
private fun ProposalDecisions(model: AppModel, plan: JSONObject, allocations: List<JSONObject>, budgetReady: Boolean) {
    val id = plan.getLong("id")
    val owner = plan.getBoolean("is_owner")
    val ownerId = plan.getLong("owner_id")
    val decisions = plan.rows("decisions").associateBy { it.getLong("user_id") }
    val participants = linkedSetOf<Long>()
    if (owner) participants.add(ownerId)
    for (part in allocations) participants.add(part.getLong("provider_id"))
    val myId = if (owner) ownerId else participants.first()
    var orderId by remember { mutableStateOf<Long?>(null) }
    Block("Persetujuan versi ${plan.getLong("version")}") {
        if (owner) {
            val approved = participants.count { decisions[it]?.getBoolean("approved") == true }
            Text("$approved dari ${participants.size} pihak setuju")
            StepTrack(approved.toFloat() / participants.size)
        }
        for (participant in participants) key(participant) {
            val who = if (participant == myId) "Anda" else "Penyedia #$participant"
            val decision = decisions[participant]
            if (decision == null) Fact(who, "Belum memutuskan")
            else {
                val result = if (decision.getBoolean("approved")) "Setuju" else "Menolak"
                Fact(who, "$result\n${wib(decision.text("decided_at"))} WIB")
            }
        }
        if (orderId != null) {
            Notice("Pesanan #$orderId dibuat. Lihat tugas di daftar pesanan.")
            Action("Buka daftar pesanan") { model.open(Page.Orders) }
        } else if (plan.text("status") == "active") {
            HorizontalDivider()
            if (owner && budgetReady && plan.getBoolean("can_confirm")) {
                Notice("Semua pihak sudah setuju. Konfirmasikan sebelum ${wib(plan.text("expires_at"))} WIB.")
                ConfirmAction("Konfirmasi pesanan", "Pesan semua alokasi senilai ${rupiah(plan.getLong("total_idr"))}? Kuota slot akan dicadangkan.") {
                    model.submit("Pesanan dikonfirmasi.") { api -> orderId = api.confirm(id).getLong("order_id") }
                }
            } else {
                Hint(if (owner) "Anda bisa mengonfirmasi setelah jumlah terpenuhi, biaya sesuai anggaran, dan semua pihak setuju."
                    else "Persetujuan berlaku untuk versi ini saja. Hanya pemesan yang bisa mengonfirmasi pesanan.")
                if (decisions[myId] == null) {
                    Action("Setujui usulan", enabled = budgetReady) {
                        model.submit("Usulan disetujui.") { api -> api.post("proposals/$id/decision", json("approved" to true)) }
                    }
                }
            }
            ConfirmAction("Tolak usulan", "Versi ini tidak akan berlaku lagi bagi semua pihak.", primary = false) {
                model.submit("Usulan ditolak.") { api -> api.post("proposals/$id/decision", json("approved" to false)) }
            }
        }
    }
}

@Composable
fun Orders(model: AppModel) {
    var selected by remember { mutableStateOf(model.targetId) }
    var selectedTask by remember { mutableStateOf<Long?>(null) }
    val id = selected
    val taskId = selectedTask
    val scroll = LocalPageScroll.current
    LaunchedEffect(id, taskId) { scroll.scrollTo(0) }
    if (id == null) {
        PlanningList(model, proposals = false) { selected = it }
        return
    }
    val back = { if (taskId != null) selectedTask = null else selected = null }
    BackHandler(enabled = !model.busy, onBack = back)
    key(id, taskId) {
        var detail by remember { mutableStateOf<JSONObject?>(null) }
        var incidents by remember { mutableStateOf<List<JSONObject>?>(null) }
        Load(model) { api ->
            detail = api.get("orders/$id")
            if (taskId != null) incidents = api.list("tasks/$taskId/incidents")
        }
        detail?.let { order ->
            val tasks = remember(order) { order.rows("tasks") }
            if (taskId == null) {
                val owner = order.getBoolean("is_owner")
                val role = if (owner) "Pemesan" else "Penyedia"
                val unit = order.text("unit")
                val progress = remember(order) { OrderProgress(order, tasks) }
                ScreenIntro("${order.text("category")} · ${order.text("region")}", "Pesanan #$id · $role · ${order.statusLabel()}")
                if (progress.attention.isNotEmpty()) Notice(progress.attention)
                Heading("${progress.received} dari ${progress.original} $unit diterima")
                StepTrack(progress.received.toFloat() / progress.original)
                Hint(if (owner) progress.label else "${progress.label} · Hanya bagian Anda")
                if (progress.released > 0) Fact("Dilepas dari pesanan ini", "${progress.released} $unit")
                Fact("Mulai", "${wib(order.text("starts_at"))} WIB")
                Fact("Selesai", "${wib(order.text("ends_at"))} WIB")
                if (!owner) WorkTerms(order)
                for (task in tasks) key(task.getLong("id")) {
                    OrderTask(model, order, task, { detail = it }) { selectedTask = task.getLong("id") }
                }
                if (order.isCateringOrder()) {
                    if (owner) RecoveryOptions(model, tasks) { selectedTask = it }
                } else ShortageDraft(model, order, progress.released)
                Pickup(order, tasks)
                if (owner) WorkTerms(order)
            } else {
                val task = tasks.first { it.getLong("id") == taskId }
                ScreenIntro("Insiden tugas #$taskId", "Pesanan #$id · ${order.text("category")} · ${task.statusLabel()}")
                Fact("Slot #${task.getLong("slot_id")}", "Penyedia #${task.getLong("provider_id")}")
                Fact("Bagian tersisa", "${task.getLong("original_quantity") - task.getLong("released")} ${order.text("unit")}")
                incidents?.let { rows ->
                    TaskIncidents(model, order, task, rows) { replacement ->
                        selected = replacement
                        selectedTask = null
                    }
                }
            }
        }
    }
    Secondary(if (taskId == null) "Daftar pesanan" else "Kembali ke pesanan #$id", onClick = back)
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
    val rental = unit.equals("hari", ignoreCase = true)
    fun transition(action: String, message: String, inspection: JSONObject? = null) {
        model.submit(message, refresh = false) { api ->
            val body = json("action" to action)
            if (inspection != null) body.put("inspection", inspection)
            updateOrder(api.post("tasks/$id/transition", body))
        }
    }
    Block("Tugas #$id · $quantity $unit") {
        StatusTag(task.statusLabel())
        Fact("Slot #${task.getLong("slot_id")}", "Penyedia #${task.getLong("provider_id")}")
        if (released > 0) Hint("Dari $original $unit semula, $released $unit sudah dilepas.")
        if (open) {
            Hint("Tugas tertunda sampai insiden ditutup.")
            Action("Tinjau insiden", onClick = viewIncidents)
        }
        if (!rental) ProductionProgress(model, order, task, updateOrder)
        InspectionHistory(task, unit)
        if (!open) when {
            !owner && (status == "assigned" || status == "revision") -> {
                Action("Serahkan hasil") { transition("submit", "Hasil diserahkan untuk diperiksa.") }
            }
            owner && status == "submitted" -> {
                val confirmation = "Terima $quantity $unit untuk tugas #$id? Hasil tidak dapat direvisi setelah diterima."
                val required = order.text("quality_standard").isNotBlank()
                var inspect by remember(task.text("submitted_at")) { mutableStateOf(false) }
                if (!required && !rental) {
                    Toggle("Catat pemeriksaan hasil", inspect) { inspect = it }
                }
                if (required || inspect) {
                    HandoffInspection(order, task) { passed, checks ->
                        if (passed) ConfirmAction("Terima hasil", confirmation) {
                            transition("accept", "Hasil diterima.", checks)
                        } else Secondary("Minta revisi") {
                            transition("revise", "Pemeriksaan dicatat. Revisi diminta.", checks)
                        }
                    }
                } else {
                    ConfirmAction("Terima hasil", confirmation) { transition("accept", "Hasil diterima.") }
                    Secondary("Minta revisi") { transition("revise", "Revisi diminta.") }
                }
            }
            status == "submitted" -> Hint("Pemesan akan memeriksa hasil Anda.")
            status == "assigned" || status == "revision" -> Hint("Menunggu penyedia menyerahkan hasil.")
        }
        if (status == "accepted" && !rental) TaskReview(model, order, task)
        if (rental) {
            HorizontalDivider()
            Heading("Pengembalian aset")
            if (!task.isNull("returned_at")) {
                Text("Dikembalikan ${wib(task.text("returned_at"))} WIB")
            } else {
                Text("Pengembalian belum tercatat.")
                if (owner) Hint("Penyedia mencatat pengembalian setelah menerima aset kembali.")
                if (!owner && !open) {
                    // The server checks the start time; the phone clock may be wrong.
                    ConfirmAction("Catat pengembalian",
                        "Pastikan aset tugas #$id sudah Anda terima kembali. Aset akan tersedia untuk disewa lagi dan insiden baru tidak dapat dibuat.",
                        primary = status != "assigned" && status != "revision") {
                        model.submit("Pengembalian dicatat.", refresh = false) { api ->
                            updateOrder(api.post("tasks/$id/return"))
                        }
                    }
                }
            }
        }
        if (!open) when {
            status == "accepted" || status == "cancelled" || !task.isNull("returned_at") ->
                Secondary("Riwayat insiden", onClick = viewIncidents)
            else -> Secondary("Lihat atau laporkan insiden", onClick = viewIncidents)
        }
    }
}

private fun resolutionEffect(
    quantity: Long, completed: Long, unit: String, waive: Boolean, rate: Long? = null,
): String {
    val outcome = if (completed == 0L) "tugas dibatalkan" else "hasil $completed $unit diserahkan untuk diperiksa"
    val released = quantity - completed
    val amount = if (rate == null) "" else " sebesar ${rupiah(rate * released)}"
    val cost = when {
        released == 0L -> ""
        waive -> " Biaya porsi yang dilepas$amount dibebaskan atas persetujuan kedua pihak. Tidak ada pengembalian dana melalui aplikasi."
        else -> " Biaya bagian yang dilepas$amount tetap dihitung."
    }
    return "Saat insiden ditutup, $outcome. Kuota yang dilepas: $released $unit.$cost"
}

@Composable
private fun TaskIncidents(
    model: AppModel, order: JSONObject, task: JSONObject, incidents: List<JSONObject>, openOrder: (Long) -> Unit,
) {
    val owner = order.getBoolean("is_owner")
    val unit = order.text("unit")
    val quantity = task.getLong("quantity")
    val canReport = task.isNull("returned_at") && task.text("status") != "accepted" && task.text("status") != "cancelled" &&
        incidents.none { it.text("status") == "open" }
    val catering = order.isCateringOrder()
    if (incidents.isEmpty()) {
        if (canReport) Hint("Belum ada insiden pada tugas ini.")
        else EmptyMessage("Belum ada insiden pada tugas ini.", "Tugas ini tidak lagi menerima laporan baru.")
    }
    for (incident in incidents.asReversed()) key(incident.getLong("id")) {
        val id = incident.getLong("id")
        val requesterApproved = incident.getBoolean("requester_approved")
        val providerApproved = incident.getBoolean("provider_approved")
        val completed = incident.getLong("completed_quantity")
        val reporter = if (incident.getLong("created_by") == order.getLong("owner_id")) "pemesan" else "penyedia"
        Block("Insiden #$id") {
            StatusTag(incident.statusLabel())
            Hint("Dilaporkan $reporter pada ${wib(incident.text("created_at"))} WIB")
            Text(incident.text("description"))
            HorizontalDivider()
            Heading(if (incident.text("status") == "open") "Usulan penyelesaian" else "Penyelesaian")
            Text(incident.text("resolution"))
            Fact("Hasil selesai", "$completed $unit")
            if (incident.text("status") == "open") Fact("Akan dilepas", "${quantity - completed} $unit")
            else if (incident.optLong("released_quantity") > 0L) Fact("Dilepas", "${incident.getLong("released_quantity")} $unit")
            Heading("Persetujuan kedua pihak")
            Fact(if (owner) "Pemesan (Anda)" else "Pemesan", if (requesterApproved) "Setuju" else "Belum setuju")
            Fact(if (owner) "Penyedia" else "Penyedia (Anda)", if (providerApproved) "Setuju" else "Belum setuju")
            val waive = incident.optBoolean("waive_cost")
            val rate = incident.optLong("rate_idr")
            if (incident.text("status") == "open") {
                val effect = resolutionEffect(quantity, completed, unit, waive, rate)
                Notice(effect)
                val approved = if (owner) requesterApproved else providerApproved
                if (!approved) {
                    ConfirmAction("Setujui penyelesaian", effect) {
                        model.submit("Penyelesaian disetujui.") { api ->
                            api.post("incidents/$id/approve", json("waive_cost" to waive))
                        }
                    }
                } else if (owner && providerApproved) {
                    ConfirmAction("Tutup insiden", effect) {
                        model.submit("Insiden ditutup.") { api -> api.post("incidents/$id/resolve") }
                    }
                } else if (requesterApproved && providerApproved) {
                    Hint("Kedua pihak sudah setuju. Menunggu pemesan menutup insiden.")
                } else Hint("Pemesan dapat menutup insiden setelah kedua pihak setuju.")
            } else if (catering && incident.optLong("released_quantity") > 0L) {
                val released = incident.getLong("released_quantity")
                Fact(if (waive) "Biaya dibebaskan" else "Biaya tetap dihitung", rupiah(rate * released))
                if (owner) RecoveryReview(model, incidentId = id, openOrder = openOrder)
            }
        }
    }
    if (canReport) IncidentForm(model, task.getLong("id"), quantity, unit, catering)
}

@Composable
private fun IncidentForm(model: AppModel, taskId: Long, quantity: Long, unit: String, catering: Boolean) {
    var description by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var resolution by remember { mutableStateOf("") }
    var waive by remember { mutableStateOf(false) }
    val completed = amount.toLongOrNull()
    val validAmount = completed != null && completed in 0L..quantity
    val canWaive = catering && completed != null && completed in 0L until quantity
    val validDescription = description.trim().validText(4000)
    val validResolution = resolution.trim().validText(4000)
    val limitError = "Gunakan maksimal 4.000 karakter tanpa karakter NUL."
    Block("Laporkan insiden") {
        Notice("Laporan menunda tugas sampai kedua pihak setuju dan pemesan menutup insiden.")
        Field("Uraian insiden", description) { description = it }
        if (!validDescription) Text(limitError, color = MaterialTheme.colorScheme.error)
        Field("Jumlah selesai ($unit)", amount, numeric = true) { amount = it }
        if (amount.isNotEmpty() && !validAmount) {
            Text("Isi bilangan bulat dari 0 sampai $quantity.", color = MaterialTheme.colorScheme.error)
        } else if (completed != null) {
            if (canWaive) Toggle("Usulkan pembebasan biaya porsi yang dilepas", waive) { waive = it }
            Hint(resolutionEffect(quantity, completed, unit, canWaive && waive))
        } else Hint("Isi 0 jika belum ada hasil. Maksimal $quantity $unit.")
        Field("Usulan penyelesaian", resolution) { resolution = it }
        if (!validResolution) Text(limitError, color = MaterialTheme.colorScheme.error)
        Action("Kirim laporan", enabled = description.isNotBlank() && resolution.isNotBlank() &&
            validAmount && validDescription && validResolution) {
            model.submit("Insiden dilaporkan. Kedua pihak perlu menyetujui penyelesaian.") { api ->
                api.post("tasks/$taskId/incidents", json(
                    "description" to description.trim(), "completed_quantity" to completed, "resolution" to resolution.trim(),
                    "waive_cost" to (canWaive && waive),
                ))
            }
        }
    }
}
