package id.peluang

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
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
        ScreenIntro("Pengelola aset", "Beri akses untuk mengatur layanan dan jadwal tiap aset.")
        Action("Tambah aset") { adding = true }
        if (data == null) return
        if (data.assets.isEmpty()) EmptyMessage("Belum ada aset", "Tambahkan barang atau jasa pertama untuk mulai mengatur akses.")
        for (asset in data.assets) key(asset.id) { AssetAccess(model, asset, data) }
    } else if (data != null) {
        if (data.assets.isEmpty()) {
            EmptyMessage("Belum ada akses aset", "Minta admin memberi akses ke barang atau jasa yang ingin kamu kelola.")
            return
        }
        ScreenIntro("Aset saya", "Pilih aset untuk mengatur profil, tarif, dan jadwal.")
        for (asset in data.assets) {
            MenuTile(Mark.Box, asset.name, "Satuan: ${asset.unit}") { model.open(Page.Profiles, asset.id) }
        }
    }
}

@Composable
private fun NewAsset(model: AppModel, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    ScreenIntro("Aset baru", "Daftarkan tiap barang sewaan secara terpisah.")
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
private fun EditHeader(title: String, detail: String, action: String, editable: Boolean = true, onEdit: () -> Unit) {
    HorizontalDivider()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
        Column(Modifier.weight(1f)) {
            Heading(title)
            Hint(detail)
        }
        if (editable) TextButton(onClick = onEdit, enabled = !LocalBusy.current) { Text(action) }
    }
}

@Composable
private fun AssetAccess(model: AppModel, asset: ManagedAsset, data: AssetDirectory) {
    val granted = data.grants[asset.id].orEmpty()
    var managing by remember { mutableStateOf(false) }
    val names = remember(data, asset.id) { granted.joinToString { data.users[it] ?: "Pengguna #$it" } }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        EditHeader(asset.name, "Satuan: ${asset.unit}", "Atur akses", editable = !managing) { managing = true }
        if (granted.isEmpty()) Hint("Belum ada pengelola") else Text("Pengelola (${granted.size}): $names")
        if (managing) AccessEditor(model, asset, data, granted) { managing = false }
    }
}

@Composable
private fun AccessEditor(model: AppModel, asset: ManagedAsset, data: AssetDirectory, granted: List<Long>, close: () -> Unit) {
    Hint("Pilih akun untuk memberi atau mencabut akses. Akunmu juga perlu akses jika ikut mengelola.")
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
internal fun ModeTabs(modes: List<Pair<Mark, String>>, selected: Int, onSelect: (Int) -> Unit) {
    val focus = LocalFocusManager.current
    TabRow(selectedTabIndex = selected, containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.primary) {
        modes.forEachIndexed { index, (mark, label) ->
            Tab(selected = index == selected, enabled = !LocalBusy.current, modifier = Modifier.heightIn(min = 64.dp),
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = {
                    focus.clearFocus()
                    onSelect(index)
                }) {
                Glyph(mark, size = 20.dp)
                Text(label, Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private val profileModes = listOf(Mark.Box to "Layanan", Mark.Calendar to "Slot aset", Mark.Shop to "Usaha")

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
    var selectedId by rememberSaveable { mutableStateOf(model.targetId) }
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
        EmptyMessage("Belum ada aset yang bisa dikelola",
            if (model.isAdmin) "Beri akunmu akses ke aset untuk mengatur profil dan slot."
            else "Minta akses aset kepada admin untuk mengelola profil dan slot.")
        if (model.isAdmin) MenuTile(Mark.Box, "Buka daftar aset", "Pilih aset, lalu atur akses.") { model.open(Page.Assets) }
        Secondary(directoryLabel, onClick = browse)
        return
    }
    var mode by rememberSaveable { mutableStateOf(0) }
    ModeTabs(profileModes, mode) { mode = it }
    if (mode != 2) {
        val options = remember(available) { available.map { it.id.toString() to it.label } }
        Choice("Aset", asset.id.toString(), options) { value ->
            val id = value.toLong()
            if (id != selectedId && !model.busy) {
                selectedId = id
                slots = null
                model.submit(refresh = false) { api -> slots = api.list("slots?asset_id=$id") }
            }
        }
    }
    // Business identity belongs to the account; service and slot drafts belong to one asset.
    val businessTab = rememberSaveableStateHolder()
    val assetTabs = key(asset.id) { rememberSaveableStateHolder() }
    when (mode) {
        2 -> businessTab.SaveableStateProvider("business") {
            MenuTile(Mark.Shop, directoryLabel, "Lihat portofolio dan ulasan penyedia.") { browse() }
            business?.let { card -> MyBusiness(model, card) { business = it } }
            if (business == null && !model.busy) Notice("Pilih Perbarui untuk memuat identitas usaha.")
        }
        1 -> assetTabs.SaveableStateProvider("slots-${asset.id}") {
            val currentSlots = slots
            if (currentSlots != null) {
                Hint("Semua pengelola aset memakai jadwal yang sama. Waktu dalam WIB.")
                if (asset.unit.equals("hari", ignoreCase = true)) {
                    Notice("Pemesanan baru menunggu pengembalian sewa sebelumnya.")
                }
                SlotRow(model, asset, null, empty = currentSlots.isEmpty())
                currentSlots.forEach { slot ->
                    key(slot.getLong("id")) { SlotRow(model, asset, slot) }
                }
            } else if (!model.busy) Notice("Perbarui data untuk memuat slot.")
        }
        else -> assetTabs.SaveableStateProvider("profiles-${asset.id}") {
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

@Composable
private fun ProfileRow(model: AppModel, asset: ManagedAsset, profile: JSONObject?, empty: Boolean = false) {
    var editing by rememberSaveable { mutableStateOf(false) }
    if (profile == null && !editing) {
        if (empty) EmptyMessage("Belum ada profil layanan", "Isi wilayah, spesifikasi, dan tarif untuk aset ini.")
        Action("Tambah profil") { editing = true }
        return
    }
    val id = profile?.getLong("id")
    if (!editing && profile != null) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
            EditHeader(profile.text("category").ifBlank { "Kategori belum diisi" }, "Profil #$id", "Ubah profil") {
                editing = true
            }
            Fact("Wilayah", profile.text("region").ifBlank { "Belum diisi" })
            val rate = if (profile.isNull("rate_idr")) "Belum diisi" else "${rupiah(profile.getLong("rate_idr"))} per ${asset.unit}"
            Fact("Tarif", rate)
            val specification = profile.text("specification")
            if (specification.isBlank()) Fact("Spesifikasi", "Belum diisi")
            else {
                Hint("Spesifikasi")
                Text(specification)
            }
        }
        return
    }
    Block(if (profile == null) "Profil baru" else "Ubah profil #$id") {
        var category by rememberSaveable { mutableStateOf(profile?.text("category").orEmpty()) }
        var region by rememberSaveable { mutableStateOf(profile?.text("region").orEmpty()) }
        var spec by rememberSaveable { mutableStateOf(profile?.text("specification").orEmpty()) }
        var rate by rememberSaveable {
            mutableStateOf(if (profile == null || profile.isNull("rate_idr")) "" else profile.getLong("rate_idr").toString())
        }
        Hint("Semua kolom boleh dikosongkan.")
        Field("Kategori", category) { category = it }
        Field("Wilayah", region) { region = it }
        Field("Tarif per ${asset.unit} (Rp)", rate, numeric = true) { rate = it }
        val amount = rate.trim().toLongOrNull()?.takeIf { it in 0L..100_000_000_000L }
        val rateError = "Tarif harus berupa bilangan bulat antara 0 dan 100.000.000.000."
        when {
            amount != null -> Hint("${rupiah(amount)} per ${asset.unit}")
            rate.isBlank() -> Hint("Tulis tarif dalam rupiah tanpa titik atau koma.")
            else -> Text(rateError, color = MaterialTheme.colorScheme.error)
        }
        Field("Spesifikasi", spec) { spec = it }
        Action("Simpan profil") {
            model.submit("Profil disimpan.") { api ->
                require(rate.isBlank() || amount != null) { rateError }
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

private val slotDay = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.forLanguageTag("id-ID"))

@Composable
private fun SlotRow(model: AppModel, asset: ManagedAsset, slot: JSONObject?, empty: Boolean = false) {
    val reserved = slot?.getLong("reserved") ?: 0L
    var editing by rememberSaveable(reserved) { mutableStateOf(false) }
    if (slot == null && !editing) {
        if (empty) EmptyMessage("Jadwal masih kosong", "Tentukan waktu dan kapasitas untuk slot pertama.")
        Action("Tambah slot") { editing = true }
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
        val unit = if (rental) "aset" else asset.unit
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
            EditHeader(title, schedule, "Ubah slot", editable = reserved == 0L) { editing = true }
            Fact("Tersedia", "${capacity - reserved} dari $capacity $unit")
            if (reserved > 0) {
                StatusTag("Slot terkunci")
                Hint("$reserved $unit sudah dipesan. Slot tidak dapat diubah.")
            }
        }
        return
    }
    Block(if (slot == null) title else "Ubah slot · $title") {
        var from by rememberSaveable { mutableStateOf(start) }
        var until by rememberSaveable { mutableStateOf(end) }
        var capacity by rememberSaveable { mutableStateOf(if (rental) "1" else slot?.getLong("capacity")?.toString().orEmpty()) }
        Hint("Pilih waktu di kalender atau ketik seperti 2027-01-31 14:30 (WIB). Jadwal tidak boleh bertumpuk.")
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
