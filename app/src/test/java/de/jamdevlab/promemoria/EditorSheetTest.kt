package de.jamdevlab.promemoria

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onFirst
import de.jamdevlab.promemoria.core.Kind
import de.jamdevlab.promemoria.core.MED_TEMPLATE
import de.jamdevlab.promemoria.core.TASK_TEMPLATE
import org.junit.Assert.assertEquals
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jamdevlab.promemoria.ui.AppModel
import de.jamdevlab.promemoria.ui.EditorScreen
import de.jamdevlab.promemoria.ui.PmTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "de-w390dp-h844dp")
class EditorSheetTest {
    @get:Rule val compose = createComposeRule()

    @Test fun repeatOptionsOnlyAppearInTheSheet() {
        val m = AppModel(ApplicationProvider.getApplicationContext<Context>())
        compose.setContent { PmTheme(1) { EditorScreen(m, null) {} } }
        compose.onAllNodesWithText("Monatlich").assertCountEquals(0)
        compose.onNodeWithText("Wiederholen").performClick()
        compose.onNodeWithText("Monatlich").assertExists()
    }

    @Test fun newReminderStartsWithTaskTemplate() {
        val m = AppModel(ApplicationProvider.getApplicationContext<Context>())
        compose.setContent { PmTheme(1) { EditorScreen(m, null) {} } }
        compose.onAllNodesWithText("Typ").assertCountEquals(0)
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Tropfen")
        compose.onNodeWithText("Speichern").performClick()
        compose.waitForIdle()
        val task = m.reminders.single { it.title == "Tropfen" }
        m.reminders.forEach { m.delete(it.id) } // the store is shared with the other test classes
        assertEquals(TASK_TEMPLATE, task.templateId); assertEquals(Kind.TASK, task.kind)
    }

    @Test fun medicationTemplateSetsKindAndPresets() {
        val m = AppModel(ApplicationProvider.getApplicationContext<Context>())
        m.saveTemplates(m.templates.map { if (it.id == MED_TEMPLATE) it.copy(icon = "eyedropper", nagMinutes = 15) else it })
        compose.setContent { PmTheme(1) { EditorScreen(m, null) {} } }
        compose.onNodeWithText("Medikament").performClick()
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Tropfen")
        compose.onNodeWithText("Speichern").performClick()
        compose.waitForIdle()
        val r = m.reminders.single { it.title == "Tropfen" }
        m.reminders.forEach { m.delete(it.id) }
        assertEquals(MED_TEMPLATE, r.templateId); assertEquals(Kind.MEDICATION, r.kind)
        assertEquals("eyedropper", r.icon); assertEquals(15, r.nagMinutes)
    }

    @Test fun switchingTemplateResetsOptionsItLeavesUnset() {
        val m = AppModel(ApplicationProvider.getApplicationContext<Context>())
        m.saveTemplates(m.templates.map { when (it.id) { MED_TEMPLATE -> it.copy(icon = "eyedropper", nagMinutes = 15); TASK_TEMPLATE -> it.copy(icon = null, nagMinutes = null); else -> it } })
        compose.setContent { PmTheme(1) { EditorScreen(m, null) {} } }
        compose.onNodeWithText("Medikament").performClick()
        compose.onNodeWithText("Aufgabe").performClick()
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Wechsel")
        compose.onNodeWithText("Speichern").performClick()
        compose.waitForIdle()
        val r = m.reminders.single { it.title == "Wechsel" }
        m.reminders.forEach { m.delete(it.id) }
        assertEquals(Kind.TASK, r.kind); assertEquals("", r.icon); assertEquals(10, r.nagMinutes)
    }

    @Test fun statusPausedSetsAPauseDate() {
        val m = AppModel(ApplicationProvider.getApplicationContext<Context>())
        compose.setContent { PmTheme(1) { EditorScreen(m, null) {} } }
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Pause")
        compose.onNodeWithText("Mehr Optionen").performClick()
        compose.onNodeWithText("Status").performClick()
        compose.onNodeWithText("Pausiert").performClick()
        compose.onNodeWithText("Pausiert bis").assertExists()
        compose.onNodeWithText("Archiv").performClick()
        compose.onNodeWithText("Pausiert bis").assertDoesNotExist()
        compose.onNodeWithText("Pausiert").performClick()
        compose.onNodeWithText("Speichern").performClick()
        compose.waitForIdle()
        val r = m.reminders.single { it.title == "Pause" }
        m.reminders.forEach { m.delete(it.id) }
        assertEquals(true, r.enabled); assertEquals(java.time.LocalDate.now().plusDays(7), r.pausedUntil)
    }

    @Test fun plusOpensTheTemplateEditor() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val m = AppModel(ctx)
        compose.setContent { PmTheme(1) { EditorScreen(m, null) {} } }
        compose.onNodeWithContentDescription(ctx.getString(R.string.cd_template)).performClick()
        compose.onNodeWithText("Verhalten").assertExists()
    }
}
