package id.peluang

import androidx.activity.compose.BackHandler
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
    Fact("Nama usaha", card.text("name").ifBlank { "Belum diisi" })
    Fact("Identitas", card.verificationLabel())
    if (!card.isNull("checked_at")) Fact("Diperiksa", "${wib(card.text("checked_at"))} WIB")
    Hint("Verifikasi identitas bukan jaminan keamanan pangan.")
    Heading("Portofolio penyedia")
    Text(card.text("portfolio").ifBlank { "Belum ada portofolio" })
    HorizontalDivider()
    Heading("Riwayat transaksi")
    val accepted = card.getLong("accepted_count")
    val cancelled = card.getLong("cancelled_count")
    if (accepted == 0L && cancelled == 0L) {
        Hint("Usaha baru di PeluangAI. Belum ada bagian yang diterima atau dibatalkan.")
    } else {
        Fact("Diterima", "$accepted bagian")
        Fact("Dibatalkan", "$cancelled bagian")
        val timed = card.getLong("timed_count")
        Fact("Tepat waktu", if (timed == 0L) "Belum ada data waktu" else "${card.getLong("on_time_count")} dari $timed bagian")
        if (timed > 0) Hint("Dihitung dari penyerahan hasil yang diterima dibandingkan waktu selesai yang disepakati.")
        if (accepted > timed) Hint("${accepted - timed} bagian diterima tanpa catatan waktu penyerahan.")
    }
    Fact("Penilaian pemesan", card.reviewLabel())
}

@Composable
internal fun MyBusiness(model: AppModel, card: JSONObject, saved: (JSONObject) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    if (!expanded) {
        MenuTile(Mark.Shop, card.text("name").ifBlank { "Identitas dan portofolio usaha" },
            "${card.verificationLabel()} · ${card.reviewLabel()}") { expanded = true }
        return
    }
    Block("Usaha saya") {
        if (!editing) {
            BusinessFacts(card)
            Action(if (card.isNull("name")) "Isi profil usaha" else "Ubah profil usaha") { editing = true }
            Secondary("Ringkas profil usaha") { expanded = false }
        } else {
            var name by rememberSaveable { mutableStateOf(card.text("name")) }
            var portfolio by rememberSaveable { mutableStateOf(card.text("portfolio")) }
            val version = rememberSaveable { card.getLong("version") }
            Hint("Nama dan portofolio dapat dibaca pengguna lain. Jangan sertakan kontak pribadi atau dokumen identitas.")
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
    BackHandler(enabled = !model.busy, onBack = close)
    val admin = model.isAdmin && !model.isDemo
    ScreenIntro("Direktori usaha", if (admin) "Tinjau identitas dan catat hasil verifikasi." else
        "Lihat portofolio dan riwayat penyedia sebelum menyetujui pembagian.")
    var directory by remember { mutableStateOf<List<JSONObject>?>(null) }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    var detail by remember { mutableStateOf<JSONObject?>(null) }
    Load(model) { api ->
        detail = null
        val businesses = api.list("businesses")
        directory = businesses
        val id = selected
        if (id != null && businesses.any { it.getLong("provider_id") == id }) detail = api.get("businesses/$id")
        else selected = null
    }
    val entries = directory
    if (entries == null) {
        Hint(if (model.busy) "Memuat daftar usaha…" else "Pilih Perbarui untuk memuat daftar usaha.")
    } else if (entries.isEmpty()) {
        EmptyMessage("Belum ada profil usaha", "Penyedia dapat menerbitkan profil setelah mendapat akses aset.")
    } else {
        val options = remember(entries) {
            entries.map {
                val id = it.getLong("provider_id")
                id.toString() to "${it.text("name")} · #$id"
            }
        }
        Choice("Pilih usaha", selected?.toString().orEmpty(), options) { value ->
            selected = value.toLong()
            detail = null
            model.submit(refresh = false) { api -> detail = api.get("businesses/$value") }
        }
        detail?.let { card ->
            val id = card.getLong("provider_id")
            Block("Penyedia #$id") {
                BusinessFacts(card)
                if (admin && !card.getBoolean("is_self")) key(id, card.getLong("version")) {
                    AdminVerification(model, card) { detail = it }
                }
            }
        }
    }
    Secondary("Kembali ke profil dan slot", onClick = close)
}

@Composable
private fun AdminVerification(model: AppModel, card: JSONObject, saved: (JSONObject) -> Unit) {
    HorizontalDivider()
    Heading("Verifikasi oleh admin")
    Hint("Cocokkan nama dan nomor penyedia dengan bukti di luar aplikasi. Jangan unggah dokumen pribadi.")
    var decision by remember { mutableStateOf("") }
    val negative = if (card.getBoolean("verified")) "Cabut verifikasi" else "Tidak terverifikasi"
    Choice("Hasil pemeriksaan", decision, listOf("yes" to "Terverifikasi", "no" to negative)) { decision = it }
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
        Secondary("Lihat profil dan ulasan penyedia") {
            model.submit(refresh = false) { api -> detail = api.get("businesses/$providerId") }
        }
    } else {
        HorizontalDivider()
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
        Fact("Penilaian pemesan", "${review.getInt("rating")} dari 5")
        if (review.text("comment").isNotBlank()) Text(review.text("comment"))
    } else if (order.getBoolean("is_owner")) {
        var editing by rememberSaveable(id) { mutableStateOf(false) }
        if (!editing) {
            Secondary("Beri ulasan bagian ini") { editing = true }
            return
        }
        var rating by rememberSaveable(id) { mutableStateOf("") }
        var comment by rememberSaveable(id) { mutableStateOf("") }
        Heading("Ulasan untuk penyedia #${task.getLong("provider_id")}")
        Hint("Nilai masuk ke rata-rata publik. Ulasan hanya bisa dikirim satu kali.")
        Choice("Nilai hasil", rating, ratings) { rating = it }
        Field("Catatan (opsional)", comment) { comment = it }
        Hint("Hanya untuk Anda dan penyedia bagian ini. Maksimal 600 karakter. Jangan sertakan data pribadi.")
        Action("Kirim ulasan", enabled = rating.isNotBlank()) {
            model.submit("Ulasan berhasil dikirim.") { api ->
                sent = api.post("tasks/$id/review", json("rating" to rating.toInt(),
                    "comment" to comment.checkedText("Catatan", 600)))
            }
        }
        Secondary("Batal") { editing = false }
    }
}
