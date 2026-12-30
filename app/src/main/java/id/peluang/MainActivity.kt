package id.peluang

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Peluang(viewModel()) }
    }
}

@Composable
fun Peluang(model: AppModel) {
    val page = model.page
    val inSection = page != Page.Login && page != Page.Menu
    BackHandler(enabled = inSection || model.busy) {
        if (!model.busy) model.open(Page.Menu)
    }
    PeluangTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            CompositionLocalProvider(LocalBusy provides model.busy) {
                if (page == Page.Login) {
                    Login(model)
                } else Column(Modifier.safeDrawingPadding().imePadding().wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = 600.dp).fillMaxWidth()) {
                    var supplier by rememberSaveable(model.username, model.isDemo) {
                        mutableStateOf(model.isDemo && model.username in demoSuppliers)
                    }
                    TopBar(model, inSection)
                    SessionNotice(model)
                    key(page) {
                        val scroll = rememberScrollState()
                        CompositionLocalProvider(LocalPageScroll provides scroll) {
                            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)
                                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                when (page) {
                                    Page.Login -> Unit
                                    Page.Menu -> Menu(model, supplier) { supplier = it }
                                    Page.Account -> Account(model)
                                    Page.Assets -> Assets(model)
                                    Page.Profiles -> Profiles(model)
                                    Page.Requests, Page.CreateRequest -> Requests(model, startCreating = page == Page.CreateRequest)
                                    Page.Opportunities -> Opportunities(model)
                                    Page.Proposals -> Proposals(model)
                                    Page.Orders -> Orders(model)
                                    Page.Assistant -> Assistant(model)
                                }
                            }
                        }
                    }
                    if (WindowInsets.ime.getBottom(LocalDensity.current) == 0) BottomBar(model)
                }
            }
        }
    }
}

@Composable
internal fun SessionNotice(model: AppModel) {
    if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (model.message.isNotBlank()) {
        Box(Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }
            .heightIn(max = 112.dp).verticalScroll(rememberScrollState())) { Notice(model.message) }
    }
}

@Composable
private fun TopBar(model: AppModel, inSection: Boolean) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = if (inSection) 4.dp else 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (inSection) {
            val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            IconButton({ back?.onBackPressed() ?: model.open(Page.Menu) }, enabled = !model.busy,
                modifier = Modifier.semantics { contentDescription = "Kembali" }) { Glyph(Mark.Back) }
            Text(model.page.title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            if (model.page != Page.Assistant && (model.page != Page.Account || model.isAdmin)) {
                TextButton(model::refresh, enabled = !model.busy) { Text("Perbarui", style = MaterialTheme.typography.labelMedium) }
            }
        } else {
            Wordmark()
            Spacer(Modifier.weight(1f))
            IconButton(model::refresh, Modifier.semantics { contentDescription = "Perbarui beranda" },
                enabled = !model.busy) { Glyph(Mark.Refresh) }
            TextButton(model::logout, enabled = !model.busy) { Text("Keluar", style = MaterialTheme.typography.labelMedium) }
        }
    }
    if (inSection) HorizontalDivider()
}

@Composable
internal fun Wordmark() {
    Image(painterResource(R.drawable.ic_launcher), null, Modifier.size(32.dp))
    Spacer(Modifier.width(9.dp))
    if (LocalDensity.current.fontScale < 1.5f) Text("PeluangAI", style = MaterialTheme.typography.titleLarge)
}

private val destinations = listOf(
    Triple(Page.Menu, Mark.Home, "Beranda"), Triple(Page.Opportunities, Mark.Shop, "Peluang"),
    Triple(Page.Orders, Mark.Bag, "Pesanan"), Triple(Page.Assistant, Mark.Chat, "Asisten")
)

@Composable
private fun BottomBar(model: AppModel) {
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
        for ((page, icon, title) in destinations) {
            val active = model.page == page
            val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            Column(Modifier.weight(1f).selectable(active, enabled = !model.busy, role = Role.Tab) {
                if (!active) model.open(page)
            }.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Glyph(icon, tint, 23.dp)
                Text(title, color = tint, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun Menu(model: AppModel, supplier: Boolean, switch: (Boolean) -> Unit) {
    val name = if (model.isDemo) demoBuyers[model.username] ?: demoSuppliers[model.username] else null
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Halo, ${name ?: model.username}", Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium)
            Hint(when {
                model.isDemo -> "Demo 30 menit · Data bersama"
                model.isAdmin -> "Administrator"
                supplier -> "Jadwal dan pekerjaan usaha"
                else -> "Pesanan dan kebutuhan acara"
            })
        }
        if (LocalDensity.current.fontScale <= 1.3f) {
            Image(painterResource(R.drawable.rantang), null, Modifier.width(98.dp).aspectRatio(1.1f))
        }
    }
    Overview(model) {
        Row(Modifier.fillMaxWidth().selectableGroup().background(MaterialTheme.colorScheme.surfaceContainerHigh, sheetShape)
            .padding(4.dp)) {
            for (business in listOf(false, true)) {
                val selected = supplier == business
                Surface(modifier = Modifier.weight(1f).selectable(selected, enabled = !model.busy, role = Role.Tab) {
                    switch(business)
                }, shape = controlShape, color = if (selected) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Box(Modifier.heightIn(min = 48.dp).padding(6.dp), contentAlignment = Alignment.Center) {
                        Text(if (business) "Usaha saya" else "Pemesan", textAlign = TextAlign.Center,
                            color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        Button({ model.open(if (supplier) Page.Opportunities else Page.CreateRequest) },
            Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = controlShape, enabled = !model.busy) {
            Glyph(if (supplier) Mark.Shop else Mark.Add)
            Spacer(Modifier.width(10.dp))
            Text(if (supplier) "Cari peluang" else "Buat permintaan")
        }
        Column {
            if (supplier) {
                MenuTile(Mark.Bag, Page.Orders.title, "Lihat tugas dapur dan tenggat") { model.open(Page.Orders) }
                MenuTile(Mark.Calendar, Page.Profiles.title, "Atur kapasitas, jadwal, dan tarif") { model.open(Page.Profiles) }
                MenuTile(Mark.Box, Page.Assets.title, if (model.isAdmin) "Atur aset dan hak akses" else "Lihat aset yang bisa digunakan") {
                    model.open(Page.Assets)
                }
            } else {
                MenuTile(Mark.Request, Page.Requests.title, "Lihat draf dan permintaan yang terbit") { model.open(Page.Requests) }
                MenuTile(Mark.Bag, Page.Orders.title, "Pantau produksi dan serah terima") { model.open(Page.Orders) }
            }
            MenuTile(Mark.Split, Page.Proposals.title, "Tinjau porsi, harga, dan persetujuan") { model.open(Page.Proposals) }
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            MenuTile(Mark.Chat, "Tanya Asisten AI", if (supplier) "Bahas tarif dan kapasitas" else "Cek anggaran dan cari dapur") {
                model.open(Page.Assistant)
            }
        }
    }
    if (!model.isDemo) MenuTile(Mark.User, Page.Account.title,
        if (model.isAdmin) "Kelola anggota dan kata sandi" else "Ubah kata sandi") { model.open(Page.Account) }
}

@Composable
private fun Account(model: AppModel) {
    ScreenIntro("Pengaturan akun", if (model.isAdmin) "Kelola akses dan anggota." else "Jaga keamanan akunmu.")
    var current by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    Block("Keamanan akun") {
        Fact("Pengguna", model.username)
        Field("Kata sandi lama", current, secret = true) { current = it }
        Field("Kata sandi baru", replacement, secret = true) { replacement = it }
        Hint("Gunakan minimal 12 karakter. Setelah sandi diganti, Anda akan keluar dari semua perangkat.")
        Action("Ubah sandi dan keluar", current.isNotEmpty() && replacement.isNotEmpty()) {
            model.changePassword(current, replacement)
        }
    }
    if (model.isAdmin) {
        var members by remember { mutableStateOf(emptyList<JSONObject>()) }
        var name by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        Load(model) { members = it.list("admin/users") }
        Block("Tambah anggota") {
            Field("Nama pengguna", name) { name = it }
            Hint("Gunakan 3–64 huruf Latin, angka, titik, garis bawah atau tanda hubung.")
            Field("Sandi awal", password, secret = true) { password = it }
            Hint("Minimal 12 karakter.")
            Action("Buat akun", name.isNotBlank() && password.isNotEmpty()) {
                model.submit("Akun dibuat.") { api ->
                    require(password.length >= 12) { "Sandi awal minimal 12 karakter." }
                    api.post("admin/users", json("username" to name.trim(), "password" to password))
                    name = ""
                    password = ""
                }
            }
        }
        Block("Daftar pengguna") {
            members.forEach { member ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Glyph(Mark.User, MaterialTheme.colorScheme.primary)
                    Text(member.text("username"))
                }
            }
        }
    }
}
