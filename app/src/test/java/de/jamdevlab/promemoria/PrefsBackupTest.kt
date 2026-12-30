package de.jamdevlab.promemoria

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.jamdevlab.promemoria.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PrefsBackupTest {
    @Test fun settingsSurviveBackupButFiltersDoNot() {
        val p = Prefs(ApplicationProvider.getApplicationContext<Context>())
        p.theme = 2; p.neutralLock = false; p.showArchive = true
        val json = p.toJson()
        assertFalse(json.has("showArchive"))
        p.theme = 0; p.neutralLock = true
        p.fromJson(json)
        assertEquals(2, p.theme); assertFalse(p.neutralLock)
        p.theme = 0; p.neutralLock = true; p.showArchive = false
    }

    @Test fun invalidSettingsInABackupAreSkipped() {
        val p = Prefs(ApplicationProvider.getApplicationContext<Context>())
        p.fromJson(org.json.JSONObject("""{"theme":"x","accent":99,"neutralLock":1,"packSizes":5,"alarmVolume":50}"""))
        assertEquals(0, p.theme); assertEquals(0, p.accent); assertEquals(true, p.neutralLock); assertEquals(listOf(20, 50, 100), p.packSizes)
        assertEquals(50, p.alarmVolume)
        p.alarmVolume = 100
    }
}
