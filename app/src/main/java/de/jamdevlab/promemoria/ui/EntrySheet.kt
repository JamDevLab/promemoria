package de.jamdevlab.promemoria.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.core.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** One planned time of a reminder; [at] null = a new extra entry. */
data class EntryRef(val id: Long, val at: Long?)

/** Shows [AppModel.entry]: answer one planned time, or correct what was logged. The plan itself is behind the pencil. */
@Composable
internal fun EntrySheet(m: AppModel, onEdit: ((Long) -> Unit)? = null) {
    val ref = m.entry ?: return
    val r = m.reminders.firstOrNull { it.id == ref.id } ?: return
    key(ref) { EntryForm(m, r, ref.at, onEdit) { m.entry = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryForm(m: AppModel, r: Reminder, scheduledAt: Long?, onEdit: ((Long) -> Unit)?, close: () -> Unit) {
    val c = LocalPm.current
    val zone = ZoneId.systemDefault()
    fun at(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone)
    val now = ZonedDateTime.now(zone)
    val e = scheduledAt?.let { m.log.answer(r.id, it) }
    val med = r.kind == Kind.MEDICATION
    val skipped = e?.action == Action.SKIPPED
    var doneAt by remember(e) { mutableStateOf(e?.at ?: scheduledAt?.let { m.pastDayTime(r, it) }) } // null = the moment it is saved
    var dose by remember(e) { mutableStateOf(r.asOf(e).dose) }
    var amount by remember(e) { mutableStateOf((e?.amount ?: 1).toString()) }
    var note by remember(e) { mutableStateOf(e?.note ?: "") }
    var pickTime by remember { mutableStateOf(false) }
    var postpone by remember { mutableStateOf(false) }
    fun fill(x: LogEntry) = x.copy(at = doneAt ?: x.at, dose = dose.trim(), amount = amount.toIntOrNull() ?: 1, note = note.trim())

    val shownAt = doneAt?.let(::at) ?: now
    if (pickTime) TimeDialog(shownAt.toLocalTime(), {
        // "X hours after" has no fixed day, so there the picked time is simply the latest one that has passed.
        val planned = scheduledAt?.takeIf { e?.extra != true && r.afterConfirmHours == 0 }?.let(::at)
        doneAt = Schedule.doneAt(planned?.toLocalDate() ?: shownAt.toLocalDate(), it, planned, now).toInstant().toEpochMilli()
        pickTime = false
    }, null) { pickTime = false }
    if (postpone && scheduledAt != null) PostponeDialog(maxOf(at(scheduledAt), now), { m.postpone(r.id, scheduledAt, it); close() }) { postpone = false }

    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card) {
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KindTile(r.kind, r.color, 40.dp, r.icon)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(shownTitle(m, r.asOf(e)), color = c.tx, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    val snoozed = m.pending.firstOrNull { it.reminderId == r.id && it.scheduledAt == scheduledAt && it.snoozedUntil > System.currentTimeMillis() }?.snoozedUntil
                    Text(listOfNotNull(
                        if (scheduledAt == null) stringResource(R.string.extra_title) else localFmt("EEEdMMM").format(at(scheduledAt)) + " · " + timeFmt.format(at(scheduledAt)),
                        when { e?.extra == true -> stringResource(R.string.extra); skipped -> stringResource(R.string.state_skipped); e == null && snoozed != null -> stringResource(R.string.state_snoozed, timeFmt.format(at(snoozed))); else -> null },
                    ).joinToString(" · "), color = c.mu, fontSize = 13.sp)
                }
                if (onEdit != null) IconButton({ close(); onEdit(r.id) }) { MdiIcon("pencil", c.pri, 22.dp, desc = stringResource(R.string.edit_edit)) }
            }
            if (scheduledAt == null) Text(stringResource(R.string.extra_text), color = c.mu, fontSize = 13.sp)
            if (r.note.isNotBlank() && !m.discreet) Text(r.note, color = c.tx, fontSize = 14.sp)
            if (!skipped) {
                val day = if (shownAt.toLocalDate() == (scheduledAt?.let(::at) ?: now).toLocalDate()) "" else localFmt("EEEdMMM").format(shownAt) + " · "
                DateRow(stringResource(if (med) R.string.entry_taken_at else R.string.csv_done_at), day + timeFmt.format(shownAt)) { pickTime = true }
                if (med && !m.discreet) InlineField(stringResource(R.string.field_dose), dose, { dose = it.take(30) }, hint = stringResource(R.string.dose_hint))
                if (r.stock != null) StepRow(stringResource(R.string.entry_amount), stringResource(R.string.entry_amount_sub, r.stock), amount, { amount = it }, 1)
            }
            if (!m.discreet) InlineField(stringResource(R.string.extra_note), note, { note = it.take(200) }, multiline = true)
            Spacer(Modifier.height(2.dp))
            when {
                scheduledAt == null -> PrimaryButton(stringResource(R.string.extra_yes), { m.logExtra(r.id, doneAt ?: System.currentTimeMillis(), ::fill); close() })
                e == null -> {
                    PrimaryButton(stringResource(if (med) R.string.action_taken else R.string.action_done), { m.answer(r.id, Action.TAKEN, scheduledAt, ::fill); close() })
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SoftButton(stringResource(R.string.action_skip), Modifier.weight(1f)) { m.answer(r.id, Action.SKIPPED, scheduledAt) { it.copy(note = note.trim()) }; close() }
                        if (at(scheduledAt).toLocalDate() == now.toLocalDate() || r.afterConfirmHours > 0) SoftButton(stringResource(R.string.entry_postpone), Modifier.weight(1f)) { postpone = true }
                    }
                }
                else -> {
                    PrimaryButton(stringResource(R.string.btn_save), { m.editEntry(e, fill(e)); close() })
                    SoftButton(stringResource(if (e.extra) R.string.entry_delete else R.string.entry_reopen), Modifier.fillMaxWidth(), if (e.extra) c.red else c.tx) { m.unanswer(r.id, e.scheduledAt); close() }
                }
            }
        }
    }
}

@Composable
private fun SoftButton(text: String, modifier: Modifier, color: Color = LocalPm.current.tx, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clip(R16).background(LocalPm.current.soft).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

private val POSTPONE_MINUTES = listOf(30, 60, 120)

/** Counts from [base]: now, or the planned time when that is still ahead. */
@Composable
private fun PostponeDialog(base: ZonedDateTime, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    var other by remember { mutableStateOf(false) }
    if (other) return TimeDialog(base.plusHours(1).toLocalTime(), {
        val t = LocalDate.now(base.zone).atTime(it).atZone(base.zone)
        onPick((if (t.isAfter(ZonedDateTime.now(base.zone))) t else t.plusDays(1)).toInstant().toEpochMilli())
    }, null, onDismiss)
    AlertDialog(onDismissRequest = onDismiss, shape = R24,
        title = { Text(stringResource(R.string.postpone_title)) },
        text = {
            Column {
                for (n in POSTPONE_MINUTES) base.plusMinutes(n.toLong()).let { t ->
                    TextButton({ onPick(t.toInstant().toEpochMilli()) }) { Text(stringResource(R.string.action_snooze, n) + " · " + timeFmt.format(t), fontSize = 16.sp) }
                }
                TextButton({ other = true }) { Text(stringResource(R.string.postpone_other), fontSize = 16.sp) }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.btn_cancel)) } })
}
