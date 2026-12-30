package de.jamdevlab.promemoria

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jamdevlab.promemoria.core.*
import de.jamdevlab.promemoria.ui.*
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-xxhdpi")
class FlowTest {
    @get:Rule val compose = createComposeRule()
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val m by lazy { AppModel(ctx) }

    @Before @After fun clean() { m.store.importJson("""{"app":"promemoria","reminders":[],"log":[]}"""); m.refresh() }

    private fun add(r: Reminder) = m.store.save(r).also { m.refresh() }

    @Test fun tappingTheBoxTicksIt() {
        val r = add(Reminder(title = "Water", isPrivate = false, times = listOf(LocalTime.MIDNIGHT)))
        compose.setContent { PmTheme(1) { TodayScreen(m, {}) {} } }
        compose.onNode(isToggleable()).assertIsOff().performClick()
        compose.onNode(isToggleable()).assertIsOn()
        assertEquals(Action.TAKEN, m.store.log().single { it.reminderId == r.id }.action)
    }

    @Test fun backAsksOnlyWhenSomethingChanged() {
        val r = add(Reminder(title = "Water", isPrivate = false))
        var closed = 0
        compose.setContent { PmTheme(1) { EditorScreen(m, r.id) { closed++ } } }
        val back = ctx.getString(R.string.cd_back)
        compose.onNodeWithContentDescription(back).performClick()
        assertEquals(1, closed)
        compose.onNodeWithText("Water").performTextReplacement("Tea")
        compose.onNodeWithContentDescription(back).performClick()
        assertEquals(1, closed)
        compose.onNodeWithText("Discard").performClick()
        assertEquals(2, closed)
        assertEquals("Water", m.store.reminder(r.id)!!.title)
    }

    @Test fun pauseMenuOffersFixedLengths() {
        var picked: LocalDate? = null
        compose.setContent { PmTheme(1) { PauseDialog({ picked = it }) {} } }
        compose.onNodeWithText("14 days", substring = true).performClick()
        assertEquals(LocalDate.now().plusDays(14), picked)
    }

    @Test fun restartedSeriesKeepsItsLength() {
        val today = LocalDate.of(2026, 5, 20)
        val old = LocalDate.of(2026, 1, 1)
        val r = Reminder(title = "A", startDate = old, endDate = old.plusDays(13), enabled = false).restarted(today)
        assertEquals(today, r.startDate); assertEquals(today.plusDays(13), r.endDate); assertTrue(r.enabled)
        assertEquals(today.plusDays(1), Reminder(title = "B", repeat = Repeat.ONCE, startDate = old).restarted(today).startDate)
    }

    @Test fun segmentSwitchesTheHistoryRange() {
        add(Reminder(title = "Water", isPrivate = false, startDate = LocalDate.now().minusDays(3)))
        compose.setContent { PmTheme(1) { HistoryScreen(m) } }
        compose.onNodeWithText("Month").performClick()
        compose.onNodeWithText("Month").assertIsSelected()
    }

    @Test fun extraIsAskedFirstThenShownInTheHistory() {
        val r = add(Reminder(title = "Water", isPrivate = false, times = listOf(LocalTime.MIDNIGHT), stock = 5))
        m.doneNow(r.id)
        assertNull(m.entry)
        compose.setContent { PmTheme(1) { EntrySheet(m); HistoryScreen(m) } }
        m.doneNow(r.id)
        assertEquals(1, m.store.log().size)
        compose.onNodeWithText("Log it").performClick()
        assertEquals(2, m.store.log().size)
        assertEquals(3, m.store.reminder(r.id)!!.stock)
        compose.onNodeWithText("1 of 1 · +1 extra").assertExists()
        compose.onNodeWithText("+1").assertExists()
    }

    @Test fun tapOpensTheEntryAndSwipeTheReminder() {
        val r = add(Reminder(title = "Water", isPrivate = false, times = listOf(LocalTime.MIDNIGHT), stock = 5))
        var edited = 0L
        compose.setContent { PmTheme(1) { EntrySheet(m) { edited = it }; TodayScreen(m, {}) { edited = it } } }
        compose.onNodeWithText("Water").performClick()
        assertEquals(0L, edited)
        compose.onNodeWithText("+").performClick()
        compose.onNodeWithText("Done").performClick()
        assertEquals(2, m.store.log().single().amount); assertEquals(3, m.store.reminder(r.id)!!.stock)
        compose.onNodeWithText("Water").performClick()
        compose.onNodeWithText("Reopen").performClick()
        assertEquals(5, m.store.reminder(r.id)!!.stock)
        compose.onNodeWithText("Water").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Edit").performClick()
        assertEquals(r.id, edited)
    }

    @Test fun swipeRightInTodayTakesBackOnlyTheEntry() {
        val r = add(Reminder(title = "Water", isPrivate = false, times = listOf(LocalTime.MIDNIGHT)))
        m.doneNow(r.id)
        compose.setContent { PmTheme(1) { TodayScreen(m, {}) {} } }
        compose.onNodeWithText("Water").performTouchInput { swipeRight() }
        compose.onNodeWithContentDescription("Take back").performClick()
        assertEquals(0, m.store.log().size); assertNotNull(m.store.reminder(r.id))
    }

    @Test fun entryListFiltersSearchesAndOpensAnEntry() {
        val zone = java.time.ZoneId.systemDefault()
        val yesterday = LocalDate.now().minusDays(1)
        val r = add(Reminder(title = "Water", isPrivate = false, times = listOf(LocalTime.MIDNIGHT), startDate = yesterday))
        add(Reminder(title = "Tea", isPrivate = false, times = listOf(LocalTime.MIDNIGHT), startDate = yesterday, endDate = yesterday))
        val at = yesterday.atStartOfDay(zone).toInstant().toEpochMilli()
        m.store.addLog(LogEntry(r.id, at, Action.TAKEN, at + 60_000, note = "with lemon")); m.refresh()
        compose.setContent { PmTheme(1) { EntrySheet(m); EntriesScreen(m, r.id) {} } }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("with lemon").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Tea").assertCountEquals(0)
        compose.onNodeWithContentDescription("Show all reminders").performClick()
        compose.onAllNodesWithText("Tea").assertCountEquals(1)
        compose.onNodeWithText("Show: All").performClick()
        compose.onNodeWithText("Missed").performClick()
        compose.onAllNodesWithText("with lemon").assertCountEquals(0)
        compose.onAllNodesWithText("Water").assertCountEquals(1) // today, not answered
        compose.onNodeWithText("Show: Missed").performClick()
        compose.onNodeWithText("All").performClick()
        compose.onNodeWithContentDescription("Search").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("LEMON")
        compose.onAllNodesWithText("Tea").assertCountEquals(0)
        compose.onNodeWithText("with lemon").performClick()
        assertEquals(EntryRef(r.id, at), m.entry)
        m.entry = null
    }

    @Test fun pastDayIsTickedAtItsPlannedTime() {
        val r = add(Reminder(title = "Water", isPrivate = false, startDate = LocalDate.now().minusDays(3)))
        val at = LocalDate.now().minusDays(1).atTime(8, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        m.answer(r.id, Action.TAKEN, at)
        assertEquals(at, m.store.log().single().at); assertFalse(m.store.log().single().extra)
    }

    @Test fun oneOffInThePastIsRefused() {
        val r = add(Reminder(title = "Water", isPrivate = false, startDate = LocalDate.now().minusDays(1), endDate = LocalDate.now().plusDays(5)))
        var closed = 0
        compose.setContent { PmTheme(1) { EditorScreen(m, r.id) { closed++ } } }
        compose.onNodeWithText(ctx.getString(R.string.row_repeat)).performClick()
        compose.onNodeWithText(ctx.getString(R.string.rep_once)).performClick()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText(ctx.getString(R.string.err_past)).assertExists()
        assertEquals(0, closed); assertEquals(Repeat.DAILY, m.store.reminder(r.id)!!.repeat)
    }

    @Test fun existingPastOneOffCanBeRenamedAndIsSavedOnce() {
        val r = add(Reminder(title = "Water", isPrivate = false, repeat = Repeat.ONCE, startDate = LocalDate.now().minusDays(1)))
        var closed = 0
        compose.setContent { PmTheme(1) { EditorScreen(m, r.id) { closed++ } } }
        compose.onNodeWithText("Water").performTextReplacement("Tea")
        compose.onNodeWithText("Save").performClick(); compose.onNodeWithText("Save").performClick()
        assertEquals("Tea", m.store.reminder(r.id)!!.title); assertEquals(1, closed)
    }

    @Test fun hoursAfterConfirmationCanBeRetyped() {
        val r = add(Reminder(title = "Water", isPrivate = false, afterConfirmHours = 8))
        compose.setContent { PmTheme(1) { EditorScreen(m, r.id) {} } }
        compose.onNodeWithText(ctx.getString(R.string.row_repeat)).performClick()
        compose.onNode(hasSetTextAction() and hasText("8")).performTextClearance()
        compose.onNode(hasSetTextAction() and hasText("")).performTextInput("12")
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Save").performClick()
        assertEquals(12, m.store.reminder(r.id)!!.afterConfirmHours)
    }

    @Test fun detailsOfAnOldReminderChangeWithoutItsSchedule() {
        val r = add(Reminder(title = "Water", isPrivate = false, startDate = LocalDate.now().minusDays(9), endDate = LocalDate.now().minusDays(3)))
        compose.setContent { PmTheme(1) { EditorScreen(m, r.id, details = true) {} } }
        compose.onNodeWithText(ctx.getString(R.string.row_time)).assertDoesNotExist()
        compose.onNodeWithText("Water").performTextReplacement("Tea")
        compose.onNodeWithText("Save").performClick()
        assertEquals(r.copy(title = "Tea"), m.store.reminder(r.id)!!.copy(templateId = r.templateId))
    }
}
