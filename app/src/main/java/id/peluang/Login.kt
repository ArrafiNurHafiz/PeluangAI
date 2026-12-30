package id.peluang

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit

internal val demoBuyers = mapOf("panitia" to "Panitia Acara", "demo" to "Pemesan Demo")
internal val demoSuppliers = mapOf(
    "dapur_melati" to "Dapur Melati", "dapur_sari" to "Dapur Sari",
    "dapur_rasa" to "Dapur Rasa", "dapur_nusa" to "Dapur Nusa",
    "dapur_laras" to "Dapur Laras", "dapur_jaya" to "Dapur Jaya",
)

private enum class Entry { Welcome, Profiles, Password }

@Composable
internal fun Login(model: AppModel) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("connection", Context.MODE_PRIVATE) }
    val configured = model.serverOrigin.isNotEmpty()
    var server by rememberSaveable { mutableStateOf(model.serverOrigin.ifEmpty { prefs.getString("origin", "").orEmpty() }) }
    val rememberServer: (String) -> Unit = { address -> prefs.edit { putString("origin", address) } }
    var entry by rememberSaveable { mutableStateOf(Entry.Welcome) }
    fun change(next: Entry) {
        if (!model.busy) {
            model.open(Page.Login)
            entry = next
        }
    }
    BackHandler(enabled = entry != Entry.Welcome) { change(Entry.Welcome) }
    if (entry == Entry.Welcome) {
        Welcome(model, { change(Entry.Profiles) }, { change(Entry.Password) })
        return
    }
    Column(Modifier.safeDrawingPadding().imePadding().wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = 520.dp).fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ change(Entry.Welcome) }, enabled = !model.busy,
                modifier = Modifier.semantics { contentDescription = "Kembali" }) { Glyph(Mark.Back) }
            Text(if (entry == Entry.Profiles) "Demo PeluangAI" else "PeluangAI",
                style = MaterialTheme.typography.titleMedium)
        }
        SessionNotice(model)
        key(entry) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val guest = entry == Entry.Profiles
                if (guest) {
                    ScreenIntro("Pilih peran untuk mencoba", "Demo berlangsung 30 menit. Data dipakai bersama, jadi jangan masukkan data pribadi.")
                } else ScreenIntro("Masuk ke akunmu", "Gunakan akun dari pengelola.")
                if (!configured) {
                    Hint("Gunakan alamat HTTPS dari administrator. Alamat disimpan setelah Anda masuk.")
                    Field("Alamat server HTTPS", server) { server = it }
                }
                if (guest) {
                    CompositionLocalProvider(LocalBusy provides (model.busy || server.isBlank())) {
                        DemoGroup("Pemesan", "Bagi pesanan dan pantau hasilnya.", Mark.User, demoBuyers) {
                            model.enterDemo(server, it, rememberServer)
                        }
                        DemoGroup("Dapur mitra", "Pilih pekerjaan dan atur kapasitas dapur.", Mark.Shop, demoSuppliers) {
                            model.enterDemo(server, it, rememberServer)
                        }
                    }
                    Secondary("Saya sudah punya akun") { change(Entry.Password) }
                } else {
                    var name by remember { mutableStateOf("") }
                    var password by remember { mutableStateOf("") }
                    Field("Nama pengguna", name) { name = it }
                    Field("Kata sandi", password, secret = true) { password = it }
                    Spacer(Modifier.height(14.dp))
                    Action("Masuk", server.isNotBlank() && name.isNotBlank() && password.isNotEmpty()) {
                        model.login(server, name, password, rememberServer)
                    }
                    Secondary("Masuk demo") { change(Entry.Profiles) }
                }
            }
        }
    }
}

@Composable
private fun DemoGroup(title: String, purpose: String, mark: Mark, users: Map<String, String>, choose: (String) -> Unit) {
    Column {
        Heading(title)
        Hint(purpose)
        Spacer(Modifier.height(6.dp))
        for ((username, name) in users) {
            HorizontalDivider()
            MenuTile(mark, name, "") { choose(username) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Welcome(model: AppModel, profiles: () -> Unit, login: () -> Unit) {
    var info by remember { mutableStateOf(false) }
    Column(Modifier.safeDrawingPadding().wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = 540.dp).fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically) {
            Wordmark()
            Spacer(Modifier.weight(1f))
            IconButton({ info = true }, Modifier.semantics { contentDescription = "Tentang PeluangAI" }) {
                Glyph(Mark.Info, MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth().aspectRatio(1.17f), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Image(painterResource(R.drawable.welcome_local), null, contentScale = ContentScale.Crop,
                alignment = BiasAlignment(.15f, -.3f),
                modifier = Modifier.weight(.59f).fillMaxHeight().clip(RoundedCornerShape(20.dp, 4.dp, 4.dp, 20.dp)))
            Column(Modifier.weight(.41f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Image(painterResource(R.drawable.welcome_team), null, contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(0f, -.22f),
                    modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(4.dp, 20.dp, 4.dp, 4.dp)))
                Image(painterResource(R.drawable.welcome_table), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().weight(.8f).clip(RoundedCornerShape(4.dp, 4.dp, 20.dp, 4.dp)))
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("Satu pesanan,", style = MaterialTheme.typography.headlineLarge)
        Text("banyak dapur.", fontFamily = editorial,
            fontSize = 49.sp, lineHeight = 54.sp, letterSpacing = (-.8).sp, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(10.dp))
        Text("Bagi porsi sesuai kemampuan tiap dapur. Pantau biaya dan persiapan hingga makanan diterima.",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (model.message.isNotEmpty()) SessionNotice(model)
        Spacer(Modifier.height(24.dp))
        Button(profiles, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = controlShape, enabled = !model.busy) {
            Text("Mulai")
            Spacer(Modifier.width(10.dp))
            Glyph(Mark.Forward, size = 19.dp)
        }
        Text("Coba demo tanpa akun", Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(login, Modifier.fillMaxWidth().padding(vertical = 8.dp), enabled = !model.busy) {
            Text("Saya sudah punya akun")
        }
    }
    if (info) ModalBottomSheet(onDismissRequest = { info = false }, containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ScreenIntro("Tentang PeluangAI", "Bagi pesanan besar ke beberapa usaha sesuai jadwal, kapasitas, dan anggaran.")
            Text("Pilih Mulai untuk mencoba profil pemesan atau penyedia selama 30 menit tanpa kata sandi. Data demo dipakai bersama. Jangan masukkan data pribadi.")
            Text("Jika sudah punya akun, gunakan nama pengguna dan kata sandi dari administrator.")
            Toggle("Ikuti mode gelap perangkat", LocalFollowSystem.current, LocalSetFollowSystem.current)
            Action("Mengerti") { info = false }
        }
    }
}
