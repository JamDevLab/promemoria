package de.jamdevlab.promemoria.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleTest {
    @Test fun pickedTimeBecomesTheRightDay() {
        fun z(s: String) = java.time.LocalDateTime.parse(s).atZone(java.time.ZoneId.of("Europe/Berlin"))
        fun at(planned: String?, time: String, now: String) = Schedule.doneAt((planned ?: now).let { z(it) }.toLocalDate(), LocalTime.parse(time), planned?.let { z(it) }, z(now)).toLocalDateTime().toString()
        assertEquals("2026-03-10T09:12", at("2026-03-10T09:00", "09:12", "2026-03-10T12:00"))
        assertEquals("2026-03-11T00:30", at("2026-03-10T23:00", "00:30", "2026-03-11T08:00")) // after midnight
        assertEquals("2026-03-10T12:00", at("2026-03-10T09:00", "15:00", "2026-03-10T12:00")) // never in the future
        assertEquals("2026-03-09T23:00", at(null, "23:00", "2026-03-10T06:00")) // an extra from last night
    }

    private val berlin = ZoneId.of("Europe/Berlin")
    private fun at(date: String, time: String, zone: ZoneId = berlin) =
        ZonedDateTime.of(LocalDate.parse(date), LocalTime.parse(time), zone)

    private fun reminder(
        repeat: Repeat = Repeat.DAILY,
        times: List<String> = listOf("08:00"),
        start: String = "2026-01-01",
        block: (Reminder) -> Reminder = { it },
    ) = block(
        Reminder(title = "t", repeat = repeat, times = times.map(LocalTime::parse), startDate = LocalDate.parse(start))
    )

    @Test fun notificationEscalatesToAlarmAfterConfiguredMinutes() {
        val r = reminder(Repeat.DAILY, start = "2026-01-01").copy(alert = Alert.NOTIFICATION, escalateMinutes = 30, nagMinutes = 10)
        assertEquals(false, r.isAlarmAt(0, 29 * 60_000L))
        assertEquals(true, r.isAlarmAt(0, 30 * 60_000L))
        assertEquals(10 * 60_000L, r.nextNagAt(0, 0))
        assertEquals(30 * 60_000L, r.nextNagAt(0, 25 * 60_000L)) // escalation caps the gap
    }

    @Test fun snoozeRestartsEscalationCountdown() {
        val r = reminder(Repeat.DAILY, start = "2026-01-01").copy(alert = Alert.NOTIFICATION, escalateMinutes = 30, nagMinutes = 0)
        val p = Pending(1, 0).copy(since = 30 * 60_000L) // snoozed +30 at t=0
        assertEquals(false, r.isAlarmAt(p.escalateBase, 59 * 60_000L))
        assertEquals(true, r.isAlarmAt(p.escalateBase, 60 * 60_000L))
    }

    @Test fun yearlyFallsBackToFeb28InNonLeapYears() {
        val r = reminder(Repeat.YEARLY, start = "2024-02-29")
        assertEquals(true, Schedule.occursOn(r, LocalDate.of(2025, 2, 28)))
        assertEquals(true, Schedule.occursOn(r, LocalDate.of(2028, 2, 29)))
        assertEquals(false, Schedule.occursOn(r, LocalDate.of(2025, 3, 1)))
    }

    @Test fun dailyPicksLaterTimeToday() {
        val r = reminder(times = listOf("08:00", "20:00"))
        assertEquals(at("2026-03-10", "20:00"), Schedule.next(r, at("2026-03-10", "08:00")))
    }

    @Test fun dailyRollsOverToTomorrow() {
        val r = reminder(times = listOf("08:00", "20:00"))
        assertEquals(at("2026-03-11", "08:00"), Schedule.next(r, at("2026-03-10", "20:00")))
    }

    @Test fun nextIsStrictlyAfter() {
        val r = reminder()
        assertEquals(at("2026-03-11", "08:00"), Schedule.next(r, at("2026-03-10", "08:00")))
    }

    @Test fun weekdaysSkipToNextSelectedDay() {
        val r = reminder(Repeat.WEEKDAYS) { it.copy(weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)) }
        // 2026-03-14 is a Saturday.
        assertEquals(at("2026-03-16", "08:00"), Schedule.next(r, at("2026-03-14", "12:00")))
    }

    @Test fun weekdaysWithNoDaySelectedNeverFire() {
        assertNull(Schedule.next(reminder(Repeat.WEEKDAYS), at("2026-03-14", "12:00")))
    }

    @Test fun monthlyOn31stFallsBackToLastDay() {
        val r = reminder(Repeat.MONTHLY, start = "2026-01-31")
        assertEquals(at("2026-02-28", "08:00"), Schedule.next(r, at("2026-01-31", "09:00")))
        assertEquals(at("2026-03-31", "08:00"), Schedule.next(r, at("2026-02-28", "09:00")))
    }

    @Test fun onceFiresOnlyOnItsDate() {
        val r = reminder(Repeat.ONCE, start = "2026-03-12")
        assertEquals(at("2026-03-12", "08:00"), Schedule.next(r, at("2026-03-10", "12:00")))
        assertNull(Schedule.next(r, at("2026-03-12", "08:00")))
    }

    @Test fun startDateInTheFutureIsRespected() {
        val r = reminder(start = "2026-04-01")
        assertEquals(at("2026-04-01", "08:00"), Schedule.next(r, at("2026-03-10", "12:00")))
    }

    @Test fun endDateIsInclusiveAndStopsAfterwards() {
        val r = reminder { it.copy(endDate = LocalDate.parse("2026-03-12")) }
        assertEquals(at("2026-03-12", "08:00"), Schedule.next(r, at("2026-03-11", "12:00")))
        assertNull(Schedule.next(r, at("2026-03-12", "12:00")))
    }

    @Test fun pauseSkipsToTheResumeDate() {
        val r = reminder { it.copy(pausedUntil = LocalDate.parse("2026-03-20")) }
        assertEquals(at("2026-03-20", "08:00"), Schedule.next(r, at("2026-03-10", "12:00")))
    }

    @Test fun disabledNeverFires() {
        assertNull(Schedule.next(reminder { it.copy(enabled = false) }, at("2026-03-10", "12:00")))
    }

    @Test fun timeInsideDstGapMovesForward() {
        // Europe/Berlin jumps from 02:00 to 03:00 on 2026-03-29.
        val r = reminder(times = listOf("02:30"))
        assertEquals(at("2026-03-29", "03:30"), Schedule.next(r, at("2026-03-28", "12:00")))
    }

    @Test fun alarmKeepsWallClockTimeAcrossDst() {
        val r = reminder()
        val next = Schedule.next(r, at("2026-03-28", "09:00"))!!
        assertEquals(LocalTime.of(8, 0), next.toLocalTime())
        assertEquals(LocalDate.parse("2026-03-29"), next.toLocalDate())
    }

    @Test fun afterConfirmCountsFromTheConfirmation() {
        val taken = at("2026-03-10", "08:04").toInstant().toEpochMilli()
        val r = reminder { it.copy(afterConfirmHours = 8, lastConfirmedAt = taken) }
        assertEquals(at("2026-03-10", "16:04"), Schedule.next(r, at("2026-03-10", "09:00")))
    }

    @Test fun afterConfirmOverdueFiresRightAway() {
        val taken = at("2026-03-10", "08:04").toInstant().toEpochMilli()
        val r = reminder { it.copy(afterConfirmHours = 8, lastConfirmedAt = taken) }
        val now = at("2026-03-10", "20:00")
        assertEquals(now.plusSeconds(5), Schedule.next(r, now))
    }

    @Test fun overdueAfterConfirmShowsOnTodayAtItsDueTimeNotAtMidnight() {
        val today = LocalDate.now(berlin)
        val taken = today.minusDays(1).atTime(8, 0).atZone(berlin).toInstant().toEpochMilli()
        val r = reminder { it.copy(afterConfirmHours = 8, lastConfirmedAt = taken, startDate = today.minusDays(5)) }
        val due = today.minusDays(1).atTime(16, 0).atZone(berlin)
        assertEquals(listOf(due), Schedule.occurrences(r, today, berlin))
        assertEquals(emptyList<ZonedDateTime>(), Schedule.occurrences(r, today.plusDays(1), berlin))
    }

    @Test fun afterConfirmWithoutConfirmationUsesFixedTimes() {
        val r = reminder { it.copy(afterConfirmHours = 8) }
        assertEquals(at("2026-03-11", "08:00"), Schedule.next(r, at("2026-03-10", "12:00")))
    }

    @Test fun occurrencesListEveryTimeOfTheDay() {
        val r = reminder(times = listOf("20:00", "08:00"))
        val list = Schedule.occurrences(r, LocalDate.parse("2026-03-10"), berlin)
        assertEquals(listOf(at("2026-03-10", "08:00"), at("2026-03-10", "20:00")), list)
    }

    @Test fun stateReflectsLogAndClock() {
        val t = at("2026-03-10", "08:00")
        val taken = LogEntry(1, t.toInstant().toEpochMilli(), Action.TAKEN, 0)
        assertEquals(Schedule.State.TAKEN, Schedule.state(t, t.plusHours(1), taken))
        assertEquals(Schedule.State.OVERDUE, Schedule.state(t, t.plusHours(1), null))
        assertEquals(Schedule.State.OPEN, Schedule.state(t, t.minusHours(1), null))
    }

    @Test fun stockLastsStockDividedByDailyDoses() {
        val r = reminder(times = listOf("08:00", "20:00")) { it.copy(stock = 28) }
        assertEquals(14, Schedule.daysOfStock(r))
        assertNull(Schedule.daysOfStock(reminder()))
    }

    @Test
    fun totalDosesCountsEveryTimeUntilEndDate() {
        val r = reminder(times = listOf("08:00", "20:00")) { it.copy(endDate = LocalDate.parse("2026-01-07")) }
        assertEquals(14, Schedule.totalDoses(r))
        assertNull(Schedule.totalDoses(reminder()))
    }

    @Test fun everyThirdDayCountsFromStartDate() {
        val r = reminder(Repeat.DAILY, start = "2026-01-01").copy(everyDays = 3)
        assertEquals(true, Schedule.occursOn(r, LocalDate.parse("2026-01-04")))
        assertEquals(false, Schedule.occursOn(r, LocalDate.parse("2026-01-05")))
        assertEquals(at("2026-01-04", "08:00"), Schedule.next(r, at("2026-01-02", "09:00")))
    }

    @Test fun pausedReminderKeepsLoggedPastButInventsNoMisses() {
        val r = reminder(Repeat.DAILY, start = "2026-01-01").copy(id = 1, pausedUntil = LocalDate.parse("2026-02-01"))
        val day = LocalDate.parse("2026-01-10")
        assertEquals(0, Stats.occurrences(r, emptyList(), day, berlin).size)
        val log = listOf(LogEntry(1, at("2026-01-10", "08:00").toInstant().toEpochMilli(), Action.TAKEN, 0))
        assertEquals(1, Stats.occurrences(r, log, day, berlin).size)
        assertEquals(1, Stats.occurrences(r.copy(pausedUntil = null), emptyList(), day, berlin).size)
    }

    @Test fun weeklyAndMonthlyIntervalsCountFromStartDate() {
        val start = java.time.LocalDate.of(2026, 6, 3) // a Wednesday
        val w = Reminder(title = "w", repeat = Repeat.WEEKDAYS, weekdays = setOf(java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.WEDNESDAY), startDate = start, everyDays = 2)
        assertTrue(Schedule.occursOn(w, start))
        assertFalse(Schedule.occursOn(w, start.plusDays(5)))
        assertTrue(Schedule.occursOn(w, start.plusDays(12)))
        val m = Reminder(title = "m", repeat = Repeat.MONTHLY, startDate = start, everyDays = 3)
        assertFalse(Schedule.occursOn(m, start.plusMonths(1)))
        assertTrue(Schedule.occursOn(m, start.plusMonths(3)))
    }
}
