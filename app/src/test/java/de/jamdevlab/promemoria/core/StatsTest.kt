package de.jamdevlab.promemoria.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class StatsTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val r = Reminder(id = 1, title = "t", times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), startDate = LocalDate.parse("2026-03-01"))
    private fun ms(date: String, time: String) = ZonedDateTime.of(LocalDate.parse(date), LocalTime.parse(time), zone).toInstant().toEpochMilli()
    private fun taken(date: String, time: String, lateMin: Long = 0) = LogEntry(1, ms(date, time), Action.TAKEN, ms(date, time) + lateMin * 60_000)
    private val now = ZonedDateTime.of(LocalDate.parse("2026-03-10"), LocalTime.of(21, 0), zone)

    @Test fun adherenceCountsOnlyDueAlerts() {
        val log = listOf(taken("2026-03-10", "08:00", 6))
        val s = Stats.summary(listOf(r), log, LocalDate.parse("2026-03-10"), LocalDate.parse("2026-03-11"), zone, now)
        assertEquals(2, s.planned)
        assertEquals(1, s.taken)
        assertEquals(1, s.missed)
        assertEquals(50, s.adherence)
        assertEquals(6, s.avgDelayMin)
    }

    @Test fun noPlannedAlertsMeansNoAdherence() {
        val s = Stats.summary(emptyList(), emptyList(), LocalDate.parse("2026-03-10"), LocalDate.parse("2026-03-10"), zone, now)
        assertNull(s.adherence)
    }

    @Test fun dayStatusDistinguishesAllPartialMissed() {
        val d = LocalDate.parse("2026-03-10")
        assertEquals(Stats.Day.ALL, Stats.day(listOf(r), listOf(taken("2026-03-10", "08:00"), taken("2026-03-10", "20:00")), d, zone, now))
        assertEquals(Stats.Day.PARTIAL, Stats.day(listOf(r), listOf(taken("2026-03-10", "08:00")), d, zone, now))
        assertEquals(Stats.Day.MISSED, Stats.day(listOf(r), emptyList(), d, zone, now))
        assertEquals(Stats.Day.NONE, Stats.day(listOf(r), emptyList(), LocalDate.parse("2026-02-01"), zone, now))
    }

    @Test fun todayIsNotMissedWhileDosesAreStillOpen() {
        val d = LocalDate.parse("2026-03-10")
        assertEquals(Stats.Day.NONE, Stats.day(listOf(r), emptyList(), d, zone, now.withHour(12)))
    }

    @Test fun laterScheduleChangesDoNotRewriteThePast() {
        val changed = r.copy(times = listOf(LocalTime.of(9, 0)), past = listOf(Past(ms("2026-03-10", "12:00"), r)))
        fun times(date: String) = Stats.occurrences(changed, emptyList(), LocalDate.parse(date), zone).map { it.toLocalTime().toString() }
        assertEquals(listOf("08:00", "20:00"), times("2026-03-05"))
        assertEquals(listOf("08:00"), times("2026-03-10"))
        assertEquals(listOf("09:00"), times("2026-03-11"))
    }

    @Test fun pausingKeepsEarlierMissesAndAddsNone() {
        val paused = r.copy(pausedUntil = LocalDate.parse("2026-03-20"), past = listOf(Past(ms("2026-03-08", "12:00"), r)))
        assertEquals(2, Stats.occurrences(paused, emptyList(), LocalDate.parse("2026-03-05"), zone).size)
        assertEquals(0, Stats.occurrences(paused, emptyList(), LocalDate.parse("2026-03-09"), zone).size)
    }

    @Test fun streakStopsAtTheFirstBrokenDay() {
        val log = listOf(
            taken("2026-03-10", "08:00"), taken("2026-03-10", "20:00"),
            taken("2026-03-09", "08:00"), taken("2026-03-09", "20:00"),
            taken("2026-03-08", "08:00"), // evening missed on the 8th
        )
        assertEquals(2, Stats.streak(listOf(r), log, LocalDate.parse("2026-03-10"), zone, now))
    }

    @Test fun hoursAfterConfirmationCountsItsAnswers() {
        val zone = java.time.ZoneId.of("UTC"); val now = java.time.ZonedDateTime.now(zone); val today = now.toLocalDate()
        val log = (1L..4L).map { val t = today.minusDays(it).atTime(8, 0).atZone(zone).toInstant().toEpochMilli(); LogEntry(7, t, Action.TAKEN, t) }
        val r = Reminder(id = 7, title = "x", startDate = today.minusDays(5), afterConfirmHours = 8, lastConfirmedAt = log.first().at)
        val s = Stats.summary(listOf(r), log, today.minusDays(5), today.minusDays(1), zone, now)
        assertEquals(4, s.planned); assertEquals(4, s.taken)
    }
}
