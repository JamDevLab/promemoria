package de.jamdevlab.promemoria.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

enum class Kind { TASK, MEDICATION }

enum class Repeat { ONCE, DAILY, WEEKDAYS, MONTHLY, YEARLY } // new values only at the end: the editor picks by ordinal

/** ALARM = full-screen alarm, NOTIFICATION = notification only. */
enum class Alert { ALARM, NOTIFICATION }

const val DEFAULT_COLOR: Int = 0xFF1E6091.toInt()

/** Presets offered in the editor (blue is the default); anything else is a custom colour. */
val PRESET_COLORS: List<Int> = listOf(DEFAULT_COLOR, 0xFF1F7A6F.toInt(), 0xFF9A5B00.toInt(), 0xFF7A3E6B.toInt())

data class Reminder(
    val id: Long = 0,
    val title: String,
    val dose: String = "",
    val kind: Kind = Kind.TASK,
    val times: List<LocalTime> = listOf(LocalTime.of(8, 0)),
    val repeat: Repeat = Repeat.DAILY,
    /** Only used with [Repeat.WEEKDAYS]. */
    val weekdays: Set<DayOfWeek> = emptySet(),
    /** First day; also the date of a one-off reminder and the day of month for [Repeat.MONTHLY]. */
    val startDate: LocalDate = LocalDate.now(),
    val endDate: LocalDate? = null,
    /** Holiday mode: no alerts before this date (the date itself is active again). */
    val pausedUntil: LocalDate? = null,
    /** 0 = fixed times; >0 = next alert comes this many hours after the last confirmation. */
    val afterConfirmHours: Int = 0,
    val alert: Alert = Alert.ALARM,
    /** Re-alert every N minutes until confirmed; 0 = off. */
    val nagMinutes: Int = 10,
    /** Notification mode only: keep the notification until the user confirms. */
    val ongoing: Boolean = false,
    /** Lock screen and alarm show only a neutral text (or [alias]) until unlocked. */
    val isPrivate: Boolean = true,
    /** Cover name shown instead of the real title in private mode; empty = neutral default. */
    val alias: String = "",
    /** Free text shown on the alarm screen (e.g. "with a glass of water"). */
    val note: String = "",
    val color: Int = DEFAULT_COLOR,
    /** Remaining pills/units, null = not tracked. */
    val stock: Int? = null,
    val stockWarnAt: Int = 7,
    /** Units in one pack; prefills "add pack" on the stock screen. */
    val packSize: Int? = null,
    val enabled: Boolean = true,
    val lastConfirmedAt: Long? = null,
    /** User-defined extra fields (name + value), e.g. "Blood pressure"; shown in the editor, stored as JSON. */
    val fields: List<CustomField> = emptyList(),
    /** Template the reminder was created from, so the editor selects it again; null = old data. */
    val templateId: Long? = null,
    /** Notification mode only: this many minutes after the planned time the alert becomes a full alarm; 0 = never. */
    val escalateMinutes: Int = 0,
    /** Notification mode only: sound plays on the alarm channel, so it also gets through Do Not Disturb. */
    val bypassDnd: Boolean = false,
    /** Content URI of the alarm sound; empty = the app default from Settings, "silent" = vibrate only. */
    val sound: String = "",
    /** Interval from startDate: every N-th day (DAILY), week (WEEKDAYS) or month (MONTHLY). */
    val everyDays: Int = 1,
    /** Name of a bundled MDI icon (see MdiIcons.kt); empty = default icon of the kind. */
    val icon: String = "",
    /** End date for which "series finished" was already announced. */
    val endNoticeFor: LocalDate? = null,
    /** Earlier schedules, oldest first, so editing or pausing does not rewrite the history. */
    val past: List<Past> = emptyList(),
) {
    fun sameSchedule(o: Reminder) = times == o.times && repeat == o.repeat && weekdays == o.weekdays && startDate == o.startDate &&
        endDate == o.endDate && pausedUntil == o.pausedUntil && afterConfirmHours == o.afterConfirmHours && enabled == o.enabled && everyDays == o.everyDays

    /** True while this occurrence should alert as a full-screen alarm (chosen level, or escalated after [escalateMinutes]). */
    fun isAlarmAt(scheduledAt: Long, now: Long) =
        alert == Alert.ALARM || (escalateMinutes > 0 && now >= scheduledAt + escalateMinutes * 60_000L)

    /** When the next repeat alert is due: the regular nag, or the escalation moment if that comes first. */
    fun nextNagAt(scheduledAt: Long, now: Long): Long? {
        val regular = if (nagMinutes > 0) now + nagMinutes * 60_000L else null
        val esc = if (alert == Alert.NOTIFICATION && escalateMinutes > 0) (scheduledAt + escalateMinutes * 60_000L).takeIf { it > now } else null
        return listOfNotNull(regular, esc).minOrNull()
    }
}

/** [def] was the schedule of its reminder until [until] (epoch millis, exclusive). */
data class Past(val until: Long, val def: Reminder)

data class CustomField(val name: String, val value: String = "")

/** Editor preset: sets kind, repeat, alert level and which custom fields a new reminder starts with. [id] is its identity, never its values. */
data class Template(val name: String, val kind: Kind, val repeat: Repeat, val alert: Alert, val fields: List<String> = emptyList(), val id: Long = 0,
    /** Optional presets: null/empty means "leave the editor's value alone". */
    val time: java.time.LocalTime? = null, val color: Int? = null, val icon: String? = null, val isPrivate: Boolean? = null,
    val dose: String = "", val stockWarnAt: Int? = null, val packSize: Int? = null,
    /** Sticky notification (the middle level); applied together with [alert]. */
    val ongoing: Boolean = false,
    val nagMinutes: Int? = null, val escalateMinutes: Int? = null, val bypassDnd: Boolean? = null, val afterConfirmHours: Int? = null) {
    /** "Task" and "Medication" always exist, cannot be deleted, and fix the kind of everything built on them. */
    val builtin get() = id == TASK_TEMPLATE || id == MED_TEMPLATE
}

// shortcut: matched by field name in the two app languages, needs a field type if more languages come.
private val BIRTH_YEAR_FIELDS = setOf("geburtsjahr", "jahrgang", "birth year", "year of birth")

/** Age reached in [year] when a field like "Birth year: 1986" exists; null otherwise. */
fun Reminder.ageIn(year: Int): Int? = fields.firstNotNullOfOrNull { f ->
    f.value.trim().toIntOrNull()?.takeIf { f.name.trim().lowercase() in BIRTH_YEAR_FIELDS && it in 1000..year }?.let { year - it }
}

const val TASK_TEMPLATE = -1L
const val MED_TEMPLATE = -2L

/** Puts the two built-in templates first, named in the current language; on old data the seeded "Task"/"Medication" template becomes the built-in one. */
fun List<Template>.withBuiltins(taskName: String, medName: String): List<Template> {
    var list = this
    for ((bid, kind, name) in listOf(Triple(TASK_TEMPLATE, Kind.TASK, taskName), Triple(MED_TEMPLATE, Kind.MEDICATION, medName))) {
        val seeded = list.firstOrNull { it.id == bid } ?: list.firstOrNull { it.id > 0 && it.kind == kind && it.name == name }
        val b = (seeded ?: Template(name, kind, Repeat.DAILY, if (kind == Kind.MEDICATION) Alert.ALARM else Alert.NOTIFICATION)).copy(id = bid, name = name, kind = kind)
        list = listOf(b) + list.filter { it !== seeded }
    }
    return list.sortedBy { if (it.id == TASK_TEMPLATE) 0 else if (it.id == MED_TEMPLATE) 1 else 2 }
}


/** A new template always starts from these neutral values, never from another template or the editor. */
fun blankTemplate(id: Long = System.currentTimeMillis()) = Template("", Kind.TASK, Repeat.DAILY, Alert.NOTIFICATION, id = id)

/** Gives templates without an id (old files, backups) or with a duplicate id a fresh one; others keep theirs. */
fun List<Template>.withIds(): List<Template> {
    val seen = mutableSetOf<Long>()
    var next = (maxOfOrNull { it.id } ?: 0L).coerceAtLeast(0L) + 1
    return map { if (it.id != 0L && seen.add(it.id)) it else it.copy(id = next++).also { n -> seen.add(n.id) } }
}

/** Replaces the template with the same id, or appends [t] if there is none. */
fun List<Template>.upsert(t: Template): List<Template> = if (any { it.id == t.id }) map { if (it.id == t.id) t else it } else this + t

enum class Action { TAKEN, SKIPPED }

/** One answered occurrence; [scheduledAt] is the epoch millis of the planned alert. */
data class LogEntry(val reminderId: Long, val scheduledAt: Long, val action: Action, val at: Long,
    /** Done on top of the plan. The default recognises old data: there an extra was logged at its own time. */
    val extra: Boolean = Stats.isExtra(scheduledAt, at),
    /** Name and dose at that moment, so later edits do not rewrite the history; null = old data, use the reminder's. */
    val title: String? = null, val dose: String? = null,
    val note: String = "",
    /** Units really taken from the stock, so taking the entry back returns exactly these; 0 = it was empty or not counted. */
    val amount: Int = 1) {
    val units get() = if (action == Action.TAKEN) amount else 0
}

/** For display only: this reminder with the name and dose that were logged. Never save it. */
fun Reminder.asOf(e: LogEntry?) = copy(title = e?.title ?: title, dose = e?.dose ?: dose)

@Volatile private var answers: Pair<List<LogEntry>, Map<Pair<Long, Long>, LogEntry>>? = null

/** Answer for one planned time, or null. The index is kept for the last list, because screens ask hundreds of times per draw. */
fun List<LogEntry>.answer(id: Long, scheduledAt: Long): LogEntry? {
    val index = answers?.takeIf { it.first === this }?.second ?: associateBy { it.reminderId to it.scheduledAt }.also { answers = this to it }
    return index[id to scheduledAt]
}

/** An alert that fired and is still waiting for the user. */
data class Pending(val reminderId: Long, val scheduledAt: Long, val nagCount: Int = 0, val snoozedUntil: Long = 0,
    /** Start of the escalation countdown; set by a snooze so "+30" also pushes the escalation back. 0 = scheduledAt. */
    val since: Long = 0) {
    val escalateBase get() = if (since > 0) since else scheduledAt
}
