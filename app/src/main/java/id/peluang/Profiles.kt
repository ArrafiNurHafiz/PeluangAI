package id.peluang

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.time.OffsetDateTime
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

private fun String.checkedText(label: String, limit: Int): String {
    val value = trim()
    require(value.codePointCount(0, value.length) <= limit) { "$label maksimal $limit karakter." }
    require('\u0000' !in value) { "$label berisi karakter yang tidak valid." }
    return value
}

@Composable
fun Assets(model: AppModel) {
    var directory by remember { mutableStateOf<AssetDirectory?>(null) }
    Load(model) { api -> directory = api.assetDirectory(model.isAdmin) }
    if (model.isAdmin) {
        Block("Aset baru") {
            var name by remember { mutableStateOf("") }
            var unit by remember { mutableStateOf("") }
            Field("Nama aset", name) { name = it }
            Field("Satuan", unit) { unit = it }
            Text("Gunakan “hari” untuk sewa satu hari atau “sesi” untuk jasa. Daftarkan setiap aset sewa secara terpisah.")
            Action("Tambah aset", enabled = name.isNotBlank() && unit.isNotBlank()) {
                model.submit("Aset ditambahkan. Atur akses pengguna di daftar aset.") { api ->
                    api.post("assets", json(
                        "name" to name.checkedText("Nama aset", 120),
                        "unit" to unit.checkedText("Satuan", 40),
                    ))
                    name = ""
                    unit = ""
                }
            }
        }
    }
    val data = directory ?: return
    Heading("Daftar aset")
    if (data.assets.isEmpty()) {
        Text(if (model.isAdmin) "Belum ada aset." else "Anda belum memiliki akses ke aset apa pun.")
    }
    data.assets.forEach { asset ->
        key(asset.id) {
            Block(asset.name) {
                Text("Satuan: ${asset.unit}")
                if (model.isAdmin) AssetAccess(model, asset, data)
            }
        }
    }
}

@Composable
private fun AssetAccess(model: AppModel, asset: ManagedAsset, data: AssetDirectory) {
    val granted = data.grants[asset.id].orEmpty()
    val names = granted.mapNotNull { data.users[it] }
    Text(if (names.isEmpty()) "Belum ada pengguna yang memiliki akses." else "Punya akses: ${names.joinToString()}")
    var managing by remember { mutableStateOf(false) }
    if (!managing) {
        Action("Atur akses") { managing = true }
        return
    }
    var selection by remember { mutableStateOf("") }
    val options = remember(data.users) { data.users.map { (id, username) -> id.toString() to username } }
    Choice("Pengguna", selection, options) { selection = it }
    val userId = selection.toLongOrNull()
    val username = userId?.let { data.users[it] }
    if (userId != null && username != null) {
        val path = "assets/${asset.id}/access/$userId"
        if (userId in granted) {
            var confirming by remember(userId) { mutableStateOf(false) }
            Action("Cabut akses") { confirming = true }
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
                                managing = false
                            }
                        }) { Text("Cabut akses") }
                    },
                    dismissButton = { TextButton(onClick = { confirming = false }) { Text("Batal") } },
                )
            }
        } else {
            Action("Beri akses") {
                model.submit("Akses diberikan kepada $username.") { api ->
                    api.put(path)
                    managing = false
                }
            }
        }
    }
    Action("Tutup") { managing = false }
}

@Composable
fun Profiles(model: AppModel) {
    var assets by remember { mutableStateOf<List<ManagedAsset>?>(null) }
    var profiles by remember { mutableStateOf<List<JSONObject>?>(null) }
    var selectedId by remember { mutableStateOf<Long?>(null) }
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
        }
    }
    val available = assets ?: return
    val asset = available.find { it.id == selectedId }
    if (asset == null) {
        Text(if (model.isAdmin) "Beri akun Anda akses ke aset di menu Aset terlebih dahulu."
            else "Minta akses aset kepada admin untuk mengelola profil dan slot.")
        return
    }
    val options = remember(available) { available.map { it.id.toString() to it.label } }
    Choice("Aset", asset.id.toString(), options) { value ->
        val id = value.toLong()
        if (id != selectedId && !model.busy) {
            selectedId = id
            slots = null
            model.submit(refresh = false) { api -> slots = api.list("slots?asset_id=$id") }
        }
    }
    key(asset.id) {
        Heading("Profil saya")
        val ownProfiles = remember(profiles, asset.id) { profiles?.filter { it.getLong("asset_id") == asset.id } }
        if (ownProfiles != null) {
            ProfileRow(model, asset, null)
            if (ownProfiles.isEmpty()) Text("Belum ada profil untuk aset ini.")
            ownProfiles.forEach { profile ->
                key(profile.getLong("id")) { ProfileRow(model, asset, profile) }
            }
        } else if (!model.busy) Text("Perbarui data untuk memuat profil.")
        Heading("Slot aset")
        Text("Slot berlaku untuk semua pengguna aset ini. Waktu ditampilkan dalam WIB.")
        val currentSlots = slots
        if (currentSlots != null) {
            SlotRow(model, asset, null)
            if (currentSlots.isEmpty()) Text("Belum ada slot untuk aset ini.")
            currentSlots.forEach { slot ->
                key(slot.getLong("id")) { SlotRow(model, asset, slot) }
            }
        } else if (!model.busy) Text("Perbarui data untuk memuat slot.")
    }
}

@Composable
private fun ProfileRow(model: AppModel, asset: ManagedAsset, profile: JSONObject?) {
    var editing by remember { mutableStateOf(false) }
    if (profile == null && !editing) {
        Action("Tambah profil") { editing = true }
        return
    }
    val id = profile?.getLong("id")
    Block(if (id == null) "Profil baru" else "Profil #$id") {
        if (!editing && profile != null) {
            Text("Kategori: ${profile.text("category").ifBlank { "Belum diisi" }}")
            Text("Wilayah: ${profile.text("region").ifBlank { "Belum diisi" }}")
            Text("Spesifikasi: ${profile.text("specification").ifBlank { "Belum diisi" }}")
            val rate = if (profile.isNull("rate_idr")) "Belum diisi" else "${rupiah(profile.getLong("rate_idr"))} per ${asset.unit}"
            Text("Tarif: $rate")
            Action("Ubah profil") { editing = true }
        } else {
            var category by remember { mutableStateOf(profile?.text("category").orEmpty()) }
            var region by remember { mutableStateOf(profile?.text("region").orEmpty()) }
            var spec by remember { mutableStateOf(profile?.text("specification").orEmpty()) }
            var rate by remember {
                mutableStateOf(if (profile == null || profile.isNull("rate_idr")) "" else profile.getLong("rate_idr").toString())
            }
            Text("Semua isian profil boleh dikosongkan.")
            Field("Kategori", category) { category = it }
            Field("Wilayah", region) { region = it }
            Field("Spesifikasi", spec) { spec = it }
            Field("Tarif per ${asset.unit} (Rp)", rate, numeric = true) { rate = it }
            Action("Simpan profil") {
                model.submit("Profil disimpan.") { api ->
                    val amount = if (rate.isBlank()) null else {
                        rate.trim().toLongOrNull()?.takeIf { it in 0L..100_000_000_000L }
                            ?: throw IllegalArgumentException("Tarif harus berupa bilangan bulat antara 0 dan 100.000.000.000.")
                    }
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
            Action("Batal") { editing = false }
        }
    }
}

@Composable
private fun SlotRow(model: AppModel, asset: ManagedAsset, slot: JSONObject?) {
    var editing by remember { mutableStateOf(false) }
    if (slot == null && !editing) {
        Action("Tambah slot") { editing = true }
        return
    }
    val id = slot?.getLong("id")
    val start = remember(slot) { slot?.let { wib(it.text("starts_at")) }.orEmpty() }
    val end = remember(slot) { slot?.let { wib(it.text("ends_at")) }.orEmpty() }
    val reserved = slot?.getLong("reserved") ?: 0L
    val rental = asset.unit.equals("hari", ignoreCase = true)
    Block(if (id == null) "Slot baru" else "$start – $end WIB") {
        if (slot != null && (!editing || reserved > 0)) {
            val capacity = slot.getLong("capacity")
            if (rental) {
                Text("Kapasitas: $capacity aset. Pemesanan baru menunggu pengembalian sewa sebelumnya.")
            } else Text("Tersedia ${capacity - reserved} dari $capacity ${asset.unit}")
            if (reserved > 0) Text("$reserved ${asset.unit} sudah dipesan. Slot tidak dapat diubah.")
            else Action("Ubah slot") { editing = true }
        } else {
            var from by remember { mutableStateOf(start) }
            var until by remember { mutableStateOf(end) }
            var capacity by remember { mutableStateOf(if (rental) "1" else slot?.getLong("capacity")?.toString().orEmpty()) }
            Text("Format waktu: yyyy-MM-dd HH:mm (WIB)")
            Field("Mulai", from) { from = it }
            Field("Selesai", until) { until = it }
            if (rental) Text("Kapasitas tetap: 1 aset per slot sewa.")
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
            Action("Batal") { editing = false }
        }
    }
}
