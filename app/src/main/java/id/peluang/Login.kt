package id.peluang

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
private val scenes = listOf(R.drawable.welcome_team, R.drawable.welcome_local, R.drawable.welcome_table)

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
            LaunchedEffect(Unit) { enter.animateTo(1f, tween(360)) }
            Column(Modifier.fillMaxWidth().graphicsLayer {
                translationX = size.width * (1 - enter.value)
            }.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)) {
                val guest = entry == Entry.Profiles
                if (guest) {
                    StepTrack(.08f)
                    ScreenIntro("Pakai profil yang mana?", "Demo 30 menit. Data dipakai bersama, jangan isi data pribadi.")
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
    val dark = Color(0xFF111111)
    val phase by rememberInfiniteTransition(label = "Suasana").animateFloat(
        initialValue = 0f, targetValue = scenes.size.toFloat(),
        animationSpec = infiniteRepeatable(tween(5300 * scenes.size, easing = LinearEasing)), label = "Foto")
    val current by remember { derivedStateOf { phase.toInt() % scenes.size } }
    Box(Modifier.fillMaxSize().background(dark)) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(.79f).clipToBounds()) {
            Crossfade(current, animationSpec = tween(700), label = "Pergantian foto") { i ->
                Image(painterResource(scenes[i]), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        val zoom = 1f + .08f * (phase - i).coerceIn(0f, 1f)
                        scaleX = zoom
                        scaleY = zoom
                    })
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x44000000),
                .32f to Color.Transparent, .54f to Color.Transparent, .72f to Color(0x600C0804), 1f to dark)))
        }
        Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().widthIn(max = 500.dp).fillMaxWidth()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (model.message.isNotEmpty()) {
                SessionNotice(model)
                Spacer(Modifier.height(16.dp))
            }
            Text("Satu pesanan besar.\nKita kerjakan bersama.", fontFamily = editorial,
                fontSize = 37.sp, lineHeight = 40.sp, letterSpacing = (-1).sp,
                textAlign = TextAlign.Center, color = Color.White)
            Spacer(Modifier.height(28.dp))
            Button(profiles, Modifier.fillMaxWidth().heightIn(min = 52.dp).background(buttonInk, CircleShape),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.White)) {
                Text("Mulai")
            }
            Spacer(Modifier.height(9.dp))
            Button(login, Modifier.fillMaxWidth().heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = dark)) {
                Text("Saya sudah punya akun", textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(18.dp))
            Text("PeluangAI · Pesan dan bekerja sama dengan usaha lokal", style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center, color = Color(0xFFCCC7C2))
        }
        IconButton({ info = true }, Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(14.dp)
            .background(Color.White, CircleShape).semantics { contentDescription = "Tentang PeluangAI" }) {
            Glyph(Mark.Info, dark)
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
