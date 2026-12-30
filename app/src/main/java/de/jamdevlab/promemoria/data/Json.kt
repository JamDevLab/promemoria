package de.jamdevlab.promemoria.data

import de.jamdevlab.promemoria.core.Action
import de.jamdevlab.promemoria.core.Alert
import de.jamdevlab.promemoria.core.CustomField
import de.jamdevlab.promemoria.core.Kind
import de.jamdevlab.promemoria.core.Repeat
import de.jamdevlab.promemoria.core.Template
import de.jamdevlab.promemoria.core.LogEntry
import de.jamdevlab.promemoria.core.Pending
import de.jamdevlab.promemoria.core.Past
import de.jamdevlab.promemoria.core.Reminder
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** JSON mapping with org.json (part of Android): no extra dependency, unknown/missing fields get defaults. */
object Json {
    fun toJson(r: Reminder): JSONObject = JSONObject().apply {
        put("id", r.id)
        put("title", r.title)
        put("dose", r.dose)
        put("kind", r.kind.name)
        put("times", JSONArray(r.times.map { it.toString() }))
        put("repeat", r.repeat.name)
        put("weekdays", JSONArray(r.weekdays.map { it.value }))
        put("start", r.startDate.toString())
        r.endDate?.let { put("end", it.toString()) }
        r.pausedUntil?.let { put("pausedUntil", it.toString()) }
        put("afterConfirmHours", r.afterConfirmHours)
        put("alert", r.alert.name)
        put("nagMinutes", r.nagMinutes)
        put("ongoing", r.ongoing)
        put("private", r.isPrivate)
        put("alias", r.alias)
        put("note", r.note)
        put("color", r.color)
        r.stock?.let { put("stock", it) }
        put("stockWarnAt", r.stockWarnAt)
        r.packSize?.let { put("packSize", it) }
        put("enabled", r.enabled)
        r.lastConfirmedAt?.let { put("lastConfirmedAt", it) }
        r.endNoticeFor?.let { put("endNoticeFor", it.toString()) }
        put("escalate", r.escalateMinutes)
        put("bypassDnd", r.bypassDnd)
        if (r.sound.isNotEmpty()) put("sound", r.sound)
        put("everyDays", r.everyDays)
        put("icon", r.icon)
        if (r.past.isNotEmpty()) put("past", JSONArray(r.past.map { JSONObject().put("until", it.until).put("def", toJson(it.def)) }))
        put("fields", JSONArray(r.fields.map { JSONObject().put("name", it.name).put("value", it.value) }))
        r.templateId?.let { put("templateId", it) }
    }

    fun toJson(t: Template): JSONObject = JSONObject().put("id", t.id).put("name", t.name).put("kind", t.kind.name)
        .put("repeat", t.repeat.name).put("alert", t.alert.name).put("fields", JSONArray(t.fields))
        .apply {
            t.time?.let { put("time", it.toString()) }; t.color?.let { put("color", it) }; t.icon?.let { put("icon", it) }
            t.isPrivate?.let { put("private", it) }; if (t.dose.isNotEmpty()) put("dose", t.dose)
            t.stockWarnAt?.let { put("stockWarnAt", it) }; t.packSize?.let { put("packSize", it) }
            if (t.ongoing) put("ongoing", true); t.nagMinutes?.let { put("nag", it) }; t.escalateMinutes?.let { put("escalate", it) }
            t.bypassDnd?.let { put("bypassDnd", it) }; t.afterConfirmHours?.let { put("afterConfirmHours", it) }
        }

    fun template(o: JSONObject): Template {
        val d = Template("", Kind.TASK, Repeat.DAILY, Alert.ALARM)
        return Template(o.optString("name"), enumOr(o.optString("kind"), d.kind), enumOr(o.optString("repeat"), d.repeat),
            enumOr(o.optString("alert"), d.alert), ints(o.optJSONArray("fields")) { it }, o.optLong("id"),
            time = o.optString("time").takeIf { it.isNotEmpty() }?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() },
            color = if (o.has("color")) o.optInt("color") else null, icon = o.optString("icon").takeIf { it.isNotEmpty() },
            isPrivate = if (o.has("private")) o.optBoolean("private") else null, dose = o.optString("dose"),
            stockWarnAt = if (o.has("stockWarnAt")) o.optInt("stockWarnAt") else null, packSize = if (o.has("packSize")) o.optInt("packSize") else null,
            ongoing = o.optBoolean("ongoing"), nagMinutes = if (o.has("nag")) o.optInt("nag") else null,
            escalateMinutes = if (o.has("escalate")) o.optInt("escalate") else null, bypassDnd = if (o.has("bypassDnd")) o.optBoolean("bypassDnd") else null,
            afterConfirmHours = if (o.has("afterConfirmHours")) o.optInt("afterConfirmHours") else null)
    }

    fun reminder(o: JSONObject): Reminder {
        val d = Reminder(title = "")
        return Reminder(
            past = o.optJSONArray("past")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).let { p -> Past(p.getLong("until"), reminder(p.getJSONObject("def"))) } } } ?: emptyList(),
            id = o.optLong("id"),
            title = o.optString("title"),
            dose = o.optString("dose"),
            kind = enumOr(o.optString("kind"), d.kind),
            times = ints(o.optJSONArray("times")) { LocalTime.parse(it) }.ifEmpty { d.times },
            repeat = enumOr(o.optString("repeat"), d.repeat),
            weekdays = ints(o.optJSONArray("weekdays")) { DayOfWeek.of(it.toInt()) }.toSet(),
            startDate = o.optString("start").takeIf { it.isNotEmpty() }?.let(LocalDate::parse) ?: d.startDate,
            endDate = o.optString("end").takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
            pausedUntil = o.optString("pausedUntil").takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
            afterConfirmHours = o.optInt("afterConfirmHours"),
            alert = enumOr(o.optString("alert"), d.alert),
            nagMinutes = o.optInt("nagMinutes", d.nagMinutes),
            ongoing = o.optBoolean("ongoing"),
            isPrivate = o.optBoolean("private", d.isPrivate),
            alias = o.optString("alias"),
            note = o.optString("note"),
            color = o.optInt("color", d.color),
            stock = if (o.has("stock")) o.optInt("stock") else null,
            stockWarnAt = o.optInt("stockWarnAt", d.stockWarnAt),
            packSize = if (o.has("packSize")) o.optInt("packSize") else null,
            enabled = o.optBoolean("enabled", true),
            lastConfirmedAt = if (o.has("lastConfirmedAt")) o.optLong("lastConfirmedAt") else null,
            endNoticeFor = o.optString("endNoticeFor").takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
            escalateMinutes = o.optInt("escalate"),
            bypassDnd = o.optBoolean("bypassDnd"),
            sound = o.optString("sound"),
            everyDays = o.optInt("everyDays", 1).coerceAtLeast(1),
            icon = o.optString("icon"),
            fields = o.optJSONArray("fields")?.let { a -> (0 until a.length()).map { CustomField(a.getJSONObject(it).optString("name"), a.getJSONObject(it).optString("value")) } } ?: emptyList(),
            templateId = if (o.has("templateId")) o.optLong("templateId") else null,
        )
    }

    fun toJson(e: LogEntry): JSONObject = JSONObject()
        .put("id", e.reminderId).put("scheduledAt", e.scheduledAt).put("action", e.action.name).put("at", e.at).put("extra", e.extra)
        .put("local", local(e.scheduledAt))
        .putOpt("title", e.title).putOpt("dose", e.dose)
        .apply { if (e.note.isNotEmpty()) put("note", e.note); if (e.amount != 1) put("amount", e.amount) }

    // Planned times are wall-clock times ("08:00"), so they are matched in the current zone; old entries have no "local".
    // An extra entry has no planned time: it stays at the moment it was made.
    fun logEntry(o: JSONObject): LogEntry {
        val raw = o.optLong("scheduledAt"); val at = o.optLong("at")
        val extra = if (o.has("extra")) o.optBoolean("extra") else de.jamdevlab.promemoria.core.Stats.isExtra(raw, at)
        val planned = if (extra) raw else plannedHere(o, raw)
        return LogEntry(o.optLong("id"), planned, enumOr(o.optString("action"), Action.TAKEN), at, extra,
            if (o.has("title")) o.optString("title") else null, if (o.has("dose")) o.optString("dose") else null, o.optString("note"), o.optInt("amount", 1).coerceAtLeast(0))
    }

    private fun local(ms: Long) = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), java.time.ZoneId.systemDefault()).toString()
    private fun plannedHere(o: JSONObject, raw: Long) =
        runCatching { java.time.LocalDateTime.parse(o.optString("local")).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrDefault(raw)

    fun toJson(p: Pending): JSONObject = JSONObject()
        .put("id", p.reminderId).put("scheduledAt", p.scheduledAt).put("local", local(p.scheduledAt)).put("nagCount", p.nagCount).put("snoozedUntil", p.snoozedUntil).put("since", p.since)

    /**
     * In another time zone an open dose still stands for its clock time, or that time would ring again; [Pending.since] keeps the
     * moment it rang. [wallClock] false = planned from the last answer, so it has no clock time to follow.
     */
    fun pending(o: JSONObject, wallClock: Boolean = true): Pending {
        val raw = o.optLong("scheduledAt")
        val planned = if (wallClock) plannedHere(o, raw) else raw
        val since = o.optLong("since").let { if (it == 0L && planned != raw) raw else it }
        return Pending(o.optLong("id"), planned, o.optInt("nagCount"), o.optLong("snoozedUntil"), since)
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private fun <T> ints(a: JSONArray?, f: (String) -> T): List<T> =
        if (a == null) emptyList() else (0 until a.length()).map { f(a.get(it).toString()) }
}
