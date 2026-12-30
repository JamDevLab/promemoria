package de.jamdevlab.promemoria.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.core.Schedule
import de.jamdevlab.promemoria.data.Prefs
import de.jamdevlab.promemoria.data.Store
import de.jamdevlab.promemoria.ui.MainActivity
import java.time.LocalTime
import java.time.ZonedDateTime

const val ACTION_FIRE = "de.jamdevlab.promemoria.FIRE"
const val ACTION_NAG = "de.jamdevlab.promemoria.NAG"
const val ACTION_POSTPONED = "de.jamdevlab.promemoria.POSTPONED"
const val ACTION_MIDNIGHT = "de.jamdevlab.promemoria.MIDNIGHT"
const val EXTRA_ID = "id"
const val EXTRA_AT = "scheduledAt"

/**
 * Plans exact alarms with AlarmManager (WorkManager may delay work, which is wrong for a reminder).
 * Only the NEXT alert per reminder is scheduled; when it fires the following one is planned.
 */
class Scheduler(private val ctx: Context, private val store: Store = Store.of(ctx)) {
    private val am = ctx.getSystemService(AlarmManager::class.java)

    /** Android 12+: the user (or, for alarm apps on 13+, the system) must allow exact alarms. */
    fun canExact(): Boolean = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()

    fun scheduleNext(r: Reminder, after: ZonedDateTime = ZonedDateTime.now()) {
        cancel(r.id, SLOT_MAIN)
        if (r.afterConfirmHours > 0 && (store.pending(r.id) != null || store.postponed().any { it.reminderId == r.id })) return // waits for the confirmation
        val t = Schedule.next(r, after) ?: return
        val at = t.toInstant().toEpochMilli()
        set(at, intent(r.id, SLOT_MAIN, at))
    }

    fun scheduleNag(id: Long, atMillis: Long, scheduledAt: Long) = set(atMillis, intent(id, SLOT_NAG, scheduledAt))

    fun cancelNag(id: Long) = cancel(id, SLOT_NAG)

    /** One alarm for the earliest postponed time of this reminder; when it fires the following one is planned. */
    fun schedulePostponed(id: Long) {
        val p = store.postponed().filter { it.reminderId == id }.minByOrNull { it.snoozedUntil }
        if (p == null) cancel(id, SLOT_POSTPONED) else set(p.snoozedUntil, intent(id, SLOT_POSTPONED, p.scheduledAt))
    }

    fun cancelAll(id: Long) { cancel(id, SLOT_MAIN); cancel(id, SLOT_NAG); cancel(id, SLOT_POSTPONED) }

    fun rescheduleAll() {
        store.reminders().forEach { scheduleNext(it) }
        scheduleMidnight()
    }

    /** Daily safety net at 00:05, in case a system event was missed (same idea as a midnight receiver). */
    private fun scheduleMidnight() {
        val now = ZonedDateTime.now()
        var t = now.toLocalDate().atTime(LocalTime.of(0, 5)).atZone(now.zone)
        if (!t.isAfter(now)) t = t.plusDays(1)
        set(t.toInstant().toEpochMilli(), intent(0, SLOT_MIDNIGHT, 0))
    }

    private fun set(at: Long, pi: PendingIntent) {
        if (canExact() && Prefs(ctx).alarmClockMode) {
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, open), pi)
        } else if (canExact()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) // inexact fallback, shown in the health check
    }

    private fun cancel(id: Long, slot: Int) = am.cancel(intent(id, slot, 0))

    // Distinct data URI + request code per (reminder, slot), so alarms never overwrite each other.
    private fun intent(id: Long, slot: Int, scheduledAt: Long): PendingIntent {
        val action = when (slot) { SLOT_MAIN -> ACTION_FIRE; SLOT_NAG -> ACTION_NAG; SLOT_POSTPONED -> ACTION_POSTPONED; else -> ACTION_MIDNIGHT }
        val i = Intent(ctx, AlarmReceiver::class.java).setAction(action)
            .setData(Uri.parse("promemoria://alarm/$id/$slot")).putExtra(EXTRA_ID, id).putExtra(EXTRA_AT, scheduledAt)
        return PendingIntent.getBroadcast(ctx, (id * 4 + slot).toInt(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private companion object { const val SLOT_MAIN = 0; const val SLOT_NAG = 1; const val SLOT_MIDNIGHT = 2; const val SLOT_POSTPONED = 3 }
}
