package com.arkive.files.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class AccentOption(val name: String, val color: Color)

data class BackgroundOption(
    val name: String,
    val gradient: List<Color>,
    val card: Color,
    val rail: Color,
    val panel: Color,
)

val Accents = listOf(
    AccentOption("Azul", Color(0xFF7DB8FF)),
    AccentOption("Índigo Neo", Color(0xFF6366F1)),
    AccentOption("Esmeralda OLED", Color(0xFF00E676)),
    AccentOption("Ámbar Retro", Color(0xFFFFAB00)),
    AccentOption("Coral", Color(0xFFFF7A59)),
    AccentOption("Violeta", Color(0xFFB794F6)),
    AccentOption("Cian", Color(0xFF22D3EE)),
    AccentOption("Rosa", Color(0xFFF472B6)),
)

val Backgrounds = listOf(
    BackgroundOption("Noche", listOf(Color(0xFF0D1628), Color(0xFF0A1120), Color(0xFF05080F)), Color(0xFF111A2C), Color(0xFF0B1222), Color(0xFF16203A)),
    BackgroundOption("Grafito", listOf(Color(0xFF1A1C20), Color(0xFF131417), Color(0xFF0B0C0E)), Color(0xFF1D1F24), Color(0xFF141518), Color(0xFF24272D)),
    BackgroundOption("Negro OLED", listOf(Color(0xFF000000), Color(0xFF000000), Color(0xFF000000)), Color(0xFF0D0D0F), Color(0xFF000000), Color(0xFF151518)),
)

@Immutable
data class ArkColors(
    val accent: Color,
    val gradient: List<Color>,
    val card: Color,
    val rail: Color,
    val panel: Color,
    val subtle: Color,
    val border: Color = Color(0x24FFFFFF),
    val text: Color = Color(0xFFF1F5FB),
    val muted: Color = Color(0xFFAEB9CB),
    val faint: Color = Color(0xFF7F8DA6),
    val danger: Color = Color(0xFFFF9C8A),
    /** Texto o ícono que va SOBRE el color de acento (blanco o casi negro según cuál se lea mejor). */
    val onAccent: Color = Color(0xFF0A0F1A),
    /** El acento ajustado para usarlo como color de texto o ícono sobre fondos oscuros. */
    val accentText: Color = accent,
)

private fun lum(c: Color): Double {
    fun ch(v: Float): Double { val x = v.toDouble(); return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
    return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
}

/** Relación de contraste WCAG entre dos colores (1 a 21). */
fun contrast(a: Color, b: Color): Double {
    val l1 = lum(a); val l2 = lum(b)
    return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
}

private val Ink = Color(0xFF0A0F1A)

fun readableOn(bg: Color): Color = if (contrast(Color.White, bg) >= contrast(Ink, bg)) Color.White else Ink

/** Aclara el acento hasta que se lea bien (contraste 4.5) sobre el fondo dado. */
private fun readableAccent(accent: Color, bg: Color): Color {
    var t = 0f
    var c = accent
    while (contrast(c, bg) < 4.5 && t < 0.9f) { t += 0.05f; c = lerp(accent, Color.White, t) }
    return c
}

fun arkColors(accentIndex: Int, backgroundIndex: Int): ArkColors {
    val a = Accents.getOrElse(accentIndex) { Accents[0] }.color
    val b = Backgrounds.getOrElse(backgroundIndex) { Backgrounds[0] }
    return ArkColors(
        accent = a,
        gradient = b.gradient,
        card = lerp(b.card, a, 0.06f),
        rail = lerp(b.rail, a, 0.05f),
        panel = lerp(b.panel, a, 0.09f),
        subtle = Color(0x1AFFFFFF),
        faint = Color(0xFF8E9AB0),
        onAccent = readableOn(a),
        accentText = readableAccent(a, lerp(b.panel, a, 0.18f)),
    )
}

val LocalArk = staticCompositionLocalOf { arkColors(0, 0) }

val Heading = FontFamily.SansSerif

private val ArkTypography = Typography(
    headlineLarge = TextStyle(fontFamily = Heading, fontWeight = FontWeight.Bold, fontSize = 32.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = Heading, fontWeight = FontWeight.SemiBold, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = Heading, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 15.sp),
    bodySmall = TextStyle(fontSize = 13.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.8.sp),
)

@Composable
fun ArkiveTheme(accentIndex: Int, backgroundIndex: Int, content: @Composable () -> Unit) {
    val c = arkColors(accentIndex, backgroundIndex)
    val scheme = darkColorScheme(
        primary = c.accent, onPrimary = c.onAccent, secondary = c.accent,
        background = c.gradient[1], surface = c.card, onSurface = c.text, onBackground = c.text,
        surfaceVariant = c.panel, onSurfaceVariant = c.muted, outline = c.border,
    )
    CompositionLocalProvider(LocalArk provides c) {
        MaterialTheme(colorScheme = scheme, typography = ArkTypography) {
            // Todo texto e ícono sin color propio sale en blanco (antes salía negro fuera de los botones).
            CompositionLocalProvider(LocalContentColor provides c.text, content = content)
        }
    }
}

/** Tamaños de interfaz, relativos al tamaño automático según la pantalla. "Normal" es el automático. */
val UiScales = listOf("Muy chico" to 0.8f, "Chico" to 0.9f, "Normal" to 1f, "Grande" to 1.12f, "Muy grande" to 1.25f)
const val DefaultUiScale = 2

/** Escala automática: la interfaz se diseñó para pantallas de unos 600 dp de alto (consolas como la Thor). */
fun autoUiScale(smallestDp: Int): Float = (smallestDp / 600f).coerceIn(0.72f, 1.1f)

fun uiScaleFor(index: Int, smallestDp: Int): Float = autoUiScale(smallestDp) * UiScales.getOrElse(index) { UiScales[DefaultUiScale] }.second
