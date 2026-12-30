package de.jamdevlab.promemoria.screenshots

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.ui.Modifier
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jamdevlab.promemoria.core.DEFAULT_COLOR
import de.jamdevlab.promemoria.core.Kind
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.ui.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import java.time.LocalTime

/** Robolectric always says no, which would put a warning banner on every Today shot. */
@org.robolectric.annotation.Implements(android.app.NotificationManager::class)
class FullScreenAllowed : org.robolectric.shadows.ShadowNotificationManager() {
    @org.robolectric.annotation.Implementation fun canUseFullScreenIntent() = true
}

/** Renders screens to PNG for comparing with the design. Run: ./gradlew testDebugUnitTest -Pscreenshots --tests '*DesignShotsTest*' (a TZ where it is mid-morning gives the best Today screen) */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "de-w390dp-h844dp-xxhdpi", shadows = [FullScreenAllowed::class])
class DesignShotsTest {
    @get:Rule val compose = createComposeRule()

    /** Every shot starts from the same demo data. */
    @org.junit.After fun reset() { de.jamdevlab.promemoria.data.Store.of(ApplicationProvider.getApplicationContext<Context>()).importJson("""{"app":"promemoria","reminders":[],"log":[]}""") }

    private val en = System.getenv("SHOTS_LANG") == "en"

    private fun shot(name: String, dark: Boolean = false, act: () -> Unit = {}, prepare: (AppModel) -> Unit = {}, content: @androidx.compose.runtime.Composable (AppModel) -> Unit) {
        if (en) org.robolectric.RuntimeEnvironment.setQualifiers("+en")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        // No permission banner and no lock icons in the README shots.
        org.robolectric.Shadows.shadowOf(ctx as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS, android.Manifest.permission.USE_FULL_SCREEN_INTENT)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val m = AppModel(ctx)
        if (m.reminders.isEmpty()) {
            m.save(Reminder(title = "Ibuprofen", dose = if (en) "1 tablet · 400 mg" else "1 Tbl. · 400 mg", kind = Kind.MEDICATION, isPrivate = false, times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), stock = 24, startDate = java.time.LocalDate.now().minusDays(7)))
            m.save(Reminder(title = if (en) "Take out trash" else "Müll rausbringen", isPrivate = false, times = listOf(LocalTime.of(18, 30)), color = 0xFF1F7A6F.toInt(), startDate = java.time.LocalDate.now().minusDays(7)))
            m.save(Reminder(title = "Vitamin D", dose = if (en) "2000 IU" else "2000 IE", kind = Kind.MEDICATION, isPrivate = false, times = listOf(LocalTime.of(20, 30)), color = 0xFF9A5B00.toInt(), stock = 6, startDate = java.time.LocalDate.now().minusDays(7)))
            val zone = java.time.ZoneId.systemDefault()
            for ((id, t) in listOf(1L to LocalTime.of(8, 0), 1L to LocalTime.of(20, 0), 2L to LocalTime.of(18, 30), 3L to LocalTime.of(20, 30))) for (d in 0L..7L) {
                val at = java.time.LocalDate.now().minusDays(d).atTime(t).atZone(zone).toInstant().toEpochMilli()
                if (at > System.currentTimeMillis() || (d == 3L && t.hour == 20) || (d == 6L && id == 2L)) continue
                m.store.addLog(de.jamdevlab.promemoria.core.LogEntry(id, at, de.jamdevlab.promemoria.core.Action.TAKEN, at + 240_000))
            }
            m.refresh()
        }
        prepare(m)
        compose.mainClock.autoAdvance = false
        compose.setContent { PmTheme(if (dark) 2 else 1) { Box(Modifier.fillMaxSize().background(LocalPm.current.bg).systemBarsPadding()) { content(m) } } }
        compose.mainClock.advanceTimeBy(1_500)
        act()
        compose.mainClock.advanceTimeBy(1_000)
        val out = File("../.tools/shots" + if (en) "/en" else "").apply { mkdirs() }
        System.setProperty("roborazzi.test.record", "true")
        compose.onRoot().captureRoboImage(File(out, "$name.png").path)
    }

    @Test fun editor() = shot("editor") { EditorScreen(it, null) {} }
    @Test fun editorDark() = shot("editor-dark", dark = true) { EditorScreen(it, 1) {} }
    @Test fun today() = shot("today") { TodayScreen(it, {}) {} }
    @Test fun todayDark() = shot("today-dark", dark = true) { TodayScreen(it, {}) {} }
    @Test fun allDark() = shot("all-dark", dark = true) { AllScreen(it, {}) {} }
    @Test fun historyDark() = shot("history-dark", dark = true) { HistoryScreen(it) }
    @Test fun stock() = shot("stock") { StockScreen(it, {}) }
    @Test fun templates() = shot("templates-dark", dark = true) { TemplatesScreen(it) {} }
    @Test fun all() = shot("all") { AllScreen(it, {}) {} }
    @Test fun history() = shot("history") { HistoryScreen(it) }
    // The list is put together off the main thread, so the paused test clock has to wait for it.
    @Test fun entries() = shot("entries", act = { Thread.sleep(500) }, prepare = ::withNote) { EntriesScreen(it, null) {} }
    @Test fun entriesDark() = shot("entries-dark", dark = true, act = { Thread.sleep(500) }, prepare = ::withNote) { EntriesScreen(it, 1) {} }
    private fun withNote(m: AppModel) { m.log.first().let { m.store.replaceLog(it, it.copy(note = if (en) "After breakfast" else "Nach dem Frühstück")) }; m.refresh() }
    @Test fun historyMonth() = shot("history-month", dark = true, act = { compose.onNodeWithText(if (en) "Month" else "Monat").performClick() }) { HistoryScreen(it) }
    @Test fun alarm() = shot("alarm") { m -> AlarmScreen(m.reminders.first().copy(note = if (en) "After breakfast, with a glass of water." else "Nach dem Frühstück, mit einem Glas Wasser.", isPrivate = false, color = DEFAULT_COLOR), System.currentTimeMillis()) {} }
    @Test fun settings() = shot("settings") { SettingsScreen(it, {}) }
    // Accessibility check at the largest system font size; not used in the README.
    @Test fun todayBigFont() { org.robolectric.RuntimeEnvironment.setFontScale(2f); shot("a11y-today") { TodayScreen(it, {}) {} } }
    @Test fun editorBigFont() { org.robolectric.RuntimeEnvironment.setFontScale(2f); shot("a11y-editor") { EditorScreen(it, 1) {} } }

    // New views, checked by eye only.
    private fun ended() = Reminder(title = "Antibiotikum", dose = "1 Tbl.", kind = Kind.MEDICATION, isPrivate = false, times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), note = "Mit Wasser", startDate = java.time.LocalDate.now().minusDays(20), endDate = java.time.LocalDate.now().minusDays(10))
    @Test fun archive() = shot("archive") { m -> ArchiveScreen(m, ended(), {}, {}) {} }
    @Test fun archiveDark() = shot("archive-dark", dark = true) { m -> ArchiveScreen(m, ended(), {}, {}) {} }

    private fun withExtra(m: AppModel) { val now = System.currentTimeMillis(); m.store.addLog(de.jamdevlab.promemoria.core.LogEntry(1, now, de.jamdevlab.promemoria.core.Action.TAKEN, now)); m.refresh() }
    @Test fun extraToday() = shot("extra-today", prepare = ::withExtra) { m -> TodayScreen(m, {}) {} }
    @Test fun extraHistory() = shot("extra-history", prepare = ::withExtra) { m -> HistoryScreen(m) }
    @Test fun oldDetails() = shot("old-details") { m -> EditorScreen(m, 1, details = true) {} }
    @Test fun swipe() = shot("swipe", act = { compose.onNodeWithText("Vitamin D").performTouchInput { swipeLeft() } }, prepare = { m -> m.reminders.first { it.title == "Vitamin D" }.let { m.save(it.copy(pausedUntil = java.time.LocalDate.now().plusDays(7))) } }) { m -> AllScreen(m, {}) {} }

    // The sheet lives in its own window, so the screen itself is captured instead of the root node.
    private fun sheet(name: String, dark: Boolean = false, prepare: (AppModel) -> Unit) {
        shot(name, dark, prepare = prepare) { m -> TodayScreen(m, {}) {}; EntrySheet(m) {} }
        com.github.takahirom.roborazzi.captureScreenRoboImage(File("../.tools/shots/$name.png").path)
    }
    private fun ms(day: Long, h: Int) = java.time.LocalDate.now().minusDays(day).atTime(h, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    @Test fun entryOpen() = sheet("entry-open") { it.entry = EntryRef(1, ms(0, 8)) }
    @Test fun entryDone() = sheet("entry-done", dark = true) { it.entry = EntryRef(1, ms(1, 8)) }
    @Test fun entryExtra() = sheet("entry-extra") { it.entry = EntryRef(1, null) }
    @Test fun swipeToday() = shot("swipe-today", act = { compose.onNodeWithText("Vitamin D").performTouchInput { swipeLeft() } }) { m -> TodayScreen(m, {}) {} }
}
