package id.peluang

import androidx.compose.foundation.Canvas
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ink = Color(0xFF152F29)
private val paper = Color(0xFFF6F7F2)
private val pine = Color(0xFF075847)
private val mint = Color(0xFFDAF2E7)
private val lightPalette = lightColorScheme(
    primary = pine, onPrimary = Color.White, primaryContainer = mint, onPrimaryContainer = Color(0xFF084E3F),
    secondary = pine, onSecondary = Color.White, secondaryContainer = mint, onSecondaryContainer = ink,
    tertiaryContainer = Color(0xFFFFEDC5), onTertiaryContainer = Color(0xFF67410B),
    background = paper, onBackground = ink, surface = Color.White, onSurface = ink,
    surfaceContainer = Color.White, surfaceContainerHigh = paper, surfaceVariant = paper,
    onSurfaceVariant = Color(0xFF50645D), outline = Color(0xFF74877E), outlineVariant = Color(0xFFDCE5DF),
    surfaceTint = Color.Transparent, error = Color(0xFFA02525)
)
private val darkPalette = darkColorScheme(
    primary = Color(0xFF97E1C4), onPrimary = Color(0xFF053D31), primaryContainer = Color(0xFF174E41), onPrimaryContainer = mint,
    secondary = mint, secondaryContainer = Color(0xFF20483D), onSecondaryContainer = mint,
    tertiaryContainer = Color(0xFF51391B), onTertiaryContainer = Color(0xFFFFE1A6),
    background = Color(0xFF0E1C18), onBackground = paper, surface = Color(0xFF192C26), onSurface = paper,
    surfaceContainer = Color(0xFF192C26), surfaceContainerHigh = Color(0xFF253B33), surfaceVariant = Color(0xFF253B33),
    onSurfaceVariant = Color(0xFFB8CDC2), outline = Color(0xFF8EA59A), outlineVariant = Color(0xFF345046),
    surfaceTint = Color.Transparent
)

internal val editorial = FontFamily(Font(R.font.instrument_serif))
private val fixel = FontFamily(Font(R.font.fixel_regular), Font(R.font.fixel_semibold, FontWeight.SemiBold))
private fun style(size: Int, height: Int, tracking: Double, bold: Boolean = false) =
    TextStyle(fontFamily = fixel, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        fontSize = size.sp, lineHeight = height.sp, letterSpacing = tracking.sp)
private val type = Typography(
    headlineLarge = style(30, 37, -0.9, true), headlineMedium = style(26, 32, -0.85, true),
    headlineSmall = style(23, 29, -0.65, true), titleLarge = style(21, 27, -0.55, true),
    titleMedium = style(17, 23, -0.35, true), titleSmall = style(15, 20, -0.25, true),
    bodyLarge = style(16, 22, -0.3), bodyMedium = style(15, 21, -0.24), bodySmall = style(13, 18, -0.15),
    labelLarge = style(16, 22, -0.3, true), labelMedium = style(14, 19, -0.2, true),
    labelSmall = style(12, 16, -0.1, true)
)
internal val controlShape = RoundedCornerShape(13.dp)
internal val sheetShape = RoundedCornerShape(20.dp)

internal val LocalFollowSystem = compositionLocalOf { false }
internal val LocalSetFollowSystem = compositionLocalOf<(Boolean) -> Unit> { error("Missing theme") }

@Composable
internal fun PeluangTheme(content: @Composable () -> Unit) {
    val app = LocalContext.current.applicationContext
    val prefs = remember(app) { app.getSharedPreferences("appearance", Context.MODE_PRIVATE) }
    val follow = remember(prefs) { mutableStateOf(prefs.getBoolean("followSystem", false)) }
    val palette = if (follow.value && isSystemInDarkTheme()) darkPalette else lightPalette
    CompositionLocalProvider(LocalFollowSystem provides follow.value, LocalSetFollowSystem provides { enabled ->
        follow.value = enabled
        prefs.edit { putBoolean("followSystem", enabled) }
    }) {
        MaterialTheme(colorScheme = palette, typography = type, content = content)
    }
}

internal enum class Mark(val path: String) {
    Home("M3 10L12 3L21 10V20Q21 21 20 21H15V14H9V21H4Q3 21 3 20Z"),
    Shop("M3 10L5 4H19L21 10M3 10a3 3 0 0 0 6 0a3 3 0 0 0 6 0a3 3 0 0 0 6 0M5 13V21H19V13M10 21V16H14V21"),
    Chat("M12 3H8Q3 3 3 8V14Q3 18 7 18V22L13 18H16Q21 18 21 13V11M17 2Q17 6 13 6Q17 6 17 10Q17 6 21 6Q17 6 17 2ZM8 10H10M8 14H15"),
    Bag("M5 7H19L21 21H3ZM9 10V6a3 3 0 0 1 6 0V10"),
    Request("M9 5H5V21H19V5H15M9 3H15V7H9ZM9 12H15M9 16H13"),
    Split("M12 3V8Q12 11 9 11H8Q5 11 5 14V21M12 7Q12 11 15 11H16Q19 11 19 14V21M2 18L5 21L8 18M16 18L19 21L22 18"),
    Calendar("M4 5H20V21H4ZM8 3V7M16 3V7M4 10H20M8 14H9M13 14H14M8 17H9"),
    Box("M3 7L12 2L21 7V17L12 22L3 17ZM3 7L12 12L21 7M12 12V22M8 5L16 9"),
    User("M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M4 21a8 6 0 0 1 16 0"),
    Back("M20 12H4M11 5L4 12L11 19"),
    Right("M9 6L15 12L9 18"), Down("M6 9L12 15L18 9"),
    Forward("M4 12H20M13 5L20 12L13 19"),
    Eye("M2 12Q12 -3 22 12Q12 27 2 12ZM9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0"),
    Hide("M3 3L21 21M9 5Q16 3 22 12L19 16M5 8L2 12Q8 21 16 18M10 10a3 3 0 0 0 4 4"),
    Info("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0M12 11V16M12 7.5V8")
}

@Composable
internal fun Glyph(mark: Mark, tint: Color = LocalContentColor.current, size: Dp = 22.dp) {
    val path = remember(mark) { PathParser().parsePathString(mark.path).toPath() }
    Canvas(Modifier.size(size)) {
        scale(this.size.minDimension / 24f, pivot = Offset.Zero) {
            drawPath(path, tint, style = Stroke(1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
