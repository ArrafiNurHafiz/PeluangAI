package id.peluang

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.json.JSONObject

private val assistantModes = listOf(Mark.Chat to "Tanya asisten", Mark.Request to "Cek kebutuhan")
private val starters = listOf(
    Mark.Split to "Bagaimana membagi pesanan ke beberapa dapur?",
    Mark.Bag to "Berapa anggaran per kotak?",
    Mark.Shop to "Kenapa usaha saya belum mendapat peluang?"
)
private val announcement = Modifier.semantics { liveRegion = LiveRegionMode.Polite }

@Composable
fun Assistant(model: AppModel) {
    var mode by remember(model.username) { mutableStateOf(0) }
    val chat = remember(model.username) { Conversation() }
    ModeTabs(assistantModes, mode) { mode = it }
    if (mode == 0) AskAssistant(model, chat) else RequestAnalysis(model)
}

private data class Exchange(val question: String, val answer: String)

private class Conversation {
    val history = mutableStateListOf<Exchange>()
    var draft by mutableStateOf("")
    var retry by mutableStateOf(false)
    var unavailable by mutableStateOf("")
    private var context: String? = null

    fun clear() {
        history.clear()
        context = null
        draft = ""
        retry = false
        unavailable = ""
    }

    suspend fun send(api: Api, question: String) {
        retry = true
        unavailable = ""
        val result = api.post("agent/chat", json("message" to question, "context" to context))
        val answer = result.getString("answer")
        if (result.text("status") == "unavailable") {
            unavailable = answer
            return
        }
        // A refusal can be displayed but must not replace the last signed context.
        if (result.text("status") == "ok") context = result.getString("context")
        history.add(Exchange(question, answer))
        draft = ""
        retry = false
    }
}

@Composable
private fun AskAssistant(model: AppModel, chat: Conversation) {
    val scroll = LocalPageScroll.current
    LaunchedEffect(chat.history.size) { scroll.scrollTo(0) }
    val latest = chat.history.lastOrNull()
    if (latest == null) {
        ScreenIntro("Mau tanya apa?", "Bahas anggaran, pembagian pesanan, atau peluang usaha tanpa mengubah pesanan.")
    } else {
        ChatTurn(latest, latest = true)
        Heading("Lanjutkan obrolan")
    }
    MessageComposer(model, chat)
    if (latest == null && chat.draft.isEmpty()) {
        Block("Contoh pertanyaan") {
            for ((mark, starter) in starters) {
                MenuTile(mark, starter, "") { if (!model.busy) chat.draft = starter }
            }
        }
    }
    if (latest != null || chat.retry) {
        var confirming by remember { mutableStateOf(false) }
        TextButton(onClick = { confirming = true }, modifier = Modifier.fillMaxWidth(), enabled = !model.busy) {
            Text("Percakapan baru")
        }
        if (confirming) AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Mulai percakapan baru?") },
            text = { Text("Riwayat obrolan dan pesan yang belum dikirim akan dihapus.") },
            confirmButton = {
                TextButton(enabled = !model.busy, onClick = {
                    confirming = false
                    chat.clear()
                }) { Text("Hapus dan mulai lagi") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Batal") } },
        )
    }
    if (chat.history.size > 1) {
        Block("Obrolan sebelumnya") {
            for (index in chat.history.lastIndex - 1 downTo 0) {
                key(index) { ChatTurn(chat.history[index], latest = false) }
            }
        }
    }
}

@Composable
private fun MessageComposer(model: AppModel, chat: Conversation) {
    val focus = LocalFocusManager.current
    val question = chat.draft.trim()
    val problem = when {
        question.codePointCount(0, question.length) > 1000 -> "Pesan maksimal 1.000 karakter."
        question.any { it.code in 0..8 || it.code in 11..31 || it.code == 127 } ->
            "Hapus karakter kontrol dari pesanmu."
        else -> null
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        Field("Pesan Anda", chat.draft) {
            if (!model.busy) {
                chat.draft = it
                chat.retry = false
                chat.unavailable = ""
            }
        }
        if (problem != null) Text(problem, announcement, color = MaterialTheme.colorScheme.error)
        if (chat.unavailable.isNotEmpty()) Box(announcement) { Notice(chat.unavailable) }
        Hint("AI membaca pesanmu. Jangan kirim kontak, tautan, atau data pribadi.")
        val label = when {
            !chat.retry -> "Kirim"
            model.busy -> "Menunggu jawaban…"
            else -> "Kirim ulang"
        }
        Action(label, question.isNotEmpty() && problem == null) {
            focus.clearFocus()
            model.submit(refresh = false) { api -> chat.send(api, question) }
        }
    }
}

@Composable
private fun ChatTurn(turn: Exchange, latest: Boolean) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        Surface(Modifier.align(Alignment.End).padding(start = 28.dp),
            shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
            color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
            Text(turn.question, Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
            Glyph(Mark.Chat, MaterialTheme.colorScheme.secondary, 20.dp)
            Text("Asisten AI", style = MaterialTheme.typography.labelLarge)
        }
        Text(turn.answer, modifier = if (latest) announcement else Modifier)
    }
}

@Composable
private fun RequestAnalysis(model: AppModel) {
    var selected by remember { mutableStateOf<Long?>(null) }
    var requests by remember(model.revision) { mutableStateOf<List<JSONObject>?>(null) }
    var offers by remember(model.revision) { mutableStateOf<Map<Long, JSONObject>>(emptyMap()) }
    Load(model) { api ->
        val owned = api.list("requests")
        requests = owned
        if (owned.any { it.text("status") == "published" }) {
            offers = api.list("proposals").filter {
                it.text("status") == "active" && it.optLong("savings_idr") > 0
            }.associateBy { it.getLong("request_id") }
        }
    }
    val owned = requests
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Heading("Daftar kebutuhan") }
        TextButton(model::refresh, enabled = !model.busy) { Text("Perbarui") }
    }
    if (owned.isNullOrEmpty()) {
        if (owned != null) {
            EmptyMessage("Belum ada kebutuhan", "Simpan draf dulu agar asisten bisa mengecek jadwal, kapasitas, dan biaya.")
            Action("Buka kebutuhan") { model.open(Page.Requests) }
        } else if (model.busy) Hint("Memuat kebutuhan…")
        return
    }
    val request = owned.find { it.getLong("id") == selected }
        ?: owned.find { it.text("status") == "published" } ?: owned.first()
    val options = remember(owned) {
        owned.map {
            val id = it.getLong("id")
            val category = it.text("category").ifBlank { "Tanpa nama" }
            id.toString() to "$category · #$id · ${it.requestStatus()}"
        }
    }
    val id = request.getLong("id")
    Choice("Kebutuhan Anda", id.toString(), options) { selected = it.toLong() }
    Hint("Cek jadwal, kapasitas, dan biaya tanpa mengubah pesanan.")
    val offer = offers[id]
    if (offer != null) {
        val total = offer.getLong("total_idr")
        val saved = offer.getLong("savings_idr")
        Block("Tawaran harga versi ${offer.getLong("version")}") {
            Fact("Total awal", rupiah(total + saved))
            Fact("Tawaran", rupiah(total))
            Text("Hemat ${rupiah(saved)}", style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary)
            for (part in remember(offer) { offer.rows("allocations") }) {
                SupplierLine(part, part.getLong("quantity"), request.text("unit"))
            }
        }
    }
    AnalyzeRequest(model, request, offer)
    Block("Rincian permintaan #$id") { RequestTerms(request) }
    Block("Jadwal (WIB)") { RequestSchedule(request) }
}

@Composable
internal fun AnalyzeRequest(model: AppModel, request: JSONObject, offer: JSONObject? = null) {
    val id = request.getLong("id")
    key(request, offer) {
        var result by remember { mutableStateOf<JSONObject?>(null) }
        var attempted by remember { mutableStateOf(false) }
        val label = when {
            attempted && !model.busy && (result == null || result?.optBoolean("can_retry") == true) -> "Coba lagi"
            offer != null -> "Bandingkan dengan AI"
            result != null -> "Analisis ulang"
            else -> "Analisis kebutuhan"
        }
        val analyze = {
            model.submit(refresh = false) { api ->
                attempted = true
                result = null
                val body = json("request_id" to id)
                if (offer != null) body.put("proposal_id", offer.getLong("id"))
                result = api.post("agent/turn", body)
            }
        }
        if (result == null) Action(label, onClick = analyze) else Secondary(label, onClick = analyze)
        result?.let { analysis ->
            AnalysisResult(analysis, request.text("unit"))
            if (model.page == Page.Assistant && analysis.text("status") == "ok") {
                if (!analysis.isNull("proposal_id")) {
                    val proposal = analysis.getLong("proposal_id")
                    MenuTile(Mark.Split, "Buka pembagian", "Tinjau usulan #$proposal") {
                        model.open(Page.Proposals, proposal)
                    }
                } else {
                    MenuTile(Mark.Request, "Buka kebutuhan", "Tinjau permintaan #$id") { model.open(Page.Requests, id) }
                }
            }
        }
    }
}

@Composable
private fun SupplierLine(item: JSONObject, quantity: Long, unit: String) {
    HorizontalDivider()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Penyedia #${item.getLong("provider_id")} · Slot #${item.getLong("slot_id")}",
            style = MaterialTheme.typography.labelLarge)
        Fact("$quantity $unit", "${rupiah(item.getLong("rate_idr"))} per $unit")
    }
}

@Composable
private fun AnalysisResult(result: JSONObject, unit: String) {
    val title = when {
        result.text("status") == "unavailable" -> "Bantuan AI tidak tersedia"
        !result.isNull("proposal_id") -> "Perbandingan harga pembagian #${result.getLong("proposal_id")}"
        result.text("action") == "clarify" -> "Lengkapi kebutuhan"
        result.text("action") == "draft" -> "Tinjau draf sebelum terbit"
        result.text("action") == "confirmed" -> "Permintaan sudah dikonfirmasi"
        result.text("action") == "no_candidates" -> "Belum ada penyedia yang cocok"
        result.text("action") == "review" -> "Saran pembagian"
        else -> "Hasil analisis"
    }
    Block(title) {
        Text(result.text("explanation"), modifier = announcement, style = MaterialTheme.typography.bodyLarge)
        val questions = result.getJSONArray("questions")
        for (index in 0 until questions.length()) {
            Text("${index + 1}. ${questions.getString(index)}", style = MaterialTheme.typography.labelLarge)
        }
    }
    val candidates = remember(result) { result.rows("candidates") }
    if (candidates.isNotEmpty()) {
        Block("Kapasitas tersedia · ${candidates.size} slot") {
            Hint("Ini batas tiap slot, bukan jumlah yang dipesan.")
            for (candidate in candidates) {
                SupplierLine(candidate, candidate.getLong("capacity"), unit)
            }
        }
    }
    val steps = remember(result) { result.rows("steps") }
    if (steps.isNotEmpty()) {
        Block("Aktivitas asisten") {
            for (step in steps) {
                val search = if (step.optBoolean("alternative")) "Pencarian alternatif" else "Pencarian mitra"
                val outcome = when (step.text("result")) {
                    "ok" -> "Berhasil"
                    "limit" -> "Batas tercapai"
                    else -> "Gagal"
                }
                Text("$search · $outcome · ${step.optLong("duration_ms")} ms", style = MaterialTheme.typography.bodyMedium)
            }
            Hint("ID operasi: ${result.text("operation_id")}")
        }
    }
}
