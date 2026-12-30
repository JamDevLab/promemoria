package de.jamdevlab.promemoria.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class CsvTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun ms(date: String, time: String) = ZonedDateTime.of(LocalDate.parse(date), LocalTime.parse(time), zone).toInstant().toEpochMilli()

    @Test fun rowsForDoneMissedAndExtra() {
        val r = Reminder(id = 1, title = "Gießen; Balkon", times = listOf(LocalTime.of(8, 0)), startDate = LocalDate.parse("2026-03-09"))
        val now = ZonedDateTime.of(LocalDate.parse("2026-03-10"), LocalTime.of(12, 0), zone)
        val log = listOf(
            LogEntry(1, ms("2026-03-09", "08:00"), Action.TAKEN, ms("2026-03-09", "08:12"), title = "Alt", dose = "5 ml", note = "spät"),
            LogEntry(1, ms("2026-03-10", "11:00"), Action.TAKEN, ms("2026-03-10", "11:00")),
        )
        val lines = Csv.history(listOf(r), log, zone, now, listOf("d", "p", "t", "x", "s", "a", "l")) { it.name }.trimEnd().split("\r\n")
        assertEquals(listOf(
            "d;p;t;x;s;a;l",
            "2026-03-09;08:00;Alt;5 ml;DONE;08:12;12;spät",
            "2026-03-10;08:00;\"Gießen; Balkon\";;MISSED;;;",
            "2026-03-10;11:00;\"Gießen; Balkon\";;EXTRA;11:00;;",
        ), lines)
    }

    @Test fun answeredAheadIsListedButOpenIsNot() {
        val r = Reminder(id = 1, title = "A", times = listOf(LocalTime.of(18, 0), LocalTime.of(20, 0)), startDate = LocalDate.parse("2026-03-10"))
        val now = ZonedDateTime.of(LocalDate.parse("2026-03-10"), LocalTime.of(12, 0), zone)
        val log = listOf(LogEntry(1, ms("2026-03-10", "18:00"), Action.TAKEN, ms("2026-03-10", "11:00"), extra = false), LogEntry(1, ms("2026-03-11", "18:00"), Action.SKIPPED, ms("2026-03-10", "11:00")))
        assertEquals(listOf(History.Status.DONE, History.Status.SKIPPED), History.rows(listOf(r), log, zone, now).map { it.status })
    }

    @Test fun formulaLikeTitleStaysText() {
        val zone = java.time.ZoneId.of("UTC"); val now = java.time.ZonedDateTime.now(zone)
        val r = Reminder(id = 1, title = "=1+1", times = listOf(java.time.LocalTime.MIDNIGHT), startDate = now.toLocalDate())
        assertEquals(true, ";'=1+1;" in Csv.history(listOf(r), emptyList(), zone, now, listOf("a")) { it.name })
    }
}
