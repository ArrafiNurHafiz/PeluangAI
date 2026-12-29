package id.peluang

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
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
import androidx.compose.ui.graphics.graphicsLayer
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
            Text(if (entry == Entry.Profiles) "Pilih profil" else "PeluangAI", Modifier.weight(1f),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(48.dp))
        }
        SessionNotice(model)
        key(entry) {
            val enter = remember { Animatable(0f) }
            LaunchedEffect(Unit) { enter.animateTo(1f, tween(190)) }
            Column(Modifier.fillMaxWidth().graphicsLayer {
                translationY = 8.dp.toPx() * (1 - enter.value)
            }.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)) {
                val guest = entry == Entry.Profiles
                if (guest) {
                    ScreenIntro("Coba sebagai siapa?", "Demo 30 menit dengan data bersama. Jangan masukkan data pribadi.")
                } else ScreenIntro("Masuk ke akunmu")
                if (!configured) {
                    Hint("Gunakan alamat HTTPS dari administrator. Alamat disimpan setelah Anda masuk.")
                    Field("Alamat server HTTPS", server) { server = it }
                }
                if (guest) {
                    Secondary("Saya sudah punya akun") { change(Entry.Password) }
                    CompositionLocalProvider(LocalBusy provides (model.busy || server.isBlank())) {
                        Heading("Pemesan")
                        for ((username, name) in demoBuyers) MenuTile(Mark.User, name, "Buat dan pantau pesanan") {
                            model.enterDemo(server, username, rememberServer)
                        }
                        Heading("Penyedia UMKM")
                        for ((username, name) in demoSuppliers) MenuTile(Mark.Shop, name, "Lihat peluang dan atur kapasitas") {
                            model.enterDemo(server, username, rememberServer)
                        }
                    }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Welcome(model: AppModel, profiles: () -> Unit, login: () -> Unit) {
    var info by remember { mutableStateOf(false) }
    Column(Modifier.safeDrawingPadding().wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = 540.dp).fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painterResource(R.drawable.ic_launcher), null, Modifier.size(34.dp))
            Text("PeluangAI", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            IconButton({ info = true }, Modifier.semantics { contentDescription = "Tentang PeluangAI" }) {
                Glyph(Mark.Info, MaterialTheme.colorScheme.primary)
            }
        }
        Image(painterResource(R.drawable.welcome_local), null, contentScale = ContentScale.Crop,
            alignment = androidx.compose.ui.BiasAlignment(0f, -.45f),
            modifier = Modifier.fillMaxWidth().aspectRatio(1.25f).clip(sheetShape))
        if (model.message.isNotEmpty()) SessionNotice(model)
        Text("Satu pesanan besar.\nDikerjakan bersama.", fontFamily = editorial,
            fontSize = 40.sp, lineHeight = 43.sp, letterSpacing = (-.8).sp, color = MaterialTheme.colorScheme.primary)
        Text("Bagi pesanan ke dapur lokal, pantau persiapannya, dan cari pengganti jika ada kendala.",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Action("Mulai", onClick = profiles)
        Secondary("Saya sudah punya akun", onClick = login)
        Hint("Pilih Mulai untuk mencoba demo tanpa akun.")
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
