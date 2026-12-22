package id.peluang

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.viewmodel.compose.viewModel
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Peluang(viewModel()) }
    }
}

private val paper = Color(0xFFFBFAF4)
private val ink = Color(0xFF132F27)
private val forest = Color(0xFF096047)
private val mint = Color(0xFFE1F1E7)
private val night = Color(0xFF10231C)
private val bright = Color(0xFF8AE5B7)
private val lightPalette = lightColorScheme(
    primary = forest, onPrimary = Color.White, primaryContainer = mint, onPrimaryContainer = ink,
    background = paper, surface = paper, onSurface = ink, onBackground = ink,
    onSurfaceVariant = Color(0xFF536A60), surfaceContainer = Color.White, surfaceContainerHigh = mint,
    surfaceTint = forest, outlineVariant = mint, error = Color(0xFFAA2C25),
)
private val darkPalette = darkColorScheme(
    primary = bright, onPrimary = night, primaryContainer = forest, onPrimaryContainer = Color.White,
    background = night, surface = night, onSurface = paper, onBackground = paper,
    onSurfaceVariant = Color(0xFFAEC6BB), surfaceContainer = Color(0xFF183229),
    surfaceContainerHigh = Color(0xFF183229), surfaceTint = bright, outlineVariant = forest,
    error = Color(0xFFFFB4AB),
)

@Composable
fun Peluang(model: AppModel) {
    val page = model.page
    val inSection = page != Page.Login && page != Page.Menu
    BackHandler(enabled = inSection || model.busy) {
        if (!model.busy) model.open(Page.Menu)
    }
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkPalette else lightPalette) {
        Surface(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalBusy provides model.busy) {
                Column(Modifier.safeDrawingPadding().imePadding().wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (inSection) {
                            TextButton({ model.open(Page.Menu) }, enabled = !model.busy) { Text("Menu") }
                            Box(Modifier.weight(1f)) { Heading(page.title) }
                            TextButton(model::refresh, enabled = !model.busy) { Text("Perbarui") }
                        } else {
                            Image(painterResource(R.drawable.ic_launcher), null, Modifier.size(36.dp))
                            Spacer(Modifier.width(gap))
                            Text("PeluangAI", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold)
                            if (page == Page.Menu) TextButton(model::logout, enabled = !model.busy) { Text("Keluar") }
                        }
                    }
                    if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (model.message.isNotBlank()) {
                        Text(model.message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            .heightIn(max = 112.dp).verticalScroll(rememberScrollState()))
                    }
                    key(page) {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = gap),
                            verticalArrangement = Arrangement.spacedBy(gap)) {
                            when (page) {
                                Page.Login -> Login(model)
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
            }
        }
    }
}

private val demoBuyers = mapOf("demo" to "Pemesan Demo", "panitia" to "Panitia Acara")
private val demoSuppliers = mapOf(
    "dapur_melati" to "Dapur Melati", "dapur_sari" to "Dapur Sari",
    "dapur_rasa" to "Dapur Rasa", "dapur_nusa" to "Dapur Nusa",
    "dapur_laras" to "Dapur Laras", "dapur_jaya" to "Dapur Jaya",
)

@Composable
private fun DemoGroup(title: String, accounts: Map<String, String>, enabled: Boolean, onPick: (String) -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    for (pair in remember(accounts) { accounts.entries.chunked(2) }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            for ((username, label) in pair) {
                OutlinedButton(
                    onClick = { onPick(username) }, enabled = enabled,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = gap, vertical = gap),
                ) { Text(label) }
            }
        }
    }
}

@Composable
private fun Login(model: AppModel) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("connection", Context.MODE_PRIVATE) }
    val configured = model.serverOrigin.isNotEmpty()
    var server by remember { mutableStateOf(model.serverOrigin.ifEmpty { prefs.getString("origin", "").orEmpty() }) }
    val rememberServer: (String) -> Unit = { address -> prefs.edit { putString("origin", address) } }
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Text("Masuk ke ruang usaha", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    if (!configured) {
        Text("Masukkan alamat HTTPS dari administrator. Alamat akan disimpan setelah Anda masuk.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Field("Alamat server HTTPS", server) { server = it }
    }
    Spacer(Modifier.height(gap))
    Field("Nama pengguna", name) { name = it }
    Field("Kata sandi", password, secret = true) { password = it }
    Spacer(Modifier.height(gap))
    Action("Masuk", server.isNotBlank() && name.isNotBlank() && password.isNotEmpty()) {
        model.login(server, name, password, rememberServer)
    }
    Block("Masuk demo") {
        Text("Ketuk nama untuk masuk 30 menit tanpa sandi. Data bersama, jangan isi data pribadi.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val enabled = server.isNotBlank() && !model.busy
        val pick: (String) -> Unit = { model.enterDemo(server, it, rememberServer) }
        DemoGroup("Pemesan", demoBuyers, enabled, pick)
        DemoGroup("Penyedia UMKM", demoSuppliers, enabled, pick)
    }
}

@Composable
private fun Menu(model: AppModel) {
    val name = if (model.isDemo) demoBuyers[model.username] ?: demoSuppliers[model.username] else null
    Text("Halo, ${name ?: model.username}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    if (model.isAdmin) Text("Administrator", color = MaterialTheme.colorScheme.primary)
    if (model.isDemo) Text("Mode demo · Data latihan bersama", color = MaterialTheme.colorScheme.primary)
    Action(Page.Assistant.title) { model.open(Page.Assistant) }
    MenuGroup(model, "Pesanan", Page.Requests to "Susun draf dan terbitkan permintaan",
        Page.Proposals to "Tinjau harga dan beri persetujuan",
        Page.Orders to "Serahkan hasil atau catat pengembalian")
    MenuGroup(model, "Usaha saya", Page.Opportunities to "Temukan permintaan yang cocok",
        Page.Profiles to "Kelola tarif dan kapasitas",
        Page.Assets to if (model.isAdmin) "Atur aset dan hak akses" else "Lihat aset yang bisa digunakan")
    if (!model.isDemo) {
        MenuItem(model, Page.Account, if (model.isAdmin) "Kelola anggota dan kata sandi" else "Ubah kata sandi")
    }
}

@Composable
private fun MenuGroup(model: AppModel, title: String, vararg items: Pair<Page, String>) {
    Spacer(Modifier.height(gap))
    Heading(title)
    for ((page, caption) in items) MenuItem(model, page, caption)
}

@Composable
private fun MenuItem(model: AppModel, page: Page, caption: String) {
    HorizontalDivider()
    Column(Modifier.fillMaxWidth().clickable(enabled = !model.busy, role = androidx.compose.ui.semantics.Role.Button) {
        model.open(page)
    }.padding(vertical = 4.dp).heightIn(min = 48.dp)) {
        Text(page.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(caption, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Account(model: AppModel) {
    var current by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    Heading(model.username)
    Field("Kata sandi lama", current, secret = true) { current = it }
    Field("Kata sandi baru (minimal 12 karakter)", replacement, secret = true) { replacement = it }
    Action("Ubah sandi dan keluar dari semua perangkat", current.isNotEmpty() && replacement.isNotEmpty()) {
        model.changePassword(current, replacement)
    }
    if (model.isAdmin) {
        var members by remember { mutableStateOf(emptyList<JSONObject>()) }
        var name by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        Load(model) { members = it.list("admin/users") }
        Block("Tambah anggota") {
            Field("Nama pengguna", name) { name = it }
            Text("Gunakan 3–64 huruf Latin, angka, titik, garis bawah atau tanda hubung.")
            Field("Sandi awal (minimal 12 karakter)", password, secret = true) { password = it }
            Action("Buat akun", name.isNotBlank() && password.isNotEmpty()) {
                model.submit("Akun dibuat.") { api ->
                    require(password.length >= 12) { "Sandi awal minimal 12 karakter." }
                    api.post("admin/users", json("username" to name.trim(), "password" to password))
                    name = ""
                    password = ""
                }
            }
        }
        Block("Daftar pengguna") { members.forEach { Text(it.text("username")) } }
    }
}
