package de.jamdevlab.promemoria.ui

import android.text.format.DateFormat
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.data.Prefs
import de.jamdevlab.promemoria.core.*
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun EditCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(R16).background(LocalPm.current.card).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp), content = content)
}

@Composable
internal fun LevelTile(title: Int, sub: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalPm.current
    Column(modifier.heightIn(min = 56.dp).clip(R12).background(if (on) c.pric else c.soft).border(1.5.dp, if (on) c.pri else Color.Transparent, R12).clickable(onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(stringResource(title), color = if (on) c.pri else c.tx, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(sub), color = if (on) c.pri else c.mu, fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 13.sp)
    }
}

@Composable
internal fun MinChips(options: List<Int>, selected: Int?, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { options.forEach { TimeChip(stringResource(R.string.min_n, it), it == selected) { onPick(it) } } }
}

@Composable
internal fun TimeChip(text: String, filled: Boolean, onClick: () -> Unit) {
    val c = LocalPm.current
    Box(Modifier.height(36.dp).widthIn(min = 36.dp).clip(R12).background(if (filled) c.pric else c.soft).border(1.5.dp, if (filled) c.pri else Color.Transparent, R12).clickable(onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center) { Text(text, color = if (filled) c.pri else c.tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
}

@Composable
internal fun IconDialog(selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val c = LocalPm.current
    AlertDialog(
        onDismissRequest = onDismiss, shape = R24,
        text = {
            LazyVerticalGrid(GridCells.Adaptive(48.dp), Modifier.heightIn(max = 360.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(MDI_ICONS.keys.filter { it !in UI_ONLY_ICONS }) { k ->
                    Box(Modifier.size(48.dp).clip(R12).background(if (k == selected) c.pric else Color.Transparent).clickable { onPick(k) }, contentAlignment = Alignment.Center) {
                        MdiIcon(k, if (k == selected) c.pri else c.tx, 26.dp)
                    }
                }
            }
        },
        confirmButton = { TextButton({ onPick("") }) { Text(stringResource(R.string.icon_default)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.btn_cancel)) } },
    )
}

@Composable
internal fun DateRow(label: String, value: String, onClick: () -> Unit) {
    val c = LocalPm.current
    Row(Modifier.fillMaxWidth().clip(R12).background(c.soft).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = c.mu, fontSize = 14.sp)
        Text(value, color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeDialog(initial: LocalTime, onDone: (LocalTime) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    val st = rememberTimePickerState(initial.hour, initial.minute, DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = onDismiss, shape = R24,
        text = { TimePicker(st) },
        confirmButton = { TextButton({ onDone(LocalTime.of(st.hour, st.minute)) }) { Text(stringResource(R.string.btn_ok)) } },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onDelete) { Text(stringResource(R.string.btn_remove), color = LocalPm.current.red) }
                TextButton(onDismiss) { Text(stringResource(R.string.btn_cancel)) }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateDialog(initial: LocalDate, onDone: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val st = rememberDatePickerState(initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ st.selectedDateMillis?.let { onDone(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: onDismiss() }) { Text(stringResource(R.string.btn_ok)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.btn_cancel)) } },
    ) { DatePicker(st) }
}

/** Bottom-sheet style dialog: hue slider plus hex field; dark tones only so white text stays readable. */
@Composable
fun CustomColorDialog(initial: Int, onDone: (Int) -> Unit, onDismiss: () -> Unit) {
    val c = LocalPm.current
    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) }
    var hue by remember { mutableStateOf(hsv[0]) }
    var hex by remember { mutableStateOf("%06X".format(initial and 0xFFFFFF)) }
    fun fromHue(h: Float) = android.graphics.Color.HSVToColor(floatArrayOf(h, 0.7f, 0.5f))
    val parsed = hex.takeIf { it.length == 6 }?.toIntOrNull(16)?.let { it or (0xFF shl 24) }
    AlertDialog(
        onDismissRequest = onDismiss, shape = R24,
        title = { Text(stringResource(R.string.color_custom), fontFamily = Display) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.fillMaxWidth().height(56.dp).clip(R16).background(Color(parsed ?: initial)))
                Slider(hue, { hue = it; hex = "%06X".format(fromHue(it) and 0xFFFFFF) }, valueRange = 0f..360f)
                OutlinedTextField(hex, { hex = it.filter { ch -> ch.isDigit() || ch.uppercaseChar() in 'A'..'F' }.uppercase().take(6) }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.color_hex)) }, prefix = { Text("#") }, singleLine = true, shape = R12, isError = parsed == null)
            }
        },
        confirmButton = { TextButton({ parsed?.let(onDone) }, enabled = parsed != null) { Text(stringResource(R.string.btn_apply), color = c.pri) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.btn_cancel)) } },
    )
}

@Composable
internal fun SectionLabel(res: Int) = Text(stringResource(res), color = LocalPm.current.pri, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)

/** Label with +/- buttons; the number can also be typed. */
@Composable
internal fun StepRow(title: String, sub: String, value: String, onChange: (String) -> Unit, step: Int, min: Int = 0) {
    val c = LocalPm.current
    val n = value.toIntOrNull()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.tx, fontSize = 16.sp)
            if (sub.isNotEmpty()) Text(sub, color = c.mu, fontSize = 12.sp)
        }
        StepButton("–") { if (n != null) onChange(maxOf(min, n - step).toString()) }
        androidx.compose.foundation.text.BasicTextField(
            value.ifEmpty { "–" }.let { if (it == "–") "" else it }, { onChange(it.filter(Char::isDigit).take(4)) },
            Modifier.width(60.dp), singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(c.pri),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            decorationBox = { inner -> Box(contentAlignment = Alignment.Center) { if (value.isEmpty()) Text("–", color = c.mu, fontSize = 20.sp); inner() } },
        )
        StepButton("+") { onChange(((n ?: 0) + step).toString()) }
    }
}

@Composable
internal fun StepButton(text: String, onClick: () -> Unit) {
    val c = LocalPm.current
    Box(Modifier.size(48.dp).clip(R12).border(1.dp, c.line, R12).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Text(text, color = c.tx, fontSize = 22.sp) }
}

/** Label in front of the field (one line instead of two). */
@Composable
internal fun InlineField(label: String, value: String, onChange: (String) -> Unit, bold: Boolean = false, error: Boolean = false, hint: String = "", labelMin: androidx.compose.ui.unit.Dp = 56.dp, multiline: Boolean = false, number: Boolean = false) {
    val c = LocalPm.current
    Row(verticalAlignment = if (multiline) Alignment.Top else Alignment.CenterVertically) {
        if (label.isNotBlank()) Text(label, Modifier.widthIn(min = labelMin).padding(end = 4.dp, top = if (multiline) 12.dp else 0.dp), color = c.mu, fontSize = 13.sp)
        androidx.compose.foundation.text.BasicTextField(
            value, onChange, Modifier.weight(1f), singleLine = !multiline, minLines = if (multiline) 3 else 1,
            keyboardOptions = if (number) androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                else androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences),
            textStyle = androidx.compose.ui.text.TextStyle(color = c.tx, fontSize = 16.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(c.pri),
            decorationBox = { inner -> Box(Modifier.fillMaxWidth().heightIn(min = if (label.isBlank()) 46.dp else 40.dp).clip(R12).background(if (error) c.redc else c.soft).padding(horizontal = 12.dp, vertical = if (multiline) 10.dp else 0.dp), contentAlignment = if (multiline) Alignment.TopStart else Alignment.CenterStart) { if (value.isEmpty() && hint.isNotEmpty()) Text(hint, color = c.mu, fontSize = 16.sp); inner() } },
        )
    }
}

@Composable
internal fun NameDialog(label: Int, initial: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var v by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, shape = R24,
        text = { OutlinedTextField(v, { v = it.take(30) }, label = { Text(stringResource(label)) }, singleLine = true, shape = R12) },
        confirmButton = { TextButton({ onDone(v.trim()) }, enabled = v.isNotBlank()) { Text(stringResource(R.string.btn_ok)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.btn_cancel)) } },
    )
}

internal val INTERVAL = setOf(Repeat.DAILY, Repeat.WEEKDAYS, Repeat.MONTHLY)

private val UI_ONLY_ICONS = setOf("chevron-down", "chevron-right", "dots-horizontal", "repeat", "palette")

@Composable
internal fun RowGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(R16).background(LocalPm.current.card), content = content)
}

@Composable
internal fun OptionRow(icon: String, label: Int, value: String, onClick: () -> Unit) {
    val c = LocalPm.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        MdiIcon(icon, c.pri, 22.dp)
        Text(stringResource(label), Modifier.padding(start = 14.dp, end = 12.dp), color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(value, Modifier.weight(1f), color = c.mu, fontSize = 15.sp, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
        MdiIcon("chevron-right", c.mu, 20.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorSheet(title: Int, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalPm.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card) {
        Column(Modifier.animateContentSize().verticalScroll(rememberScrollState()).imePadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(title), color = c.tx, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            content()
            PrimaryButton(stringResource(R.string.btn_done), onDismiss)
        }
    }
}

@Composable
internal fun RadioLine(text: String, on: Boolean, onClick: () -> Unit) {
    val c = LocalPm.current
    Row(Modifier.fillMaxWidth().clip(R12).clickable(onClick = onClick).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), color = c.tx, fontSize = 16.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
        RadioButton(on, null)
    }
}

@Composable
internal fun WeekdayChips(selected: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) {
    val c = LocalPm.current
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DayOfWeek.entries.forEach { d ->
            val on = d in selected
            Box(Modifier.weight(1f).height(40.dp).clip(R12).background(if (on) c.pri else c.soft).clickable { onChange(if (on) selected - d else selected + d) }, contentAlignment = Alignment.Center) {
                Text(d.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2), color = if (on) (if (c.dark) c.bg else Color.White) else c.tx, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
