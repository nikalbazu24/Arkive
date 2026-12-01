package com.arkive.files.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkive.files.ui.theme.LocalArk

/** Fondo vivo: degradado + haz de líneas finas del color de acento que avanza sin fin. */
@Composable
fun ArkBackground(modifier: Modifier = Modifier) {
    val c = LocalArk.current
    val transition = rememberInfiniteTransition(label = "fondo")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(38_000, easing = LinearEasing)), label = "fase",
    )
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(Brush.linearGradient(c.gradient, start = Offset(0f, 0f), end = Offset(w * 0.35f, h)))
        drawCircle(
            Brush.radialGradient(listOf(Color(0x30466EC8), Color.Transparent), center = Offset(w * 0.72f, -h * 0.08f), radius = w * 0.5f),
            radius = w * 0.5f, center = Offset(w * 0.72f, -h * 0.08f),
        )
        val period = w
        val shift = phase * period
        val stroke = Stroke(width = 1.2.dp.toPx())
        for (i in 0 until 8) {
            val y = h * 0.55f + i * h * 0.024f
            val amp = h * (0.075f + i * 0.012f)
            val half = period / 2f
            val path = Path()
            var x = -shift
            path.moveTo(x, y)
            for (k in 0 until 4) {
                val s = if (k % 2 == 0) -1f else 1f
                path.cubicTo(x + half / 3f, y + s * amp, x + half * 2f / 3f, y + s * amp, x + half, y)
                x += half
            }
            drawPath(path, c.accent.copy(alpha = (0.42f - i * 0.045f).coerceAtLeast(0.05f)), style = stroke)
        }
    }
}

/** Logo de Arkive: disco que se abre con una cremallera. */
@Composable
fun ArkLogo(size: Dp, accent: Color = LocalArk.current.accent, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val s = this.size.width / 48f
        drawRoundRect(
            Brush.linearGradient(listOf(Color(0xFF18243D), Color(0xFF080D18)), start = Offset.Zero, end = Offset(this.size.width, this.size.height)),
            cornerRadius = CornerRadius(13 * s),
        )
        drawRoundRect(Color(0x14FFFFFF), topLeft = Offset(0.5f * s, 0.5f * s), size = Size(47 * s, 47 * s),
            cornerRadius = CornerRadius(12.5f * s), style = Stroke(1 * s))
        val r = 13 * s
        val g = 1.4f * s
        val cx = 24 * s
        val cy = 24 * s
        drawArc(accent.copy(alpha = 0.6f), 90f, 180f, true, topLeft = Offset(cx - r - g, cy - r), size = Size(2 * r, 2 * r))
        drawArc(accent, -90f, 180f, true, topLeft = Offset(cx - r + g, cy - r), size = Size(2 * r, 2 * r))
        for (i in 0 until 5) {
            val x = if (i % 2 == 0) cx - 1.7f * s else cx + 0.3f * s
            drawRoundRect(Color(0xFFF1F5FB), topLeft = Offset(x, (13f + i * 2.4f) * s), size = Size(1.4f * s, 1.4f * s), cornerRadius = CornerRadius(0.4f * s))
        }
        val tri = Path().apply { moveTo(cx - 1 * s, cy + 1.5f * s); lineTo(cx, cy + 13 * s); lineTo(cx + 1 * s, cy + 1.5f * s); close() }
        drawPath(tri, Color(0xFF080D18))
        drawCircle(Color(0xFFF1F5FB), radius = 2.4f * s, center = Offset(cx, cy + 2 * s))
    }
}

@Composable
fun ArkCard(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(18.dp), content: @Composable ColumnScope.() -> Unit) {
    val c = LocalArk.current
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(c.card)
            .border(1.dp, c.border, RoundedCornerShape(18.dp))
            .padding(padding),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = LocalArk.current.text, modifier = modifier)
}

@Composable
fun GroupLabel(text: String) {
    Text(text.uppercase(), style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = LocalArk.current.muted,
        modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 4.dp))
}

/** Botón principal relleno con el acento. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val c = LocalArk.current
    Surface(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp), color = if (enabled) c.accent else c.subtle, contentColor = c.onAccent,
    ) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Box(Modifier.size(10.dp)) }
            Text(text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

/** Botón secundario translúcido. */
@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, outlined: Boolean = false, tint: Color? = null) {
    val c = LocalArk.current
    Surface(
        onClick = onClick, modifier = modifier.heightIn(min = 46.dp), shape = RoundedCornerShape(12.dp),
        color = if (outlined) Color.Transparent else c.subtle, contentColor = tint ?: c.text,
        border = if (outlined) BorderStroke(1.dp, c.border) else null,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, Modifier.size(19.dp)); Box(Modifier.size(8.dp)) }
            Text(text, fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun IconSquareButton(icon: ImageVector, description: String, onClick: () -> Unit, active: Boolean = false) {
    val c = LocalArk.current
    Surface(
        onClick = onClick, modifier = Modifier.size(46.dp), shape = RoundedCornerShape(12.dp),
        color = if (active) c.accent else Color.Transparent, contentColor = if (active) c.onAccent else c.text,
        border = if (active) null else BorderStroke(1.dp, c.border),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, description, Modifier.size(21.dp)) }
    }
}

/** Ícono dentro de un cuadrado teñido de su color. */
@Composable
fun TintedIcon(icon: ImageVector, color: Color, box: Dp = 44.dp, iconSize: Dp = 24.dp) {
    Box(Modifier.size(box).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(iconSize), tint = color)
    }
}

@Composable
fun PlatformPill(short: String, color: Color) {
    Text(
        short, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDCE3EE),
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.22f)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun ArkProgress(fraction: Float?, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val c = LocalArk.current
    if (fraction == null) {
        LinearProgressIndicator(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)), color = c.accent, trackColor = c.subtle, strokeCap = StrokeCap.Round)
    } else {
        LinearProgressIndicator(progress = { fraction.coerceIn(0f, 1f) }, modifier = modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)),
            color = c.accent, trackColor = c.subtle, strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {})
    }
}

/** Fila de lista con ícono, título, descripción y extra a la derecha. */
@Composable
fun ListRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val c = LocalArk.current
    Surface(onClick = onClick, color = Color.Transparent, contentColor = c.text, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.heightIn(min = 54.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(icon, null, Modifier.size(22.dp), tint = iconTint)
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, color = c.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            trailing()
        }
    }
}
