package de.jamdevlab.promemoria.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Every planned time that is over or answered, plus the extras: the flat history behind the entry list and the CSV export. */
object History {
    enum class Status { DONE, SKIPPED, MISSED, EXTRA }

    /** [planned] = planned time in ms (for an extra the time it was done); [entry] is null when nobody answered. */
    data class Row(val reminder: Reminder, val planned: Long, val entry: LogEntry?, val status: Status)

    /** Oldest first. */
    fun rows(reminders: List<Reminder>, log: List<LogEntry>, zone: ZoneId, now: ZonedDateTime): List<Row> {
        val today = now.toLocalDate()
        fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        val byId = reminders.associateBy { it.id }
        val mine = log.filter { it.reminderId in byId }
        // A start date far in the past would only add years of missed entries, so without a log it is cut to 3 years.
        val oldest = minOf(today.minusYears(3), mine.minOfOrNull { it.scheduledAt }?.let(::day) ?: today)
        val last = maxOf(today, mine.maxOfOrNull { it.scheduledAt }?.let(::day) ?: today) // answered ahead of time
        val seen = HashSet<Pair<Long, Long>>()
        val rows = ArrayList<Row>()
        for (r in reminders) {
            var d: LocalDate = maxOf(oldest, (r.past.map { it.def.startDate } + r.startDate).min())
            while (!d.isAfter(last)) {
                for (at in Stats.occurrences(r, log, d, zone)) {
                    val ms = at.toInstant().toEpochMilli()
                    seen += r.id to ms
                    val e = log.answer(r.id, ms)
                    if (e == null && at.isAfter(now)) continue
                    rows += Row(r, ms, e, when (e?.action) { Action.TAKEN -> Status.DONE; Action.SKIPPED -> Status.SKIPPED; null -> Status.MISSED })
                }
                d = d.plusDays(1)
            }
        }
        // Entries outside the plan (e.g. "done now" with nothing due) have no occurrence of their own.
        for (e in mine) if ((e.reminderId to e.scheduledAt) !in seen && e.action == Action.TAKEN) rows += Row(byId.getValue(e.reminderId), e.scheduledAt, e, Status.EXTRA)
        return rows.sortedBy { it.planned }
    }
}
