package de.jamdevlab.promemoria

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jamdevlab.promemoria.ui.AppModel
import de.jamdevlab.promemoria.ui.PmTheme
import de.jamdevlab.promemoria.ui.StockScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "de-w390dp-h844dp")
class StockScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun stockScreenListsTrackedMedication() {
        var opened: Long? = null
        val m = AppModel(ApplicationProvider.getApplicationContext<Context>())
        compose.setContent { PmTheme(1) { StockScreen(m, {}) { opened = it } } }
        compose.onNodeWithText("Kein Vorrat erfasst").assertExists()
        m.save(de.jamdevlab.promemoria.core.Reminder(title = "Magnesium", stock = 3, stockWarnAt = 7))
        compose.onNodeWithText("Magnesium").assertExists()
        compose.onNodeWithText("1 zum Nachfüllen").assertExists()
        compose.onNodeWithText("Magnesium").performClick()
        assert(opened == m.reminders.first { it.title == "Magnesium" }.id)
        compose.onNodeWithText("Archiv").assertDoesNotExist()
    }
}
