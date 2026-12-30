package de.jamdevlab.promemoria

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jamdevlab.promemoria.core.Action
import de.jamdevlab.promemoria.core.LogEntry
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.data.Store
import de.jamdevlab.promemoria.ui.AppModel
import de.jamdevlab.promemoria.ui.HistoryScreen
import de.jamdevlab.promemoria.ui.PmTheme
import de.jamdevlab.promemoria.ui.TodayScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "de-w390dp-h844dp")
class TodayGroupTest {
    @get:Rule val compose = createComposeRule()
    private val store get() = Store.of(ApplicationProvider.getApplicationContext<Context>())
    private fun rem(title: String, t: LocalTime) = store.save(Reminder(title = title, times = listOf(t), startDate = LocalDate.now().minusDays(3)))

    @Test fun allDoneAnswersTheGroupAndFoldsIt() {
        val made = listOf(rem("Erste", LocalTime.of(0, 3)), rem("Zweite", LocalTime.of(0, 3)), rem("Später", LocalTime.of(23, 59)))
        try {
            val m = AppModel(ApplicationProvider.getApplicationContext())
            compose.setContent { PmTheme(1) { TodayScreen(m, {}) {} } }
            compose.onAllNodesWithText("Alle erledigen")[0].performClick() // other tests may leave rows in the shared store
            compose.onNodeWithText("Erledigt (2)").assertExists()
            compose.onNodeWithText("Erste").assertDoesNotExist()
            compose.onNodeWithText("Erledigt (2)").performClick()
            compose.onNodeWithText("Erste").assertExists()
        } finally { made.forEach { store.delete(it.id) } }
    }

    @Test fun onlyDoneNowEntriesShowAsExtra() {
        val r = rem("Wasser", LocalTime.of(23, 59))
        val day = LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        try {
            store.addLog(LogEntry(r.id, day + 60_000, Action.TAKEN, day + 60_000)) // "done now"
            store.addLog(LogEntry(r.id, day + 120_000, Action.TAKEN, day + 600_000)) // answered, then the time was changed
            val m = AppModel(ApplicationProvider.getApplicationContext())
            compose.setContent { PmTheme(1) { TodayScreen(m, {}) {} } }
            compose.onNodeWithText("Zusätzlich").assertExists() // visible without unfolding "done"
            compose.onNodeWithText("+1 extra").assertExists()
        } finally { store.delete(r.id) }
    }

    @Test fun historyShowsLastWeekPerReminder() {
        val r = rem("Gießen", LocalTime.of(0, 0))
        try {
            val m = AppModel(ApplicationProvider.getApplicationContext())
            compose.setContent { PmTheme(1) { HistoryScreen(m) } }
            compose.onNodeWithText("Letzte 7 Tage").assertExists()
        } finally { store.delete(r.id) }
    }
}
