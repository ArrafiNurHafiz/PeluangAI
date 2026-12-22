package id.peluang

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

private val splitOptions = listOf(
    "" to "Belum ditentukan",
    "true" to "Boleh dibagi ke beberapa slot",
    "false" to "Harus dalam satu slot",
)

private val requestLabels = mapOf(
    "category" to "kategori", "region" to "wilayah", "specification" to "spesifikasi",
    "unit" to "satuan", "quantity" to "jumlah", "budget_idr" to "anggaran",
    "starts_at" to "waktu mulai", "ends_at" to "waktu selesai", "deadline" to "tenggat",
    "splittable" to "pembagian pekerjaan",
)

private class RequestDraft(
    private val source: JSONObject? = null,
    val editId: Long? = null,
    shortage: Long? = null,
    val questions: List<String>? = null,
) {
    private fun initial(field: String) = source?.text(field).orEmpty()

    val published = editId != null && initial("status") == "published"
    var category by mutableStateOf(initial("category"))
    var region by mutableStateOf(initial("region"))
    var specification by mutableStateOf(initial("specification"))
    var unit by mutableStateOf(initial("unit"))
    var quantity by mutableStateOf(shortage?.toString() ?: initial("quantity"))
    var budget by mutableStateOf(initial("budget_idr"))
    var start by mutableStateOf(wib(initial("starts_at")))
    var end by mutableStateOf(wib(initial("ends_at")))
    var deadline by mutableStateOf(wib(initial("deadline")))
    var split by mutableStateOf(initial("splittable"))

    private fun timestamp(field: String, value: String): String? {
        if (value.isBlank()) return null
        // Preserve seconds on untouched server timestamps shown at minute precision.
        val original = initial(field)
        return if (value.trim() == wib(original)) original else instant(value.trim())
    }

    fun payload(): JSONObject {
        fun number(value: String, range: LongRange, error: String): Long? {
            if (value.isBlank()) return null
            val n = value.trim().toLongOrNull()
            require(n != null && n in range) { error }
            return n
        }
        fun text(value: String, limit: Int, label: String): String? {
            val trimmed = value.trim()
            require(trimmed.codePointCount(0, trimmed.length) <= limit && '\u0000' !in trimmed) {
                "$label maksimal $limit karakter dan tidak boleh mengandung NUL."
            }
            return trimmed.ifEmpty { null }
        }
        val body = json(
            "category" to text(category, 120, "Kategori"),
            "region" to text(region, 120, "Wilayah"),
            "specification" to text(specification, 4000, "Spesifikasi"),
            "unit" to text(unit, 40, "Satuan"),
            "quantity" to number(quantity, 1L..100_000L, "Jumlah harus bilangan bulat 1–100.000."),
            "budget_idr" to number(budget, 0L..100_000_000_000L, "Anggaran harus Rp0–Rp100.000.000.000."),
            "starts_at" to timestamp("starts_at", start),
            "ends_at" to timestamp("ends_at", end),
            "deadline" to timestamp("deadline", deadline),
            "splittable" to split.toBooleanStrictOrNull(),
        )
        val from = body.time("starts_at")
        val until = body.time("ends_at")
        val due = body.time("deadline")
        require(from == null || until == null || from < until) { "Waktu selesai harus setelah waktu mulai." }
        if (unit.trim().equals("hari", ignoreCase = true) && from != null && until != null) {
            require(Duration.between(from, until) <= Duration.ofHours(24)) { "Durasi sewa maksimal 24 jam." }
        }
        require(due == null || from == null || due <= from) { "Tenggat tidak boleh setelah waktu mulai." }
        if (published) {
            require(requestLabels.keys.none(body::isNull)) { "Lengkapi semua kolom permintaan yang sudah terbit." }
            require(due != null && due > Instant.now()) { "Tenggat harus di masa depan." }
        }
        return body
    }
}

private fun JSONObject.time(field: String): Instant? =
    if (isNull(field)) null else OffsetDateTime.parse(text(field)).toInstant()

@Composable
private fun ExtractRequest(model: AppModel, text: String, change: (String) -> Unit, review: (RequestDraft?) -> Unit) {
    var feedback by remember(text) { mutableStateOf("") }
    var attempted by remember(text) { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val message = text.trim()
    val length = message.codePointCount(0, message.length)
    Heading("Draf dari cerita Anda")
    Text("Contoh: Butuh 300 kotak nasi ayam di Bandung. Anggaran Rp3 juta. Boleh dibagi.")
    Field("Ceritakan kebutuhan Anda", text) { change(it) }
    Text("Gunakan tanggal lengkap dan jam WIB. Pesan dikirim ke AI, jadi jangan tulis kontak atau data pribadi.")
    if (length > 1000) Text("Maksimal 1.000 karakter.", color = MaterialTheme.colorScheme.error)
    if (feedback.isNotBlank()) Text(feedback, color = MaterialTheme.colorScheme.error)
    Action(if (attempted && !model.busy) "Coba lagi" else "Susun draf", length in 1..1000) {
        focus.clearFocus()
        model.submit(refresh = false) { api ->
            attempted = true
            feedback = ""
            val result = api.post("agent/extract", json("message" to message))
            if (result.text("status") == "ok") {
                val questions = result.getJSONArray("questions")
                review(RequestDraft(result.getJSONObject("draft"), questions = List(questions.length()) {
                    questions.getString(it)
                }))
            } else {
                feedback = result.getString("explanation")
                attempted = result.optBoolean("can_retry")
            }
        }
    }
    TextButton(onClick = { review(null) }, enabled = !model.busy) { Text("Kembali ke daftar") }
}

@Composable
private fun RequestForm(model: AppModel, draft: RequestDraft, onClose: (JSONObject?) -> Unit) {
    val id = draft.editId
    Heading(if (id == null) "Permintaan baru" else "Ubah permintaan #$id")
    if (draft.questions != null) {
        Text("Periksa hasil AI sebelum menyimpan. Permintaan ini belum diterbitkan.")
        draft.questions.forEach { Text(it, color = MaterialTheme.colorScheme.primary) }
    } else if (draft.published) {
        Text("Semua kolom wajib diisi. Perubahan akan membatalkan proposal aktif.")
    } else {
        Text("Anda bisa menyimpan draf sebelum semua kolom terisi.")
    }
    Field("Kategori", draft.category) { draft.category = it }
    Field("Wilayah", draft.region) { draft.region = it }
    Field("Spesifikasi", draft.specification) { draft.specification = it }
    Field("Satuan", draft.unit) { draft.unit = it }
    when (draft.unit.trim().lowercase()) {
        "hari" -> Text("Sewa maksimal 24 jam. Jumlah menunjukkan banyaknya aset.")
        "sesi" -> Text("Setiap slot harus mencakup seluruh jadwal sesi.")
    }
    Field("Jumlah", draft.quantity, numeric = true) { draft.quantity = it }
    Field("Anggaran total (Rp)", draft.budget, numeric = true) { draft.budget = it }
    Choice("Pembagian pekerjaan", draft.split, splitOptions) { draft.split = it }
    Text("Waktu dalam WIB, format YYYY-MM-DD HH:mm. Tenggat paling lambat saat pekerjaan dimulai.")
    Field("Tenggat", draft.deadline) { draft.deadline = it }
    Field("Mulai", draft.start) { draft.start = it }
    Field("Selesai", draft.end) { draft.end = it }
    Action(if (draft.published) "Simpan perubahan" else "Simpan draf") {
        model.submit("Permintaan disimpan.") { api ->
            val body = draft.payload()
            onClose(if (id == null) api.post("requests", body) else api.put("requests/$id", body))
        }
    }
    TextButton(onClick = { onClose(null) }, enabled = !model.busy) {
        Text(if (draft.questions != null) "Kembali ke cerita" else "Batal")
    }
}

@Composable
private fun RequestTerms(row: JSONObject) {
    fun value(field: String) = row.text(field).ifBlank { "Belum diisi" }
    fun date(field: String) = wib(row.text(field)).ifBlank { "Belum diisi" }
    Text("Kategori: ${value("category")} · Wilayah: ${value("region")}")
    Text("Spesifikasi: ${value("specification")}")
    Text("Jumlah: ${value("quantity")} · Satuan: ${value("unit")}")
    val budget = if (row.isNull("budget_idr")) "Belum diisi" else rupiah(row.getLong("budget_idr"))
    Text("Anggaran total: $budget")
    Text("Pembagian: ${splitOptions.first { it.first == row.text("splittable") }.second}")
    Text("Mulai (WIB): ${date("starts_at")}\nSelesai (WIB): ${date("ends_at")}\nTenggat (WIB): ${date("deadline")}")
}

@Composable
private fun CalculateAllocation(model: AppModel, id: Long, onCopy: (RequestDraft) -> Unit) {
    var result by remember { mutableStateOf<JSONObject?>(null) }
    Text("Menghitung alokasi membuat proposal baru dan membatalkan proposal aktif beserta persetujuannya.")
    Action("Hitung alokasi") {
        model.submit("Proposal dibuat.") { api -> result = api.post("requests/$id/proposals") }
    }
    result?.let { plan ->
        val shortage = plan.getLong("shortage")
        val over = plan.getLong("over_budget_idr")
        val unit = plan.text("unit")
        Block("Hasil hitung · Proposal versi ${plan.getLong("version")}") {
            Text("Teralokasi: ${plan.getLong("quantity") - shortage} $unit")
            Text("Total: ${rupiah(plan.getLong("total_idr"))}")
            if (over > 0) Text("Melebihi anggaran sebesar ${rupiah(over)}.")
            if (shortage > 0) {
                Text("Kekurangan: $shortage $unit. Periksa kembali anggaran dan jadwal sebelum menerbitkan salinan.")
                Action("Buat permintaan untuk kekurangan") { onCopy(RequestDraft(plan, shortage = shortage)) }
            }
            Text("Lihat rincian alokasi dan persetujuan di menu Pembagian.")
        }
    }
}

private fun JSONObject.requestStatus() = when (text("status")) {
    "draft" -> "Draf"
    "published" -> "Terbit"
    "confirmed" -> "Dikonfirmasi"
    else -> text("status")
}

@Composable
fun Requests(model: AppModel) {
    var requests by remember { mutableStateOf<List<JSONObject>?>(null) }
    var review by remember { mutableStateOf<JSONObject?>(null) }
    var editor by remember { mutableStateOf<RequestDraft?>(null) }
    var extracting by remember { mutableStateOf(false) }
    var story by remember { mutableStateOf("") }
    BackHandler(enabled = !model.busy && (editor != null || extracting || review != null)) {
        when {
            editor != null -> editor = null
            extracting -> extracting = false
            else -> review = null
        }
    }
    LaunchedEffect(model.copyRequest) {
        model.copyRequest?.let {
            editor = RequestDraft(it)
            model.copyRequest = null
        }
    }
    Load(model) { api ->
        val rows = api.list("requests")
        requests = rows
        review?.let { selected -> review = rows.firstOrNull { it.getLong("id") == selected.getLong("id") } }
    }
    val draft = editor
    val row = review
    when {
        draft != null -> RequestForm(model, draft) { saved ->
            if (saved != null) {
                review = saved
                extracting = false
                story = ""
            }
            editor = null
        }
        extracting -> ExtractRequest(model, story, { story = it }) {
            if (it == null) extracting = false else editor = it
        }
        row != null -> {
            val id = row.getLong("id")
            val status = row.text("status")
            Heading("Permintaan #$id · ${row.requestStatus()}")
            RequestTerms(row)
            if (status == "draft" || status == "published") {
                val missing = requestLabels.filterKeys(row::isNull).values
                val expired = row.time("deadline")?.let { it <= Instant.now() } == true
                if (missing.isNotEmpty()) Text("Lengkapi sebelum terbit: ${missing.joinToString()}.")
                if (expired) Text("Tenggat sudah lewat. Ubah jadwal untuk melanjutkan.")
                OutlinedButton(onClick = { editor = RequestDraft(row, editId = id) },
                    modifier = Modifier.fillMaxWidth(), enabled = !model.busy) { Text("Ubah permintaan") }
                if (!expired) AnalyzeRequest(model, row)
                if (status == "draft") {
                    Action("Terbitkan permintaan", enabled = missing.isEmpty() && !expired) {
                        model.submit("Permintaan diterbitkan.") { api -> review = api.post("requests/$id/publish") }
                    }
                } else if (!expired) {
                    key(id) { CalculateAllocation(model, id) { editor = it } }
                }
            }
            TextButton(onClick = { editor = RequestDraft(row) }, enabled = !model.busy) { Text("Salin ke permintaan baru") }
            TextButton(onClick = { review = null }, enabled = !model.busy) { Text("Kembali ke daftar") }
        }
        else -> {
            Heading("Permintaan saya")
            Action("Buat draf dengan AI") { extracting = true }
            OutlinedButton(onClick = { editor = RequestDraft() }, modifier = Modifier.fillMaxWidth(), enabled = !model.busy) {
                Text("Isi formulir manual")
            }
            if (requests?.isEmpty() == true) Text("Belum ada permintaan.")
            requests?.forEach { item ->
                val id = item.getLong("id")
                key(id) {
                    Block("#${id} · ${item.text("category").ifBlank { "Tanpa kategori" }}") {
                        Text(item.requestStatus() + item.text("region").let { if (it.isBlank()) "" else " · $it" })
                        if (!item.isNull("deadline")) Text("Tenggat: ${wib(item.text("deadline"))} WIB")
                        Action("Tinjau permintaan") {
                            model.submit(refresh = false) { api -> review = api.get("requests/$id") }
                        }
                    }
                }
            }
        }
    }
}

private val interestOptions = listOf("" to "Semua", "true" to "Diminati", "false" to "Belum diminati")
private val searchFields = listOf("category", "region", "specification", "asset_name", "unit")

@Composable
fun Opportunities(model: AppModel) {
    var items by remember { mutableStateOf<List<JSONObject>?>(null) }
    var emptyReason by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var interest by remember { mutableStateOf("") }
    var enough by remember { mutableStateOf(false) }
    Load(model) { api ->
        val response = api.get("opportunities")
        items = response.rows("items")
        emptyReason = response.text("empty_reason")
    }
    Heading("Peluang yang cocok")
    val rows = items ?: return
    if (rows.isEmpty()) {
        Text(emptyReason)
        return
    }
    Field("Cari kategori, wilayah, spesifikasi, satuan, atau aset", search) { search = it }
    Choice("Status minat", interest, interestOptions) { interest = it }
    Toggle("Kapasitas cukup untuk seluruh permintaan", enough) { enough = it }
    val query = search.trim()
    val filtered = remember(rows, query, interest, enough) {
        rows.filter { row ->
            (interest.isEmpty() || row.getBoolean("interested") == interest.toBoolean()) &&
                (!enough || row.getLong("available") >= row.getLong("quantity")) &&
                (query.isEmpty() || searchFields.any { row.text(it).contains(query, ignoreCase = true) })
        }
    }
    if (filtered.isEmpty()) Text("Tidak ada peluang yang sesuai dengan filter.")
    filtered.forEach { row ->
        val id = row.getLong("id")
        val slot = row.getLong("slot_id")
        val interested = row.getBoolean("interested")
        key(id, slot, row.getLong("profile_id")) {
            Block("Permintaan #$id · ${row.text("asset_name")}") {
                RequestTerms(row)
                Text("Slot #$slot: ${wib(row.text("slot_starts_at"))} – ${wib(row.text("slot_ends_at"))} WIB")
                Text("Tersedia: ${row.getLong("available")} ${row.text("unit")} · Tarif Anda: ${rupiah(row.getLong("rate_idr"))} per ${row.text("unit")}")
                Text("Sumber: ${if (row.text("source") == "internal") "PeluangAI" else row.text("source")}")
                Text(row.text("reason"))
                if (interested) Text("Anda sudah berminat. Menarik minat membatalkan proposal aktif.")
                Action(if (interested) "Tarik minat" else "Nyatakan minat") {
                    model.submit(if (interested) "Minat ditarik." else "Minat disampaikan.") { api ->
                        val path = "requests/$id/interests/$slot"
                        if (interested) api.delete(path) else api.post(path)
                    }
                }
            }
        }
    }
}
