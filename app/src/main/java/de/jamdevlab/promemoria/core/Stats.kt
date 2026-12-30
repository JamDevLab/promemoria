package de.jamdevlab.promemoria.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** History numbers, derived from reminders + log (nothing is stored twice). */
object Stats {
    enum class Day { NONE, ALL, PARTIAL, MISSED }

    data class Summary(val planned: Int, val taken: Int, val skipped: Int, val missed: Int, val avgDelayMin: Int?) {
        /** Share of planned alerts that were taken, 0..100; null without any planned alert. */
        val adherence: Int? get() = if (planned == 0) null else taken * 100 / planned
    }

    /**
     * Past alerts of [r] on [date] as the history sees them: a pause or archiving does not erase what was
     * logged, but it also does not invent missed alerts while the reminder was off.
     */
    fun occurrences(r: Reminder, log: List<LogEntry>, date: LocalDate, zone: ZoneId): List<ZonedDateTime> {
        var from = Long.MIN_VALUE
        val earlier = r.past.flatMap { p ->
            val since = from
            from = p.until
            of(p.def, log, date, zone, current = false).filter { it.toInstant().toEpochMilli() in since until p.until }
        }
        return earlier + of(r, log, date, zone).filter { it.toInstant().toEpochMilli() >= from }
    }

    private fun of(r: Reminder, log: List<LogEntry>, date: LocalDate, zone: ZoneId, current: Boolean = true): List<ZonedDateTime> {
        val off = !r.enabled || (r.pausedUntil?.let { date < it } ?: false)
        val all = planned(r.copy(enabled = true, pausedUntil = null), log, date, zone, current)
        return if (!off) all else all.filter { at -> log.answer(r.id, at.toInstant().toEpochMilli()) != null }
    }

    /**
     * What the day list shows for [r]. "X hours after confirmation" has no fixed plan: there the answers of the day
     * are the plan, plus the alert that is due next ([current] = false leaves that out for an earlier schedule).
     */
    fun planned(r: Reminder, log: List<LogEntry>, date: LocalDate, zone: ZoneId, current: Boolean = true): List<ZonedDateTime> {
        if (r.afterConfirmHours == 0 || r.repeat == Repeat.ONCE || r.lastConfirmedAt == null) return Schedule.occurrences(r, date, zone)
        val answered = log.filter { it.reminderId == r.id }.map { Instant.ofEpochMilli(it.scheduledAt).atZone(zone) }.filter { it.toLocalDate() == date }
        return (answered + if (current) Schedule.occurrences(r, date, zone) else emptyList()).distinct().sorted()
    }

    /** For old entries without a stored flag: "done" outside the plan was logged at its own time. */
    fun isExtra(scheduledAt: Long, at: Long) = kotlin.math.abs(at - scheduledAt) < 5_000

    /** Entries of [date] that were done on top of the plan. They count for the stock, never for the rate. */
    fun extras(r: Reminder, log: List<LogEntry>, date: LocalDate, zone: ZoneId): List<LogEntry> {
        val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val until = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val found = log.filter { it.reminderId == r.id && it.scheduledAt in from until until && it.action == Action.TAKEN && it.extra }
        if (found.isEmpty()) return found
        val planned = occurrences(r, log, date, zone).map { it.toInstant().toEpochMilli() }.toSet()
        return found.filter { it.scheduledAt !in planned }
    }

    /** Only alerts that are already due count; future ones are neither taken nor missed. */
    fun summary(reminders: List<Reminder>, log: List<LogEntry>, from: LocalDate, to: LocalDate, zone: ZoneId, now: ZonedDateTime): Summary {
        var planned = 0; var taken = 0; var skipped = 0; var delaySum = 0L
        var d = from
        while (!d.isAfter(to)) {
            for (r in reminders) for (at in occurrences(r, log, d, zone)) {
                if (at.isAfter(now)) continue
                planned++
                val ms = at.toInstant().toEpochMilli()
                val e = log.answer(r.id, ms)
                when (e?.action) {
                    Action.TAKEN -> { taken++; delaySum += (e.at - ms).coerceAtLeast(0) }
                    Action.SKIPPED -> skipped++
                    null -> {}
                }
            }
            d = d.plusDays(1)
        }
        return Summary(planned, taken, skipped, planned - taken - skipped, if (taken == 0) null else (delaySum / taken / 60_000).toInt())
    }

    fun day(reminders: List<Reminder>, log: List<LogEntry>, date: LocalDate, zone: ZoneId, now: ZonedDateTime): Day {
        val s = summary(reminders, log, date, date, zone, now)
        return when {
            s.planned == 0 -> Day.NONE
            s.taken == s.planned -> Day.ALL
            // A missed morning dose must not paint today red while later ones are still open.
            s.taken == 0 && s.skipped == 0 -> if (date == now.toLocalDate() && reminders.any { r -> occurrences(r, log, date, zone).any { it.isAfter(now) } }) Day.NONE else Day.MISSED
            else -> Day.PARTIAL
        }
    }

    /** Consecutive days with everything taken, counted back from today (days without alerts are skipped). */
    fun streak(reminders: List<Reminder>, log: List<LogEntry>, today: LocalDate, zone: ZoneId, now: ZonedDateTime): Int {
        val first = reminders.minOfOrNull { r -> (r.past.map { it.def.startDate } + r.startDate).min() } ?: return 0
        var n = 0
        var d = today
        while (!d.isBefore(first) && d.isAfter(today.minusDays(365))) {
            when (day(reminders, log, d, zone, now)) {
                Day.ALL -> n++
                Day.NONE -> {}
                else -> return n
            }
            d = d.minusDays(1)
        }
        return n
    }
}
