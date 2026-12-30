package de.jamdevlab.promemoria

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.data.Store
import de.jamdevlab.promemoria.system.RingService
import de.jamdevlab.promemoria.ui.AlarmScreen
import de.jamdevlab.promemoria.ui.PmTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AlarmScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun showsOtherAlarmsAtTheSameTime() {
        val store = Store.of(ApplicationProvider.getApplicationContext<Context>())
        val t = LocalTime.of(9, 0)
        val a = store.save(Reminder(title = "Erste", times = listOf(t), startDate = LocalDate.now().minusDays(1)))
        val b = store.save(Reminder(title = "Zweite", times = listOf(t), startDate = LocalDate.now().minusDays(1)))
        val at = LocalDate.now().atTime(t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        try {
            compose.setContent { PmTheme(1) { AlarmScreen(a, at) {} } }
            compose.onNodeWithText("+1 more: Zweite", substring = true).assertExists()
        } finally { store.delete(a.id); store.delete(b.id) }
    }

    @Test fun silencedTextGoesAwayWhenItRingsAgain() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        compose.setContent { PmTheme(1) { AlarmScreen(Reminder(title = "Erste"), 1000L) {} } }
        val hint = ctx.getString(R.string.alarm_tap_hint)
        compose.onNodeWithText(hint).assertExists()
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3))
        compose.onNodeWithText(hint).performClick()
        compose.onNodeWithText(ctx.getString(R.string.alarm_silenced)).assertExists()
        compose.runOnIdle { RingService.start(ctx, 1, "", loop = true) }
        compose.onNodeWithText(hint).assertExists()
        compose.runOnIdle { RingService.stopAll() }
    }
}
