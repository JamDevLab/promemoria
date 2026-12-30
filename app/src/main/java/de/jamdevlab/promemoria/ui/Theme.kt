package de.jamdevlab.promemoria.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import de.jamdevlab.promemoria.R
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Design tokens from the v7 design: one palette for light and one for dark. */
data class Pm(
    val bg: Color, val card: Color, val soft: Color, val line: Color,
    val pri: Color, val pric: Color, val tx: Color, val mu: Color, val red: Color, val redc: Color,
    val dark: Boolean,
)

val LightPm = Pm(
    Color(0xFFF8F9FA), Color(0xFFFFFFFF), Color(0xFFECEFF2), Color(0xFFD5DAE0),
    Color(0xFF1E6091), Color(0xFFDCEAF5), Color(0xFF1A1C1E), Color(0xFF5C6470), Color(0xFFC4311A), Color(0xFFFBE5E0), false,
)
val DarkPm = Pm(
    Color(0xFF121417), Color(0xFF1E2229), Color(0xFF2A2F37), Color(0xFF3B424C),
    Color(0xFF8ECAE6), Color(0xFF1F3A4D), Color(0xFFE2E2E6), Color(0xFF9EA7B3), Color(0xFFFFB4AB), Color(0xFF3D2523), true,
)

val LocalPm = staticCompositionLocalOf { LightPm }

/** Corner radii: 12 controls, 16 cards/rows/buttons, 24 sheets and the big alarm button. */
val R12 = RoundedCornerShape(12.dp)
val R16 = RoundedCornerShape(16.dp)
val R24 = RoundedCornerShape(24.dp)
/** Headings use the system font like the rest (the serif of the first build was not liked). */
val Display = FontFamily.Default

/** Accent presets recolour the primary tones; 0 is the default blue. */
fun withAccent(c: Pm, idx: Int): Pm {
    if (idx == 0) return c
    val base = Color(de.jamdevlab.promemoria.core.PRESET_COLORS[idx])
    return if (c.dark) c.copy(pri = androidx.compose.ui.graphics.lerp(base, Color.White, 0.45f), pric = androidx.compose.ui.graphics.lerp(base, c.bg, 0.7f))
    else c.copy(pri = base, pric = androidx.compose.ui.graphics.lerp(base, Color.White, 0.86f))
}

/** @param mode 0 = follow system, 1 = light, 2 = dark */
@Composable
fun PmTheme(mode: Int, accent: Int = 0, content: @Composable () -> Unit) {
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val c = withAccent(if (dark) DarkPm else LightPm, accent)
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = c.pri, onPrimary = if (dark) c.bg else Color.White,
        background = c.bg, onBackground = c.tx, surface = c.card, onSurface = c.tx,
        surfaceVariant = c.soft, onSurfaceVariant = c.mu, outline = c.line, outlineVariant = c.line,
        primaryContainer = c.pric, onPrimaryContainer = c.pri,
        surfaceContainerHigh = c.card, surfaceContainerHighest = c.soft, surfaceContainer = c.card,
        error = c.red,
    )
    CompositionLocalProvider(LocalPm provides c) { MaterialTheme(colorScheme = scheme, content = content) }
}

@Composable
fun Header(title: String, big: Boolean = true, onBack: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    val c = LocalPm.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (big) 8.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack, Modifier.padding(end = 4.dp)) { MdiIcon("arrow-left", c.tx, desc = stringResource(R.string.cd_back)) }
        }
        Text(title, Modifier.weight(1f), color = c.tx, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = if (big) 24.sp else 20.sp)
        trailing()
    }
}

@Composable
fun Seg(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, small: Boolean = false) {
    val c = LocalPm.current
    val pos by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "seg")
    Box(modifier.fillMaxWidth().clip(R12).background(c.soft).padding(2.dp)) {
        // One highlight that slides to the chosen option.
        Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxWidth(1f / options.size).fillMaxHeight().graphicsLayer { translationX = size.width * pos }.clip(RoundedCornerShape(10.dp)).background(if (c.dark) c.line else c.card))
        }
        Row {
            options.forEachIndexed { i, o ->
                val on = i == selected
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).selectable(on, onClick = { onSelect(i) }, role = Role.RadioButton).padding(vertical = if (small) 6.dp else 7.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(o, color = if (on) c.tx else c.mu, fontSize = if (small) 12.sp else 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

@Composable
fun PmCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalPm.current
    Column(modifier.fillMaxWidth().clip(R16).background(c.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
fun Label(text: String) = Text(text, color = LocalPm.current.mu, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)

/** Click with a small spring-back scale, so tapping a row feels physical. Place it before background/padding. */
@Composable
fun Modifier.pressClick(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "press")
    return this.scale(scale).clickable(src, LocalIndication.current, onClick = onClick)
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = LocalPm.current
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 44.dp), enabled = enabled, shape = R16,
        colors = ButtonDefaults.buttonColors(containerColor = c.pri, contentColor = if (c.dark) c.bg else Color.White)) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun ColorDot(color: Int, size: Int = 12, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    val c = LocalPm.current
    var m = Modifier.size(size.dp).clip(CircleShape).background(Color(color))
    if (selected) m = Modifier.size((size + 8).dp).border(2.dp, c.tx, CircleShape).padding(4.dp).clip(CircleShape).background(Color(color))
    if (onClick != null) m = m.clickable(onClick = onClick)
    Box(m)
}

/** Filled text field from the design: small label above, 44dp soft box. */
@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, size: TextUnit = 15.sp, bold: Boolean = false, error: Boolean = false, number: Boolean = false) {
    val c = LocalPm.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = c.mu, fontSize = 12.sp)
        BasicTextField(
            value, onChange, Modifier.fillMaxWidth(), singleLine = true,
            textStyle = TextStyle(color = c.tx, fontSize = size, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal),
            cursorBrush = SolidColor(c.pri),
            keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(R12).background(if (error) c.redc else c.soft).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) { inner() }
            },
        )
    }
}

/** One 52dp row of a settings-style card; [onClick] makes the whole row tappable. */
@Composable
fun SettingRow(title: String, sub: String = "", divider: Boolean = true, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    val c = LocalPm.current
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, color = c.tx, fontSize = 15.sp)
                if (sub.isNotEmpty()) Text(sub, color = c.mu, fontSize = 12.sp)
            }
            trailing()
        }
        if (divider) HorizontalDivider(color = c.soft)
    }
}

/** Horizontal swipe: left or right by more than ~50dp. Children that drag themselves (sliders, rows) consume the gesture first. */
fun Modifier.swipeSides(onLeft: () -> Unit = {}, onRight: () -> Unit = {}): Modifier = pointerInput(onLeft, onRight) {
    var dx = 0f
    detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (dx < -150f) onLeft() else if (dx > 150f) onRight() }) { _, d -> dx += d }
}
