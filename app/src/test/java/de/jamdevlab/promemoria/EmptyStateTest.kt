package de.jamdevlab.promemoria

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jamdevlab.promemoria.ui.AllScreen
import de.jamdevlab.promemoria.ui.AppModel
import de.jamdevlab.promemoria.ui.HistoryScreen
import de.jamdevlab.promemoria.ui.PmTheme
import de.jamdevlab.promemoria.ui.TodayScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "de-w390dp-h844dp")
class EmptyStateTest {
    @get:Rule val compose = createComposeRule()
    private fun model() = AppModel(ApplicationProvider.getApplicationContext<Context>())

    @Test fun todayExplainsHowToStart() {
        val m = model()
        compose.setContent { PmTheme(1) { TodayScreen(m, {}) {} } }
        compose.onNodeWithText("Noch keine Erinnerungen").assertExists()
        compose.onNodeWithText("Tippe unten auf +, um die erste anzulegen.").assertExists()
    }

    @Test fun allExplainsHowToStart() {
        val m = model()
        compose.setContent { PmTheme(1) { AllScreen(m, {}) {} } }
        compose.onNodeWithText("Noch keine Erinnerungen").assertExists()
    }

    @Test fun historyShowsPlaceholderInsteadOfEmptyStatistics() {
        val m = model()
        compose.setContent { PmTheme(1) { HistoryScreen(m) } }
        compose.onNodeWithText("Noch nichts bestätigt.").assertExists()
    }
}
