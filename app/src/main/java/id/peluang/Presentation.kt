package id.peluang

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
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
    Surface(shape = sheetShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(label, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
internal fun MenuTile(mark: Mark, title: String, caption: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
        .clickable(enabled = !LocalBusy.current, role = Role.Button, onClick = onClick)
        .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Glyph(mark, MaterialTheme.colorScheme.onSurface, 23.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            if (caption.isNotBlank()) Hint(caption)
        }
        Glyph(Mark.Right, MaterialTheme.colorScheme.onSurfaceVariant, 18.dp)
    }
}
