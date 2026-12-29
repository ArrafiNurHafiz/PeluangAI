package id.peluang

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONObject

private data class ManagedAsset(val id: Long, val name: String, val unit: String) {
    val label = "$name ($unit)"
}

private data class AssetDirectory(
    val assets: List<ManagedAsset>,
    val users: Map<Long, String>,
    val grants: Map<Long, List<Long>>,
)

private suspend fun Api.assetDirectory(admin: Boolean): AssetDirectory {
    val assets = list("assets").map { ManagedAsset(it.getLong("id"), it.text("name"), it.text("unit")) }
    if (!admin) return AssetDirectory(assets, emptyMap(), emptyMap())
    val users = list("admin/users").associate { it.getLong("id") to it.text("username") }
    val grants = list("asset-access").groupBy({ it.getLong("asset_id") }, { it.getLong("user_id") })
    return AssetDirectory(assets, users, grants)
}

internal fun String.checkedText(label: String, limit: Int): String {
    val value = trim()
    require(value.codePointCount(0, value.length) <= limit) { "$label maksimal $limit karakter." }
    require('\u0000' !in value) { "$label berisi karakter yang tidak valid." }
    return value
}

@Composable
fun Assets(model: AppModel) {
    var directory by remember { mutableStateOf<AssetDirectory?>(null) }
    Load(model) { api -> directory = api.assetDirectory(model.isAdmin) }
    var adding by remember { mutableStateOf(false) }
    if (adding && model.isAdmin) {
        BackHandler(enabled = !model.busy) { adding = false }
        NewAsset(model) { adding = false }
        return
    }
    val data = directory
    if (model.isAdmin) {
        ScreenIntro(if (data?.assets?.isEmpty() == true) "Belum ada aset" else "Siapa yang mengelola aset?",
            "Daftarkan barang atau jasa, lalu atur akses tiap pengguna.")
        Action("Tambah aset") { adding = true }
        if (data == null || data.assets.isEmpty()) return
        Heading("Daftar aset (${data.assets.size})")
        for (asset in data.assets) key(asset.id) { AssetAccess(model, asset, data) }
    } else if (data == null) return
    else if (data.assets.isEmpty()) {
        ScreenIntro("Belum ada akses aset", "Minta admin memberi Anda akses ke barang atau jasa yang Anda kelola.")
    } else {
        ScreenIntro("Aset Anda", "Anda bisa mengatur tarif dan jadwal untuk aset berikut.")
        MenuTile(Mark.Calendar, "Kelola profil dan slot", "Pilih aset untuk mengatur layanan.") { model.open(Page.Profiles) }
        Block("Daftar aset (${data.assets.size})") {
            for (asset in data.assets) Fact(asset.name, asset.unit)
        }
    }
}

@Composable
private fun NewAsset(model: AppModel, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    ScreenIntro("Apa yang ingin didaftarkan?", "Daftarkan setiap barang sewaan secara terpisah.")
    Field("Nama aset", name) { name = it }
    Field("Satuan", unit) { unit = it }
    Hint("Gunakan “hari” untuk sewa satu hari atau “sesi” untuk jasa.")
    Action("Simpan aset", enabled = name.isNotBlank() && unit.isNotBlank()) {
        model.submit("Aset ditambahkan. Atur akses pengguna di daftar aset.") { api ->
            api.post("assets", json(
                "name" to name.checkedText("Nama aset", 120),
                "unit" to unit.checkedText("Satuan", 40),
            ))
            onClose()
        }
    }
    Secondary("Batal", onClick = onClose)
}

@Composable
private fun AssetAccess(model: AppModel, asset: ManagedAsset, data: AssetDirectory) {
    val granted = data.grants[asset.id].orEmpty()
    var managing by remember { mutableStateOf(false) }
    val access = if (granted.isEmpty()) "Belum ada akses" else "${granted.size} pengguna"
    if (!managing) {
        MenuTile(Mark.Box, asset.name, "Satuan: ${asset.unit} · $access\nAtur akses") { managing = true }
        return
    }
    Block(asset.name) {
        Fact("Satuan", asset.unit)
        Fact("Akses", access)
        AccessEditor(model, asset, data, granted) { managing = false }
    }
}

@Composable
private fun AccessEditor(model: AppModel, asset: ManagedAsset, data: AssetDirectory, granted: List<Long>, close: () -> Unit) {
    if (granted.isNotEmpty()) {
        val names = remember(data, asset.id) { granted.mapNotNull { data.users[it] }.joinToString() }
        Hint("Punya akses: $names")
    }
    Hint("Pilih akun yang boleh mengelola profil dan slot. Sertakan akun Anda jika Anda juga mengelolanya.")
    var selection by remember { mutableStateOf("") }
    val options = remember(data.users, granted) {
        val withAccess = granted.toSet()
        data.users.map { (id, username) ->
            id.toString() to if (id in withAccess) "$username · punya akses" else username
        }
    }
    Choice("Pengguna", selection, options) { selection = it }
    val userId = selection.toLongOrNull()
    val username = userId?.let { data.users[it] }
    if (userId != null && username != null) {
        val path = "assets/${asset.id}/access/$userId"
        if (userId in granted) {
            var confirming by remember(userId) { mutableStateOf(false) }
            Secondary("Cabut akses") { confirming = true }
            if (confirming) {
                AlertDialog(
                    onDismissRequest = { confirming = false },
                    title = { Text("Cabut akses $username?") },
                    text = { Text("$username tidak lagi dapat mengelola profil dan slot ${asset.label}.") },
                    confirmButton = {
                        TextButton(enabled = !model.busy, onClick = {
                            confirming = false
                            model.submit("Akses $username dicabut.") { api ->
                                api.delete(path)
                                close()
                            }
                        }) { Text("Cabut akses", color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = { TextButton(onClick = { confirming = false }) { Text("Batal") } },
                )
            }
        } else {
            Action("Beri akses") {
                model.submit("Akses diberikan kepada $username.") { api ->
                    api.put(path)
                    close()
                }
            }
        }
    }
    Secondary("Tutup", onClick = close)
}

@Composable
fun Profiles(model: AppModel) {
    var browsing by rememberSaveable { mutableStateOf(false) }
    val sections = rememberSaveableStateHolder()
    if (browsing) {
        BusinessDirectory(model) { browsing = false }
    } else sections.SaveableStateProvider("profiles") {
        ProfileManagement(model) { browsing = true }
    }
}

@Composable
private fun ProfileManagement(model: AppModel, browse: () -> Unit) {
    var assets by remember { mutableStateOf<List<ManagedAsset>?>(null) }
    var business by remember { mutableStateOf<JSONObject?>(null) }
    var profiles by remember { mutableStateOf<List<JSONObject>?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var slots by remember { mutableStateOf<List<JSONObject>?>(null) }
    Load(model) { api ->
        val directory = api.assetDirectory(model.isAdmin)
        // Admins see every asset, but still need an explicit grant to manage its profiles and slots.
        val available = if (model.isAdmin) {
            val ownId = directory.users.entries.first { it.value == model.username }.key
            directory.assets.filter { ownId in directory.grants[it.id].orEmpty() }
        } else directory.assets
        val selected = available.find { it.id == selectedId } ?: available.firstOrNull()
        assets = available
        if (selectedId != selected?.id) slots = null
        selectedId = selected?.id
        if (selected != null) {
            profiles = api.list("profiles")
            slots = api.list("slots?asset_id=${selected.id}")
            business = api.get("businesses/me")
        }
    }
    val available = assets ?: return
    val asset = available.find { it.id == selectedId }
    val directoryLabel = if (model.isAdmin && !model.isDemo) "Direktori dan verifikasi usaha" else "Lihat direktori usaha"
    if (asset == null) {
        Secondary(directoryLabel, onClick = browse)
        ScreenIntro("Belum ada aset yang bisa dikelola",
            if (model.isAdmin) "Beri akun Anda akses ke aset untuk mengatur profil dan slot."
            else "Minta akses aset kepada admin untuk mengelola profil dan slot.")
        if (model.isAdmin) MenuTile(Mark.Box, "Buka daftar aset", "Pilih aset, lalu atur akses.") { model.open(Page.Assets) }
        return
    }
    var showSlots by rememberSaveable { mutableStateOf(false) }
    if (showSlots) ScreenIntro("Kapan aset tersedia?", "Slot berlaku bagi semua pengelola aset. Waktu dalam WIB.")
    else ScreenIntro("Apa yang Anda tawarkan?", "Atur wilayah layanan, spesifikasi, dan tarif.")
    business?.let { card -> MyBusiness(model, card) { business = it } }
    if (business == null && !model.busy) Hint("Pilih Perbarui untuk memuat identitas usaha.")
    Secondary(directoryLabel, onClick = browse)
    val options = remember(available) { available.map { it.id.toString() to it.label } }
    Choice("Aset", asset.id.toString(), options) { value ->
        val id = value.toLong()
        if (id != selectedId && !model.busy) {
            selectedId = id
            slots = null
            model.submit(refresh = false) { api -> slots = api.list("slots?asset_id=$id") }
        }
    }
    val tabColors = SegmentedButtonDefaults.colors(
        activeContainerColor = MaterialTheme.colorScheme.primary,
        activeContentColor = MaterialTheme.colorScheme.onPrimary,
        inactiveContainerColor = MaterialTheme.colorScheme.surface,
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = !showSlots, onClick = { showSlots = false }, enabled = !model.busy,
            shape = SegmentedButtonDefaults.itemShape(0, 2), colors = tabColors, modifier = Modifier.heightIn(min = 48.dp),
        ) { Text("Profil saya") }
        SegmentedButton(
            selected = showSlots, onClick = { showSlots = true }, enabled = !model.busy,
            shape = SegmentedButtonDefaults.itemShape(1, 2), colors = tabColors, modifier = Modifier.heightIn(min = 48.dp),
        ) { Text("Slot aset") }
    }
    key(asset.id) {
        // Keep unfinished forms when switching tabs, never across different assets.
        val tabs = rememberSaveableStateHolder()
        tabs.SaveableStateProvider(if (showSlots) "slots" else "profiles") {
            if (showSlots) {
                val currentSlots = slots
                if (currentSlots != null) {
                    if (asset.unit.equals("hari", ignoreCase = true)) {
                        Notice("Pemesanan baru menunggu pengembalian sewa sebelumnya.")
                    }
                    SlotRow(model, asset, null, empty = currentSlots.isEmpty())
                    currentSlots.forEach { slot ->
                        key(slot.getLong("id")) { SlotRow(model, asset, slot) }
                    }
                } else if (!model.busy) Notice("Perbarui data untuk memuat slot.")
            } else {
                val own = remember(profiles, asset.id) { profiles?.filter { it.getLong("asset_id") == asset.id } }
                if (own != null) {
                    ProfileRow(model, asset, null, empty = own.isEmpty())
                    own.forEach { profile ->
                        key(profile.getLong("id")) { ProfileRow(model, asset, profile) }
                    }
                } else if (!model.busy) Notice("Perbarui data untuk memuat profil.")
            }
        }
    }
}

@Composable
private fun ProfileRow(model: AppModel, asset: ManagedAsset, profile: JSONObject?, empty: Boolean = false) {
    var editing by rememberSaveable { mutableStateOf(false) }
    if (profile == null && !editing) {
        if (empty) {
            AccentPanel("Profil pertama") {
                MenuTile(Mark.Shop, "Tambah profil", "Belum ada profil untuk aset ini.") { editing = true }
            }
        } else Action("Tambah profil") { editing = true }
        return
    }
    val id = profile?.getLong("id")
    val title = when {
        profile == null -> "Profil baru"
        editing -> "Ubah profil #$id"
        else -> profile.text("category").ifBlank { "Profil #$id" }
    }
    Block(title) {
        if (!editing && profile != null) {
            if (profile.text("category").isBlank()) Fact("Kategori", "Belum diisi") else Hint("Profil #$id")
            Fact("Wilayah", profile.text("region").ifBlank { "Belum diisi" })
            val rate = if (profile.isNull("rate_idr")) "Belum diisi" else "${rupiah(profile.getLong("rate_idr"))} per ${asset.unit}"
            Fact("Tarif", rate)
            val specification = profile.text("specification")
            if (specification.isBlank()) Fact("Spesifikasi", "Belum diisi")
            else Specification(specification)
            Secondary("Ubah profil") { editing = true }
        } else {
            var category by rememberSaveable { mutableStateOf(profile?.text("category").orEmpty()) }
            var region by rememberSaveable { mutableStateOf(profile?.text("region").orEmpty()) }
            var spec by rememberSaveable { mutableStateOf(profile?.text("specification").orEmpty()) }
            var rate by rememberSaveable {
                mutableStateOf(if (profile == null || profile.isNull("rate_idr")) "" else profile.getLong("rate_idr").toString())
            }
            Hint("Semua kolom boleh dikosongkan.")
            Field("Kategori", category) { category = it }
            Field("Wilayah", region) { region = it }
            Field("Spesifikasi", spec) { spec = it }
            Field("Tarif per ${asset.unit} (Rp)", rate, numeric = true) { rate = it }
            val amount = rate.trim().toLongOrNull()?.takeIf { it in 0L..100_000_000_000L }
            if (amount != null) Hint("${rupiah(amount)} per ${asset.unit}")
            else Hint("Tulis tarif dalam rupiah tanpa titik atau koma.")
            Action("Simpan profil") {
                model.submit("Profil disimpan.") { api ->
                    require(rate.isBlank() || amount != null) { "Tarif harus berupa bilangan bulat antara 0 dan 100.000.000.000." }
                    val body = json(
                        "category" to category.checkedText("Kategori", 120).ifEmpty { null },
                        "region" to region.checkedText("Wilayah", 120).ifEmpty { null },
                        "specification" to spec.checkedText("Spesifikasi", 4000).ifEmpty { null },
                        "rate_idr" to amount,
                    )
                    if (id == null) api.post("profiles", body.put("asset_id", asset.id))
                    else api.patch("profiles/$id", body)
                    editing = false
                }
            }
            Secondary("Batal") { editing = false }
        }
    }
}

@Composable
private fun Specification(value: String) {
    var expanded by remember(value) { mutableStateOf(false) }
    var clipped by remember(value) { mutableStateOf(false) }
    Hint("Spesifikasi")
    Text(
        value,
        maxLines = if (expanded) Int.MAX_VALUE else 3,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (!expanded) clipped = it.hasVisualOverflow },
    )
    if (expanded || clipped) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Ringkas spesifikasi" else "Lihat selengkapnya")
        }
    }
}

private val slotDay = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.forLanguageTag("id-ID"))

@Composable
private fun SlotRow(model: AppModel, asset: ManagedAsset, slot: JSONObject?, empty: Boolean = false) {
    val reserved = slot?.getLong("reserved") ?: 0L
    var editing by rememberSaveable(reserved) { mutableStateOf(false) }
    if (slot == null && !editing) {
        if (empty) {
            AccentPanel("Jadwal pertama") {
                MenuTile(Mark.Calendar, "Tambah slot", "Tentukan waktu dan kapasitas aset.") { editing = true }
            }
        } else Action("Tambah slot") { editing = true }
        return
    }
    val id = slot?.getLong("id")
    val start = remember(slot) { slot?.let { wib(it.text("starts_at")) }.orEmpty() }
    val end = remember(slot) { slot?.let { wib(it.text("ends_at")) }.orEmpty() }
    val rental = asset.unit.equals("hari", ignoreCase = true)
    val title = remember(start) {
        if (start.isEmpty()) "Slot baru" else slotDay.format(LocalDate.parse(start.substringBefore(' ')))
    }
    if (slot != null && (!editing || reserved > 0)) {
        val capacity = slot.getLong("capacity")
        val finish = if (start.substringBefore(' ') == end.substringBefore(' ')) end.substringAfter(' ') else end
        val schedule = "${start.substringAfter(' ')} – $finish WIB"
        val stock = if (rental) "Kapasitas $capacity aset" else "Tersedia ${capacity - reserved} dari $capacity ${asset.unit}"
        if (reserved == 0L) {
            MenuTile(Mark.Calendar, title, "$schedule\n$stock · Ubah slot") { editing = true }
        } else Block(title) {
            Hint(schedule)
            Text(stock)
            StatusTag("Slot terkunci")
            Hint("$reserved ${asset.unit} sudah dipesan. Slot tidak dapat diubah.")
        }
        return
    }
    Block(if (slot == null) title else "Ubah slot · $title") {
        var from by rememberSaveable { mutableStateOf(start) }
        var until by rememberSaveable { mutableStateOf(end) }
        var capacity by rememberSaveable { mutableStateOf(if (rental) "1" else slot?.getLong("capacity")?.toString().orEmpty()) }
        Hint("Pilih tanggal dan jam atau ketik seperti 2027-01-31 14:30 (WIB).")
        TimeField("Mulai", from) { from = it }
        TimeField("Selesai", until) { until = it }
        if (rental) Notice("Kapasitas tetap: 1 aset per slot sewa.")
        else Field("Kapasitas (${asset.unit})", capacity, numeric = true) { capacity = it }
        Action("Simpan slot", enabled = from.isNotBlank() && until.isNotBlank() && capacity.isNotBlank()) {
            model.submit("Slot disimpan.") { api ->
                // Keep seconds and fractional seconds when only the capacity changes.
                val startsAt = if (slot != null && from == start) slot.text("starts_at") else instant(from.trim())
                val endsAt = if (slot != null && until == end) slot.text("ends_at") else instant(until.trim())
                require(OffsetDateTime.parse(startsAt).isBefore(OffsetDateTime.parse(endsAt))) {
                    "Waktu selesai harus setelah waktu mulai."
                }
                val count = capacity.trim().toLongOrNull()
                require(count != null && count in 1L..100_000L) { "Kapasitas harus berupa bilangan bulat antara 1 dan 100.000." }
                val body = json("starts_at" to startsAt, "ends_at" to endsAt, "capacity" to count)
                if (id == null) api.post("slots", body.put("asset_id", asset.id))
                else api.patch("slots/$id", body)
                editing = false
            }
        }
        Secondary("Batal") { editing = false }
    }
}
