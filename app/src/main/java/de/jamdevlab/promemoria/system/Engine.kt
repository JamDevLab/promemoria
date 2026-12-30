package de.jamdevlab.promemoria.system

import android.app.NotificationManager
import android.content.Context
import de.jamdevlab.promemoria.core.Action
import de.jamdevlab.promemoria.core.LogEntry
import de.jamdevlab.promemoria.core.Pending
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.core.Repeat
import de.jamdevlab.promemoria.core.Schedule
import de.jamdevlab.promemoria.core.Stats
import de.jamdevlab.promemoria.core.answer
import de.jamdevlab.promemoria.data.Prefs
import de.jamdevlab.promemoria.data.Store
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** What happens when an alarm fires, is nagged, snoozed or answered. Used by receivers and screens. */
object Engine {
    /** Re-alert at most this often per occurrence (10 min x 12 = 2 h), then the notification just stays. */
    const val MAX_NAGS = 12
    private const val COME_BACK_MS = 15 * 60_000L
    /** Long enough for the alarm that started this process to run first and replace the planned one. */
    private const val RESUME_MS = 5_000L

    /** [since] = end of a postponement, from which the escalation counts. */
    fun fire(ctx: Context, id: Long, scheduledAt: Long, since: Long = 0) {
        val store = Store.of(ctx)
        val r = store.reminder(id) ?: return
        if (!r.enabled) return
        val scheduler = Scheduler(ctx, store)
        val now = System.currentTimeMillis()
        // Plan the following alert first, so the chain survives a crash while alerting.
        // (Below: skip when this occurrence was already answered in advance or is already showing.)
        if (r.afterConfirmHours == 0) {
            val after = ZonedDateTime.ofInstant(Instant.ofEpochMilli(maxOf(now, scheduledAt)), ZoneId.systemDefault())
            scheduler.scheduleNext(r, after)
        }
        val open = store.pending(id)?.scheduledAt
        if (store.log().answer(id, scheduledAt) != null || open == scheduledAt) return
        // Travelling west brings earlier times of the day back: they must not replace the later one that is already open.
        if (since == 0L && open != null && open > scheduledAt) return
        if (store.postponed().any { it.reminderId == id && it.scheduledAt == scheduledAt }) return // rings later
        // A snoozed earlier time keeps its own alarm instead of being replaced by this one.
        store.pending(id)?.takeIf { it.snoozedUntil > now }?.let { store.postpone(it); scheduler.cancelNag(id); scheduler.schedulePostponed(id) }
        val p = Pending(id, scheduledAt, since = since)
        store.setPending(p)
        Notifier.show(ctx, r, scheduledAt)
        r.nextNagAt(p.escalateBase, now)?.let { scheduler.scheduleNag(id, it, scheduledAt) }
    }

    /** Puts off a time that is not alerting right now, also ahead of it; an alert of another time goes on. */
    fun postpone(ctx: Context, id: Long, scheduledAt: Long, until: Long) {
        val store = Store.of(ctx)
        store.postpone(Pending(id, scheduledAt, snoozedUntil = until))
        Scheduler(ctx, store).schedulePostponed(id)
    }

    /** Rings what was postponed until now and plans the rest. */
    fun firePostponed(ctx: Context, id: Long) {
        val store = Store.of(ctx)
        val now = System.currentTimeMillis()
        val due = store.postponed().filter { it.reminderId == id && it.snoozedUntil <= now }.sortedBy { it.snoozedUntil }
        store.dropPostponed { it in due }
        for (p in due) fire(ctx, id, p.scheduledAt, since = p.snoozedUntil)
        Scheduler(ctx, store).schedulePostponed(id)
    }

    /** Re-posts the notification (it keeps coming back until confirmed). */
    fun nag(ctx: Context, id: Long) {
        val store = Store.of(ctx)
        val p = store.pending(id) ?: return
        val r = store.reminder(id) ?: return
        if (p.nagCount >= MAX_NAGS) return
        store.setPending(p.copy(nagCount = p.nagCount + 1, snoozedUntil = 0))
        Notifier.show(ctx, r, p.scheduledAt)
        val now = System.currentTimeMillis()
        val scheduler = Scheduler(ctx, store)
        r.nextNagAt(p.escalateBase, now)?.let { scheduler.scheduleNag(id, it, p.scheduledAt) } ?: scheduler.cancelNag(id)
    }

    /**
     * Answer an occurrence. [scheduledAt] null = the one currently pending. Several alarms for the same
     * reminder never clash: the log keeps one entry per planned time. [edit] fills in what differs this once.
     */
    fun confirm(ctx: Context, id: Long, action: Action, scheduledAt: Long? = null, edit: (LogEntry) -> LogEntry = { it }) {
        val store = Store.of(ctx)
        val r = store.reminder(id) ?: return
        val now = System.currentTimeMillis()
        val p = store.pending(id)
        val at = scheduledAt ?: p?.scheduledAt ?: return // nothing to answer (e.g. already answered elsewhere)
        val answersPending = p != null && (scheduledAt == null || scheduledAt == p.scheduledAt || r.afterConfirmHours > 0)
        // First thing: stop the looping alarm sound before any (slow) storage work.
        if (answersPending) Notifier.cancel(ctx, id)
        if (store.log().answer(id, at) != null) return // double tap / two screens
        val e = edit(LogEntry(id, at, action, now, extra = false, title = r.title, dose = r.dose)).let { it.copy(amount = minOf(it.amount, r.stock ?: 0)) }
        store.dropPostponed { it.reminderId == id && (it.scheduledAt == at || r.afterConfirmHours > 0) }
        Scheduler(ctx, store).schedulePostponed(id)
        store.addLog(e)
        val last = maxOf(r.lastConfirmedAt ?: 0, e.at) // something entered late must not move it back
        var updated = r
        if (action == Action.TAKEN) updated = updated.copy(lastConfirmedAt = last, stock = r.stock?.minus(e.units))
        else if (r.afterConfirmHours > 0) updated = updated.copy(lastConfirmedAt = last)
        updated = store.save(updated)
        if (answersPending) {
            store.clearPending(id)
            Scheduler(ctx, store).cancelNag(id)
        }
        // "After confirmation" mode: the next alert counts from this answer.
        if (r.afterConfirmHours > 0 && r.repeat != Repeat.ONCE) Scheduler(ctx, store).scheduleNext(updated)
        noticeEnd(ctx, updated)
        if (action == Action.TAKEN) warnLowStock(ctx, updated)
    }

    /** Logs something done at [at] on top of the plan: it counts for the stock, never for the rate. */
    fun logExtra(ctx: Context, id: Long, at: Long, edit: (LogEntry) -> LogEntry = { it }) =
        confirm(ctx, id, Action.TAKEN, freeSlot(ctx, id, at)) { edit(it.copy(at = at, extra = true)) }

    /** Entries are found by their time, so an extra must not sit on a planned time (always a full minute) or on another entry. */
    private fun freeSlot(ctx: Context, id: Long, at: Long): Long {
        val log = Store.of(ctx).log()
        return generateSequence(if (at % 60_000 == 0L) at + 1 else at) { it + 1 }.first { log.answer(id, it) == null }
    }

    /** Corrects a logged entry; the stock and "X hours after" follow. */
    fun edit(ctx: Context, old: LogEntry, new: LogEntry) {
        if (old == new) return
        val store = Store.of(ctx)
        val r = store.reminder(old.reminderId) ?: return
        val e = new.copy(amount = minOf(new.amount, old.units + (r.stock ?: 0)), scheduledAt = if (new.extra && new.at != old.at) freeSlot(ctx, r.id, new.at) else new.scheduledAt)
        store.replaceLog(old, e)
        val used = e.units - old.units
        val saved = store.save(r.copy(lastConfirmedAt = lastAnswer(store, r.id), stock = r.stock?.minus(used)))
        if (r.afterConfirmHours > 0) Scheduler(ctx, store).scheduleNext(saved)
        if (used > 0) warnLowStock(ctx, saved)
    }

    private fun lastAnswer(store: Store, id: Long) = store.log().filter { it.reminderId == id }.maxOfOrNull { it.at }

    private fun warnLowStock(ctx: Context, r: Reminder) { if (r.stock != null && r.stock <= r.stockWarnAt) Notifier.showRefill(ctx, r) }

    /** The open time "done now" would tick; null when nothing is left and it would become an extra entry. */
    fun openTime(ctx: Context, id: Long, now: ZonedDateTime = ZonedDateTime.now()): Long? {
        val store = Store.of(ctx)
        val r = store.reminder(id) ?: return null
        val log = store.log()
        return Schedule.occurrences(r, if (r.repeat == Repeat.ONCE) r.startDate else now.toLocalDate(), now.zone).map { it.toInstant().toEpochMilli() }
            .filter { log.answer(id, it) == null }
            .minByOrNull { kotlin.math.abs(it - now.toInstant().toEpochMilli()) }
    }

    /** Takes an answer back; a taken dose returns to the stock and an already due alert becomes open again. */
    fun unanswer(ctx: Context, id: Long, scheduledAt: Long) {
        val store = Store.of(ctx)
        val e = store.log().answer(id, scheduledAt) ?: return
        store.removeLog(id, scheduledAt)
        val r = store.reminder(id) ?: return
        val fixed = store.save(r.copy(lastConfirmedAt = lastAnswer(store, id), stock = r.stock?.plus(e.units)))
        val scheduler = Scheduler(ctx, store)
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val due = Schedule.occurrences(fixed, LocalDate.now(zone), zone).any { it.toInstant().toEpochMilli() == scheduledAt } && scheduledAt <= now
        if (due && store.pending(id) == null) {
            store.setPending(Pending(id, scheduledAt, since = now))
            scheduler.scheduleNag(id, fixed.nextNagAt(now, now) ?: (now + COME_BACK_MS), scheduledAt)
        }
        scheduler.scheduleNext(fixed) // "after confirmation" counts from the previous answer again
    }

    /** Saves an edited reminder and keeps its open alert going, unless the edit removed that alert (paused, archived, other time). */
    fun save(ctx: Context, r: Reminder): Reminder {
        catchUp(ctx) // before the new definition could make past times look missed
        val store = Store.of(ctx)
        val old = store.reminder(r.id)
        val saved = store.save(r)
        val zone = ZoneId.systemDefault()
        val paused = saved.pausedUntil?.isAfter(LocalDate.now(zone)) == true
        fun gone(at: Long) = old != null && !old.sameSchedule(saved) && (!saved.enabled || paused || (saved.afterConfirmHours == 0 &&
            Schedule.occurrences(saved, Instant.ofEpochMilli(at).atZone(zone).toLocalDate(), zone).none { it.toInstant().toEpochMilli() == at }))
        store.dropPostponed { it.reminderId == saved.id && gone(it.scheduledAt) }
        Scheduler(ctx, store).schedulePostponed(saved.id)
        val p = store.pending(saved.id)
        if (p != null) {
            if (gone(p.scheduledAt)) {
                Notifier.cancel(ctx, saved.id)
                store.clearPending(saved.id)
                Scheduler(ctx, store).cancelNag(saved.id)
            } else planNag(ctx, saved, p)
        }
        Scheduler(ctx, store).scheduleNext(saved)
        return saved
    }

    /** Plans the next repeat of the open alert [p]: the end of its snooze, or the regular repeat. */
    private fun planNag(ctx: Context, r: Reminder, p: Pending) {
        val now = System.currentTimeMillis()
        val scheduler = Scheduler(ctx)
        val at = if (p.snoozedUntil > now) p.snoozedUntil else if (p.nagCount < MAX_NAGS) r.nextNagAt(p.escalateBase, now) else null
        if (at != null) scheduler.scheduleNag(r.id, at, p.scheduledAt) else scheduler.cancelNag(r.id)
    }

    /** Tells once that a series with an end date is over: right after its last answer, or in the night after the end. */
    private fun noticeEnd(ctx: Context, r: Reminder, quiet: Boolean = false) {
        val end = r.endDate ?: return
        val now = ZonedDateTime.now()
        val today = now.toLocalDate()
        // Long finished series stay quiet, e.g. after an update or an import.
        if (!r.enabled || r.repeat == Repeat.ONCE || r.endNoticeFor == end || end < today.minusDays(3)) return
        val store = Store.of(ctx)
        val log = store.log()
        // Times ticked in advance do not count as still to come.
        val more = generateSequence(Schedule.next(r, now)) { Schedule.next(r, it) }.any { log.answer(r.id, it.toInstant().toEpochMilli()) == null }
        if (end >= today && (more || store.pending(r.id) != null || store.postponed().any { it.reminderId == r.id })) return
        val s = Stats.summary(listOf(r), log, r.startDate, end, now.zone, end.plusDays(1).atStartOfDay(now.zone))
        store.save(r.copy(endNoticeFor = end))
        if (s.planned > 0) Notifier.showEnded(ctx, r, s.taken, s.planned, quiet)
    }

    fun snooze(ctx: Context, id: Long, minutes: Int = SNOOZE_MINUTES) = snoozeUntil(ctx, id, System.currentTimeMillis() + minutes * 60_000L)

    fun snoozeUntil(ctx: Context, id: Long, until: Long) {
        val store = Store.of(ctx)
        val p = store.pending(id) ?: return
        Notifier.cancel(ctx, id)
        store.setPending(p.copy(nagCount = 0, snoozedUntil = until, since = until)) // a snooze must not run into the nag limit
        Scheduler(ctx, store).scheduleNag(id, until, p.scheduledAt)
    }

    /** Stops the sound of every ringing alarm; without repeats each comes back once, so it is not lost. */
    fun silence(ctx: Context) {
        val store = Store.of(ctx)
        val now = System.currentTimeMillis()
        RingService.stopAll()
        val nm = ctx.getSystemService(NotificationManager::class.java)
        // An alarm that rings through its own notification only stops with it.
        nm.activeNotifications.filter { it.notification.channelId == CH_LOUD }.forEach { nm.cancel(it.id) }
        for (p in store.pending()) {
            val r = store.reminder(p.reminderId) ?: continue
            if (p.snoozedUntil <= now && r.isAlarmAt(p.escalateBase, now) && r.nagMinutes == 0) Scheduler(ctx, store).scheduleNag(r.id, now + COME_BACK_MS, p.scheduledAt)
        }
    }

    /**
     * Fires the newest occurrence that fell between the last run and now without being answered
     * (phone was off, process was killed). Older ones are dropped on purpose: no stale alarm storm.
     */
    fun catchUp(ctx: Context) {
        val store = Store.of(ctx)
        val prefs = Prefs(ctx)
        val now = ZonedDateTime.now()
        val since = prefs.lastSeen
        val log = store.log()
        for (r in store.reminders()) {
            if (!r.enabled || r.afterConfirmHours > 0) continue
            val missed = listOf(now.toLocalDate().minusDays(1), now.toLocalDate())
                .flatMap { Schedule.occurrences(r, it, now.zone) }
                .map { it.toInstant().toEpochMilli() }
                .filter { it <= now.toInstant().toEpochMilli() }
                .maxOrNull() ?: continue
            // Judged by the newest one only: an older ignored time must not ring again once a later one was answered.
            if (missed <= since || log.answer(r.id, missed) != null) continue // a postponed one is held back in fire()
            // An older open alert must not hide a newer missed one, unless it came back later than that (end of a postponement).
            val open = store.pending(r.id)
            if (open != null && (open.scheduledAt >= missed || (open.snoozedUntil == 0L && open.since >= missed))) continue
            fire(ctx, r.id, missed)
        }
        prefs.lastSeen = System.currentTimeMillis()
    }

    /** Plans snoozes and repeats of open alerts again; "force stop" and a withdrawn exact-alarm permission delete them. */
    fun resume(ctx: Context) {
        val store = Store.of(ctx)
        val scheduler = Scheduler(ctx, store)
        val now = System.currentTimeMillis()
        for (p in store.pending()) {
            val r = store.reminder(p.reminderId) ?: continue
            if (!r.enabled) continue
            val step = r.nagMinutes * 60_000L
            val at = when {
                p.snoozedUntil > now -> p.snoozedUntil
                p.snoozedUntil > 0 -> now + RESUME_MS // the snooze ended while no alarm could ring
                p.nagCount >= MAX_NAGS -> null
                // Counted from the alert, not from now: otherwise every start of the app would push the repeat back.
                else -> listOfNotNull(r.nextNagAt(p.escalateBase, now), if (step > 0) now + step - Math.floorMod(now - p.escalateBase, step) else null)
                    .minOrNull()?.coerceAtLeast(now + RESUME_MS)
            }
            if (at != null) scheduler.scheduleNag(r.id, at, p.scheduledAt)
        }
        store.postponed().map { it.reminderId }.distinct().forEach(scheduler::schedulePostponed)
    }

    /** After reboot, app update or clock/time zone change: re-plan everything; [repost] also re-shows open alerts (boot/update only). */
    fun restore(ctx: Context, repost: Boolean = false) {
        val store = Store.of(ctx)
        Notifier.ensureChannels(ctx)
        catchUp(ctx)
        val scheduler = Scheduler(ctx, store)
        scheduler.rescheduleAll()
        store.postponed().map { it.reminderId }.distinct().forEach { firePostponed(ctx, it) }
        store.reminders().forEach { r -> if (r.endDate?.isBefore(LocalDate.now()) == true) noticeEnd(ctx, r, quiet = true) } // runs at night
        if (!repost) return resume(ctx)
        for (p in store.pending()) {
            val r = store.reminder(p.reminderId) ?: continue
            if (p.snoozedUntil <= System.currentTimeMillis()) {
                if (p.snoozedUntil > 0) store.setPending(p.copy(snoozedUntil = 0)) // rings now, so resume() must not ring it again
                Notifier.show(ctx, r, p.scheduledAt)
            }
            planNag(ctx, r, p)
        }
    }
}
