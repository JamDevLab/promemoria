package de.jamdevlab.promemoria

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.data.Store
import de.jamdevlab.promemoria.ui.AppModel
import de.jamdevlab.promemoria.ui.HistoryScreen
import de.jamdevlab.promemoria.ui.PmTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "de-w390dp-h844dp")
class HistoryMonthTest {
    @get:Rule val compose = createComposeRule()

    private fun title(ym: YearMonth) = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()).format(ym.atDay(1))

    @Test fun arrowsChangeTheMonth() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Store.of(ctx).save(Reminder(title = "x"))
        val m = AppModel(ctx)
        compose.setContent { PmTheme(1) { HistoryScreen(m) } }
        val now = YearMonth.now()
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText(title(now.minusMonths(1))).assertExists()
        compose.onNodeWithContentDescription("Weiter").performClick()
        compose.onNodeWithText(title(now)).assertExists()
        compose.onNodeWithContentDescription("Weiter").performClick() // planned days are browsable
        compose.onNodeWithText(title(now.plusMonths(1))).assertExists()
        compose.onAllNodesWithText(" geplant", substring = true).assertCountEquals(1)
    }
}
