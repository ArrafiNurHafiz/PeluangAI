package id.peluang

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.json.JSONObject

private val assistantModes = listOf("chat" to "Tanya asisten", "analysis" to "Periksa kebutuhan")
private val starters = listOf(
    "Bagaimana membagi pesanan kalau satu dapur tidak sanggup?",
    "Bagaimana menentukan anggaran per kotak?",
    "Mengapa usaha saya belum mendapat peluang?"
)
private val announcement = Modifier.semantics { liveRegion = LiveRegionMode.Polite }

@Composable
fun Assistant(model: AppModel) {
    var mode by remember(model.username) { mutableStateOf("chat") }
    val chat = remember(model.username) { Conversation() }
    Choice("Layanan asisten", mode, assistantModes) { mode = it }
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
    val focus = LocalFocusManager.current
    Text("Tanyakan cara menggunakan PeluangAI. Obrolan tidak membuka atau mengubah pesanan Anda.")
    Text("Pesan diproses oleh layanan AI. Jangan kirim kontak, tautan, atau data pribadi.")
    Field("Pesan Anda", chat.draft) {
        if (!model.busy) {
            chat.draft = it
            chat.retry = false
            chat.unavailable = ""
        }
    }
    val question = chat.draft.trim()
    val problem = when {
        question.codePointCount(0, question.length) > 1000 -> "Pesan maksimal 1.000 karakter."
        question.any { it.code in 0..8 || it.code in 11..31 || it.code == 127 } ->
            "Hapus karakter kontrol dari pesan Anda."
        else -> null
    }
    if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error)
    if (chat.unavailable.isNotEmpty()) Text(chat.unavailable, modifier = announcement)
    Action(if (chat.retry && !model.busy) "Kirim ulang" else "Kirim", question.isNotEmpty() && problem == null) {
        focus.clearFocus()
        model.submit(refresh = false) { api -> chat.send(api, question) }
    }
    if (chat.history.isNotEmpty() || chat.retry) {
        TextButton(enabled = !model.busy, onClick = { chat.clear() }) {
            Text("Percakapan baru (hapus riwayat)")
        }
    }
    if (chat.history.isEmpty() && chat.draft.isEmpty()) {
        Heading("Contoh pertanyaan")
        for (starter in starters) {
            key(starter) {
                TextButton(enabled = !model.busy, onClick = { chat.draft = starter }) { Text(starter) }
            }
        }
    }
    if (chat.history.isNotEmpty()) {
        Heading("Riwayat percakapan (terbaru dahulu)")
        for (index in chat.history.lastIndex downTo 0) {
            val turn = chat.history[index]
            key(index) {
                Block("Anda: ${turn.question}") {
                    Text("Asisten: ${turn.answer}", modifier = if (index == chat.history.lastIndex) announcement else Modifier)
                }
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
    val owned = requests ?: return
    if (owned.isEmpty()) {
        Text("Belum ada kebutuhan untuk dianalisis. Simpan draf di menu Kebutuhan terlebih dahulu.")
        return
    }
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
    Block(status) {
        if (request.text("region").isNotBlank()) Text("Wilayah: ${request.text("region")}")
        if (!request.isNull("quantity")) Text("Jumlah: ${request.getLong("quantity")} $unit")
        if (!request.isNull("budget_idr")) Text("Anggaran: ${rupiah(request.getLong("budget_idr"))}")
        if (!request.isNull("deadline")) Text("Batas pemesanan: ${wib(request.text("deadline"))} WIB")
        if (offer != null) {
            val total = offer.getLong("total_idr")
            val saved = offer.getLong("savings_idr")
            Text("Tawaran harga versi ${offer.getLong("version")}")
            Text("Total awal: ${rupiah(total + saved)}")
            Text("Total tawaran: ${rupiah(total)} (hemat ${rupiah(saved)})")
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
        result?.let { AnalysisResult(it, request.text("unit")) }
    }
}

@Composable
private fun AnalysisResult(result: JSONObject, unit: String) {
    val title = when {
        result.text("status") == "unavailable" -> "Bantuan AI tidak tersedia"
        !result.isNull("proposal_id") -> "Perbandingan harga pembagian #${result.getLong("proposal_id")}"
        result.text("action") == "clarify" -> "Lengkapi kebutuhan"
        result.text("action") == "no_candidates" -> "Belum ada penyedia yang cocok"
        result.text("action") == "review" -> "Periksa kapasitas dan biaya"
        else -> "Hasil analisis"
    }
    Block(title) {
        Text(result.text("explanation"), modifier = announcement)
        val steps = result.rows("steps")
        if (steps.isNotEmpty()) {
            Heading("Aktivitas asisten")
            for (step in steps) {
                val search = if (step.optBoolean("alternative")) "Pencarian alternatif" else "Pencarian mitra"
                val outcome = when (step.text("result")) {
                    "ok" -> "Berhasil"
                    "limit" -> "Batas tercapai"
                    else -> "Gagal"
                }
                Text("$search · $outcome · ${step.optLong("duration_ms")} ms")
            }
            Text("ID operasi: ${result.text("operation_id")}", style = MaterialTheme.typography.bodySmall)
        }
        val questions = result.getJSONArray("questions")
        for (index in 0 until questions.length()) {
            key(index) { Text("${index + 1}. ${questions.getString(index)}") }
        }
    }
    val candidates = result.rows("candidates")
    if (candidates.isNotEmpty()) {
        Heading("${candidates.size} slot yang cocok")
        for (candidate in candidates) {
            val slot = candidate.getLong("slot_id")
            key(slot) {
                Block("Penyedia #${candidate.getLong("provider_id")} · Slot #$slot") {
                    Text("Tersedia ${candidate.getLong("capacity")} $unit")
                    Text("${rupiah(candidate.getLong("rate_idr"))} per $unit")
                }
            }
        }
    }
}
