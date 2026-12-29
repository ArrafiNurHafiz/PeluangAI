package id.peluang

import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
    if (proposals) ScreenIntro("Usulan pembagian", "Periksa jumlah, biaya, dan persetujuan tiap pihak.")
    else ScreenIntro("Pesanan Anda", "Pilih pesanan untuk melihat tugas dan hasilnya.")
    for (item in rows) key(item.getLong("id")) {
        val id = item.getLong("id")
        val owner = item.getBoolean("is_owner")
        val role = if (owner) "Pemesan" else "Penyedia"
        val subject = "${item.text("category")} · ${item.text("region")}"
        val context = "$role · Permintaan #${item.getLong("request_id")} · Versi ${item.getLong("version")}"
        if (proposals) {
            val total = if (owner) " · ${rupiah(item.getLong("total_idr"))}" else ""
            val summary = "$subject\n${item.getLong("quantity")} ${item.text("unit")}$total\n$context"
            val expiry = "Batas konfirmasi ${wib(item.text("expires_at"))} WIB"
            if (item.getBoolean("can_confirm")) {
                AccentPanel("Siap dikonfirmasi") {
                    Hint(expiry)
                    MenuTile(Mark.Split, "Lihat usulan #$id", summary) { open(id) }
                }
            } else {
                MenuTile(Mark.Split, "Lihat usulan #$id", "$summary\n${item.statusLabel()} · $expiry") { open(id) }
            }
        } else {
            val tasks = item.rows("tasks")
            val incidents = tasks.count { it.getBoolean("has_open_incident") }
            val pending = if (item.text("unit").equals("hari", ignoreCase = true)) tasks.count { it.isNull("returned_at") } else 0
            val summary = "$subject · ${item.statusLabel()}\n${tasks.acceptedLabel()}\nJadwal selesai ${wib(item.text("ends_at"))} WIB\n$context"
            if (incidents > 0 || pending > 0) {
                AccentPanel("Perlu ditinjau") {
                    if (incidents > 0) Hint("$incidents insiden terbuka. Tinjau penyelesaiannya.")
                    if (pending > 0) Hint("$pending aset belum tercatat kembali.")
                    MenuTile(Mark.Bag, "Lihat pesanan #$id", summary) { open(id) }
                }
            } else MenuTile(Mark.Bag, "Lihat pesanan #$id", summary) { open(id) }
        }
    }
}

private fun List<JSONObject>.acceptedLabel(): String {
    val accepted = count { it.text("status") == "accepted" }
    return "$accepted dari $size tugas diterima"
}

@Composable
private fun WorkTerms(record: JSONObject) {
    val role = if (record.getBoolean("is_owner")) "pemesan" else "penyedia"
    Hint("Anda sebagai $role · Permintaan #${record.getLong("request_id")}")
    Fact("Mulai", "${wib(record.text("starts_at"))} WIB")
    Fact("Selesai", "${wib(record.text("ends_at"))} WIB")
    QualityTerms(record)
    var expanded by remember { mutableStateOf(false) }
    Secondary(if (expanded) "Ringkas permintaan" else "Rincian permintaan") { expanded = !expanded }
    if (expanded) {
        Fact("Pemesan", "#${record.getLong("owner_id")}")
        if (!record.isNull("created_at")) Fact("Dibuat", "${wib(record.text("created_at"))} WIB")
        if (record.text("specification").isNotBlank()) Text(record.text("specification"))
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
    ScreenIntro("${plan.text("category")} · ${plan.text("region")}", "Usulan #$id · Versi ${plan.getLong("version")} · ${plan.statusLabel()}")
    AccentPanel("Pembagian $needed $unit") {
        if (owner) {
            val allocated = needed - shortage
            Fact("Dialokasikan", "$allocated dari $needed $unit")
            StepTrack(allocated.toFloat() / needed)
        } else {
            Fact("Bagian Anda", "${allocations.sumOf { it.getLong("quantity") }} $unit")
            Hint("Anda hanya melihat alokasi dan keputusan Anda sendiri.")
        }
        Hint(if (plan.getBoolean("splittable")) "Bisa dibagi ke beberapa slot." else "Seluruh kebutuhan harus dari satu slot.")
        if (shortage > 0) Notice("Masih kurang $shortage $unit. Usulan ini tidak dapat dikonfirmasi.")
        if (owner) {
            val total = plan.getLong("total_idr")
            val budget = plan.getLong("budget_idr")
            val savings = plan.getLong("savings_idr")
            val excess = plan.getLong("over_budget_idr")
            HorizontalDivider()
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
    Block("Jadwal dan permintaan") {
        Fact("Batas konfirmasi", "${wib(plan.text("expires_at"))} WIB")
        Fact("Tenggat permintaan", "${wib(plan.text("deadline"))} WIB")
        WorkTerms(plan)
    }
    if (allocations.isEmpty()) {
        EmptyMessage("Belum ada slot yang dialokasikan.", "Periksa minat penyedia dan hitung kembali pembagian di Kebutuhan.")
    } else {
        Heading(if (owner) "Rincian per slot" else "Slot Anda")
        for (part in allocations) key(part.getLong("slot_id")) {
            Block("Slot #${part.getLong("slot_id")} · Penyedia #${part.getLong("provider_id")}") {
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
            val tasks = order.rows("tasks")
            if (taskId == null) {
                ScreenIntro("${order.text("category")} · ${order.text("region")}", "Pesanan #$id · ${order.statusLabel()}")
                AccentPanel("Perkembangan tugas") {
                    Heading(tasks.acceptedLabel())
                    Hint("Usulan #${order.getLong("proposal_id")} · Versi ${order.getLong("version")}")
                    WorkTerms(order)
                }
                Pickup(order, tasks)
                if (order.isCateringOrder()) {
                    if (order.getBoolean("is_owner")) RecoveryOptions(model, tasks) { selectedTask = it }
                } else ShortageDraft(model, order, tasks.sumOf { it.getLong("released") })
                Heading(if (order.getBoolean("is_owner")) "Tugas penyedia (${tasks.size})" else "Tugas Anda (${tasks.size})")
                for (task in tasks) key(task.getLong("id")) {
                    OrderTask(model, order, task, { detail = it }) { selectedTask = task.getLong("id") }
                }
            } else {
                val task = tasks.first { it.getLong("id") == taskId }
                ScreenIntro("Insiden tugas #$taskId", "${order.text("category")} · Slot #${task.getLong("slot_id")} · ${task.statusLabel()}")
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
    Block("Tugas #$id · Slot #${task.getLong("slot_id")}") {
        StatusTag(task.statusLabel())
        Fact("Penyedia #${task.getLong("provider_id")}", "$quantity $unit")
        if (released > 0) Hint("Dari $original $unit semula, $released $unit sudah dilepas.")
        if (!rental) ProductionProgress(model, order, task, updateOrder)
        InspectionHistory(task, unit)
        when {
            open -> Notice("Tugas tertunda sampai insiden ditutup.")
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
        when {
            open -> Action("Tinjau insiden", onClick = viewIncidents)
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
                Fact("Dilepas", "$released $unit")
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
