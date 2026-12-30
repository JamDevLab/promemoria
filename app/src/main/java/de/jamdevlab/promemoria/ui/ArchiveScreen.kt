package de.jamdevlab.promemoria.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.core.*
import java.time.LocalDate
import java.time.ZonedDateTime

/** Page of a finished or archived reminder: what it was and how it went. Its schedule is fixed; the pencil edits the rest. */
@Composable
fun ArchiveScreen(m: AppModel, r: Reminder, onRestart: () -> Unit, onDetails: () -> Unit, onEntries: () -> Unit = {}, onClose: () -> Unit) {
    val c = LocalPm.current
    val now = ZonedDateTime.now()
    val today = now.toLocalDate()
    val over = r.isOver(today)
    var ask by remember { mutableStateOf<Long?>(null) }
    DeleteDialog(m, ask, onDeleted = onClose) { ask = null }
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(if (over) R.string.archive_ended else R.string.seg_archive), big = false, onBack = onClose) {
            IconButton(onDetails) { MdiIcon("pencil", c.tx, desc = stringResource(R.string.edit_edit)) }
            IconButton({ if (m.prefs.confirmDelete) ask = r.id else { m.delete(r.id); onClose() } }) { MdiIcon("delete", c.red, desc = stringResource(R.string.cd_delete)) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PmCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KindTile(r.kind, r.color, 46.dp, r.icon)
                    Text(shownTitle(m, r), Modifier.padding(start = 12.dp), color = c.tx, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
            val s = Stats.summary(listOf(r), m.log, (r.past.map { it.def.startDate } + r.startDate).min(), minOf(today, r.endDate ?: today), now.zone, now)
            if (s.planned > 0) PmCard {
                Row {
                    Figure("${s.taken}/${s.planned}", R.string.csv_done, Modifier.weight(1f))
                    Figure("${s.missed}", R.string.legend_missed, Modifier.weight(1f))
                    Figure(s.adherence?.let { "$it %" } ?: "–", R.string.archive_rate, Modifier.weight(1f))
                }
            }
            if (s.planned > 0 || m.log.any { it.reminderId == r.id }) RowGroup { OptionRow("format-list-bulleted", R.string.entries_title, "", onEntries) }
            val from = mediumDate.format(r.startDate)
            val facts = listOfNotNull(
                if (r.repeat == Repeat.ONCE) stringResource(R.string.field_date_once) to from
                else stringResource(R.string.row_period) to from + " – " + (r.endDate?.let { mediumDate.format(it) } ?: stringResource(R.string.period_open)),
                stringResource(R.string.row_time) to r.times.joinToString { timeFmt.format(it) },
                stringResource(R.string.row_repeat) to repeatLabel(r.repeat),
                (stringResource(R.string.csv_dose) to r.dose).takeIf { r.dose.isNotBlank() && !m.discreet },
                (stringResource(R.string.extra_note) to r.note).takeIf { r.note.isNotBlank() && !m.discreet },
            ) + if (m.discreet) emptyList() else r.fields.filter { it.value.isNotBlank() }.map { it.name to it.value }
            PmCard {
                facts.forEachIndexed { i, (label, value) ->
                    if (i > 0) HorizontalDivider(color = c.soft)
                    Row(Modifier.fillMaxWidth()) {
                        Text(label, Modifier.padding(end = 16.dp), color = c.mu, fontSize = 14.sp)
                        Text(value, Modifier.weight(1f), color = c.tx, fontSize = 15.sp, textAlign = TextAlign.End)
                    }
                }
            }
            Text(stringResource(R.string.archive_hint), color = c.mu, fontSize = 13.sp)
        }
        PrimaryButton(stringResource(if (over) R.string.archive_again else R.string.menu_activate), {
            // A finished one needs new dates first; a merely archived one just continues.
            if (over) onRestart() else { m.save(r.copy(enabled = true, pausedUntil = null)); onClose() }
        }, Modifier.padding(16.dp, 8.dp, 16.dp, 12.dp))
    }
}

@Composable
private fun Figure(value: String, label: Int, modifier: Modifier) {
    val c = LocalPm.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = c.tx, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(label), color = c.mu, fontSize = 12.sp)
    }
}

/** The same reminder with fresh dates: same length, starting today (a one-off: tomorrow). */
internal fun Reminder.restarted(today: LocalDate): Reminder {
    val first = if (repeat == Repeat.ONCE) today.plusDays(1) else today
    return copy(startDate = first, endDate = endDate?.let { first.plusDays(java.time.temporal.ChronoUnit.DAYS.between(startDate, it)) }, pausedUntil = null, enabled = true, lastConfirmedAt = null)
}
