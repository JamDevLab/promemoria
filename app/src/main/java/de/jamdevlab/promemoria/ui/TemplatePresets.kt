package de.jamdevlab.promemoria.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.core.Kind
import de.jamdevlab.promemoria.core.PRESET_COLORS
import de.jamdevlab.promemoria.core.Template

internal val PRESET_SHEETS = setOf("time", "look", "private", "dose", "behavior")

/** Optional template presets; an unset value leaves the editor's own default alone. */
@Composable
internal fun PresetRows(t: Template, open: (String) -> Unit) {
    val none = stringResource(R.string.preset_unset)
    SectionLabel(R.string.preset_title)
    RowGroup {
        OptionRow("clock-outline", R.string.row_time, t.time?.let { timeFmt.format(it) } ?: none) { open("time") }
        OptionRow("palette", R.string.preset_look, if (t.color != null || t.icon != null) "✓" else none) { open("look") }
        val behavior = listOf(t.nagMinutes, t.escalateMinutes, t.bypassDnd, t.afterConfirmHours).count { it != null }
        OptionRow("bell-ring", R.string.preset_behavior, if (behavior > 0) "$behavior ✓" else none) { open("behavior") }
        OptionRow("lock", R.string.switch_private, t.isPrivate?.let { stringResource(if (it) R.string.state_on else R.string.state_off) } ?: none) { open("private") }
        if (t.kind == Kind.MEDICATION)
            OptionRow("pill", R.string.row_dose, listOfNotNull(t.dose.ifEmpty { null }, t.packSize?.toString(), t.stockWarnAt?.toString()).joinToString(" · ").ifEmpty { none }) { open("dose") }
    }
}

@Composable
internal fun PresetSheet(which: String, t: Template, set: (Template) -> Unit, close: () -> Unit) {
    var icons by remember { mutableStateOf(false) }
    if (which == "time") {
        TimeDialog(t.time ?: java.time.LocalTime.of(8, 0), { set(t.copy(time = it)); close() }, if (t.time != null) ({ set(t.copy(time = null)); close() }) else null) { close() }
        return
    }
    if (icons) { IconDialog(t.icon ?: "", { set(t.copy(icon = it.ifEmpty { null })); icons = false }) { icons = false }; return }
    EditorSheet(when (which) { "look" -> R.string.preset_look; "behavior" -> R.string.preset_behavior; "private" -> R.string.switch_private; else -> R.string.row_dose }, close) {
        when (which) {
            "look" -> {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PRESET_COLORS.forEach { p -> ColorDot(p, 28, selected = t.color == p) { set(t.copy(color = p)) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TimeChip(stringResource(R.string.preset_icon), t.icon != null) { icons = true }
                    TimeChip(stringResource(R.string.preset_clear), false) { set(t.copy(color = null, icon = null)) }
                }
            }
            "behavior" -> {
                Text(stringResource(R.string.switch_nag), fontSize = 13.sp)
                UnsetChips(listOf(10, 15, 30), t.nagMinutes) { set(t.copy(nagMinutes = it)) }
                Text(stringResource(R.string.switch_escalate), fontSize = 13.sp)
                UnsetChips(listOf(15, 30, 60, 120), t.escalateMinutes) { set(t.copy(escalateMinutes = it)) }
                Text(stringResource(R.string.gap_hours), fontSize = 13.sp)
                UnsetChips(listOf(4, 8, 12, 24), t.afterConfirmHours) { set(t.copy(afterConfirmHours = it)) }
                Text(stringResource(R.string.switch_dnd), fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(null to R.string.preset_unset, true to R.string.state_on, false to R.string.state_off).forEach { (v, s) ->
                        TimeChip(stringResource(s), t.bypassDnd == v) { set(t.copy(bypassDnd = v)) }
                    }
                }
            }
            "private" -> listOf(null to R.string.preset_unset, true to R.string.state_on, false to R.string.state_off).forEach { (v, s) ->
                RadioLine(stringResource(s), t.isPrivate == v) { set(t.copy(isPrivate = v)) }
            }
            else -> {
                InlineField(stringResource(R.string.field_dose), t.dose, { set(t.copy(dose = it.take(30))) }, hint = stringResource(R.string.dose_hint), labelMin = 96.dp)
                InlineField(stringResource(R.string.field_stock_warn), t.stockWarnAt?.toString() ?: "", { set(t.copy(stockWarnAt = it.filter(Char::isDigit).take(3).toIntOrNull())) }, labelMin = 96.dp, number = true)
                InlineField(stringResource(R.string.field_pack), t.packSize?.toString() ?: "", { set(t.copy(packSize = it.filter(Char::isDigit).take(4).toIntOrNull()?.takeIf { n -> n > 0 })) }, labelMin = 96.dp, number = true)
            }
        }
    }
}

/** "Not preset", "Off" (0) or one of [options]. */
@Composable
private fun UnsetChips(options: List<Int>, selected: Int?, set: (Int?) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TimeChip(stringResource(R.string.preset_unset), selected == null) { set(null) }
        TimeChip(stringResource(R.string.state_off), selected == 0) { set(0) }
        options.forEach { n -> TimeChip(n.toString(), selected == n) { set(n) } }
    }
