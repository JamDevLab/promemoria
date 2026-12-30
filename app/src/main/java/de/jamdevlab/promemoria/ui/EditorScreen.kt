package de.jamdevlab.promemoria.ui

import androidx.compose.ui.semantics.Role
import android.text.format.DateFormat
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.data.Prefs
import de.jamdevlab.promemoria.system.Engine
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

internal val mediumDate: DateTimeFormatter get() = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
internal val timeFmt: DateTimeFormatter get() = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EditorScreen(m: AppModel, id: Long?, restart: Boolean = false, details: Boolean = false, onClose: () -> Unit) {
    val c = LocalPm.current
    // [details]: an old reminder whose schedule stays fixed, so its history keeps its meaning.
    // [restart]: a finished reminder gets new dates; nothing changes until it is saved.
    val old = remember(id) { id?.let { m.store.reminder(it) }?.let { if (restart) it.restarted(LocalDate.now()) else it } }
    var kind by remember { mutableStateOf(old?.kind ?: Kind.TASK) }
    var title by remember { mutableStateOf(old?.title ?: "") }
    var dose by remember { mutableStateOf(old?.dose ?: "") }
    var repeat by remember { mutableStateOf(old?.repeat ?: Repeat.DAILY) }
    var weekdays by remember { mutableStateOf(old?.weekdays ?: emptySet()) }
    var times by remember { mutableStateOf(old?.times ?: listOf(LocalTime.of(8, 0))) }
    var start by remember { mutableStateOf(old?.startDate ?: LocalDate.now()) }
    var end by remember { mutableStateOf(old?.endDate) }
    var alert by remember { mutableStateOf(old?.alert ?: Alert.ALARM) }
    var color by remember { mutableStateOf(old?.color ?: m.prefs.defaultColor) }
    var iconDialog by remember { mutableStateOf(false) }
    var icon by remember { mutableStateOf(old?.icon ?: "") }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var stock by remember { mutableStateOf(old?.stock?.toString() ?: "") }
    var stockWarn by remember { mutableStateOf((old?.stockWarnAt ?: 7).toString()) }
    var pack by remember { mutableStateOf(old?.packSize?.toString() ?: "") }
    var every by remember { mutableStateOf((old?.everyDays ?: 1).toString()) }
    var alias by remember { mutableStateOf(old?.alias ?: "") }
    var pause by remember { mutableStateOf(old?.pausedUntil) }
    var afterH by remember { mutableStateOf(old?.afterConfirmHours?.takeIf { it > 0 }?.toString() ?: "") }
    var afterOn by remember { mutableStateOf(afterH.isNotEmpty()) } // apart from the number, so the field may be empty while typing
    var nag by remember { mutableStateOf((old?.nagMinutes ?: 10).toString()) }
    var ongoing by remember { mutableStateOf(old?.ongoing ?: false) }
    var priv by remember { mutableStateOf(old?.isPrivate ?: true) }
    var escalate by remember { mutableStateOf((old?.escalateMinutes ?: 0).toString()) }
    var dnd by remember { mutableStateOf(old?.bypassDnd ?: false) }
    var sound by remember { mutableStateOf(old?.sound ?: "") }
    var soundDialog by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(old?.enabled ?: true) }
    var fields by remember { mutableStateOf(old?.fields ?: emptyList()) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var more by remember { mutableStateOf(details) }
    var tplDialog by remember { mutableStateOf<Template?>(null) } // long-pressed template: rename or delete
    var newTplId by remember { mutableStateOf<Long?>(null) } // "+" opens the full template editor on top
    // The chip the user tapped, by id: templates with equal values must not light up together.
    var tplId by remember { mutableStateOf(old?.let { o -> o.templateId?.takeIf { id -> m.templates.any { it.id == id } } ?: if (o.kind == Kind.MEDICATION) MED_TEMPLATE else TASK_TEMPLATE }) }
    var newField by remember { mutableStateOf(false) }
    var editTime by remember { mutableStateOf<Int?>(null) } // index in times, -1 = new
    var pickDate by remember { mutableStateOf<String?>(null) } // "start" or "pause"
    var customColor by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var loadedStock by remember { mutableStateOf(stock) }
    // The form as a reminder. [b] supplies what the form does not show; the stock follows it unless the user typed a new one.
    fun build(b: Reminder?) = (b ?: Reminder(title = "")).copy(
        title = title.trim(), dose = if (kind == Kind.MEDICATION) dose.trim() else "", kind = kind, times = times.sorted(),
        repeat = repeat, weekdays = weekdays, startDate = start, endDate = if (repeat == Repeat.ONCE) null else end, pausedUntil = pause,
        afterConfirmHours = if (repeat == Repeat.ONCE || !afterOn) 0 else afterH.toIntOrNull()?.takeIf { it > 0 } ?: 8, alert = alert, nagMinutes = nag.toIntOrNull() ?: 0,
        ongoing = ongoing && alert == Alert.NOTIFICATION, isPrivate = priv, alias = alias.trim(), note = note.trim(), color = color, icon = icon,
        stock = if (kind != Kind.MEDICATION) null else if (b != null && stock == loadedStock) b.stock else stock.toIntOrNull(),
        stockWarnAt = stockWarn.toIntOrNull() ?: 7, packSize = pack.toIntOrNull()?.takeIf { it > 0 }, enabled = enabled,
        everyDays = if (repeat in INTERVAL) (every.toIntOrNull() ?: 1).coerceAtLeast(1) else 1,
        escalateMinutes = if (alert == Alert.NOTIFICATION) escalate.toIntOrNull() ?: 0 else 0, bypassDnd = dnd && alert == Alert.NOTIFICATION,
        sound = sound, fields = fields.filter { it.name.isNotBlank() }, templateId = tplId,
    )
    var untouched by remember { mutableStateOf<Reminder?>(null) } // the form as it was opened
    var confirmDiscard by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) } // a second tap while the page closes would add the reminder twice
    val leave = { if (untouched != null && build(old) != untouched) confirmDiscard = true else onClose() }
    BackHandler { leave() }
    if (old != null) LaunchedEffect(m.tick) {
        val left = m.store.reminder(old.id)?.stock?.toString() ?: ""
        if (stock == loadedStock) stock = left // show the dose just taken; a typed number stays
        loadedStock = left
    }
    val nagOn = (nag.toIntOrNull() ?: 0) > 0
    // One status instead of a switch plus a date: archived = disabled, paused = a pause date in the future.
    val status = when { !enabled -> 2; pause?.isAfter(LocalDate.now()) == true -> 1; else -> 0 }
    // The template decides the kind and every option; what it leaves unset falls back to the defaults. Title and times stay.
    fun apply(t: Template) {
        tplId = t.id; kind = t.kind; repeat = t.repeat; alert = t.alert; ongoing = t.ongoing && t.alert == Alert.NOTIFICATION
        t.time?.let { times = listOf(it) }; color = t.color ?: m.prefs.defaultColor; icon = t.icon ?: ""; priv = t.isPrivate ?: true
        nag = (t.nagMinutes ?: 10).toString(); escalate = (t.escalateMinutes ?: 0).toString(); dnd = t.bypassDnd ?: false
        afterH = t.afterConfirmHours?.takeIf { it > 0 }?.toString() ?: ""
        afterOn = afterH.isNotEmpty()
        dose = t.dose; stockWarn = (t.stockWarnAt ?: 7).toString(); pack = t.packSize?.toString() ?: ""
        fields = t.fields.map { n -> fields.firstOrNull { it.name == n } ?: CustomField(n) }
    }
    LaunchedEffect(Unit) { if (old == null) m.templates.firstOrNull { it.id == TASK_TEMPLATE }?.let(::apply); untouched = build(old) }

    val level = when { alert == Alert.ALARM -> 2; ongoing -> 1; else -> 0 }
    fun setLevel(l: Int) { alert = if (l == 2) Alert.ALARM else Alert.NOTIFICATION; ongoing = l == 1 }
    val escOn = (escalate.toIntOrNull() ?: 0) > 0
    val endText = start.let { Schedule.totalDoses(Reminder(title = "", repeat = repeat, weekdays = weekdays, startDate = start, endDate = end, times = times)) }
    val stockN = stock.toIntOrNull()

    newTplId?.let { nid ->
        // Back returns to the reminder; a template that was saved (it has a name) is applied right away.
        val close = { newTplId = null; m.templates.firstOrNull { it.id == nid }?.let(::apply) }
        BackHandler { close() }
        TemplateDetail(m, nid) { close() }
        return
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Header(stringResource(if (old == null) R.string.edit_new else R.string.edit_edit), big = false, onBack = leave) {
            if (old != null && !details) IconButton({ if (Prefs(m.ctx).confirmDelete) confirmDelete = true else { m.delete(old.id); onClose() } }) { MdiIcon("delete", c.red, desc = stringResource(R.string.cd_delete)) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EditCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(46.dp).clip(R12).background(Color(color).copy(alpha = 0.18f)).clickable { iconDialog = true }, contentAlignment = Alignment.Center) {
                        ReminderIcon(icon, kind, Color(color), 24.dp)
                    }
                    Box(Modifier.weight(1f)) { InlineField("", title, { title = it; error = null }, bold = true, error = error == R.string.err_title, hint = stringResource(R.string.title_hint)) }
                }
                // Templates only preset the fields below; long-press one to rename or delete it, "+" adds a blank one (details are set in Settings > Templates).
                if (!details) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    m.templates.forEach { t ->
                        val on = t.id == tplId
                        Box(Modifier.heightIn(min = 32.dp).clip(R12).background(if (on) c.pric else c.soft).border(1.5.dp, if (on) c.pri else Color.Transparent, R12)
                            .combinedClickable(onLongClick = { if (!t.builtin) tplDialog = t }) { apply(t) }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                            Text(t.name, color = if (on) c.pri else c.mu, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Box(Modifier.size(32.dp).clip(CircleShape).background(c.soft).clickable { newTplId = blankTemplate().id }, contentAlignment = Alignment.Center) { MdiIcon("plus", c.mu, 18.dp, desc = stringResource(R.string.cd_template)) }
                }
            }
            if (!details) RowGroup {
                OptionRow("clock-outline", R.string.row_time, times.joinToString { timeFmt.format(it) }) { sheet = "time" }
                OptionRow("repeat", R.string.row_repeat, if (repeat == Repeat.ONCE) mediumDate.format(start) else repeatLabel(repeat)) { sheet = "repeat" }
                OptionRow("bell", R.string.row_notify, stringResource(listOf(R.string.level_quiet, R.string.level_sticky, R.string.level_alarm)[level])) { sheet = "notify" }
            }
            if (fields.isNotEmpty()) EditCard {
                fields.forEachIndexed { i, f ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { InlineField(f.name, f.value, { v -> fields = fields.toMutableList().also { it[i] = f.copy(value = v) } }, labelMin = 0.dp) }
                        Text("×", Modifier.clip(CircleShape).clickable { fields = fields.filterIndexed { j, _ -> j != i } }.padding(horizontal = 8.dp), color = c.mu, fontSize = 20.sp)
                    }
                }
            }
            Box(Modifier.animateContentSize()) {
            if (!more) RowGroup { OptionRow("dots-horizontal", R.string.row_more, "") { more = true } }
            else RowGroup {
                if (repeat != Repeat.ONCE && !details) OptionRow("calendar", R.string.row_period, end?.let { mediumDate.format(it) } ?: stringResource(R.string.period_open)) { sheet = "period" }
                OptionRow("pencil", R.string.extra_note, note) { sheet = "note" }
                if (kind == Kind.MEDICATION) OptionRow("pill", R.string.row_dose, dose) { sheet = "dose" }
                OptionRow("palette", R.string.field_color, "") { sheet = "color" }
                OptionRow("lock", R.string.switch_private, stringResource(if (priv) R.string.state_on else R.string.state_off)) { sheet = "private" }
                if (!details) OptionRow(listOf("play-circle-outline", "pause-circle-outline", "archive-outline")[status], R.string.row_status,
                    when (status) { 1 -> stringResource(R.string.paused_until_short, mediumDate.format(pause!!)); 2 -> stringResource(R.string.seg_archive); else -> stringResource(R.string.seg_active) }) { sheet = "pause" }
                OptionRow("plus", R.string.row_field, "") { newField = true }
            }
            }
            Spacer(Modifier.height(4.dp))
        }
        if (old != null && old.enabled && !restart && !details) Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).fillMaxWidth().heightIn(min = 44.dp).clip(R16).background(c.pric)
            .clickable(role = Role.Button) { m.doneNow(old.id) }, contentAlignment = Alignment.Center) {
            Text(stringResource(if (remember(m.tick) { Engine.openTime(m.ctx, old.id) } == null) R.string.extra_title else R.string.done_now), color = c.pri, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        PrimaryButton(stringResource(R.string.btn_save), {
            val r = build(old?.let { o -> (m.store.reminder(o.id) ?: o).let { if (restart) it.restarted(LocalDate.now()) else it } })
            when {
                saved -> {}
                title.isBlank() -> error = R.string.err_title
                repeat == Repeat.WEEKDAYS && weekdays.isEmpty() -> { error = R.string.err_weekdays; sheet = "repeat" }
                // A one-off in the past would never ring. One that already exists may still get a new title.
                repeat == Repeat.ONCE && enabled && start.atTime(times.max()) < java.time.LocalDateTime.now() && (old == null || !r.sameSchedule(old)) -> { error = R.string.err_past; sheet = "repeat" }
                else -> {
                    saved = true
                    m.save(r)
                    onClose()
                }
            }
        }, Modifier.padding(16.dp, 8.dp, 16.dp, 12.dp))
    }


    sheet?.let { which ->
        EditorSheet(when (which) {
            "time" -> R.string.row_time; "repeat" -> R.string.row_repeat; "notify" -> R.string.row_notify; "period" -> R.string.row_period
            "note" -> R.string.extra_note; "dose" -> R.string.row_dose; "color" -> R.string.field_color; "private" -> R.string.switch_private; else -> R.string.row_status
        }, { sheet = null }) {
            when (which) {
                "time" -> Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    times.forEachIndexed { i, t -> TimeChip(timeFmt.format(t), true) { editTime = i } }
                    TimeChip("+", false) { editTime = -1 }
                }
                "repeat" -> {
                    Repeat.entries.forEach { r ->
                        if (r.ordinal > 0) androidx.compose.material3.HorizontalDivider(color = c.soft)
                        RadioLine(repeatLabel(r), r == repeat) { repeat = r; error = null }
                        if (r == repeat) {
                            if (r == Repeat.WEEKDAYS) {
                                WeekdayChips(weekdays) { weekdays = it; error = null }
                                if (error == R.string.err_weekdays) Text(stringResource(R.string.err_weekdays), color = c.red, fontSize = 13.sp)
                            }
                            if (r == Repeat.ONCE) DateRow(stringResource(R.string.field_date_once), mediumDate.format(start)) { pickDate = "start" }
                            if (r == Repeat.ONCE && error == R.string.err_past) Text(stringResource(R.string.err_past), color = c.red, fontSize = 13.sp)
                            if (r in INTERVAL) StepRow(every.toIntOrNull().let { n -> pluralStringResource(when (r) { Repeat.WEEKDAYS -> R.plurals.every_weeks; Repeat.MONTHLY -> R.plurals.every_months; else -> R.plurals.every_days }, n ?: 1, n ?: 1) }, "", every, { every = it.take(2).let { s -> if (s.toIntOrNull() == 0) "1" else s } }, 1, min = 1)
                        }
                    }
                    if (repeat != Repeat.ONCE) {
                        Seg(listOf(stringResource(R.string.gap_fixed), stringResource(R.string.gap_after)), if (afterOn) 1 else 0, { afterOn = it == 1; if (afterOn && afterH.isEmpty()) afterH = "8" }, small = true)
                        if (afterOn) InlineField(stringResource(R.string.gap_hours), afterH, { afterH = it.filter(Char::isDigit).take(3) }, labelMin = 0.dp, number = true)
                    }
                }
                "notify" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LevelTile(R.string.level_quiet, R.string.level_quiet_sub, level == 0, Modifier.weight(1f)) { setLevel(0) }
                        LevelTile(R.string.level_sticky, R.string.level_sticky_sub, level == 1, Modifier.weight(1f)) { setLevel(1) }
                        LevelTile(R.string.level_alarm, R.string.level_alarm_sub, level == 2, Modifier.weight(1f)) { setLevel(2) }
                    }
                    SwitchRow(stringResource(R.string.switch_nag), if (nagOn) stringResource(R.string.nag_sub, nag) else "", nagOn) { nag = if (it) "10" else "0" }
                    if (nagOn) MinChips(listOf(10, 15, 30), nag.toIntOrNull()) { nag = it.toString() }
                    if (level < 2) {
                        SwitchRow(stringResource(R.string.switch_escalate), if (escOn) stringResource(R.string.escalate_sub, escalate) else stringResource(R.string.escalate_off), escOn) { escalate = if (it) "30" else "0" }
                        if (escOn) MinChips(listOf(15, 30, 60, 120), escalate.toIntOrNull()) { escalate = it.toString() }
                        SwitchRow(stringResource(R.string.switch_dnd), stringResource(R.string.dnd_sub), dnd) { dnd = it }
                    } else Text(stringResource(R.string.escalate_is_alarm), color = c.mu, fontSize = 13.sp)
                    if (level == 2 || escOn || dnd) {
                        val def = stringResource(R.string.sound_app_default)
                        SettingRow(stringResource(R.string.sound_title), soundName(m.ctx, sound, def), divider = false, onClick = { soundDialog = true }) { Text("›", color = c.mu, fontSize = 22.sp) }
                        if (soundDialog) SoundDialog(sound, def, { sound = it }, allowSilent = true) { soundDialog = false }
                    }
                }
                "period" -> {
                    DateRow(stringResource(R.string.from_label), mediumDate.format(start)) { pickDate = "start" }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TimeChip("∞", end == null) { end = null }
                        listOf(7, 14, 30).forEach { n -> TimeChip(stringResource(R.string.chip_days, n), end == start.plusDays(n - 1L)) { end = start.plusDays(n - 1L) } }
                        TimeChip("…", end != null && listOf(7L, 14, 30).none { end == start.plusDays(it - 1) }) { pickDate = "end" }
                    }
                    if (end != null && endText != null) Text(pluralStringResource(R.plurals.ends_on, endText, endText, mediumDate.format(end)), color = c.mu, fontSize = 12.sp)
                }
                "note" -> InlineField("", note, { note = it }, multiline = true)
                "dose" -> {
                    InlineField(stringResource(R.string.field_dose), dose, { dose = it }, hint = stringResource(R.string.dose_hint), labelMin = 96.dp)
                    InlineField(stringResource(R.string.stock_label), stock, { stock = it.filter(Char::isDigit).take(4) }, labelMin = 96.dp, number = true)
                    InlineField(stringResource(R.string.field_stock_warn), stockWarn, { stockWarn = it.filter(Char::isDigit).take(3) }, labelMin = 96.dp, number = true)
                    InlineField(stringResource(R.string.field_pack), pack, { pack = it.filter(Char::isDigit).take(4) }, labelMin = 96.dp, number = true)
                    PackChips(m, pack.toIntOrNull()) { pack = it.toString() }
                    if (stockN != null && stockN > 0 && times.isNotEmpty() && repeat == Repeat.DAILY)
                        Text(stringResource(R.string.lasts, times.size, mediumDate.format(LocalDate.now().plusDays(stockN / times.size * (every.toLongOrNull() ?: 1L).coerceAtLeast(1)))), color = c.mu, fontSize = 12.sp)
                }
                "color" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PRESET_COLORS.forEach { p -> ColorDot(p, 28, selected = color == p) { color = p } }
                    if (color !in PRESET_COLORS) ColorDot(color, 28, selected = true) { customColor = true }
                    RainbowDot { customColor = true }
                }
                "private" -> {
                    SwitchRow(stringResource(R.string.switch_private), "", priv) { priv = it }
                    if (priv) InlineField(stringResource(R.string.alias_sub), alias, { alias = it }, labelMin = 0.dp)
                }
                else -> {
                    Seg(listOf(stringResource(R.string.seg_active), stringResource(R.string.seg_paused), stringResource(R.string.seg_archive)), status, { s ->
                        enabled = s != 2; pause = if (s == 1) pause?.takeIf { it.isAfter(LocalDate.now()) } ?: LocalDate.now().plusDays(7) else null
                    }, small = true)
                    if (status == 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PAUSE_DAYS.forEach { n -> val d = LocalDate.now().plusDays(n.toLong()); TimeChip(stringResource(R.string.chip_days, n), pause == d) { pause = d } }
                    }
                    if (status == 1) DateRow(stringResource(R.string.pause_label), mediumDate.format(pause!!)) { pickDate = "pause" }
                }
            }
        }
    }
    editTime?.let { idx ->
        TimeDialog(if (idx >= 0) times[idx] else LocalTime.of(8, 0), { t ->
            times = (if (idx >= 0) times.filterIndexed { j, _ -> j != idx } + t else times + t).distinct().sorted(); editTime = null
        }, if (idx >= 0 && times.size > 1) ({ times = times.filterIndexed { j, _ -> j != idx }; editTime = null }) else null) { editTime = null }
    }
    pickDate?.let { which ->
        DateDialog(when (which) { "start" -> start; "end" -> end ?: start; else -> pause ?: LocalDate.now() }, { d ->
            when (which) { 
                // The end never lies before the start, which would never ring: a later start moves it along.
                "start" -> { end = end?.let { if (it < d) it.plusDays(java.time.temporal.ChronoUnit.DAYS.between(start, d)) else it }; start = d; error = null }
                "end" -> end = maxOf(d, start); else -> pause = d
            }
            pickDate = null
        }) { pickDate = null }
    }
    if (newField) NameDialog(R.string.field_name, "", { n -> fields = fields + CustomField(n); newField = false }) { newField = false }
    tplDialog?.let { t ->
        var nm by remember(t.id) { mutableStateOf(t.name) }
        AlertDialog(
            onDismissRequest = { tplDialog = null }, shape = R24,
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(nm, { nm = it.take(30) }, label = { Text(stringResource(R.string.tpl_name)) }, singleLine = true, shape = R12)
                    TextButton({ m.saveTemplates(m.templates.filter { it.id != t.id }); if (tplId == t.id) tplId = null; tplDialog = null }) { Text(stringResource(R.string.btn_delete), color = c.red) }
                }
            },
            confirmButton = { TextButton({ m.saveTemplates(m.templates.map { if (it.id == t.id) it.copy(name = nm.trim()) else it }); tplDialog = null }, enabled = nm.isNotBlank()) { Text(stringResource(R.string.btn_ok)) } },
            dismissButton = { TextButton({ tplDialog = null }) { Text(stringResource(R.string.btn_cancel)) } },
        )
    }
    if (iconDialog) IconDialog(icon, { icon = it; iconDialog = false }) { iconDialog = false }
    if (customColor) CustomColorDialog(color, { color = it; customColor = false }) { customColor = false }
    if (confirmDiscard) AlertDialog(
        onDismissRequest = { confirmDiscard = false }, shape = R24,
        text = { Text(stringResource(R.string.discard_text)) },
        confirmButton = { TextButton({ confirmDiscard = false; onClose() }) { Text(stringResource(R.string.discard_yes), color = c.red) } },
        dismissButton = { TextButton({ confirmDiscard = false }) { Text(stringResource(R.string.discard_no)) } },
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        text = { Text(stringResource(R.string.delete_confirm)) },
        confirmButton = { TextButton({ m.delete(old!!.id); onClose() }) { Text(stringResource(R.string.btn_delete), color = c.red) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(R.string.btn_cancel)) } },
    )
}

