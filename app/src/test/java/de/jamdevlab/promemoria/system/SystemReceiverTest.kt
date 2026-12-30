package de.jamdevlab.promemoria.system

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.core.Schedule
import de.jamdevlab.promemoria.data.Store
import org.junit.After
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

}
