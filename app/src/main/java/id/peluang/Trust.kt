package id.peluang

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Locale
import org.json.JSONObject

private fun JSONObject.verificationLabel() = when {
    getBoolean("verified") -> "Terverifikasi"
    isNull("checked_at") -> "Belum diverifikasi"
    else -> "Tidak terverifikasi"
}

private fun JSONObject.reviewLabel(): String {
    val count = getLong("review_count")
    if (count == 0L) return "Belum ada ulasan"
    val average = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID")).format(getDouble("average_rating"))
    return "$average dari 5 · $count ulasan"
}

@Composable
private fun BusinessFacts(card: JSONObject) {
    HorizontalDivider()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Glyph(Mark.Shop, size = 24.dp)
        Column(Modifier.weight(1f)) {
            Heading(card.text("name").ifBlank { "Nama usaha belum diisi" })
            Hint("Penyedia #${card.getLong("provider_id")}")
        }
    }
    if (card.getBoolean("verified")) {
        Text("Identitas terverifikasi", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
    } else Fact("Identitas", card.verificationLabel())
    if (!card.isNull("checked_at")) Fact("Diperiksa", "${wib(card.text("checked_at"))} WIB")
    Hint("Verifikasi identitas bukan jaminan keamanan pangan.")
    HorizontalDivider()
    Heading("Riwayat transaksi")
    Fact("Penilaian pemesan", card.reviewLabel())
    val accepted = card.getLong("accepted_count")
    val cancelled = card.getLong("cancelled_count")
    if (accepted == 0L && cancelled == 0L) {
        Hint("Belum ada bagian pesanan yang diterima atau dibatalkan.")
    } else {
        Fact("Diterima", "$accepted bagian")
        Fact("Dibatalkan", "$cancelled bagian")
        val timed = card.getLong("timed_count")
        Fact("Tepat waktu", if (timed == 0L) "Belum ada data waktu" else "${card.getLong("on_time_count")} dari $timed bagian")
        if (timed > 0) Hint("Tepat waktu berarti hasil diserahkan paling lambat pada waktu selesai yang disepakati.")
        if (accepted > timed) Hint("${accepted - timed} bagian diterima tanpa catatan waktu penyerahan.")
    }
    HorizontalDivider()
    Heading("Portofolio penyedia")
    Text(card.text("portfolio").ifBlank { "Belum ada portofolio" })
}

@Composable
internal fun MyBusiness(model: AppModel, card: JSONObject, saved: (JSONObject) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    var editing by rememberSaveable { mutableStateOf(false) }
    if (!expanded) {
        MenuTile(Mark.Shop, card.text("name").ifBlank { "Identitas dan portofolio usaha" },
            "${card.verificationLabel()} · ${card.reviewLabel()}") { expanded = true }
        return
    }
    Block("Usaha saya") {
        if (!editing) {
            Action(if (card.isNull("name")) "Isi profil usaha" else "Ubah profil usaha") { editing = true }
            BusinessFacts(card)
            Secondary("Ringkas profil usaha") { expanded = false }
        } else {
            var name by rememberSaveable { mutableStateOf(card.text("name")) }
            var portfolio by rememberSaveable { mutableStateOf(card.text("portfolio")) }
            val version = rememberSaveable { card.getLong("version") }
            Hint("Nama dan portofolio bisa dilihat pengguna lain. Jangan sertakan kontak pribadi atau dokumen identitas.")
            Field("Nama usaha", name) { name = it }
            Hint("Maksimal 120 karakter dalam satu baris.")
            Field("Portofolio (opsional)", portfolio) { portfolio = it }
            Hint("Ceritakan contoh pekerjaan atau menu andalan, maksimal 2.000 karakter.")
            val stale = version != card.getLong("version")
            if (stale) Notice("Profil berubah. Salin isian yang ingin disimpan, lalu batalkan dan buka kembali formulir.")
            else if (card.getBoolean("verified")) Notice("Perubahan nama atau portofolio memerlukan verifikasi ulang oleh admin.")
            Action("Terbitkan profil usaha", enabled = name.isNotBlank() && !stale) {
                model.submit("Profil usaha diterbitkan.", refresh = false) { api ->
                    val businessName = name.checkedText("Nama usaha", 120)
                    require(businessName.none { it.isISOControl() }) { "Tulis nama usaha dalam satu baris." }
                    saved(api.put("businesses/me", json("name" to businessName,
                        "portfolio" to portfolio.checkedText("Portofolio", 2000), "version" to version)))
                    editing = false
                }
            }
            Secondary("Batal") { editing = false }
        }
    }
}

@Composable
internal fun BusinessDirectory(model: AppModel, close: () -> Unit) {
    val admin = model.isAdmin && !model.isDemo
    var directory by remember { mutableStateOf<List<JSONObject>?>(null) }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    var detail by remember { mutableStateOf<JSONObject?>(null) }
    val scroll = LocalPageScroll.current
    LaunchedEffect(detail?.getLong("provider_id")) { scroll.scrollTo(0) }
    fun showDirectory() {
        selected = null
        detail = null
    }
    BackHandler(enabled = !model.busy) {
        if (detail == null) close() else showDirectory()
    }
    Load(model) { api ->
        detail = null
        val businesses = api.list("businesses")
        directory = businesses
        val id = selected
        if (id != null && businesses.any { it.getLong("provider_id") == id }) detail = api.get("businesses/$id")
        else selected = null
    }
    val entries = directory
    val card = detail
    if (card != null) {
        val id = card.getLong("provider_id")
        Secondary("Kembali ke direktori", onClick = ::showDirectory)
        BusinessFacts(card)
        if (admin && !card.getBoolean("is_self")) key(id, card.getLong("version")) {
            AdminVerification(model, card) { updated ->
                detail = updated
                directory = directory?.map { if (it.getLong("provider_id") == id) updated else it }
            }
        }
    } else {
        ScreenIntro("Direktori usaha", if (admin) "Pilih usaha untuk memeriksa identitas dan mencatat hasil verifikasi."
            else "Pilih usaha untuk melihat portofolio, penilaian, dan riwayat transaksi.")
        if (entries == null) {
            Hint(if (model.busy) "Memuat daftar usaha…" else "Pilih Perbarui untuk memuat daftar usaha.")
        } else if (entries.isEmpty()) {
            EmptyMessage("Belum ada profil usaha", "Penyedia bisa menerbitkan profil setelah mendapat akses aset.")
        } else {
            for (entry in entries) {
                val id = entry.getLong("provider_id")
                val verified = if (entry.getBoolean("verified")) "Terverifikasi" else "Tanpa verifikasi"
                MenuTile(Mark.Shop, entry.text("name"), "Penyedia #$id · $verified") {
                    selected = id
                    model.submit(refresh = false) { api -> detail = api.get("businesses/$id") }
                }
            }
        }
    }
    Secondary("Kembali ke profil dan slot", onClick = close)
}

@Composable
private fun RadioChoices(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val enabled = !LocalBusy.current
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        for ((value, label) in options) {
            val checked = value == selected
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .selectable(checked, enabled = enabled, role = Role.RadioButton) { onSelect(value) }
                .padding(horizontal = gap, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RadioButton(checked, onClick = null, enabled = enabled)
                Text(label)
            }
        }
    }
}

@Composable
private fun AdminVerification(model: AppModel, card: JSONObject, saved: (JSONObject) -> Unit) {
    HorizontalDivider()
    Heading("Verifikasi oleh admin")
    Fact("Nama usaha", card.text("name"))
    Fact("Penyedia", "#${card.getLong("provider_id")}")
    Hint("Cocokkan nama dan nomor penyedia dengan bukti di luar aplikasi. Jangan unggah dokumen pribadi.")
    var decision by remember { mutableStateOf("") }
    val negative = if (card.getBoolean("verified")) "Cabut verifikasi" else "Tidak terverifikasi"
    Heading("Hasil pemeriksaan")
    RadioChoices(remember(negative) { listOf("yes" to "Terverifikasi", "no" to negative) }, decision) { decision = it }
    Action("Catat hasil pemeriksaan", enabled = decision.isNotBlank()) {
        model.submit("Hasil verifikasi dicatat.", refresh = false) { api ->
            saved(api.put("admin/businesses/${card.getLong("provider_id")}/verification",
                json("version" to card.getLong("version"), "verified" to (decision == "yes"))))
        }
    }
}

@Composable
internal fun ProposalBusiness(model: AppModel, providerId: Long) {
    var detail by remember(providerId, model.revision) { mutableStateOf<JSONObject?>(null) }
    val card = detail
    if (card == null) {
        MenuTile(Mark.Shop, "Lihat profil dan ulasan penyedia", "Penyedia #$providerId") {
            model.submit(refresh = false) { api -> detail = api.get("businesses/$providerId") }
        }
    } else {
        BusinessFacts(card)
        Secondary("Tutup profil penyedia") { detail = null }
    }
}

private val ratings = listOf("1" to "1 · Sangat kurang", "2" to "2 · Kurang", "3" to "3 · Cukup",
    "4" to "4 · Baik", "5" to "5 · Sangat baik")

@Composable
internal fun TaskReview(model: AppModel, order: JSONObject, task: JSONObject) {
    if (task.text("status") != "accepted" || order.text("unit").equals("hari", ignoreCase = true)) return
    val id = task.getLong("id")
    var sent by remember(id) { mutableStateOf<JSONObject?>(null) }
    val review = task.optJSONObject("review") ?: sent
    if (review != null) {
        HorizontalDivider()
        Fact("Penilaian pemesan", "${review.getInt("rating")} dari 5")
        if (review.text("comment").isNotBlank()) {
            Hint("Catatan untuk penyedia")
            Text(review.text("comment"))
        }
    } else if (order.getBoolean("is_owner")) {
        var editing by rememberSaveable(id) { mutableStateOf(false) }
        if (!editing) {
            Secondary("Beri ulasan bagian ini") { editing = true }
            return
        }
        var rating by rememberSaveable(id) { mutableStateOf("") }
        var comment by rememberSaveable(id) { mutableStateOf("") }
        HorizontalDivider()
        Heading("Ulasan untuk penyedia #${task.getLong("provider_id")}")
        Hint("Nilai masuk ke rata-rata publik. Ulasan hanya bisa dikirim satu kali.")
        Heading("Nilai hasil")
        RadioChoices(ratings, rating) { rating = it }
        Field("Catatan (opsional)", comment) { comment = it }
        Hint("Hanya kamu dan penyedia yang bisa membaca catatan ini. Maksimal 600 karakter. Jangan sertakan data pribadi.")
        Action("Kirim ulasan", enabled = rating.isNotBlank()) {
            model.submit("Ulasan berhasil dikirim.") { api ->
                sent = api.post("tasks/$id/review", json("rating" to rating.toInt(),
                    "comment" to comment.checkedText("Catatan", 600)))
            }
        }
        Secondary("Batal") { editing = false }
    }
}
