package de.jamdevlab.promemoria.data

import de.jamdevlab.promemoria.core.Reminder
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JsonTest {
    @Test fun entryKeepsWhatWasLogged() {
        val e = de.jamdevlab.promemoria.core.LogEntry(1, 60_000, de.jamdevlab.promemoria.core.Action.TAKEN, 60_000, extra = false, title = "A", dose = "", note = "n", amount = 2)
        assertEquals(e, Json.logEntry(Json.toJson(e)))
        // Old entries have no flag: done at its own time means extra.
        val old = org.json.JSONObject("""{"id":1,"scheduledAt":5000,"action":"TAKEN","at":5000}""")
        assertEquals(true, Json.logEntry(old).extra); assertEquals(null, Json.logEntry(old).title)
    }

    @Test
    fun iconSurvivesRoundtrip() {
        assertEquals("bell", Json.reminder(Json.toJson(Reminder(title = "t", icon = "bell"))).icon)
    }

    @Test
    fun soundSurvivesRoundtripAndDefaultsToEmpty() {
        assertEquals("content://media/1", Json.reminder(Json.toJson(Reminder(title = "t", sound = "content://media/1"))).sound)
        assertEquals("", Json.reminder(Json.toJson(Reminder(title = "t"))).sound)
    }

    @Test
    fun oldBackupWithoutIconGetsDefault() {
        val o = Json.toJson(Reminder(title = "t")).also { it.remove("icon") }
        assertEquals("", Json.reminder(JSONObject(o.toString())).icon)
    }

    @org.junit.Test fun loggedTimeFollowsTheWallClockAcrossTimeZones() {
        val old = java.util.TimeZone.getDefault()
        fun at(zone: String) = java.time.LocalDateTime.of(2026, 6, 1, 8, 0).atZone(java.time.ZoneId.of(zone)).toInstant().toEpochMilli()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin"))
            val o = Json.toJson(de.jamdevlab.promemoria.core.LogEntry(1, at("Europe/Berlin"), de.jamdevlab.promemoria.core.Action.TAKEN, 5))
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Tokyo"))
            org.junit.Assert.assertEquals(at("Asia/Tokyo"), Json.logEntry(o).scheduledAt)
        } finally { java.util.TimeZone.setDefault(old) }
    }

    @Test fun templatePresetsRoundTripAndOldTemplatesStayUnset() {
        val full = de.jamdevlab.promemoria.core.Template("M", de.jamdevlab.promemoria.core.Kind.MEDICATION, de.jamdevlab.promemoria.core.Repeat.DAILY,
            de.jamdevlab.promemoria.core.Alert.ALARM, id = 3, time = java.time.LocalTime.of(7, 30), color = 0xFF112233.toInt(), icon = "pill",
            isPrivate = false, dose = "1 tablet", stockWarnAt = 5, packSize = 20,
            ongoing = true, nagMinutes = 0, escalateMinutes = 30, bypassDnd = true, afterConfirmHours = 8)
        assertEquals(full, Json.template(JSONObject(Json.toJson(full).toString())))
        val old = Json.template(JSONObject("""{"name":"X","kind":"TASK","repeat":"DAILY","alert":"ALARM"}"""))
        assertEquals(null, old.time); assertEquals(null, old.isPrivate); assertEquals(null, old.packSize); assertEquals(null, old.nagMinutes); assertEquals(null, old.bypassDnd)
        assertEquals(-2L, Json.reminder(Json.toJson(Reminder(title = "t", templateId = -2))).templateId)
        assertEquals(20, Json.reminder(Json.toJson(Reminder(title = "t", packSize = 20))).packSize)
    }
}
