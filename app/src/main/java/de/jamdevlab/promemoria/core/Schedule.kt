package de.jamdevlab.promemoria.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Pure next-occurrence logic (no Android types), so it can be unit-tested on the JVM. */
object Schedule {
    // Longest real gap is a monthly reminder across a pause (a few months); this is a generous bound.
    private const val MAX_DAYS = 3200

    fun occursOn(r: Reminder, date: LocalDate): Boolean {
        if (date < r.startDate) return false
        if (r.endDate != null && date > r.endDate) return false
        if (r.pausedUntil != null && date < r.pausedUntil) return false
        val every = r.everyDays.coerceAtLeast(1)
        return when (r.repeat) {
            Repeat.ONCE -> date == r.startDate
            Repeat.DAILY -> ChronoUnit.DAYS.between(r.startDate, date) % every == 0L
            Repeat.WEEKDAYS -> date.dayOfWeek in r.weekdays && ChronoUnit.WEEKS.between(r.startDate.with(DayOfWeek.MONDAY), date.with(DayOfWeek.MONDAY)) % every == 0L
            // The 31st falls back to the last day of shorter months.
            // Feb 29 falls back to Feb 28 in non-leap years.
            Repeat.YEARLY -> date.monthValue == r.startDate.monthValue && date.dayOfMonth == minOf(r.startDate.dayOfMonth, date.month.length(date.isLeapYear))
            Repeat.MONTHLY -> date.dayOfMonth == minOf(r.startDate.dayOfMonth, date.lengthOfMonth()) && ChronoUnit.MONTHS.between(r.startDate.withDayOfMonth(1), date.withDayOfMonth(1)) % every == 0L
        }
    }

    /** Total doses from startDate to endDate (all times of every matching day); null without an end date. */
    fun totalDoses(r: Reminder): Int? {
        val end = r.endDate ?: return null
        val open = r.copy(pausedUntil = null)
        val days = generateSequence(r.startDate) { it.plusDays(1) }.takeWhile { it <= end }.count { occursOn(open, it) }
        return days * r.times.size
    }

    /** First alert strictly after [after], or null if there is none (disabled, ended, one-off in the past). */
    fun next(r: Reminder, after: ZonedDateTime): ZonedDateTime? {
        if (!r.enabled || r.times.isEmpty()) return null
        if (r.afterConfirmHours > 0 && r.repeat != Repeat.ONCE && r.lastConfirmedAt != null) return nextAfterConfirm(r, after)
        val times = r.times.sorted()
        var date = maxOf(after.toLocalDate(), r.startDate, r.pausedUntil ?: LocalDate.MIN)
        repeat(MAX_DAYS) {
            if (r.endDate != null && date > r.endDate) return null
            if (r.repeat == Repeat.ONCE && date > r.startDate) return null
            if (occursOn(r, date)) {
                for (t in times) {
                    // ZonedDateTime.of moves a time inside a DST gap forward and takes the earlier offset on overlaps.
                    val z = ZonedDateTime.of(date, t, after.zone)
                    if (z.isAfter(after)) return z
                }
            }
            date = date.plusDays(1)
        }
        return null
    }

    private fun dueAfterConfirm(r: Reminder, zone: ZoneId): ZonedDateTime? {
        var c = Instant.ofEpochMilli(r.lastConfirmedAt!!).atZone(zone).plusHours(r.afterConfirmHours.toLong())
        r.pausedUntil?.let { p -> if (c.toLocalDate() < p) c = p.atTime(r.times.minOrNull()!!).atZone(zone) }
        return c.takeUnless { r.endDate != null && it.toLocalDate() > r.endDate }
    }

    private fun nextAfterConfirm(r: Reminder, after: ZonedDateTime): ZonedDateTime? {
        val c = dueAfterConfirm(r, after.zone) ?: return null
        // Overdue (e.g. phone was off): alert right away instead of silently skipping.
        return if (c.isAfter(after)) c else after.plusSeconds(5)
    }

    /** All planned alerts on [date] for the Today list, in time order. */
    fun occurrences(r: Reminder, date: LocalDate, zone: ZoneId): List<ZonedDateTime> {
        if (!r.enabled) return emptyList()
        if (r.afterConfirmHours > 0 && r.repeat != Repeat.ONCE && r.lastConfirmedAt != null) {
            val due = dueAfterConfirm(r, zone) ?: return emptyList()
            // Overdue: show it once on today at its real due time, not as a phantom 00:00 row.
            val day = maxOf(due.toLocalDate(), LocalDate.now(zone))
            return if (day == date) listOf(due) else emptyList()
        }
        if (!occursOn(r, date)) return emptyList()
        return r.times.sorted().map { ZonedDateTime.of(date, it, zone) }
    }

    /**
     * Turns a picked clock time into the moment something was done, never later than [now].
     * [planned] null = no fixed time: the latest such moment on or before [day].
     */
    fun doneAt(day: LocalDate, time: java.time.LocalTime, planned: ZonedDateTime?, now: ZonedDateTime): ZonedDateTime {
        val t = day.atTime(time).atZone(now.zone)
        return when {
            planned == null -> if (t.isAfter(now)) t.minusDays(1) else t
            // Planned 23:00, done 00:30: that is the next day.
            t.isBefore(planned.minusHours(12)) -> minOf(t.plusDays(1), now)
            else -> minOf(t, now)
        }
    }

    enum class State { OPEN, OVERDUE, TAKEN, SKIPPED }

    fun state(at: ZonedDateTime, now: ZonedDateTime, entry: LogEntry?): State = when {
        entry?.action == Action.TAKEN -> State.TAKEN
        entry?.action == Action.SKIPPED -> State.SKIPPED
        at.isBefore(now) -> State.OVERDUE
        else -> State.OPEN
    }

    /** Days until [stock] runs out at the current daily dose count, or null if unknown. */
    fun daysOfStock(r: Reminder): Int? {
        val s = r.stock ?: return null
        val perDay = if (r.repeat == Repeat.DAILY) r.times.size else return null
        return if (perDay == 0) null else s * r.everyDays.coerceAtLeast(1) / perDay
    }
}
