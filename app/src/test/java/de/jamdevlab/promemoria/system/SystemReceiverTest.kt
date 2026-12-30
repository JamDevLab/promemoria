package de.jamdevlab.promemoria.system

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import de.jamdevlab.promemoria.core.Action
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.core.Schedule
import de.jamdevlab.promemoria.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.TimeZone

/** Boot, time zone and clock changes must leave every reminder planned at its wall-clock time. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SystemReceiverTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val am = ctx.getSystemService(AlarmManager::class.java)
    private val tz = TimeZone.getDefault()

    @Before fun clean() {
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true) // Robolectric starts with false
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        Store.of(ctx).importJson("""{"app":"promemoria","reminders":[],"log":[]}""")
    }

    @After fun restoreZone() = TimeZone.setDefault(tz)

    private fun planned() = shadowOf(am).scheduledAlarms.map { it.triggerAtTime }.toSet()
    private fun expected(r: Reminder) = Schedule.next(r, ZonedDateTime.now())!!.toInstant().toEpochMilli()
    private fun send(action: String) = SystemReceiver().onReceive(ctx, Intent(action))

    @Test fun bootPlansEveryReminder() {
        val r = Store.of(ctx).save(Reminder(title = "A", times = listOf(LocalTime.of(8, 0))))
        send(Intent.ACTION_BOOT_COMPLETED)
        assertTrue(expected(r) in planned())
    }

    @Test fun timeZoneChangeKeepsTheLocalTime() {
        val r = Store.of(ctx).save(Reminder(title = "A", times = listOf(LocalTime.of(8, 0))))
        send(Intent.ACTION_BOOT_COMPLETED)
        val berlin = expected(r)
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        send(Intent.ACTION_TIMEZONE_CHANGED)
        val newYork = expected(r)
        assertTrue(newYork != berlin)
        assertTrue(newYork in planned())
    }

    @Test fun clockChangeReplans() {
        val r = Store.of(ctx).save(Reminder(title = "A", times = listOf(LocalTime.of(8, 0))))
        send(Intent.ACTION_TIME_CHANGED)
        assertTrue(expected(r) in planned())
    }

    private fun slot(minutesAgo: Long) = ZonedDateTime.now().minusMinutes(minutesAgo).withSecond(0).withNano(0)
    private fun ZonedDateTime.ms() = toInstant().toEpochMilli()
    private fun ZonedDateTime.sameClockTimeHere() = toLocalDateTime().atZone(java.time.ZoneId.systemDefault()).ms()
    private fun travel(zone: String) {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        send(Intent.ACTION_TIMEZONE_CHANGED)
    }

    @Test fun openDoseDoesNotRingAgainAtTheNewLocalTime() {
        for (zone in listOf("America/New_York", "Asia/Tokyo")) {
            clean()
            val store = Store.of(ctx)
            val dose = slot(10)
            val r = store.save(Reminder(title = "A", times = listOf(dose.toLocalTime()), nagMinutes = 10))
            Engine.fire(ctx, r.id, dose.ms())
            travel(zone)
            val here = dose.sameClockTimeHere()
            val open = store.pending(r.id)!!
            assertEquals(zone, dose.ms(), open.escalateBase) // repeats and escalation keep counting from the real moment
            Engine.fire(ctx, r.id, here)
            assertEquals(zone, open, store.pending(r.id))
            Engine.confirm(ctx, r.id, Action.TAKEN)
            val e = store.log().single()
            assertEquals(zone, here, e.scheduledAt) // ticks the planned time instead of becoming an extra
            Engine.fire(ctx, r.id, here)
            assertNull(zone, store.pending(r.id))
        }
    }

    @Test fun postponedDoseKeepsItsMomentAcrossTimeZones() {
        val store = Store.of(ctx)
        val dose = slot(10)
        val r = store.save(Reminder(title = "A", times = listOf(dose.toLocalTime())))
        val until = System.currentTimeMillis() + 30 * 60_000L
        Engine.postpone(ctx, r.id, dose.ms(), until)
        travel("America/New_York")
        assertTrue(until in planned())
        Engine.fire(ctx, r.id, dose.sameClockTimeHere())
        assertNull(store.pending(r.id)) // still rings only when the postponement ends
    }

    @Test fun earlierDoseDoesNotReplaceTheOpenOneAfterTravellingWest() {
        val store = Store.of(ctx)
        val first = slot(60); val second = slot(10)
        val r = store.save(Reminder(title = "A", times = listOf(first.toLocalTime(), second.toLocalTime())))
        Engine.fire(ctx, r.id, first.ms())
        Engine.fire(ctx, r.id, second.ms())
        travel("America/New_York")
        val open = store.pending(r.id)
        Engine.fire(ctx, r.id, first.sameClockTimeHere())
        assertEquals(open, store.pending(r.id))
    }

    @Test fun doseCountedFromTheLastAnswerIsNotTiedToTheClockTime() {
        val store = Store.of(ctx)
        val dose = slot(10)
        val r = store.save(Reminder(title = "A", times = listOf(LocalTime.of(8, 0)), afterConfirmHours = 6, lastConfirmedAt = dose.minusHours(6).ms()))
        Engine.fire(ctx, r.id, dose.ms())
        travel("America/New_York")
        assertEquals(dose.ms(), store.pending(r.id)!!.scheduledAt)
    }
}
