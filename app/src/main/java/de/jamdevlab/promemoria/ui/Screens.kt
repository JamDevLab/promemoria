package de.jamdevlab.promemoria.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import de.jamdevlab.promemoria.system.SNOOZE_MINUTES
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.data.Prefs
import de.jamdevlab.promemoria.core.*
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** Locale-aware pattern from a skeleton, so English does not get German-style dates. */
fun localFmt(skeleton: String): DateTimeFormatter =
    DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton), Locale.getDefault())


/** Shown instead of the real title while "discreet" is on. */
@Composable
fun shownTitle(m: AppModel, r: Reminder): String =
    if (m.discreet) r.alias.ifBlank { stringResource(R.string.neutral_title) } else r.title

@Composable
fun repeatLabel(r: Repeat) = stringResource(when (r) {
    Repeat.ONCE -> R.string.rep_once
    Repeat.DAILY -> R.string.rep_daily
    Repeat.WEEKDAYS -> R.string.rep_weekdays
    Repeat.MONTHLY -> R.string.rep_monthly
    Repeat.YEARLY -> R.string.rep_yearly
})

@Composable
private fun Banner(text: String, onClick: (() -> Unit)?) {
    val c = LocalPm.current
    Text(text, Modifier.padding(16.dp, 4.dp).fillMaxWidth().clip(R12).background(c.redc).let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(12.dp), color = c.red, fontSize = 13.sp)
}

private data class Occ(val r: Reminder, val at: ZonedDateTime, val entry: LogEntry?, val extra: Boolean = false)

@Composable
fun TodayScreen(m: AppModel, onSettings: () -> Unit, onEdit: (Long) -> Unit) {
    val c = LocalPm.current
    val zone = ZoneId.systemDefault()
    val now = ZonedDateTime.now()
    val today = now.toLocalDate()
    var sel by remember(today) { mutableStateOf(today) } // a new day starts on today again
    val week = (-3L..3L).map { today.plusDays(it) }
    val active = m.reminders.filter { it.enabled }
    val all = active.flatMap { r -> Stats.planned(r, m.log, sel, zone).map { at -> Occ(r, at, m.log.answer(r.id, at.toInstant().toEpochMilli())) } }.sortedBy { it.at }
    val open = all.filter { it.entry == null }
    val done = all.filter { it.entry != null }
    // Done on top of the plan: own section, not counted in the ring.
    val extras = active.flatMap { r -> Stats.extras(r, m.log, sel, zone).map { e -> Occ(r, Instant.ofEpochMilli(e.scheduledAt).atZone(zone), e, extra = true) } }.sortedBy { it.at }
    var openId by remember { mutableStateOf<Long?>(null) }
    var showDone by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp, 16.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.nav_today), color = c.tx, fontWeight = FontWeight.Bold, fontSize = 24.sp)
            Text(localFmt("EEEdMMM").format(today), Modifier.padding(start = 8.dp).weight(1f), color = c.mu, fontSize = 13.sp)
            if (extras.isNotEmpty()) Text(stringResource(R.string.extra_n, extras.size), Modifier.padding(end = 8.dp), color = c.pri, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            if (all.isNotEmpty()) ProgressRing(done.size, all.size)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            for (d in week) {
                val on = d == sel
                val day = Stats.day(active, m.log, d, zone, now)
                val dayBg by animateColorAsState(if (on) c.pri else c.pri.copy(alpha = 0f), label = "day")
                Column(Modifier.weight(1f).clickable { sel = d }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).removeSuffix("."), color = c.mu, fontSize = 12.sp)
                    Box(Modifier.padding(top = 4.dp).size(32.dp).clip(CircleShape).background(dayBg), contentAlignment = Alignment.Center) {
                        Text("${d.dayOfMonth}", color = if (on) (if (c.dark) c.bg else Color.White) else c.tx, fontSize = with(LocalDensity.current) { 14.dp.toSp() }, lineHeight = with(LocalDensity.current) { 16.dp.toSp() }, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                    }
                    Box(Modifier.padding(top = 2.dp).size(5.dp).clip(CircleShape).background(when (day) {
                        Stats.Day.ALL -> c.pri; Stats.Day.PARTIAL -> Color(0xFFB7791F); Stats.Day.MISSED -> c.red; Stats.Day.NONE -> Color.Transparent
                    }))
                }
            }
        }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        m.tick
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        val notifOk = android.os.Build.VERSION.SDK_INT < 33 || androidx.core.content.ContextCompat.checkSelfPermission(ctx, "android.permission.POST_NOTIFICATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!m.scheduler.canExact() || !notifOk || !nm.areNotificationsEnabled()) Banner(stringResource(R.string.perm_banner), onSettings)
        if (android.os.Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) Banner(stringResource(R.string.fullscreen_banner)) {
            ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, android.net.Uri.parse("package:" + ctx.packageName)))
        }
        de.jamdevlab.promemoria.data.Store.corruptFile?.let { Banner(stringResource(R.string.corrupt_warn, it), null) }
        if (all.isEmpty() && extras.isEmpty()) {
            val first = m.reminders.isEmpty()
            EmptyState("calendar-today", if (first) R.string.empty_first else R.string.today_empty, if (first) R.string.empty_first_hint else null)
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((time, group) in open.groupBy { it.at.toLocalTime() }) {
                val overdue = sel == today && group.any { Schedule.state(it.at, now, null) == Schedule.State.OVERDUE }
                item(key = "g-$time") {
                    val t = timeFmt.format(time)
                    Column(Modifier.animateItem()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (overdue) stringResource(R.string.group_overdue, t) else t, Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp).weight(1f),
                                color = if (overdue) c.red else c.pri, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            if (group.size > 1 && !sel.isAfter(today)) Text(stringResource(R.string.all_done), Modifier.clip(R12).clickable {
                                for (o in group) m.answer(o.r.id, Action.TAKEN, o.at.toInstant().toEpochMilli())
                            }.padding(8.dp, 6.dp), color = if (overdue) c.red else c.pri, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        // One card per time: identical times share a single card with dividers.
                        Column(Modifier.clip(R16).background(if (overdue) c.redc else c.card).animateContentSize()) {
                            group.forEachIndexed { i, o ->
                                if (i > 0) HorizontalDivider(color = c.line)
                                SwipeRow(m, o.r, openId, { openId = it }, null, onDone = { m.answer(o.r.id, Action.TAKEN, o.at.toInstant().toEpochMilli()) }, onEdit = { onEdit(o.r.id) }) { OccurrenceRow(m, o, now, sel == today) }
                            }
                        }
                    }
                }
            }
            if (extras.isNotEmpty()) item(key = "extras") {
                Column(Modifier.animateItem()) {
                    Text(stringResource(R.string.extra_section), Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp), color = c.pri, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Column(Modifier.clip(R16).background(c.card).animateContentSize()) {
                        extras.forEachIndexed { i, o ->
                            if (i > 0) HorizontalDivider(color = c.line)
                            SwipeRow(m, o.r, openId, { openId = it }, null, onDone = null, onEdit = { onEdit(o.r.id) }, onUndo = { m.unanswer(o.r.id, o.at.toInstant().toEpochMilli()) }) { OccurrenceRow(m, o, now, sel == today) }
                        }
                    }
                }
            }
            // Done rows fold away so open ones stay on top; with nothing open they are shown anyway.
            if (done.isNotEmpty() && open.isNotEmpty()) item(key = "done") {
                Row(Modifier.animateItem().fillMaxWidth().padding(top = 8.dp).clip(R12).clickable { showDone = !showDone }.heightIn(min = 40.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.done_section, done.size), Modifier.weight(1f), color = c.mu, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    MdiIcon(if (showDone) "chevron-up" else "chevron-down", c.mu, 18.dp)
                }
            }
            if (showDone || open.isEmpty()) for (o in done) item(key = "d-${o.r.id}-${o.at.toInstant().toEpochMilli()}") {
                Column(Modifier.animateItem()) {
                Text(timeFmt.format(o.at), Modifier.padding(top = 8.dp, bottom = 4.dp), color = c.mu, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                SwipeRow(m, o.r, openId, { openId = it }, null, Modifier.clip(R16), onDone = null, onEdit = { onEdit(o.r.id) }, onUndo = { m.unanswer(o.r.id, o.at.toInstant().toEpochMilli()) }) { OccurrenceRow(m, o, now, sel == today) }
                }
            }
            item(key = "end") { Spacer(Modifier.fillParentMaxHeight(0.5f)) }
        }
    }
}

@Composable
private fun ProgressRing(done: Int, total: Int) {
    val c = LocalPm.current
    var target by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(done, total) { target = done.toFloat() / total } // starts at 0, so the ring fills on every visit
    val frac by androidx.compose.animation.core.animateFloatAsState(target, androidx.compose.animation.core.tween(700), label = "ring")
    // A small bounce when the last one of the day is ticked.
    val pop = remember { Animatable(1f) }
    var before by remember { mutableIntStateOf(done) }
    LaunchedEffect(done) { if (done == total && before < total) { pop.animateTo(1.2f, tween(160)); pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }; before = done }
    Box(Modifier.size(40.dp).scale(pop.value), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 4.dp.toPx(); val inset = w / 2
            val sz = Size(size.width - w, size.height - w)
            drawArc(c.soft, 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(w))
            drawArc(c.pri, -90f, 360f * frac, false, Offset(inset, inset), sz, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text("$done/$total", color = c.tx, fontSize = with(LocalDensity.current) { 11.dp.toSp() }, lineHeight = with(LocalDensity.current) { 13.dp.toSp() }, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun OccurrenceRow(m: AppModel, o: Occ, now: ZonedDateTime, isToday: Boolean) {
    val c = LocalPm.current
    val r = o.r
    val ms = o.at.toInstant().toEpochMilli()
    val st = Schedule.state(o.at, now, o.entry)
    val snoozedUntil = m.pending.firstOrNull { it.reminderId == r.id && it.scheduledAt == ms && it.snoozedUntil > System.currentTimeMillis() }?.snoozedUntil
    val overdue = st == Schedule.State.OVERDUE && isToday && snoozedUntil == null
    val finished = o.entry != null
    val shownTitle0 = shownTitle(m, r.asOf(o.entry))
    Row(
        Modifier.fillMaxWidth().pressClick { m.entry = EntryRef(r.id, ms) }.background(if (overdue) c.redc else c.card).padding(horizontal = 14.dp, vertical = 10.dp).alpha(if (finished && !o.extra) 0.6f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KindTile(r.kind, r.color, 36.dp, r.icon)
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(shownTitle0, Modifier.weight(1f, fill = false), color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (finished && !o.extra) TextDecoration.LineThrough else null)
                if (r.isPrivate) MdiIcon("lock", c.mu, 13.dp, Modifier.padding(start = 6.dp))
            }
            val sub = when (st) {
                Schedule.State.TAKEN -> stringResource(if (r.kind == Kind.MEDICATION) R.string.state_taken else R.string.state_done, timeFmt.format(Instant.ofEpochMilli(o.entry!!.at).atZone(o.at.zone)))
                Schedule.State.SKIPPED -> stringResource(R.string.state_skipped)
                else -> if (snoozedUntil != null) stringResource(R.string.state_snoozed, timeFmt.format(Instant.ofEpochMilli(snoozedUntil).atZone(o.at.zone))) else listOfNotNull(r.dose.takeIf { it.isNotBlank() && !m.discreet }, r.ageIn(o.at.year)?.takeIf { !m.discreet }?.let { stringResource(R.string.age_turns, it) }, repeatLabel(r.repeat).lowercase()).joinToString(" · ")
            }
            val logged = o.entry?.note?.takeIf { it.isNotEmpty() && !m.discreet }
            Text(listOfNotNull(sub, logged).joinToString(" · "), color = c.mu, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (overdue) {
            Box(Modifier.padding(end = 4.dp).heightIn(min = 40.dp).clip(R12).border(1.5.dp, c.red, R12).clickable { m.snooze(r.id, ms, SNOOZE_MINUTES) }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Text("+$SNOOZE_MINUTES", color = c.red, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
        // Square check box inside a 48dp touch area; tapping a ticked box takes the answer back.
        var ticked by remember(o.entry) { mutableStateOf(o.entry?.action == Action.TAKEN) } // set by the tap, so the mark is drawn before the row moves
        val fill by animateColorAsState(if (ticked) c.pri else c.pri.copy(alpha = 0f), label = "box")
        val mark by animateFloatAsState(if (ticked) 1f else 0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "mark")
        val haptic = LocalHapticFeedback.current
        Box(Modifier.size(48.dp).toggleable(finished || ticked, role = Role.Checkbox, onValueChange = {
            if (finished) m.unanswer(r.id, ms) else if (!ticked) { ticked = true; haptic.performHapticFeedback(HapticFeedbackType.LongPress); m.tickOff(r.id, ms) }
        }).semantics { contentDescription = shownTitle0 }, contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(fill)
                    .border(2.dp, if (ticked) c.pri else if (overdue) c.red else c.mu.copy(alpha = 0.6f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) { if (mark > 0f) Box(Modifier.scale(mark)) { CheckMark(if (c.dark) c.bg else Color.White) } }
        }
    }
}

internal fun Reminder.isPaused(today: LocalDate) = pausedUntil?.isAfter(today) ?: false
/** Finished by its dates: switching it on again needs new ones. */
internal fun Reminder.isOver(today: LocalDate) = (endDate?.isBefore(today) ?: false) || (repeat == Repeat.ONCE && startDate.isBefore(today))
internal fun Reminder.isArchived(today: LocalDate) = !enabled || isOver(today)

@Composable
fun AllScreen(m: AppModel, onStock: () -> Unit, onEdit: (Long) -> Unit) {
    val c = LocalPm.current
    var chip by remember { mutableIntStateOf(m.prefs.allKind) }
    // Status filters are multi-select; paused/archived rows stay visible but dimmed.
    var showActive by remember { mutableStateOf(m.prefs.showActive) }
    var showPaused by remember { mutableStateOf(m.prefs.showPaused) }
    var showArchive by remember { mutableStateOf(m.prefs.showArchive) }
    var openId by remember { mutableStateOf<Long?>(null) }
    var delId by remember { mutableStateOf<Long?>(null) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val now = ZonedDateTime.now()
    val today = now.toLocalDate()
    fun paused(r: Reminder) = r.isPaused(today)
    fun archived(r: Reminder) = r.isArchived(today)
    val list = m.reminders.filter {
        (!searching || query.isBlank() || listOf(it.title, it.alias, it.note, it.dose).any { s -> s.contains(query.trim(), ignoreCase = true) }) &&
            (chip == 0 || (chip == 1) == (it.kind == Kind.MEDICATION)) &&
            when { archived(it) -> showArchive; paused(it) -> showPaused; else -> showActive }
    }.sortedWith(compareBy<Reminder> { archived(it) }.thenBy { paused(it) })
    @Composable
    fun FilterChip(label: String, on: Boolean, click: () -> Unit) {
        Box(Modifier.clip(CircleShape).background(if (on) c.pric else c.card).border(1.dp, if (on) c.pri else c.line, CircleShape).clickable { click() }.heightIn(min = 32.dp).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
            Text(label, color = if (on) c.pri else c.tx, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.nav_all), trailing = {
            IconButton(onStock) { MdiIcon("pill", c.tx, desc = stringResource(R.string.stock_title)) }
            IconButton({ searching = !searching; query = "" }) { MdiIcon(if (searching) "close" else "magnify", c.tx, desc = stringResource(if (searching) R.string.cd_close else R.string.search)) }
        })
        if (searching) SearchField(query) { query = it }
        Row(Modifier.padding(16.dp, 0.dp, 16.dp, 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(R.string.chip_all, R.string.chip_med, R.string.chip_task).forEachIndexed { i, label ->
                val n = m.reminders.count { i == 0 || (i == 1) == (it.kind == Kind.MEDICATION) }
                FilterChip(stringResource(label) + " $n", chip == i) { chip = i; m.prefs.allKind = i }
            }
        }
        Row(Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(stringResource(R.string.seg_active), showActive) { showActive = !showActive; m.prefs.showActive = showActive }
            FilterChip(stringResource(R.string.seg_paused), showPaused) { showPaused = !showPaused; m.prefs.showPaused = showPaused }
            FilterChip(stringResource(R.string.seg_archive), showArchive) { showArchive = !showArchive; m.prefs.showArchive = showArchive }
        }
        DeleteDialog(m, delId) { delId = null }
        if (list.isEmpty()) {
            val first = m.reminders.isEmpty()
            EmptyState("format-list-bulleted", if (first) R.string.empty_first else R.string.all_empty, if (first) R.string.empty_first_hint else null)
        }
        LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            run {
                val group = list
                items(group.size, key = { group[it].id }) { i ->
                    val r = group[i]
                    SwipeRow(m, r, openId, { openId = it }, { delId = r.id }, Modifier.animateItem().clip(R16)) {
                    Row(Modifier.fillMaxWidth().pressClick { onEdit(r.id) }.background(c.card).padding(horizontal = 14.dp, vertical = 10.dp).alpha(if (archived(r) || paused(r)) 0.7f else 1f), verticalAlignment = Alignment.CenterVertically) {
                        KindTile(r.kind, r.color, 36.dp, r.icon)
                        Column(Modifier.padding(horizontal = 12.dp).weight(1f)) {
                            Text(shownTitle(m, r), color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val parts = mutableListOf(repeatLabel(r.repeat).lowercase() + " " + r.times.joinToString(", ") { timeFmt.format(it) })
                            Schedule.next(r, now)?.let { r.ageIn(it.year) }?.let { parts += stringResource(R.string.age_turns, it) }
                            Schedule.daysOfStock(r)?.let { parts += stringResource(R.string.left_n, r.stock ?: it) }
                            Text(parts.joinToString(" · "), color = c.mu, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val next = Schedule.next(r, now)
                        val label = when {
                            paused(r) -> stringResource(R.string.until_short, localFmt("ddMM").format(r.pausedUntil))
                            next == null -> ""
                            next.toLocalDate() == today -> stringResource(R.string.next_today) + " " + timeFmt.format(next)
                            next.toLocalDate() == today.plusDays(1) -> stringResource(R.string.next_tomorrow) + " " + timeFmt.format(next)
                            else -> localFmt("ddMM").format(next) + " " + timeFmt.format(next)
                        }
                        Text(label, Modifier.padding(end = 4.dp), color = if (!archived(r) && !paused(r)) c.pri else c.mu, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (archived(r)) Box(Modifier.size(40.dp).clip(CircleShape).clickable { if (r.isOver(today)) onEdit(r.id) else m.save(r.copy(enabled = true, pausedUntil = null)) }, contentAlignment = Alignment.Center) { MdiIcon("restore", c.pri, 22.dp, desc = stringResource(R.string.menu_activate)) }
                        else if (paused(r)) MdiIcon("pause-circle-outline", Color(0xFFE3B15B), 22.dp, Modifier.padding(start = 2.dp))
                    }
                    }
                }
            }
            item(key = "end") { Spacer(Modifier.fillParentMaxHeight(0.5f)) }
        }
    }
}

@Composable
internal fun SearchField(query: String, onChange: (String) -> Unit) {
    val c = LocalPm.current
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.foundation.text.BasicTextField(query, onChange, Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp).fillMaxWidth().clip(R12).background(c.soft).padding(12.dp).focusRequester(focus),
        singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = c.tx, fontSize = 16.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(c.pri),
        decorationBox = { inner -> if (query.isEmpty()) Text(stringResource(R.string.search), color = c.mu, fontSize = 16.sp); inner() })
    LaunchedEffect(Unit) { focus.requestFocus() }
}
