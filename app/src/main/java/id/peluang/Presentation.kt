package id.peluang

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

internal val LocalPageScroll = staticCompositionLocalOf<ScrollState> { error("No page scroll") }
internal val buttonInk = Brush.horizontalGradient(0f to Color(0xFF605D59), .37f to Color(0xFF111111), 1f to Color(0xFF111111))
private val sunset = Brush.horizontalGradient(listOf(Color(0xFFF98216), Color(0xFFFF88CA)))

@Composable
internal fun ScreenIntro(title: String, subtitle: String = "") {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap)) {
        Text(title, Modifier.semantics { heading() }, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.headlineMedium)
        if (subtitle.isNotBlank()) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun StepTrack(fraction: Float) {
    val progress by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(400), label = "Progres")
    Box(Modifier.fillMaxWidth().height(4.dp).background(MaterialTheme.colorScheme.outlineVariant, CircleShape)) {
        Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(sunset, CircleShape))
    }
}

@Composable
internal fun AccentPanel(label: String, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Column(Modifier.fillMaxWidth().padding(top = 14.dp).border(1.5.dp, Color(0xFFF58016), sheetShape)
            .padding(start = 8.dp, end = 8.dp, top = 26.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
        Text(label, Modifier.align(Alignment.TopCenter).padding(horizontal = 18.dp)
            .background(sunset, RoundedCornerShape(11.dp)).padding(horizontal = 11.dp, vertical = 5.dp),
            color = Color.Black, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun MenuTile(mark: Mark, title: String, caption: String, onClick: () -> Unit) {
    val (tint, back) = when (mark) {
        Mark.Calendar, Mark.Shop, Mark.Bag -> Color(0xFF007C54) to Color(0xFFD9FAE8)
        Mark.Chat, Mark.Split -> Color(0xFFBB2571) to Color(0xFFFFE3F1)
        Mark.Box, Mark.User -> Color(0xFF4659AD) to Color(0xFFE7EBFF)
        else -> Color(0xFFC45800) to Color(0xFFFFEDE1)
    }
    Surface(onClick = onClick, enabled = !LocalBusy.current, modifier = Modifier.fillMaxWidth(),
        shape = sheetShape, shadowElevation = 1.dp) {
        Row(Modifier.heightIn(min = 86.dp).padding(15.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(48.dp).background(back, controlShape), contentAlignment = Alignment.Center) {
                Glyph(mark, tint, 25.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (caption.isNotBlank()) Hint(caption)
            }
            Box(Modifier.size(31.dp).background(buttonInk, CircleShape), contentAlignment = Alignment.Center) {
                Glyph(Mark.Forward, Color.White, 17.dp)
            }
        }
    }
}

@Composable
internal fun QuantityFace(fraction: Float) {
    val position by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(210), label = "Jumlah pesanan")
    val smile = remember { Path() }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(100.dp).clip(CircleShape)) {
            val start = if (position < .5f) lerp(Color(0xFFFFE4AB), Color(0xFFCFC7FF), position * 2)
                else lerp(Color(0xFFCFC7FF), Color(0xFFFFD7DF), position * 2 - 1)
            val end = if (position < .5f) lerp(Color(0xFFFFCF4E), Color(0xFFFF90D9), position * 2)
                else lerp(Color(0xFFFF90D9), Color(0xFFFF7817), position * 2 - 1)
            drawRect(Brush.linearGradient(listOf(start, end)))
            val s = size.width
            fun eye(x: Float) {
                drawCircle(Color.White, s * .113f, Offset(x * s, s * .42f))
                drawCircle(Color.Black, s * .056f, Offset((x + (position - .5f) * .072f) * s, s * .42f))
            }
            eye(.397f); eye(.603f)
            smile.reset()
            smile.moveTo(.34f * s, .61f * s)
            smile.quadraticTo(.5f * s, .58f * s, .66f * s, .61f * s)
            smile.quadraticTo(.5f * s, (.78f + .13f * position) * s, .34f * s, .61f * s)
            drawPath(smile, Color.Black)
        }
    }
}
