package com.arkive.files.ui.theme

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
    val onAccent: Color = Color(0xFF0A0F1A),
)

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
        MaterialTheme(colorScheme = scheme, typography = ArkTypography, content = content)
    }
}
