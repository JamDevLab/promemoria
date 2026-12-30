package de.jamdevlab.promemoria.data

import de.jamdevlab.promemoria.core.Action
import de.jamdevlab.promemoria.core.Alert
import de.jamdevlab.promemoria.core.CustomField
import de.jamdevlab.promemoria.core.Template
import de.jamdevlab.promemoria.core.Kind
import de.jamdevlab.promemoria.core.LogEntry
import de.jamdevlab.promemoria.core.Pending
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.core.Repeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

// Robolectric only provides org.json here; the store itself is plain Kotlin.
// SDK 35: Robolectric's SDK 36 needs Java 21, the Gradle toolchain here is 17.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private val full = Reminder(
        title = "Magnesium", dose = "400 mg", kind = Kind.MEDICATION,
        times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 30)), repeat = Repeat.WEEKDAYS,
        weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), startDate = LocalDate.parse("2026-03-01"),
        endDate = LocalDate.parse("2026-12-31"), pausedUntil = LocalDate.parse("2026-04-01"),
        afterConfirmHours = 8, alert = Alert.NOTIFICATION, nagMinutes = 5, ongoing = true, isPrivate = false,
        alias = "Vitamine", note = "with water", color = 0xFF123456.toInt(), stock = 28, stockWarnAt = 7, enabled = false,
        lastConfirmedAt = 1234L,
    )

    @Test fun onlyScheduleChangesAreKeptAsHistory() {
        val store = Store(tmp.root)
        val a = store.save(full)
        store.save(a.copy(title = "renamed", stock = 3))
        assertTrue(store.reminder(a.id)!!.past.isEmpty())
        store.save(a.copy(times = listOf(LocalTime.of(9, 0))), now = 5000)
        val past = Store(tmp.root).reminder(a.id)!!.past
        assertEquals(listOf(5000L), past.map { it.until })
        assertEquals(full.times, past.single().def.times)
    }

    @Test fun deletedIdIsNotReusedWhileItHasHistory() {
        val store = Store(tmp.root)
        val a = store.save(Reminder(title = "a"))
        store.delete(a.id)
        store.addLog(LogEntry(a.id, 1000L, Action.TAKEN, 1000L)) // left behind by an older version
        assertTrue(store.save(Reminder(title = "b")).id != a.id)
    }

    @Test fun saveAssignsIdsAndRoundTripsEveryField() {
        val store = Store(tmp.root)
        val saved = store.save(full)
        assertEquals(1L, saved.id)
        assertEquals(full.copy(id = 1), Store(tmp.root).reminder(1))
        assertEquals(2L, store.save(full).id)
    }

    @Test fun saveWithExistingIdReplaces() {
        val store = Store(tmp.root)
        val a = store.save(full)
        store.save(a.copy(title = "Changed"))
        assertEquals(listOf("Changed"), store.reminders().map { it.title })
    }

    @Test fun deleteRemovesReminderAndItsPendingAlert() {
        val store = Store(tmp.root)
        val a = store.save(full)
        store.setPending(Pending(a.id, 10L))
        store.delete(a.id)
        assertTrue(store.reminders().isEmpty())
        assertNull(store.pending(a.id))
    }

    @Test fun pendingIsReplacedPerReminder() {
        val store = Store(tmp.root)
        store.setPending(Pending(1, 10L, 0))
        store.setPending(Pending(1, 10L, 3))
        assertEquals(listOf(Pending(1, 10L, 3)), store.pending())
    }

    @Test fun logKeepsEntriesInOrder() {
        val store = Store(tmp.root)
        store.addLog(LogEntry(1, 10L, Action.TAKEN, 11L))
        store.addLog(LogEntry(1, 20L, Action.SKIPPED, 21L))
        assertEquals(listOf(Action.TAKEN, Action.SKIPPED), store.log().map { it.action })
    }

    @Test fun corruptFileIsSetAsideInsteadOfCrashing() {
        File(tmp.root, "reminders.json").writeText("{not json")
        val store = Store(tmp.root)
        assertTrue(store.reminders().isEmpty())
        assertTrue(tmp.root.list()!!.any { it.startsWith("reminders.json.") && it.endsWith(".corrupt") })
    }

    @Test fun oneUnreadableEntryDoesNotTakeTheOthers() {
        val a = Store(tmp.root)
        a.save(Reminder(title = "good")); a.save(Reminder(title = "bad"))
        val f = File(tmp.root, "reminders.json")
        val json = org.json.JSONArray(f.readText()).also { it.getJSONObject(1).put("start", "broken") }
        f.writeText(json.toString())
        assertEquals(listOf("good"), Store(tmp.root).reminders().map { it.title })
        assertTrue(tmp.root.list()!!.any { it.endsWith(".corrupt") })
        assertEquals(listOf("good"), Store(tmp.root).reminders().map { it.title })
    }

    @Test fun deleteHandsBackTheHistoryForUndo() {
        val store = Store(tmp.root)
        val a = store.save(Reminder(title = "a"))
        store.addLog(LogEntry(a.id, 1000L, Action.TAKEN, 1000L)); store.addLog(LogEntry(99, 1000L, Action.TAKEN, 1000L))
        val gone = store.delete(a.id)
        assertEquals(listOf(99L), store.log().map { it.reminderId })
        store.addLog(gone); store.save(a)
        assertEquals(1, store.log().count { it.reminderId == a.id })
    }

    @Test fun backupRoundTripAndBadFileChangesNothing() {
        val a = Store(tmp.newFolder("a"))
        val saved = a.save(full)
        a.addLog(LogEntry(saved.id, 1000, Action.TAKEN, 2000))
        val b = Store(tmp.newFolder("b"))
        b.save(full.copy(title = "old"))
        assertEquals(1, b.importJson(a.exportJson()))
        assertEquals(listOf(saved), b.reminders())
        assertEquals(1, b.log().size)
        try { b.importJson("{\"app\":\"other\"}"); org.junit.Assert.fail() } catch (e: IllegalArgumentException) {}
        assertEquals(listOf(saved), b.reminders())
    }

    @Test fun customFieldsAndTemplatesSurviveExportImport() {
        val a = Store(tmp.newFolder())
        a.save(Reminder(title = "BP", fields = listOf(CustomField("Blood pressure", "120/80"))))
        a.saveTemplates(listOf(Template("Vitals", Kind.MEDICATION, Repeat.DAILY, Alert.NOTIFICATION, listOf("Blood pressure"))))
        val b = Store(tmp.newFolder())
        b.importJson(a.exportJson())
        assertEquals(listOf(CustomField("Blood pressure", "120/80")), b.reminders().single().fields)
        assertEquals(a.templates(), b.templates())
    }

    @Test fun backupWithABadTemplateChangesNothing() {
        val s = Store(tmp.newFolder())
        val kept = s.save(Reminder(title = "kept"))
        val r = runCatching { s.importJson("""{"app":"promemoria","reminders":[],"log":[],"templates":["broken"]}""") }
        assertTrue(r.isFailure)
        assertEquals(listOf(kept), s.reminders())
    }

    @Test fun oldTemplatesWithoutIdGetStableIds() {
        val dir = tmp.newFolder()
        File(dir, "templates.json").writeText("""[{"name":"A","kind":"TASK","repeat":"DAILY","alert":"ALARM"},{"name":"A","kind":"TASK","repeat":"DAILY","alert":"ALARM"}]""")
        val s = Store(dir)
        val t = s.templates()
        assertEquals(listOf(1L, 2L), t.map { it.id })
        s.saveTemplates(t.filter { it.id != 1L })
        assertEquals(listOf(t[1]), s.templates())
    }
}
