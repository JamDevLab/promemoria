package de.jamdevlab.promemoria.system

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.jamdevlab.promemoria.core.*
import de.jamdevlab.promemoria.data.Json
import de.jamdevlab.promemoria.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EngineTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val store get() = Store.of(ctx)

    @Before fun clean() {
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true) // Robolectric starts with false
 store.importJson("""{"app":"promemoria","reminders":[],"log":[]}""") }

    private fun med(stock: Int? = 10) = store.save(Reminder(title = "Med", kind = Kind.MEDICATION, times = listOf(LocalTime.of(8, 0)), stock = stock, nagMinutes = 10))

    @Test fun confirmTwiceCountsOnce() {
        val r = med()
        store.setPending(Pending(r.id, 1000L))
        Engine.confirm(ctx, r.id, Action.TAKEN)
        Engine.confirm(ctx, r.id, Action.TAKEN) // second screen / double tap
        Engine.confirm(ctx, r.id, Action.TAKEN, 1000L)
        assertEquals(1, store.log().size)
        assertEquals(9, store.reminder(r.id)!!.stock)
    }

    @Test fun confirmRemovesNotificationAndNagDoesNotRepostIt() {
        val r = med()
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        Engine.fire(ctx, r.id, 5000L)
        assertEquals(1, nm.activeNotifications.size)
        Engine.confirm(ctx, r.id, Action.TAKEN)
        Engine.nag(ctx, r.id)
        assertEquals(0, nm.activeNotifications.count { it.id == r.id.toInt() })
    }

    @Test fun silenceStopsEveryRingingAlarm() {
        val a = med(); val b = med()
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        Engine.fire(ctx, a.id, 5000L); Engine.fire(ctx, b.id, 5000L)
        Engine.silence(ctx)
        assertNull(RingService.ringingId)
        assertEquals(2, nm.activeNotifications.size) // the alarms stay visible
        assertTrue(store.pending(a.id) != null && store.pending(b.id) != null) // still open, only quiet
    }

    @Test fun alarmStartsRingServiceAndConfirmStopsIt() {
        val r = store.save(Reminder(title = "Wake", times = listOf(LocalTime.of(8, 0)), alert = Alert.ALARM))
        val app = org.robolectric.Shadows.shadowOf(ctx as android.app.Application)
        Engine.fire(ctx, r.id, System.currentTimeMillis())
        val started = app.nextStartedService
        assertEquals(RingService::class.java.name, started.component?.className)
        val svc = org.robolectric.Robolectric.buildService(RingService::class.java, started).create().startCommand(0, 1)
        assertEquals(r.id, RingService.ringingId)
        // The sound notification opens the alarm on tap and has its own confirm button.
        val note = org.robolectric.Shadows.shadowOf(svc.get()).lastForegroundNotification
        val tap = org.robolectric.Shadows.shadowOf(note.contentIntent).savedIntent
        assertEquals(de.jamdevlab.promemoria.ui.AlarmActivity::class.java.name, tap.component?.className)
        assertFalse(org.robolectric.Robolectric.buildActivity(de.jamdevlab.promemoria.ui.AlarmActivity::class.java, tap).create().get().isFinishing)
        // A newer alarm rings and is answered: the notification names the older one again, and its button confirms that one.
        val b = store.save(Reminder(title = "Newer", times = listOf(LocalTime.of(8, 0)), alert = Alert.ALARM))
        Engine.fire(ctx, b.id, System.currentTimeMillis()); svc.startCommand(0, 2)
        Engine.confirm(ctx, b.id, Action.TAKEN)
        val after = ctx.getSystemService(android.app.NotificationManager::class.java).activeNotifications.single { it.id == 99_999 }.notification
        assertEquals("Wake", after.extras.getString("android.title"))
        assertEquals(Notifier.publicTitle(ctx, r), after.publicVersion.extras.getString("android.title")) // lock screen
        ActionReceiver().onReceive(ctx, org.robolectric.Shadows.shadowOf(after.actions[0].actionIntent).savedIntent)
        assertEquals(Action.TAKEN, store.log().single { it.reminderId == r.id }.action)
        assertTrue(org.robolectric.Shadows.shadowOf(svc.get()).isStoppedBySelf)
        svc.destroy()
        assertNull(RingService.ringingId)
    }

    @Test fun fireSkipsAnAlreadyAnsweredOccurrence() {
        val r = med()
        store.addLog(LogEntry(r.id, 5000L, Action.TAKEN, 4000L))
        Engine.fire(ctx, r.id, 5000L)
        assertNull(store.pending(r.id))
    }

    @Test fun fireTwiceKeepsOnePending() {
        val r = med()
        Engine.fire(ctx, r.id, 5000L)
        store.setPending(store.pending(r.id)!!.copy(nagCount = 3))
        Engine.fire(ctx, r.id, 5000L)
        assertEquals(3, store.pending(r.id)!!.nagCount)
    }

    @Test fun snoozeResetsNagCount() {
        val r = med()
        store.setPending(Pending(r.id, 5000L, nagCount = Engine.MAX_NAGS))
        Engine.snooze(ctx, r.id, 30)
        assertEquals(0, store.pending(r.id)!!.nagCount)
        assertTrue(store.pending(r.id)!!.snoozedUntil > System.currentTimeMillis())
    }

    @Test fun importRenumbersDuplicateIds() {
        val r = Json.toJson(Reminder(id = 0, title = "A")).toString()
        assertEquals(2, store.importJson("""{"app":"promemoria","reminders":[$r,$r],"log":[]}"""))
        assertEquals(2, store.reminders().map { it.id }.toSet().size)
        assertTrue(store.reminders().all { it.id > 0 })
    }

    @Test fun onceWithAfterConfirmDoesNotRepeat() {
        val r = Reminder(id = 1, title = "x", repeat = Repeat.ONCE, afterConfirmHours = 8, lastConfirmedAt = 1000L,
            times = listOf(LocalTime.of(8, 0)), startDate = LocalDate.of(2020, 1, 1))
        assertNull(Schedule.next(r, ZonedDateTime.now(ZoneId.systemDefault())))
    }

    @Test fun doneNowFindsTheOpenTimeAndExtrasComeOnTop() {
        val r = med()
        val zone = ZoneId.systemDefault()
        val day = LocalDate.now().plusDays(1)
        val at8 = ZonedDateTime.of(day, LocalTime.of(8, 0), zone)
        // 07:30: the 08:00 alert is within the hour, so it gets answered.
        assertEquals(at8.toInstant().toEpochMilli(), Engine.openTime(ctx, r.id, at8.minusMinutes(30)))
        Engine.confirm(ctx, r.id, Action.TAKEN, at8.toInstant().toEpochMilli())
        // 12:00: 08:00 is already done, so this is an extra entry at 12:00.
        val noon = at8.plusHours(4)
        assertNull(Engine.openTime(ctx, r.id, noon))
        Engine.logExtra(ctx, r.id, noon.toInstant().toEpochMilli())
        assertEquals(2, store.log().size)
        assertEquals(8, store.reminder(r.id)!!.stock)
    }

    @Test fun doneNowTicksTodaysTimeHoursAhead() {
        val r = med()
        val at8 = ZonedDateTime.of(LocalDate.now().plusDays(1), LocalTime.of(8, 0), ZoneId.systemDefault())
        assertEquals(at8.toInstant().toEpochMilli(), Engine.openTime(ctx, r.id, at8.minusHours(6)))
    }

    @Test fun extraOnAPlannedTimeLeavesThePlanOpen() {
        val r = med()
        val at8 = ZonedDateTime.of(LocalDate.now().minusDays(1), LocalTime.of(8, 0), ZoneId.systemDefault()).toInstant().toEpochMilli()
        Engine.logExtra(ctx, r.id, at8); Engine.logExtra(ctx, r.id, at8)
        assertNull(store.log().answer(r.id, at8))
        assertEquals(2, store.log().map { it.scheduledAt }.toSet().size)
        assertEquals(8, store.reminder(r.id)!!.stock)
    }

    @Test fun editedEntryMovesStockAndTimeAndUndoGivesItAllBack() {
        val r = store.save(med().copy(afterConfirmHours = 8))
        val t = System.currentTimeMillis()
        Engine.confirm(ctx, r.id, Action.TAKEN, t - 3_600_000) { it.copy(amount = 2) }
        assertEquals(8, store.reminder(r.id)!!.stock)
        val e = store.log().single()
        assertEquals(r.title, e.title); assertFalse(e.extra)
        Engine.edit(ctx, e, e.copy(amount = 3, at = t - 1_800_000, note = "late"))
        assertEquals(7, store.reminder(r.id)!!.stock)
        assertEquals(t - 1_800_000, store.reminder(r.id)!!.lastConfirmedAt)
        Engine.unanswer(ctx, r.id, e.scheduledAt)
        assertEquals(10, store.reminder(r.id)!!.stock)
    }

    private fun shown() = ctx.getSystemService(android.app.NotificationManager::class.java).activeNotifications.size

    @Test fun postponedAheadOfTimeStaysQuietUntilThen() {
        val r = med(); val t = System.currentTimeMillis()
        Engine.postpone(ctx, r.id, t + 1000, t + 3_600_000)
        Engine.fire(ctx, r.id, t + 1000)
        assertNull(store.pending(r.id)); assertEquals(0, shown())
        Engine.postpone(ctx, r.id, t + 1000, t - 1) // now it is over
        Engine.firePostponed(ctx, r.id)
        assertEquals(t + 1000, store.pending(r.id)!!.scheduledAt); assertEquals(1, shown())
        assertEquals(0, store.postponed().size)
    }

    @Test fun postponingOneTimeLeavesTheOtherRinging() {
        val r = med(); val t = System.currentTimeMillis()
        Engine.fire(ctx, r.id, t - 1000)
        val m = de.jamdevlab.promemoria.ui.AppModel(ctx)
        m.postpone(r.id, t + 9_000, t + 3_600_000)
        assertEquals(t - 1000, store.pending(r.id)!!.scheduledAt); assertEquals(1, shown())
        assertEquals(1, store.postponed().size)
        Engine.confirm(ctx, r.id, Action.TAKEN, t + 9_000)
        assertEquals(0, store.postponed().size); assertEquals(1, shown())
    }

    @Test fun snoozedTimeSurvivesTheNextOne() {
        val r = med(); val t = System.currentTimeMillis()
        Engine.fire(ctx, r.id, t - 1000)
        Engine.snoozeUntil(ctx, r.id, t + 3_600_000)
        Engine.fire(ctx, r.id, t)
        assertEquals(t, store.pending(r.id)!!.scheduledAt)
        assertEquals(t - 1000, store.postponed().single().scheduledAt)
        Engine.save(ctx, store.reminder(r.id)!!.copy(enabled = false))
        assertEquals(0, store.postponed().size)
    }

    @Test fun takingBackAnEntryFromAnEmptyStockGivesNothing() {
        val r = med(stock = 1)
        Engine.confirm(ctx, r.id, Action.TAKEN, 1000L) { it.copy(amount = 2) }
        Engine.confirm(ctx, r.id, Action.TAKEN, 2000L)
        assertEquals(0, store.reminder(r.id)!!.stock)
        Engine.unanswer(ctx, r.id, 2000L); assertEquals(0, store.reminder(r.id)!!.stock)
        Engine.unanswer(ctx, r.id, 1000L); assertEquals(1, store.reminder(r.id)!!.stock)
    }

    private val now = ZonedDateTime.now()
    private fun ms(z: ZonedDateTime) = z.withSecond(0).withNano(0).toInstant().toEpochMilli()
    private fun clock(z: ZonedDateTime) = z.toLocalTime().withSecond(0).withNano(0)
    private fun nags() = org.robolectric.Shadows.shadowOf(ctx.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms
        .count { org.robolectric.Shadows.shadowOf(it.operation).savedIntent.action == ACTION_NAG }

    @Test fun ignoredTimeDoesNotRingAgainAfterALaterOneWasAnswered() {
        val early = now.minusHours(4); val late = now.minusHours(1)
        val r = store.save(Reminder(title = "A", times = listOf(clock(early), clock(late)), startDate = LocalDate.now().minusDays(3)))
        de.jamdevlab.promemoria.data.Prefs(ctx).lastSeen = ms(now.minusHours(10))
        Engine.fire(ctx, r.id, ms(early)); Engine.fire(ctx, r.id, ms(late))
        Engine.confirm(ctx, r.id, Action.TAKEN)
        Engine.restore(ctx)
        assertNull(store.pending(r.id))
    }

    @Test fun missedAlarmStillFiresOnce() {
        val r = store.save(Reminder(title = "A", times = listOf(clock(now.minusHours(1))), startDate = LocalDate.now().minusDays(3)))
        de.jamdevlab.promemoria.data.Prefs(ctx).lastSeen = ms(now.minusHours(2))
        Engine.restore(ctx)
        assertEquals(ms(now.minusHours(1)), store.pending(r.id)?.scheduledAt)
    }

    @Test fun laterMissedTimeRingsAlthoughAnEarlierOneIsOpen() {
        val early = now.minusMinutes(20); val late = now.minusMinutes(5)
        val r = store.save(Reminder(title = "A", times = listOf(clock(early), clock(late)), startDate = LocalDate.now().minusDays(3)))
        store.setPending(Pending(r.id, ms(early)))
        de.jamdevlab.promemoria.data.Prefs(ctx).lastSeen = ms(now.minusMinutes(10)) // phone off in between
        Engine.catchUp(ctx)
        assertEquals(ms(late), store.pending(r.id)?.scheduledAt)
        // The earlier time came back after the later one: that one was already shown and must not ring again.
        store.setPending(Pending(r.id, ms(early), since = ms(now)))
        de.jamdevlab.promemoria.data.Prefs(ctx).lastSeen = ms(now.minusMinutes(10))
        Engine.catchUp(ctx)
        assertEquals(ms(early), store.pending(r.id)?.scheduledAt)
    }

    /** What is left after "force stop" and opening the app: the time of the planned repeat, relative to now. */
    private fun nagAfterForceStop(r: Reminder, p: Pending): Long? {
        store.setPending(p)
        val am = org.robolectric.Shadows.shadowOf(ctx.getSystemService(android.app.AlarmManager::class.java))
        while (am.nextScheduledAlarm != null) Unit
        val t = System.currentTimeMillis()
        Engine.resume(ctx)
        return am.scheduledAlarms.singleOrNull { org.robolectric.Shadows.shadowOf(it.operation).savedIntent.action == ACTION_NAG }?.let { it.triggerAtMs - t }
    }

    @Test fun forceStopDoesNotSilenceSnoozesAndRepeats() {
        val min = 60_000L
        val r = store.save(Reminder(title = "A", alert = Alert.NOTIFICATION, nagMinutes = 10, escalateMinutes = 15))
        val t = System.currentTimeMillis()
        fun near(expected: Long, actual: Long?) = assertTrue("$expected, was $actual", actual != null && kotlin.math.abs(actual - expected) < 3_000)
        near(30 * min, nagAfterForceStop(r, Pending(r.id, t - 5 * min, snoozedUntil = t + 30 * min)))
        near(5_000, nagAfterForceStop(r, Pending(r.id, t - 60 * min, snoozedUntil = t - 5 * min))) // ended meanwhile
        near(6 * min, nagAfterForceStop(r, Pending(r.id, t - 4 * min))) // opening the app does not push it back
        near(1 * min, nagAfterForceStop(r, Pending(r.id, t - 14 * min))) // escalation comes first
        near(3 * min, nagAfterForceStop(r, Pending(r.id, t - 17 * min))) // past escalation does not ring again
        assertNull(nagAfterForceStop(r, Pending(r.id, t - 5 * min, nagCount = Engine.MAX_NAGS)))
        store.postpone(Pending(r.id, t, snoozedUntil = t + 20 * min))
        Engine.resume(ctx)
        val am = org.robolectric.Shadows.shadowOf(ctx.getSystemService(android.app.AlarmManager::class.java))
        assertEquals(1, am.scheduledAlarms.count { org.robolectric.Shadows.shadowOf(it.operation).savedIntent.action == ACTION_POSTPONED })
    }

    @Test fun editingKeepsTheSnoozeButPausingEndsTheAlert() {
        val at = now.minusHours(1)
        val r = store.save(Reminder(title = "Med", kind = Kind.MEDICATION, stock = 3, times = listOf(clock(at)), startDate = LocalDate.now().minusDays(3)))
        Engine.fire(ctx, r.id, ms(at)); Engine.snooze(ctx, r.id, 30)
        Engine.save(ctx, store.reminder(r.id)!!.copy(stock = 53))
        assertEquals(1, nags())
        assertTrue(store.pending(r.id)!!.snoozedUntil > 0)
        Engine.save(ctx, store.reminder(r.id)!!.copy(pausedUntil = LocalDate.now().plusDays(7)))
        assertEquals(0, nags())
        assertNull(store.pending(r.id))
    }

    @Test fun untickedAlertComesBack() {
        val at = ZonedDateTime.now().with(LocalTime.MIDNIGHT)
        val r = store.save(Reminder(title = "A", times = listOf(LocalTime.MIDNIGHT), startDate = LocalDate.now().minusDays(3), nagMinutes = 0))
        Engine.confirm(ctx, r.id, Action.TAKEN, ms(at))
        Engine.unanswer(ctx, r.id, ms(at))
        assertEquals(ms(at), store.pending(r.id)?.scheduledAt)
        assertEquals(1, nags())
    }

    @Test fun rebootKeepsASnoozeQuiet() {
        val at = now.minusHours(1)
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        val r = store.save(Reminder(title = "A", times = listOf(clock(at)), startDate = LocalDate.now().minusDays(3)))
        Engine.fire(ctx, r.id, ms(at)); Engine.snooze(ctx, r.id, 60)
        Engine.restore(ctx, repost = true)
        assertEquals(0, nm.activeNotifications.size)
        assertEquals(1, nags())
    }

    @Test fun olderAlarmTakesOverTheSoundWhenTheNewerIsAnswered() {
        val a = store.save(Reminder(title = "A", nagMinutes = 0)); val b = store.save(Reminder(title = "B", nagMinutes = 0))
        val quiet = store.save(Reminder(title = "C", alert = Alert.NOTIFICATION, bypassDnd = true))
        Engine.fire(ctx, a.id, 5000L); Engine.fire(ctx, b.id, 5000L)
        Engine.fire(ctx, quiet.id, 5000L) // rings once: must not replace a running alarm
        assertEquals(b.id, RingService.ringingId)
        Engine.confirm(ctx, b.id, Action.TAKEN)
        assertEquals(a.id, RingService.ringingId)
        Engine.confirm(ctx, a.id, Action.TAKEN)
        assertNull(RingService.ringingId)
    }

    @Test fun alarmRingsThroughItsChannelWhenTheServiceMayNotRun() {
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
        try {
            val r = store.save(Reminder(title = "A")); val silent = store.save(Reminder(title = "B", sound = RingService.SILENT))
            Engine.fire(ctx, r.id, 5000L); Engine.fire(ctx, silent.id, 5000L)
            val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
            assertEquals(CH_LOUD, nm.activeNotifications.single { it.id == r.id.toInt() }.notification.channelId)
            assertEquals(CH_ALARM, nm.activeNotifications.single { it.id == silent.id.toInt() }.notification.channelId)
        } finally { org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true) }
    }

    @Test fun endOfASeriesIsAnnouncedOnceAfterTheLastAnswer() {
        val today = LocalDate.now()
        val r = store.save(Reminder(title = "A", times = listOf(LocalTime.MIDNIGHT), startDate = today.minusDays(1), endDate = today))
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        fun notes() = nm.activeNotifications.count { it.id == 200000 + r.id.toInt() }
        Engine.confirm(ctx, r.id, Action.TAKEN, ms(today.minusDays(1).atStartOfDay(now.zone)))
        // Today's midnight has passed, so nothing is left to come: announced here already.
        assertEquals(1, notes())
        nm.cancelAll()
        Engine.confirm(ctx, r.id, Action.TAKEN, ms(today.atStartOfDay(now.zone)))
        Engine.restore(ctx)
        assertEquals(0, notes())
    }
}
