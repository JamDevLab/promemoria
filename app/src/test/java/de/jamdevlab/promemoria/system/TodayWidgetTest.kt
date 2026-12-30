package de.jamdevlab.promemoria.system

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.data.Store
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TodayWidgetTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun listHidesPrivateTitlesAndCheckboxToggles() {
        val store = Store.of(ctx)
        store.importJson("""{"app":"promemoria","reminders":[],"log":[]}""")
        val r = store.save(Reminder(title = "Secret", alias = "Cover", times = listOf(LocalTime.of(8, 0))))
        val size = Bundle().apply { putInt("appWidgetMinWidth", 300); putInt("appWidgetMaxHeight", 400) }
        val view = TodayWidget.render(ctx, size).apply(ctx, FrameLayout(ctx))
        val rows = view.findViewById<LinearLayout>(R.id.rows)
        assertEquals(1, rows.childCount)
        assertEquals("Cover", rows.getChildAt(0).findViewById<TextView>(R.id.title).text.toString())

        val at = java.time.LocalDate.now().atTime(8, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val tap = Intent(TodayWidget.ACTION_CHECK).putExtra(EXTRA_ID, r.id).putExtra("at", at)
        TodayWidget().onReceive(ctx, tap)
        assertEquals(1, store.log().size)
        TodayWidget().onReceive(ctx, tap)
        assertEquals(0, store.log().size)
    }

    @Test fun nextCardShowsOnlyTheNextOpenReminder() {
        val store = Store.of(ctx)
        store.importJson("""{"app":"promemoria","reminders":[],"log":[]}""")
        store.save(Reminder(title = "Soon", isPrivate = false, times = listOf(LocalTime.of(23, 58))))
        val view = TodayWidget.render(ctx, Bundle(), nextCard = true).apply(ctx, FrameLayout(ctx))
        assertEquals("Soon", view.findViewById<TextView>(R.id.next_title).text.toString())
        assertEquals("23:58", view.findViewById<TextView>(R.id.next_time).text.toString())
    }
}
