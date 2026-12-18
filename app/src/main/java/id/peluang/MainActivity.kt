package id.peluang

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

@Composable
fun Peluang(model: AppModel) {
    val page = model.page
    val inSection = page != Page.Login && page != Page.Menu
    BackHandler(enabled = inSection || model.busy) {
        if (!model.busy) model.open(Page.Menu)
    }
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalBusy provides model.busy) {
                Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (inSection) TextButton({ model.open(Page.Menu) }, enabled = !model.busy) { Text("Menu") }
                        Box(Modifier.weight(1f)) { Heading(page.title) }
                        if (inSection) TextButton(model::refresh, enabled = !model.busy) { Text("Perbarui") }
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

@Composable
private fun Login(model: AppModel) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("connection", Context.MODE_PRIVATE) }
    var server by remember { mutableStateOf(prefs.getString("origin", "").orEmpty()) }
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Text("Gunakan alamat server dari administrator. Contoh: https://192.168.1.20:18443")
    Field("Alamat server HTTPS", server) { server = it }
    Field("Nama pengguna", name) { name = it }
    Field("Kata sandi", password, secret = true) { password = it }
    Action("Masuk", server.isNotBlank() && name.isNotBlank() && password.isNotEmpty()) {
        model.login(server, name, password) { address -> prefs.edit { putString("origin", address) } }
    }
}

@Composable
private fun Menu(model: AppModel) {
    Text("Masuk sebagai ${model.username}" + if (model.isAdmin) " (administrator)" else "")
    Page.entries.forEach { section ->
        if (section != Page.Login && section != Page.Menu) Action(section.title) { model.open(section) }
    }
    Action("Keluar", onClick = model::logout)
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
