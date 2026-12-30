package de.jamdevlab.promemoria.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.jamdevlab.promemoria.core.Kind

// Small hand-drawn icons (the extended Material icon set is not available offline); 24-unit grid scaled to [size].

/** Capsule for medication, flag for tasks. */
@Composable
fun KindIcon(kind: Kind, color: Color, size: Dp = 22.dp) = MdiIcon(if (kind == Kind.MEDICATION) "pill" else "flag", color, size)

/** Chosen MDI icon, or the drawn kind icon when [icon] is empty or unknown. */
@Composable
fun ReminderIcon(icon: String, kind: Kind, color: Color, size: Dp = 22.dp) =
    if (icon in MDI_ICONS) MdiIcon(icon, color, size) else KindIcon(kind, color, size)

@Composable
fun MdiIcon(name: String, color: Color, size: Dp = 24.dp, modifier: Modifier = Modifier, desc: String? = null) {
    val path = remember(name) { PathParser().parsePathString(MDI_ICONS[name] ?: "").toPath() }
    Canvas(modifier.size(size).then(if (desc != null) Modifier.semantics { contentDescription = desc } else Modifier)) { scale(this.size.width / 24f, pivot = Offset.Zero) { drawPath(path, color) } }
}

@Composable
fun KindTile(kind: Kind, color: Int, size: Dp = 44.dp, icon: String = "") =
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(Color(color).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { ReminderIcon(icon, kind, Color(color)) }

@Composable
fun BarsIcon(color: Color) = Canvas(Modifier.size(24.dp)) {
    val u = size.width / 24f
    for ((x, y1) in listOf(6f to 12f, 12f to 5f, 18f to 9f)) drawLine(color, Offset(x * u, y1 * u), Offset(x * u, 20f * u), 2.2f * u, StrokeCap.Round)
}

@Composable
fun SlidersIcon(color: Color) = Canvas(Modifier.size(24.dp)) {
    val u = size.width / 24f
    drawLine(color, Offset(4f * u, 8f * u), Offset(20f * u, 8f * u), 2f * u, StrokeCap.Round)
    drawLine(color, Offset(4f * u, 16f * u), Offset(20f * u, 16f * u), 2f * u, StrokeCap.Round)
    drawCircle(Color.Transparent, 0f)
    drawCircle(color, 3f * u, Offset(15f * u, 8f * u), style = Stroke(2f * u))
    drawCircle(color, 3f * u, Offset(9f * u, 16f * u), style = Stroke(2f * u))
}

/** Eye (names visible) and eye with slash (discreet mode). */
@Composable
fun EyeIcon(color: Color, slashed: Boolean) = Canvas(Modifier.size(24.dp)) {
    val u = size.width / 24f
    val st = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(Path().apply {
        moveTo(2f * u, 12f * u); cubicTo(5f * u, 6f * u, 19f * u, 6f * u, 22f * u, 12f * u); cubicTo(19f * u, 18f * u, 5f * u, 18f * u, 2f * u, 12f * u)
    }, color, style = st)
    drawCircle(color, 3f * u, Offset(12f * u, 12f * u), style = st)
    if (slashed) drawLine(color, Offset(4f * u, 4f * u), Offset(20f * u, 20f * u), 2f * u, StrokeCap.Round)
}

@Composable
fun CheckMark(color: Color, size: Dp = 16.dp) = Canvas(Modifier.size(size)) {
    val u = this.size.width / 16f
    drawPath(Path().apply { moveTo(3f * u, 8.5f * u); lineTo(6.5f * u, 12f * u); lineTo(13f * u, 4.5f * u) }, color, style = Stroke(2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
