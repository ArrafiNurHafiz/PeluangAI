package id.peluang

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import org.json.JSONObject

private val assistantModes = listOf("chat" to "Tanya asisten", "analysis" to "Cek kebutuhan")
private val starters = listOf(
    Mark.Split to "Bagaimana membagi pesanan kalau satu dapur tidak sanggup?",
    Mark.Bag to "Bagaimana menentukan anggaran per kotak?",
    Mark.Shop to "Mengapa usaha saya belum mendapat peluang?"
)
private val announcement = Modifier.semantics { liveRegion = LiveRegionMode.Polite }

@Composable
fun Assistant(model: AppModel) {
    var mode by remember(model.username) { mutableStateOf("chat") }
    val chat = remember(model.username) { Conversation() }
    val focus = LocalFocusManager.current
    Surface(Modifier.fillMaxWidth(), shape = CircleShape) {
        Row(Modifier.selectableGroup().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((id, label) in assistantModes) {
                val active = id == mode
                Surface(Modifier.weight(1f), shape = CircleShape,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface) {
                    Box(Modifier.selectable(active, enabled = !model.busy, role = Role.Tab) {
                        focus.clearFocus()
                        mode = id
                    }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center) {
                        Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
    if (mode == "chat") {
        AskAssistant(model, chat)
    } else {
        RequestAnalysis(model)
    }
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
    if (chat.history.isEmpty()) {
        ScreenIntro("Apa yang ingin kamu tanyakan?", "Bahas anggaran, pembagian pesanan, atau peluang usaha. Obrolan tidak mengubah pesanan.")
    } else {
        Heading("Lanjutkan obrolan")
    }
    MessageComposer(model, chat)
    if (chat.history.isEmpty() && chat.draft.isEmpty()) {
        Heading("Mulai dari sini")
        for ((mark, starter) in starters) {
            MenuTile(mark, starter, "") { if (!model.busy) chat.draft = starter }
        }
    }
    if (chat.history.isNotEmpty()) {
        Heading("Jawaban terbaru")
        for (index in chat.history.lastIndex downTo 0) {
            key(index) { ChatTurn(chat.history[index], latest = index == chat.history.lastIndex) }
        }
    }
    if (chat.history.isNotEmpty() || chat.retry) {
        TextButton(onClick = { chat.clear() }, modifier = Modifier.fillMaxWidth(), enabled = !model.busy) {
            Text("Percakapan baru (hapus riwayat)", textDecoration = TextDecoration.Underline)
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
            "Hapus karakter kontrol dari pesan Anda."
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
        if (chat.unavailable.isNotEmpty()) Text(chat.unavailable, modifier = announcement)
        Hint("AI memproses pesan Anda. Jangan kirim kontak, tautan, atau data pribadi.")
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
        Surface(Modifier.align(Alignment.End).padding(start = 32.dp),
            shape = RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp), color = MaterialTheme.colorScheme.primary) {
            Text(turn.question, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
        }
        Surface(Modifier.padding(end = 16.dp), shape = RoundedCornerShape(6.dp, 22.dp, 22.dp, 22.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Glyph(Mark.Chat, size = 20.dp)
                    Text("Asisten AI", style = MaterialTheme.typography.labelLarge)
                }
                Text(turn.answer, modifier = if (latest) announcement else Modifier)
            }
        }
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
    if (owned != null && owned.isEmpty()) {
        ScreenIntro("Belum ada yang bisa diperiksa", "Simpan draf agar asisten bisa memeriksa jadwal, kapasitas, dan biaya.")
        Action("Buka kebutuhan") { model.open(Page.Requests) }
    } else {
        ScreenIntro("Kebutuhan mana yang ingin kamu cek?", "Cek jadwal, kapasitas, dan biaya tanpa mengubah pesanan.")
    }
    TextButton(model::refresh, modifier = Modifier.fillMaxWidth(), enabled = !model.busy) {
        Text("Perbarui daftar kebutuhan", textDecoration = TextDecoration.Underline)
    }
    if (owned.isNullOrEmpty()) return
    val request = owned.find { it.getLong("id") == selected }
        ?: owned.find { it.text("status") == "published" } ?: owned.first()
    val options = remember(owned) {
        owned.map {
            val id = it.getLong("id")
            val category = it.text("category").ifBlank { "Tanpa nama" }
            id.toString() to "#$id · $category"
        }
    }
    val id = request.getLong("id")
    Choice("Kebutuhan Anda", id.toString(), options) { selected = it.toLong() }
    val offer = offers[id]
    val unit = request.text("unit")
    val status = when (request.text("status")) {
        "published" -> "Terbit"
        "confirmed" -> "Dikonfirmasi"
        else -> "Draf"
    }
    Block("Rincian permintaan #$id") {
        StatusTag(status)
        if (request.text("region").isNotBlank()) Fact("Wilayah", request.text("region"))
        if (!request.isNull("quantity")) Fact("Jumlah", "${request.getLong("quantity")} $unit")
        if (!request.isNull("budget_idr")) Fact("Anggaran", rupiah(request.getLong("budget_idr")))
        if (!request.isNull("deadline")) Fact("Tenggat", "${wib(request.text("deadline"))} WIB")
    }
    if (offer != null) {
        val total = offer.getLong("total_idr")
        val saved = offer.getLong("savings_idr")
        AccentPanel("Hemat ${rupiah(saved)}") {
            Heading("Tawaran harga versi ${offer.getLong("version")}")
            Fact("Total awal", rupiah(total + saved))
            Fact("Tawaran", rupiah(total))
        }
    }
    AnalyzeRequest(model, request, offer)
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
        Action(label) {
            model.submit(refresh = false) { api ->
                attempted = true
                result = null
                val body = json("request_id" to id)
                if (offer != null) body.put("proposal_id", offer.getLong("id"))
                result = api.post("agent/turn", body)
            }
        }
        result?.let { analysis ->
            AnalysisResult(analysis, request.text("unit"))
            if (model.page == Page.Assistant && analysis.text("status") == "ok") {
                if (!analysis.isNull("proposal_id")) {
                    MenuTile(Mark.Split, "Buka daftar pembagian", "Tinjau pembagian #${analysis.getLong("proposal_id")}") {
                        model.open(Page.Proposals)
                    }
                } else {
                    MenuTile(Mark.Request, "Buka kebutuhan", "Tinjau permintaan #$id") { model.open(Page.Requests) }
                }
            }
        }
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
        result.text("action") == "review" -> "Periksa kapasitas dan biaya"
        else -> "Hasil analisis"
    }
    AccentPanel("Asisten AI") {
        Heading(title)
        Text(result.text("explanation"), modifier = announcement)
        val questions = result.getJSONArray("questions")
        for (index in 0 until questions.length()) {
            Text("${index + 1}. ${questions.getString(index)}", style = MaterialTheme.typography.labelLarge)
        }
    }
    val candidates = result.rows("candidates")
    if (candidates.isNotEmpty()) {
        Heading("${candidates.size} slot yang cocok")
        for (candidate in candidates) {
            val slot = candidate.getLong("slot_id")
            key(slot) {
                Surface(Modifier.fillMaxWidth(), shape = sheetShape) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = controlShape, color = MaterialTheme.colorScheme.primaryContainer) {
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Glyph(Mark.Shop) }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Penyedia #${candidate.getLong("provider_id")} · Slot #$slot",
                                style = MaterialTheme.typography.labelLarge)
                            Text("Tersedia ${candidate.getLong("capacity")} $unit")
                            Hint("${rupiah(candidate.getLong("rate_idr"))} per $unit")
                        }
                    }
                }
            }
        }
    }
    val steps = result.rows("steps")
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
