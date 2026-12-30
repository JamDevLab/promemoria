package de.jamdevlab.promemoria.core

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** History as CSV with ";" so spreadsheet apps in comma-decimal locales open it without an import dialog. */
object Csv {
    fun history(reminders: List<Reminder>, log: List<LogEntry>, zone: ZoneId, now: ZonedDateTime, header: List<String>, status: (History.Status) -> String): String {
        val rows = History.rows(reminders, log, zone, now).map { (r, planned, e, st) ->
            val at = Instant.ofEpochMilli(planned).atZone(zone)
            val doneAt = e?.takeIf { it.action == Action.TAKEN }?.let { Instant.ofEpochMilli(it.at).atZone(zone) }
            val delay = if (st == History.Status.DONE && doneAt != null) ((doneAt.toInstant().toEpochMilli() - planned).coerceAtLeast(0) / 60_000).toString() else ""
            listOf(DATE.format(at), TIME.format(at), e?.title ?: r.title, e?.dose ?: r.dose, status(st), doneAt?.let { TIME.format(it) } ?: "", delay, e?.note ?: "")
        }
        return (listOf(header) + rows).joinToString("\r\n", postfix = "\r\n") { cells -> cells.joinToString(";") { cell(it) } }
    }

    private fun cell(text: String): String {
        // A title like "=1+1" would run as a formula in the spreadsheet; the apostrophe keeps it text.
        val s = if (text.firstOrNull() in setOf('=', '+', '-', '@')) "'$text" else text
        return if (s.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    private val DATE = DateTimeFormatter.ISO_LOCAL_DATE
    private val TIME = DateTimeFormatter.ofPattern("HH:mm")
}
