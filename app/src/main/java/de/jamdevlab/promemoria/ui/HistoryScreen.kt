package de.jamdevlab.promemoria.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.animation.*
import androidx.compose.ui.platform.LocalDensity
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


@Composable
fun HistoryScreen(m: AppModel, onEntries: (Long?) -> Unit = {}) {
    val c = LocalPm.current
    var range by remember { mutableIntStateOf(1) }
    val zone = ZoneId.systemDefault()
    val now = ZonedDateTime.now()
    val today = now.toLocalDate()
    var med by remember { mutableStateOf<Long?>(null) }
    val active = m.reminders.filter { (it.enabled || it.past.isNotEmpty() || m.log.any { e -> e.reminderId == it.id }) && (med == null || it.id == med) }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    val from = when (range) { 0 -> today.minusDays(6); 1 -> today.minusDays(29); else -> month.atDay(1) }
    val to = if (range == 2) minOf(today, month.atEndOfMonth()) else today
    val len = maxOf(1, java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1)
    val s = Stats.summary(active, m.log, from, to, zone, now)
    val prev = Stats.summary(active, m.log, from.minusDays(len), from.minusDays(1), zone, now)
    val streak = Stats.streak(active, m.log, today, zone, now)
    var sel by remember { mutableStateOf(today) }
    var showAll by remember { mutableStateOf(false) }
    if (m.reminders.isEmpty()) {
        Column(Modifier.fillMaxSize()) { Header(stringResource(R.string.nav_history)); EmptyState("chart-bar", R.string.hist_empty, R.string.hist_none_hint) }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.nav_history)) {
            IconButton({ onEntries(med) }) { MdiIcon("format-list-bulleted", c.tx, desc = stringResource(R.string.entries_title)) }
        }
        Seg(listOf(stringResource(R.string.seg_7d), stringResource(R.string.seg_30d), stringResource(R.string.seg_month)), range, { range = it; if (it != 2) { month = YearMonth.from(today); sel = today } }, Modifier.padding(horizontal = 16.dp))
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(s.adherence?.let { "$it %" } ?: "–", when (range) { 0 -> stringResource(R.string.seg_7d); 1 -> stringResource(R.string.seg_30d); else -> DateTimeFormatter.ofPattern("LLLL", Locale.getDefault()).format(month.atDay(1)) }, Modifier.weight(1f)) { MdiIcon("check", c.pri, 16.dp) }
                Tile("$streak", stringResource(R.string.tile_streak_sub), Modifier.weight(1f)) { MdiIcon("fire", Color(0xFFE3B15B), 16.dp) }
                Tile(s.avgDelayMin?.toString() ?: "–", stringResource(R.string.tile_delay), Modifier.weight(1f), s.avgDelayMin?.let { stringResource(R.string.tile_delay_unit) } ?: "") { MdiIcon("clock-outline", c.mu, 16.dp) }
            }
            PmCard {
                MonthHeader(month, today) { month = it; range = 2; sel = if (it > YearMonth.from(today)) it.atDay(1) else minOf(today, it.atEndOfMonth()); showAll = false }
                Row { for (d in DayOfWeek_Mon_Sun) Text(d.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2), Modifier.weight(1f), color = c.mu, fontSize = 12.sp, textAlign = TextAlign.Center) }
                AnimatedContent(month, label = "month", transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally { it / 3 * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 * dir } + fadeOut())
                }) { shown -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val lead = shown.atDay(1).dayOfWeek.value - 1
                val cells = List(lead) { null } + (1..shown.lengthOfMonth()).map { shown.atDay(it) }
                for (week in cells.chunked(7)) {
                    Row {
                        for (i in 0 until 7) {
                            val d = week.getOrNull(i)
                            val planned = if (d != null && d.isAfter(today)) active.sumOf { r -> Stats.occurrences(r, m.log, d, zone).size } else 0
                            val st = if (d != null && !d.isAfter(today)) Stats.day(active, m.log, d, zone, now) else Stats.Day.NONE
                            val tint = when (st) { Stats.Day.ALL -> c.pri.copy(alpha = 0.2f); Stats.Day.PARTIAL -> Color(0xFFB7791F).copy(alpha = 0.25f); Stats.Day.MISSED -> c.red.copy(alpha = 0.2f); Stats.Day.NONE -> Color.Transparent }
                            Column(Modifier.weight(1f).padding(vertical = 2.dp).clip(R12).background(tint).then(if (d == sel) Modifier.border(2.dp, c.pri, R12) else Modifier).then(if (d != null) Modifier.clickable { sel = d; showAll = false } else Modifier).padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(d?.dayOfMonth?.toString() ?: " ", color = if (d != null && d.isAfter(today)) c.mu else c.tx, fontSize = 14.sp, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal)
                                if (planned > 0) Row(Modifier.height(5.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) { repeat(minOf(planned, 3)) { Box(Modifier.size(5.dp).clip(CircleShape).background(c.pri)) } }
                            }
                        }
                    }
                }
                } }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center) {
                    Legend(c.pri, R.string.legend_all); Legend(Color(0xFFB7791F), R.string.legend_part); Legend(c.red, R.string.legend_missed); Legend(c.mu, R.string.legend_planned)
                }
            }
            val meds = m.reminders.filter { (it.enabled && it.kind == Kind.MEDICATION) || it.id == med }
            if (meds.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (r in listOf<Reminder?>(null) + meds) {
                    val on = med == r?.id
                    Row(Modifier.clip(CircleShape).background(if (on) c.pric else c.card).border(1.5.dp, if (on) c.pri else Color.Transparent, CircleShape).clickable { med = r?.id; showAll = false }.heightIn(min = 30.dp).padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (r != null) MdiIcon(if (r.kind == Kind.MEDICATION) "pill" else "flag", if (on) c.pri else c.mu, 15.dp)
                        Text(if (r == null) stringResource(R.string.chip_all) else shownTitle(m, r), color = if (on) c.pri else c.mu, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
            WeekDots(m, active, today, zone, now) { med = if (med == it) null else it; showAll = false }
            // Day detail: tap a day in the calendar; long days are cut to 3 rows.
            val planned = active.flatMap { r -> Stats.occurrences(r, m.log, sel, zone).map { at -> r to at } }
            val extras = active.flatMap { r -> Stats.extras(r, m.log, sel, zone).map { e -> r to Instant.ofEpochMilli(e.scheduledAt).atZone(zone) } }
            val rows = (planned + extras).sortedBy { it.second }
            if (rows.isNotEmpty()) {
                val done = planned.count { (r, at) -> m.log.answer(r.id, at.toInstant().toEpochMilli())?.action == Action.TAKEN }
                Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.Bottom) {
                    Text(localFmt("EEEEdMMMM").format(sel), Modifier.weight(1f), color = c.tx, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(listOfNotNull(
                        if (sel.isAfter(today)) stringResource(R.string.day_planned, planned.size) else if (planned.isEmpty()) null else stringResource(R.string.day_of, done, planned.size),
                        if (extras.isEmpty()) null else stringResource(R.string.extra_n, extras.size)).joinToString(" · "), color = c.mu, fontSize = 12.sp)
                }
                Column(Modifier.clip(R16).background(c.card)) {
                    for ((k, row) in (if (showAll) rows else rows.take(3)).withIndex()) {
                        val (r, at) = row
                        val e = m.log.answer(r.id, at.toInstant().toEpochMilli())
                        if (k > 0) HorizontalDivider(color = c.line)
                        EntryRow(m, r, at, e, row in extras)
                    }
                    if (rows.size > 3) {
                        HorizontalDivider(color = c.line)
                        Row(Modifier.fillMaxWidth().clickable { showAll = !showAll }.heightIn(min = 38.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Text(stringResource(if (showAll) R.string.less else R.string.more_n, rows.size - 3), color = c.pri, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            MdiIcon(if (showAll) "chevron-up" else "chevron-down", c.pri, 16.dp)
                        }
                    }
                }
            }
        }
    }
}

/** One row per reminder with a dot per day of the last week, so gaps in a habit show at a glance. A tap filters the page to it. */
@Composable
private fun WeekDots(m: AppModel, reminders: List<Reminder>, today: LocalDate, zone: ZoneId, now: ZonedDateTime, onPick: (Long) -> Unit) {
    val c = LocalPm.current
    val days = (6L downTo 0L).map { today.minusDays(it) }
    val rows = reminders.map { r -> r to days.map { Stats.day(listOf(r), m.log, it, zone, now) } }.filter { (r, d) -> d.any { it != Stats.Day.NONE } || days.any { Stats.extras(r, m.log, it, zone).isNotEmpty() } }
    // With several times a day one mark hides how many were done, so an incomplete day shows "1/2".
    fun count(r: Reminder, d: LocalDate): String? {
        val all = Stats.occurrences(r, m.log, d, zone)
        val done = all.count { m.log.answer(r.id, it.toInstant().toEpochMilli())?.action == Action.TAKEN }
        return "$done/${all.size}".takeIf { done in 1 until all.size }
    }
    if (rows.isEmpty()) return
    PmCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.last_7_days), Modifier.weight(1f), color = c.tx, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            for (d in days) Text(d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2), Modifier.width(26.dp), color = if (d == today) c.pri else c.mu, fontSize = 11.sp, textAlign = TextAlign.Center)
        }
        for ((r, st) in rows) {
            Row(Modifier.fillMaxWidth().clip(R12).clickable { onPick(r.id) }.heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(shownTitle(m, r), Modifier.weight(1f), color = c.tx, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                for ((i, s) in st.withIndex()) Column(Modifier.width(26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val col = when (s) { Stats.Day.ALL -> c.pri; Stats.Day.PARTIAL -> Color(0xFFB7791F); Stats.Day.MISSED -> c.red; Stats.Day.NONE -> c.line }
                    val part = count(r, days[i])
                    val fixed = with(LocalDensity.current) { 11.dp.toSp() }
                    if (part != null) Box(Modifier.size(24.dp, 18.dp).clip(CircleShape).background(col), contentAlignment = Alignment.Center) {
                        Text(part, color = if (c.dark) c.bg else Color.White, fontSize = fixed, lineHeight = fixed, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    } else Box(Modifier.size(if (s == Stats.Day.NONE) 6.dp else 18.dp).clip(CircleShape).background(col), contentAlignment = Alignment.Center) {
                        // Icon besides colour, so the state is readable without telling colours apart.
                        if (s != Stats.Day.NONE) MdiIcon(when (s) { Stats.Day.ALL -> "check"; Stats.Day.MISSED -> "close"; else -> "minus" }, if (c.dark) c.bg else Color.White, 12.dp)
                    }
                    val more = Stats.extras(r, m.log, days[i], zone).size
                    if (more > 0) Text("+$more", color = c.pri, fontSize = fixed, lineHeight = fixed, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private val DayOfWeek_Mon_Sun = java.time.DayOfWeek.entries

@Composable
private fun Tile(value: String, label: String, modifier: Modifier, unit: String = "", icon: @Composable () -> Unit) {
    val c = LocalPm.current
    Column(modifier.clip(R16).background(c.card).padding(10.dp, 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon()
            Row(Modifier.padding(start = 6.dp)) {
                Text(value, Modifier.alignByBaseline(), color = c.tx, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (unit.isNotEmpty()) Text(unit, Modifier.padding(start = 3.dp).alignByBaseline(), color = c.mu, fontSize = 12.sp, maxLines = 1)
            }
        }
        Text(label, color = c.mu, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Legend(color: Color, label: Int) {
    Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(stringResource(label), Modifier.padding(start = 4.dp), color = color, fontSize = 12.sp)
    }
}
