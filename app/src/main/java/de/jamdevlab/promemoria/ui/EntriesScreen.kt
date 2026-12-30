package de.jamdevlab.promemoria.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

private val PERIODS = listOf(0 to R.string.chip_all, 7 to R.string.seg_7d, 30 to R.string.seg_30d, 365 to R.string.seg_365d)
private val SHOWN = listOf(null to R.string.chip_all, History.Status.DONE to R.string.show_done, History.Status.SKIPPED to R.string.show_skipped,
    History.Status.MISSED to R.string.show_missed, History.Status.EXTRA to R.string.show_extra)

/** All entries, newest first, grouped by day. [only] = limited to one reminder until its chip is removed. */
@Composable
fun EntriesScreen(m: AppModel, only: Long?, onBack: () -> Unit) {
    val c = LocalPm.current
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()
    var one by remember { mutableStateOf(only) }
    var days by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<History.Status?>(null) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf<Int?>(null) }
    // Years of history take a moment, so they are put together off the main thread; null = not ready yet.
    val all by produceState<List<History.Row>?>(null, m.tick) {
        val (reminders, log) = m.reminders to m.log
        value = withContext(Dispatchers.Default) { History.rows(reminders, log, zone, ZonedDateTime.now()).asReversed() }
    }
    val q = query.trim()
    val byDay = remember(all, one, days, status, q, m.discreet, today) {
        all?.filter { h ->
            (one == null || h.reminder.id == one) &&
                (status == null || h.status == status || (status == History.Status.DONE && h.status == History.Status.EXTRA)) &&
                // "Discreet" hides names and notes, so a search must not give them away either.
                (q.isEmpty() || (if (m.discreet) listOf(h.reminder.alias) else listOf(h.entry?.title ?: h.reminder.title, h.entry?.dose ?: h.reminder.dose, h.entry?.note ?: "")).any { it.contains(q, ignoreCase = true) })
        }?.groupBy { Instant.ofEpochMilli(it.planned).atZone(zone).toLocalDate() }?.filterKeys { days == 0 || it.isAfter(today.minusDays(days.toLong())) }?.toList()
    }
    val list = rememberLazyListState()
    LaunchedEffect(one, days, status, q) { list.scrollToItem(0) }

    Column(Modifier.fillMaxSize().imePadding()) {
        Header(stringResource(R.string.entries_title), big = false, onBack = onBack) {
            IconButton({ searching = !searching; query = "" }) { MdiIcon(if (searching) "close" else "magnify", c.tx, desc = stringResource(if (searching) R.string.cd_close else R.string.search)) }
        }
        if (searching) SearchField(query) { query = it }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(16.dp, 0.dp, 16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterPill(R.string.entries_period, stringResource(PERIODS.first { it.first == days }.second), days != 0) { sheet = R.string.entries_period }
            FilterPill(R.string.entries_show, stringResource(SHOWN.first { it.first == status }.second), status != null) { sheet = R.string.entries_show }
            m.reminders.firstOrNull { it.id == one }?.let { r -> Pill(shownTitle(m, r), true, "close", stringResource(R.string.entries_clear)) { one = null } }
        }
        if (byDay?.isEmpty() == true) EmptyState("format-list-bulleted", R.string.entries_empty)
        LazyColumn(Modifier.weight(1f), list, PaddingValues(16.dp, 0.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(byDay.orEmpty(), key = { it.first.toEpochDay() }) { (day, rows) ->
                Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 6.dp)) {
                    val date = localFmt(if (day.year == today.year) "EEEdMMM" else "EEEdMMMyyyy").format(day)
                    val name = when (day) { today -> stringResource(R.string.nav_today); today.minusDays(1) -> stringResource(R.string.yesterday); else -> null }
                    Text(listOfNotNull(name, date).joinToString(" · "), Modifier.weight(1f), color = c.tx, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("${rows.size}", color = c.mu, fontSize = 12.sp)
                }
                Column(Modifier.clip(R16).background(c.card)) {
                    rows.forEachIndexed { i, h ->
                        if (i > 0) HorizontalDivider(color = c.line)
                        EntryRow(m, h.reminder, Instant.ofEpochMilli(h.planned).atZone(zone), h.entry, h.status == History.Status.EXTRA, full = true)
                    }
                }
            }
        }
    }
    sheet?.let { title ->
        EditorSheet(title, { sheet = null }) {
            if (title == R.string.entries_period) for ((n, label) in PERIODS) RadioLine(stringResource(label), n == days) { days = n; sheet = null }
            else for ((s, label) in SHOWN) RadioLine(stringResource(label), s == status) { status = s; sheet = null }
        }
    }
}

@Composable
private fun FilterPill(name: Int, value: String, on: Boolean, onClick: () -> Unit) = Pill(stringResource(name) + ": " + value, on, "chevron-down", null, onClick)

@Composable
private fun Pill(text: String, on: Boolean, icon: String, desc: String?, onClick: () -> Unit) {
    val c = LocalPm.current
    Row(Modifier.clip(CircleShape).background(if (on) c.pric else c.card).border(1.dp, if (on) c.pri else c.line, CircleShape).clickable(role = Role.Button, onClick = onClick).heightIn(min = 36.dp).padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text, Modifier.widthIn(max = 200.dp), color = if (on) c.pri else c.tx, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        MdiIcon(icon, if (on) c.pri else c.mu, 16.dp, desc = desc)
    }
}

/** One planned time with what became of it; a tap opens the entry. [full] adds the reminder's icon and the note. */
@Composable
internal fun EntryRow(m: AppModel, r: Reminder, at: ZonedDateTime, e: LogEntry?, extra: Boolean, full: Boolean = false) {
    val c = LocalPm.current
    val ms = at.toInstant().toEpochMilli()
    val missed = e == null && at.isBefore(ZonedDateTime.now())
    val late = e?.action == Action.TAKEN && e.at - ms > 15 * 60_000L
    val col = when { missed -> c.red; late -> Color(0xFFE3B15B); e?.action == Action.TAKEN -> c.pri; else -> c.mu }
    Row(Modifier.fillMaxWidth().clickable { m.entry = EntryRef(r.id, ms) }.heightIn(min = if (full) 48.dp else 42.dp).padding(horizontal = 12.dp, vertical = if (full) 6.dp else 0.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(timeFmt.format(at), Modifier.widthIn(min = if (full) 46.dp else 62.dp), color = c.mu, fontSize = 13.sp, fontWeight = FontWeight.Bold, softWrap = false)
        if (full) ReminderIcon(r.icon, r.kind, Color(r.color), 20.dp)
        Column(Modifier.weight(1f)) {
            Text(shownTitle(m, r.asOf(e)), color = c.tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (full && !m.discreet && !e?.note.isNullOrBlank()) Text(e!!.note, color = c.mu, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(when { extra -> stringResource(R.string.extra); e?.action == Action.TAKEN -> timeFmt.format(Instant.ofEpochMilli(e.at).atZone(at.zone)); e != null -> stringResource(R.string.state_skipped); missed -> stringResource(R.string.legend_missed); else -> stringResource(R.string.state_open) },
            color = col, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        MdiIcon(when { extra -> "plus"; e?.action == Action.TAKEN && !late -> "check"; late -> "clock-outline"; e != null || missed -> "close"; else -> "clock-outline" }, col, 16.dp)
    }
}
