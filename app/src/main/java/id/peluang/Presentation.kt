package id.peluang

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal val LocalPageScroll = staticCompositionLocalOf<ScrollState> { error("No page scroll") }

@Composable
internal fun ScreenIntro(title: String, subtitle: String = "") {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        if (subtitle.isNotBlank()) Hint(subtitle)
    }
}

@Composable
internal fun StepTrack(fraction: Float) {
    val progress by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(180), label = "Progres")
    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(6.dp),
        trackColor = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun AccentPanel(label: String, content: @Composable () -> Unit) {
    Surface(shape = sheetShape, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer)
                .padding(horizontal = 16.dp, vertical = 12.dp).semantics { heading() },
                color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.titleSmall)
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
        }
    }
}

@Composable
internal fun AssistantBanner(model: AppModel, supplier: Boolean) {
    Surface(onClick = { model.open(Page.Assistant) }, enabled = !model.busy, shape = sheetShape,
        color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tanya Asisten AI", style = MaterialTheme.typography.titleLarge)
                Text(if (supplier) "Bahas harga dan kapasitas dapur." else "Cek anggaran dan cari mitra untuk pesananmu.",
                    style = MaterialTheme.typography.bodyMedium)
                Glyph(Mark.Forward)
            }
            if (LocalDensity.current.fontScale < 1.5f) {
                Image(painterResource(R.drawable.kios), null, Modifier.width(105.dp).aspectRatio(7f / 6))
            }
        }
    }
}

@Composable
internal fun MenuTile(mark: Mark, title: String, caption: String, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = !LocalBusy.current, modifier = Modifier.fillMaxWidth(), shape = controlShape) {
        Row(Modifier.heightIn(min = 68.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, controlShape),
                contentAlignment = Alignment.Center) { Glyph(mark, MaterialTheme.colorScheme.onPrimaryContainer) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (caption.isNotBlank()) Hint(caption)
            }
            Glyph(Mark.Forward, MaterialTheme.colorScheme.onSurfaceVariant, 18.dp)
        }
    }
}
