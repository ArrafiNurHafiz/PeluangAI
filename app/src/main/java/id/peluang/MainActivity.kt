package id.peluang

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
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
                    TopBar(model, inSection)
                    SessionNotice(model)
                    key(page) {
                        val scroll = rememberScrollState()
                        val enter = remember { Animatable(0f) }
                        LaunchedEffect(Unit) { enter.animateTo(1f, tween(340)) }
                        CompositionLocalProvider(LocalPageScroll provides scroll) {
                            Column(Modifier.weight(1f).fillMaxWidth().graphicsLayer {
                                translationX = (1f - enter.value) * size.width * (if (inSection) .28f else -.16f)
                                alpha = .5f + .5f * enter.value
                            }.verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                when (page) {
                                    Page.Login -> Unit
                                    Page.Menu -> Menu(model)
                                    Page.Account -> Account(model)
                                    Page.Assets -> Assets(model)
                                    Page.Profiles -> Profiles(model)
                                    Page.Requests -> Requests(model)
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
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(90.dp)) {
            if (inSection) {
                val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
                IconButton({ back?.onBackPressed() ?: model.open(Page.Menu) }, enabled = !model.busy,
                    modifier = Modifier.semantics { contentDescription = "Kembali" }) { Glyph(Mark.Back) }
            }
        }
        Text(if (inSection) model.page.title else "PeluangAI", Modifier.weight(1f).semantics { heading() },
            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        Box(Modifier.width(90.dp), contentAlignment = Alignment.CenterEnd) {
            if (!inSection) TextButton(model::logout, enabled = !model.busy) { Text("Keluar") }
            else if (model.page != Page.Assistant && (model.page != Page.Account || model.isAdmin)) {
                TextButton(model::refresh, enabled = !model.busy) { Text("Perbarui", style = MaterialTheme.typography.labelMedium) }
            }
        }
    }
}

private val destinations = listOf(
    Triple(Page.Menu, Mark.Home, "Beranda"), Triple(Page.Opportunities, Mark.Shop, "Peluang"),
    Triple(Page.Orders, Mark.Bag, "Pesanan"), Triple(Page.Assistant, Mark.Chat, "Asisten")
)

@Composable
private fun BottomBar(model: AppModel) {
    HorizontalDivider()
    NavigationBar(containerColor = MaterialTheme.colorScheme.background, windowInsets = WindowInsets(0)) {
        for ((page, icon, title) in destinations) {
            NavigationBarItem(selected = model.page == page, onClick = {
                if (model.page != page) model.open(page)
            }, enabled = !model.busy, icon = { Glyph(icon) },
                colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.surface),
                label = { Text(title, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall) })
        }
    }
}

@Composable
private fun Menu(model: AppModel) {
    val name = if (model.isDemo) demoBuyers[model.username] ?: demoSuppliers[model.username] else null
    val supplier = model.isDemo && model.username in demoSuppliers
    ScreenIntro("Halo, ${name ?: model.username}", when {
        model.isDemo -> "Demo 30 menit · Data dipakai bersama"
        model.isAdmin -> "Administrator"
        else -> "Kelola pesanan dan usahamu."
    })
    AccentPanel("Untukmu") {
        MenuTile(Mark.Chat, "Tanya Asisten AI", if (supplier) "Bahas harga dan kapasitas usahamu" else
            "Hitung anggaran dan temukan mitra") { model.open(Page.Assistant) }
    }
    if (supplier) BusinessMenu(model)
    Heading("Kelola pesanan")
    MenuTile(Mark.Request, Page.Requests.title, "Buat atau terbitkan permintaan") { model.open(Page.Requests) }
    MenuTile(Mark.Split, Page.Proposals.title, "Tinjau harga dan setujui pembagian") { model.open(Page.Proposals) }
    MenuTile(Mark.Bag, Page.Orders.title, "Cek pengerjaan dan pengembalian") { model.open(Page.Orders) }
    if (!supplier) BusinessMenu(model)
    if (!model.isDemo) MenuTile(Mark.User, Page.Account.title,
        if (model.isAdmin) "Kelola anggota dan kata sandi" else "Ubah kata sandi") { model.open(Page.Account) }
}

@Composable
private fun BusinessMenu(model: AppModel) {
    Heading("Usaha saya")
    MenuTile(Mark.Shop, Page.Opportunities.title, "Cari permintaan yang sesuai") { model.open(Page.Opportunities) }
    MenuTile(Mark.Calendar, Page.Profiles.title, "Atur jadwal, tarif, dan kapasitas") { model.open(Page.Profiles) }
    MenuTile(Mark.Box, Page.Assets.title, if (model.isAdmin) "Atur aset dan hak akses" else
        "Lihat aset yang bisa digunakan") { model.open(Page.Assets) }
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
