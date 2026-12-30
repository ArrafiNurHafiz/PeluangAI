package id.peluang

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class RequestStep { Need, Region, Quantity, Budget, Schedule, Split, Review }

private data class MenuOption(val title: String, val unit: String)
private val menus = listOf(
    MenuOption("Nasi ayam bakar", "kotak"),
    MenuOption("Nasi ayam", "kotak"),
    MenuOption("Kudapan rapat", "kotak"),
    MenuOption("Paket sarapan", "paket"),
    MenuOption("Kopi susu", "gelas"),
)
private val quantities = intArrayOf(0, 1, 5, 10, 25, 50, 75, 100, 150, 200, 250, 300, 350, 400)
private val budgets = listOf(1_000_000L, 2_500_000L, 5_000_000L)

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
    var step by mutableStateOf(if (source == null) RequestStep.Need else null)
    var custom by mutableStateOf(false)
    var category by mutableStateOf(initial("category"))
    var region by mutableStateOf(initial("region"))
    var specification by mutableStateOf(initial("specification"))
    val quality = QualityDraft(initial("quality_standard"))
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
            "quality_standard" to text(quality.value(), 4000, "Standar mutu"),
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
private fun OptionRow(
    title: String, selected: Boolean, unit: String? = null,
    onClick: () -> Unit,
) {
    val enabled = !LocalBusy.current
    Row(Modifier.fillMaxWidth().selectable(selected, enabled, Role.RadioButton, onClick)
        .heightIn(min = 56.dp).padding(vertical = gap),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick = null, enabled = enabled)
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        if (unit != null) Hint(unit)
    }
}

@Composable
private fun NeedStep(draft: RequestDraft) {
    ScreenIntro("Apa yang kamu butuhkan?", "Pilih menu atau tulis kebutuhan lain.")
    val selected = menus.firstOrNull { draft.category == "Katering" && it.title == draft.specification }
    if (draft.custom) {
        Field("Kategori", draft.category) { draft.category = it }
        Field("Spesifikasi", draft.specification) { draft.specification = it }
        Hint("Kategori, spesifikasi, wilayah, dan satuan harus cocok dengan profil mitra.")
        TextButton(onClick = { draft.custom = false }, enabled = !LocalBusy.current, modifier = Modifier.fillMaxWidth()) {
            Text("Lihat pilihan menu")
        }
        return
    }
    Column(Modifier.selectableGroup()) {
        menus.forEach { option ->
            OptionRow(option.title, option == selected, option.unit) {
                if (option != selected) {
                    draft.category = "Katering"
                    draft.specification = option.title
                    draft.unit = option.unit
                }
            }
        }
        HorizontalDivider()
        val hasCustom = selected == null && (draft.category.isNotBlank() || draft.specification.isNotBlank())
        OptionRow("Kebutuhan lain", hasCustom) { draft.custom = true }
    }
}

@Composable
private fun QuantityFields(draft: RequestDraft) {
    if (LocalDensity.current.fontScale > 1.25f) {
        Field("Jumlah", draft.quantity, numeric = true) { draft.quantity = it }
        Field("Satuan", draft.unit) { draft.unit = it }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) { Field("Jumlah", draft.quantity, numeric = true) { draft.quantity = it } }
            Box(Modifier.weight(1f)) { Field("Satuan", draft.unit) { draft.unit = it } }
        }
    }
    when (draft.unit.trim().lowercase()) {
        "hari" -> Hint("Sewa maksimal 24 jam. Isi jumlah dengan banyaknya aset.")
        "sesi" -> Hint("Setiap slot harus mencakup seluruh jadwal sesi.")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuantityStep(draft: RequestDraft) {
    ScreenIntro("Berapa jumlahnya?")
    val amount = draft.quantity.trim().toIntOrNull()?.takeIf { it in 1..100_000 }
    val index = quantities.indices.minBy { abs(quantities[it] - (amount ?: 0)) }
    val label = if (amount == null) "Pilih jumlah" else "$amount ${draft.unit.trim()}".trim()
    val context = listOf(draft.specification.ifBlank { draft.category }, draft.region)
        .filter(String::isNotBlank).joinToString(" · ")
    if (context.isNotBlank()) Hint(context)
    Text(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
    Slider(value = index.toFloat(), onValueChange = {
        val selected = quantities[it.roundToInt()]
        draft.quantity = if (selected == 0) "" else selected.toString()
    }, modifier = Modifier.fillMaxWidth().semantics {
        contentDescription = "Geser untuk mengubah jumlah"
        stateDescription = label
    }, enabled = !LocalBusy.current, valueRange = 0f..quantities.lastIndex.toFloat(), steps = quantities.size - 2)
    Hint("Geser hingga 400 atau ketik jumlah lain.")
    QuantityFields(draft)
    if (amount == null && draft.quantity.isNotBlank()) {
        Text("Jumlah harus bilangan bulat 1–100.000.", color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun BudgetField(draft: RequestDraft) {
    Field("Anggaran total (Rp)", draft.budget, numeric = true) { draft.budget = it }
    val quantity = draft.quantity.trim().toLongOrNull()
    val budget = draft.budget.trim().toLongOrNull()
    if (quantity != null && quantity > 0 && budget != null && budget > 0 && draft.unit.isNotBlank()) {
        Text("Batas per ${draft.unit}: ${rupiah(budget / quantity)}",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
    } else {
        Hint("Tulis angka tanpa titik atau koma, misalnya 3000000.")
    }
}

@Composable
private fun ScheduleFields(draft: RequestDraft) {
    TimeField("Tenggat", draft.deadline) { draft.deadline = it }
    Hint("Batas waktu penawaran tidak boleh lewat dari waktu mulai.")
    TimeField("Mulai", draft.start) { draft.start = it }
    TimeField("Selesai", draft.end) { draft.end = it }
}

@Composable
private fun GuidedStep(draft: RequestDraft, step: RequestStep) {
    when (step) {
        RequestStep.Need -> NeedStep(draft)
        RequestStep.Region -> {
            ScreenIntro("Di mana lokasinya?", "Mitra dicari di wilayah yang kamu pilih.")
            OptionRow("Bandung", draft.region.trim().equals("Bandung", ignoreCase = true)) {
                draft.region = "Bandung"
            }
            Field("Wilayah", draft.region) { draft.region = it }
            Hint("Untuk wilayah lain, ketik nama kota atau kabupaten.")
        }
        RequestStep.Quantity -> QuantityStep(draft)
        RequestStep.Budget -> {
            ScreenIntro("Berapa anggaranmu?", "Pilih total anggaran atau ketik nominal lain.")
            val current = draft.budget.trim().toLongOrNull()
            Column(Modifier.selectableGroup()) {
                budgets.forEach { amount ->
                    OptionRow(rupiah(amount), current == amount) { draft.budget = amount.toString() }
                }
            }
            BudgetField(draft)
        }
        RequestStep.Schedule -> {
            ScreenIntro("Kapan kamu membutuhkannya?", "Pilih tanggal dan jam dalam WIB.")
            ScheduleFields(draft)
        }
        RequestStep.Split -> {
            ScreenIntro("Boleh dibagi ke beberapa slot?", "Satu slot adalah waktu kerja yang ditawarkan mitra.")
            Column(Modifier.selectableGroup()) {
                splitOptions.forEach { (value, label) ->
                    OptionRow(label, draft.split == value) { draft.split = value }
                }
            }
        }
        RequestStep.Review -> ScreenIntro("Sudah sesuai?", "Periksa dan ubah rincian sebelum menyimpan draf.")
    }
}

@Composable
private fun ExtractRequest(model: AppModel, text: String, change: (String) -> Unit, review: (RequestDraft?) -> Unit) {
    var feedback by remember(text) { mutableStateOf("") }
    var result by remember(text) { mutableStateOf<JSONObject?>(null) }
    val focus = LocalFocusManager.current
    val message = text.trim()
    val length = message.codePointCount(0, message.length)
    val canRead = length in 1..1000

    fun extract(useAi: Boolean) {
        focus.clearFocus()
        feedback = ""
        model.submit(refresh = false) { api ->
            val response = api.post("agent/extract", json("message" to message, "use_ai" to useAi))
            if (response.text("status") == "ok") result = response
            else feedback = response.getString("explanation")
        }
    }

    ScreenIntro("Draf dari pesan", "Hapus nama, kontak, dan alamat lengkap sebelum menempel pesan.")
    Field("Pesan kebutuhan", text, onChange = change)
    if (length > 1000) {
        Text("Kurangi ${length - 1000} karakter.", color = MaterialTheme.colorScheme.error)
    } else {
        Text("$length / 1.000 karakter", Modifier.fillMaxWidth(), textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val response = result
    if (response == null) {
        Hint("Sertakan menu, pantangan, jumlah, wilayah, anggaran, jadwal WIB dan izin pembagian.")
        if (feedback.isNotBlank()) {
            Text(feedback, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
        }
        Notice("Jika memilih “Susun draf dengan AI”, isi pesan akan dikirim ke layanan AI.")
        Action("Susun draf dengan AI", canRead) { extract(true) }
        Secondary("Baca tanpa AI", canRead) { extract(false) }
        TextButton(onClick = { review(RequestDraft(JSONObject())) }, enabled = !model.busy,
            modifier = Modifier.fillMaxWidth()) { Text("Isi sendiri") }
    } else {
        val draft = response.getJSONObject("draft")
        val questions = response.getJSONArray("questions")
        Block("Hasil pembacaan") {
            Text(if (questions.length() == 0) "Cocokkan semua rincian dengan pesan asli."
                else "${questions.length()} isian perlu dilengkapi.",
                Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            RequestTerms(draft)
            if (draft.text("quality_standard").isBlank()) Hint("Periksa kembali pantangan dan syarat di pesan asli.")
            Heading("Jadwal (WIB)")
            RequestSchedule(draft)
        }
        Hint("Kamu masih bisa mengubah draf sebelum menyimpannya.")
        Action("Periksa dan lengkapi draf") {
            review(RequestDraft(draft, questions = List(questions.length()) { questions.getString(it) }))
        }
        Secondary("Baca ulang pesan") { result = null }
    }
    TextButton(onClick = { review(null) }, enabled = !model.busy) { Text("Kembali ke daftar") }
}

@Composable
private fun RequestForm(model: AppModel, draft: RequestDraft, onClose: (JSONObject?) -> Unit) {
    val id = draft.editId
    val focus = LocalFocusManager.current
    fun save() {
        focus.clearFocus()
        model.submit("Permintaan disimpan.") { api ->
            val body = draft.payload()
            onClose(if (id == null) api.post("requests", body) else api.put("requests/$id", body))
        }
    }
    val step = draft.step
    if (step != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Langkah ${step.ordinal + 1} dari ${RequestStep.entries.size}",
                style = MaterialTheme.typography.labelMedium)
            Box(Modifier.weight(1f)) { StepTrack((step.ordinal + 1f) / RequestStep.entries.size) }
        }
        if (step != RequestStep.Review) {
            val viewport = with(LocalDensity.current) { LocalPageScroll.current.viewportSize.toDp() }
            // Parent scrolls on compact displays and with the keyboard open.
            Column(Modifier.fillMaxWidth().heightIn(min = (viewport - 72.dp).coerceAtLeast(0.dp)),
                verticalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GuidedStep(draft, step)
                }
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    Action("Lanjut") { draft.step = RequestStep.entries[step.ordinal + 1] }
                    TextButton(onClick = ::save, enabled = !model.busy, modifier = Modifier.fillMaxWidth()) {
                        Text("Simpan draf")
                    }
                }
            }
            return
        }
        GuidedStep(draft, step)
    } else {
        ScreenIntro(when {
            id != null -> "Ubah permintaan #$id"
            draft.questions != null -> "Periksa draf dari pesan"
            else -> "Permintaan baru"
        })
    }
    if (draft.questions != null) {
        Notice("Periksa hasil sebelum menyimpan draf. Permintaan ini belum diterbitkan.")
        if (draft.questions.isNotEmpty()) {
            Block("Yang perlu dilengkapi") {
                draft.questions.forEach { Text(it) }
            }
        }
    } else if (draft.published) {
        Notice("Perubahan, termasuk standar mutu, membatalkan usulan aktif. Semua pihak harus menyetujui versi baru.")
    } else {
        Hint("Draf bisa disimpan meski belum lengkap.")
    }
    Block("Rincian kebutuhan") {
        Field("Kategori", draft.category) { draft.category = it }
        Field("Spesifikasi", draft.specification) { draft.specification = it }
        Field("Wilayah", draft.region) { draft.region = it }
    }
    Block("Jumlah dan anggaran") {
        QuantityFields(draft)
        BudgetField(draft)
        Choice("Pembagian pekerjaan", draft.split, splitOptions) { draft.split = it }
    }
    Block("Jadwal (WIB)") {
        Hint("Pilih tanggal dan jam atau ketik dalam WIB, misalnya 2030-01-12 08:00.")
        ScheduleFields(draft)
    }
    QualityFields(draft.quality)
    Action(if (draft.published) "Simpan perubahan" else "Simpan draf", onClick = ::save)
    TextButton(onClick = { onClose(null) }, enabled = !model.busy, modifier = Modifier.fillMaxWidth()) {
        Text(if (draft.questions != null) "Kembali ke pesan" else "Batal")
    }
}

@Composable
internal fun RequestTerms(row: JSONObject) {
    fun value(field: String) = row.text(field).ifBlank { "Belum diisi" }
    Text(row.text("specification").ifBlank { "Spesifikasi belum diisi" }, style = MaterialTheme.typography.titleLarge)
    Fact("Kategori", value("category"))
    Fact("Wilayah", value("region"))
    if (row.isNull("quantity") || row.isNull("unit")) {
        Fact("Jumlah", value("quantity"))
        Fact("Satuan", value("unit"))
    } else {
        Fact("Jumlah", "${value("quantity")} ${value("unit")}")
    }
    Fact("Anggaran total", if (row.isNull("budget_idr")) "Belum diisi" else rupiah(row.getLong("budget_idr")))
    Fact("Pembagian", splitOptions.first { it.first == row.text("splittable") }.second)
    QualityTerms(row)
}

@Composable
internal fun RequestSchedule(row: JSONObject) {
    fun date(field: String) = wib(row.text(field)).ifBlank { "Belum diisi" }
    Fact("Tenggat", date("deadline"))
    Fact("Mulai", date("starts_at"))
    Fact("Selesai", date("ends_at"))
}

@Composable
private fun CalculateAllocation(model: AppModel, id: Long, onCopy: (RequestDraft) -> Unit) {
    var result by remember { mutableStateOf<JSONObject?>(null) }
    StrategyChooser(model, id) { result = it }
    result?.let { plan ->
        val shortage = plan.getLong("shortage")
        val over = plan.getLong("over_budget_idr")
        val unit = plan.text("unit")
        Block("Usulan versi ${plan.getLong("version")}") {
            Fact("Teralokasi", "${plan.getLong("quantity") - shortage} $unit")
            Fact("Total", rupiah(plan.getLong("total_idr")))
            if (over > 0) Notice("Biaya melebihi anggaran sebesar ${rupiah(over)}.")
            if (shortage > 0) {
                Fact("Kekurangan", "$shortage $unit")
                if (plan.isNull("recovery_incident_id")) {
                    Hint("Periksa kembali anggaran dan jadwal sebelum menerbitkan salinan.")
                    Secondary("Buat permintaan untuk kekurangan") { onCopy(RequestDraft(plan, shortage = shortage)) }
                } else {
                    Hint("Tunggu minat pengganti, lalu hitung ulang pemulihan ini.")
                }
            }
            Hint("Lihat rincian alokasi dan persetujuan di menu Pembagian.")
        }
    }
}

internal fun JSONObject.requestStatus() = when (text("status")) {
    "draft" -> "Draf"
    "published" -> "Terbit"
    "confirmed" -> "Dikonfirmasi"
    else -> text("status")
}

@Composable
fun Requests(model: AppModel, startCreating: Boolean = false) {
    var requests by remember { mutableStateOf<List<JSONObject>?>(null) }
    var review by remember { mutableStateOf<JSONObject?>(null) }
    var editor by remember {
        mutableStateOf(if (startCreating && model.targetId == null && model.copyRequest == null) RequestDraft() else null)
    }
    var extracting by remember { mutableStateOf(false) }
    var story by remember { mutableStateOf("") }
    val draft = editor
    val row = review
    val step = draft?.step
    val scroll = LocalPageScroll.current
    val focus = LocalFocusManager.current
    LaunchedEffect(draft, step, draft?.custom, extracting, row?.getLong("id")) {
        focus.clearFocus()
        scroll.scrollTo(0)
    }
    BackHandler(enabled = !model.busy && (draft != null || extracting || row != null)) {
        when {
            draft != null && step != null && step != RequestStep.Need -> draft.step = RequestStep.entries[step.ordinal - 1]
            draft != null && draft.custom -> draft.custom = false
            draft != null -> editor = null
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
        val target = if (requests == null) model.targetId else review?.getLong("id")
        requests = rows
        if (target != null) review = rows.firstOrNull { it.getLong("id") == target }
    }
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
            ScreenIntro("Permintaan #$id · ${row.requestStatus()}")
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) { RequestTerms(row) }
            Block("Jadwal (WIB)") { RequestSchedule(row) }
            if (status == "draft" || status == "published") {
                val missing = requestLabels.filterKeys(row::isNull).values
                val expired = row.time("deadline")?.let { it <= Instant.now() } == true
                if (missing.isNotEmpty()) Notice("Lengkapi sebelum terbit: ${missing.joinToString()}.")
                if (row.isNull("recovery_incident_id")) {
                    if (expired) Notice("Tenggat sudah lewat. Ubah jadwal untuk melanjutkan.")
                    Secondary("Ubah permintaan") { editor = RequestDraft(row, editId = id) }
                } else Notice(if (expired) "Tenggat penggantian sudah lewat." else
                    "Penggantian insiden #${row.getLong("recovery_incident_id")}. Syarat mengikuti kesepakatan awal.")
                if (status == "draft") {
                    Action("Terbitkan permintaan", enabled = missing.isEmpty() && !expired) {
                        model.submit("Permintaan diterbitkan.") { api ->
                            require(row.time("deadline")?.isAfter(Instant.now()) == true) {
                                "Tenggat sudah lewat. Ubah jadwal untuk melanjutkan."
                            }
                            review = api.post("requests/$id/publish")
                        }
                    }
                }
                if (!expired) {
                    AnalyzeRequest(model, row)
                    if (status == "published") {
                        key(id) { CalculateAllocation(model, id) { editor = it } }
                    }
                }
            }
            if (row.isNull("recovery_incident_id")) {
                TextButton(onClick = { editor = RequestDraft(row) }, enabled = !model.busy) { Text("Salin ke permintaan baru") }
            }
            TextButton(onClick = { review = null }, enabled = !model.busy) { Text("Kembali ke daftar") }
        }
        else -> {
            ScreenIntro("Permintaan saya")
            Action("Buat permintaan") { editor = RequestDraft() }
            MenuTile(Mark.Chat, "Buat draf dengan AI", "Tempel pesan panitia atau baca tanpa AI") { extracting = true }
            if (requests?.isEmpty() == true) {
                EmptyMessage("Belum ada permintaan", "Draf yang kamu simpan akan muncul di sini.")
            } else if (requests != null) {
                Heading("${requests?.size} permintaan")
            }
            requests?.forEach { item ->
                val id = item.getLong("id")
                key(id) {
                    HorizontalDivider()
                    Column(Modifier.fillMaxWidth().clickable(enabled = !model.busy, role = Role.Button) {
                        model.submit(refresh = false) { api -> review = api.get("requests/$id") }
                    }.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        RequestIdentity(id, item.requestStatus())
                        Text(item.text("specification").ifBlank { item.text("category").ifBlank { "Tanpa kategori" } },
                            style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val summary = listOf("${item.text("quantity")} ${item.text("unit")}".trim(), item.text("region"),
                            if (item.isNull("budget_idr")) "" else rupiah(item.getLong("budget_idr")))
                            .filter(String::isNotBlank).joinToString(" · ")
                        if (summary.isNotBlank()) Text(summary)
                        if (!item.isNull("deadline")) Hint("Tenggat ${wib(item.text("deadline"))} WIB")
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                            Text("Tinjau permintaan", style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary)
                            Glyph(Mark.Forward, MaterialTheme.colorScheme.primary, 18.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestIdentity(id: Long, status: String) {
    if (LocalDensity.current.fontScale > 1.25f) {
        Heading("Permintaan #$id")
        StatusTag(status)
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Heading("Permintaan #$id") }
            StatusTag(status)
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
    ScreenIntro("Peluang yang cocok")
    val rows = items ?: return
    if (rows.isEmpty()) {
        EmptyMessage("Belum ada peluang yang cocok", emptyReason)
        return
    }
    val scroll = LocalPageScroll.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var filtersOpen by remember { mutableStateOf(false) }
    val filtering = search.isNotEmpty() || interest.isNotEmpty() || enough
    if (filtersOpen) {
        Field("Kata kunci", search) { search = it }
        Hint("Cari kategori, wilayah, spesifikasi, satuan, atau nama aset.")
        Choice("Status minat", interest, interestOptions) { interest = it }
        Toggle("Kapasitas cukup untuk seluruh permintaan", enough) { enough = it }
        Action("Lihat hasil") {
            focus.clearFocus()
            filtersOpen = false
        }
    } else {
        val summary = if (filtering) buildList {
            if (search.isNotBlank()) add(search.trim())
            if (interest.isNotEmpty()) add(interestOptions.first { it.first == interest }.second)
            if (enough) add("Kapasitas cukup")
        }.joinToString(" · ") else "Kata kunci, status minat, atau kapasitas"
        MenuTile(Mark.Shop, "Cari peluang", summary) { filtersOpen = true }
    }
    if (filtering) {
        TextButton(onClick = {
            search = ""
            interest = ""
            enough = false
        }, enabled = !model.busy) { Text("Hapus filter") }
    }
    val query = search.trim()
    val filtered = remember(rows, query, interest, enough) {
        if (query.isEmpty() && interest.isEmpty() && !enough) rows else rows.filter { row ->
            (interest.isEmpty() || row.getBoolean("interested") == interest.toBoolean()) &&
                (!enough || row.getLong("available") >= row.getLong("quantity")) &&
                (query.isEmpty() || searchFields.any { row.text(it).contains(query, ignoreCase = true) })
        }
    }
    if (filtered.isEmpty()) {
        EmptyMessage("Tidak ada hasil", "Ubah kata kunci atau hapus filter untuk melihat semua peluang.")
        return
    }
    Heading("${filtered.size} peluang")
    filtered.forEach { row ->
        val id = row.getLong("id")
        val slot = row.getLong("slot_id")
        val interested = row.getBoolean("interested")
        key(id, slot, row.getLong("profile_id")) {
            val unit = row.text("unit")
            val available = row.getLong("available")
            val changeInterest = {
                model.submit(if (interested) "Minat ditarik." else "Minat disampaikan.") { api ->
                    val path = "requests/$id/interests/$slot"
                    if (interested) api.delete(path) else api.post(path)
                }
            }
            HorizontalDivider(thickness = 2.dp)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
                RequestIdentity(id, if (interested) "Diminati" else "Belum diminati")
                RequestTerms(row)
                Heading("Jadwal permintaan (WIB)")
                RequestSchedule(row)
            }
            Block("Slot kamu #$slot") {
                Fact("Aset", row.text("asset_name"))
                Fact("Tersedia", "$available $unit")
                Fact("Tarif kamu", "${rupiah(row.getLong("rate_idr"))} per $unit")
                Fact("Mulai (WIB)", wib(row.text("slot_starts_at")))
                Fact("Selesai (WIB)", wib(row.text("slot_ends_at")))
                Fact("Sumber", if (row.text("source") == "internal") "PeluangAI" else row.text("source"))
                Hint(row.text("reason"))
                if (interested) {
                    Notice("Menarik minat akan membatalkan usulan aktif.")
                    Secondary("Tarik minat", onClick = changeInterest)
                } else {
                    Action("Nyatakan minat", onClick = changeInterest)
                }
                TextButton(onClick = {
                    focus.clearFocus()
                    scope.launch { scroll.scrollTo(0) }
                }, enabled = !model.busy, modifier = Modifier.fillMaxWidth()) { Text("Kembali ke pencarian") }
            }
        }
    }
}
