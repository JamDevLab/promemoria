package de.jamdevlab.promemoria.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.jamdevlab.promemoria.core.Action
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.core.Alert
import de.jamdevlab.promemoria.core.Kind
import de.jamdevlab.promemoria.core.LogEntry
import de.jamdevlab.promemoria.core.Repeat
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.core.Template
import de.jamdevlab.promemoria.core.withBuiltins
import de.jamdevlab.promemoria.data.Prefs
import de.jamdevlab.promemoria.data.Store
import de.jamdevlab.promemoria.system.Engine
import de.jamdevlab.promemoria.system.Notifier
import de.jamdevlab.promemoria.system.Scheduler

/** Time the check mark is shown before a ticked row moves on. */
internal const val TICK_MS = 350L

/** Plain holder for what the screens show; no ViewModel library needed (the activity handles rotation itself). */
class AppModel(val ctx: Context) {
    val store = Store.of(ctx)
    val prefs = Prefs(ctx)
    val scheduler = Scheduler(ctx, store)

    var reminders by mutableStateOf(store.reminders())
    var templates by mutableStateOf(seedTemplates())
    var log by mutableStateOf(store.log())
    var pending by mutableStateOf(store.pending() + store.postponed())
    var discreet by mutableStateOf(prefs.discreet)
    var theme by mutableIntStateOf(prefs.theme)
    var accent by mutableIntStateOf(prefs.accent)
    /** Bumped on resume so permission states in the settings are re-read. */
    var tick by mutableIntStateOf(0)
    /** Set by the refill notification; the root view then opens the stock screen. */
    var stockRequest by mutableStateOf(false)
    /** Set by the "series finished" notification; the root view then opens that reminder. */
    var editRequest by mutableStateOf<Long?>(null)
    /** The entry sheet that is open, see [EntrySheet]. */
    var entry by mutableStateOf<EntryRef?>(null)
    var shortcut by mutableStateOf<String?>(null)

    private fun seedTemplates(): List<Template> = loadTemplates()

    private fun loadTemplates() = store.templates().withBuiltins(ctx.getString(R.string.kind_task), ctx.getString(R.string.kind_med))

    fun saveTemplates(t: List<Template>) { store.saveTemplates(t); templates = loadTemplates() }

    fun refresh() { templates = loadTemplates(); reminders = store.reminders(); log = store.log(); pending = store.pending() + store.postponed(); tick++ }

    fun save(r: Reminder): Reminder {
        val saved = Engine.save(ctx, r)
        refresh()
        return saved
    }

    /** The reminder that was just deleted, offered for undo. */
    var deleted by mutableStateOf<Reminder?>(null)
    private var deletedLog = emptyList<LogEntry>()

    fun undoDelete() {
        deleted?.let { store.addLog(deletedLog); save(it) }
        deleted = null
    }

    fun delete(id: Long) {
        deleted = store.reminder(id)
        scheduler.cancelAll(id)
        Notifier.cancel(ctx, id)
        deletedLog = store.delete(id)
        refresh()
    }

    /** Backup with the app settings added; [import] restores both. */
    fun export(): String = org.json.JSONObject(store.exportJson()).put("settings", prefs.toJson()).toString(2)

    /** Replaces all data with a backup; old alarms are cancelled first, then everything is planned again. */
    fun import(text: String): Int {
        val old = store.reminders()
        val n = store.importJson(text)
        org.json.JSONObject(text).optJSONObject("settings")?.let { prefs.fromJson(it); discreet = prefs.discreet; theme = prefs.theme; accent = prefs.accent }
        old.forEach { scheduler.cancelAll(it.id); Notifier.cancel(ctx, it.id) }
        scheduler.rescheduleAll()
        refresh()
        return n
    }

    /** Ticked on a past day: most likely forgotten to tick, not done late. Null = now counts. */
    fun pastDayTime(r: Reminder, scheduledAt: Long): Long? {
        val zone = java.time.ZoneId.systemDefault()
        return scheduledAt.takeIf { r.afterConfirmHours == 0 && java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate() < java.time.LocalDate.now(zone) }
    }

    private fun onTime(e: LogEntry) = e.copy(at = store.reminder(e.reminderId)?.let { pastDayTime(it, e.scheduledAt) } ?: e.at)

    fun answer(id: Long, action: Action, scheduledAt: Long, edit: (LogEntry) -> LogEntry = ::onTime) { Engine.confirm(ctx, id, action, scheduledAt, edit); refresh() }

    fun editEntry(old: LogEntry, new: LogEntry) { Engine.edit(ctx, old, new); refresh() }

    private val main = Handler(Looper.getMainLooper())
    private val refresher = Runnable { refresh() }
    private var holdUntil = 0L

    /** Shows changes made elsewhere (notification, widget); several writes in a row cause one refresh. */
    fun refreshSoon() { main.removeCallbacks(refresher); main.postAtTime(refresher, maxOf(holdUntil, SystemClock.uptimeMillis())) }

    /** Ticks a box: saved at once, but the row leaves the list only after its check mark was drawn. */
    fun tickOff(id: Long, scheduledAt: Long) {
        holdUntil = SystemClock.uptimeMillis() + TICK_MS
        Engine.confirm(ctx, id, Action.TAKEN, scheduledAt, ::onTime)
        refreshSoon()
    }

    fun doneNow(id: Long) {
        val at = Engine.openTime(ctx, id)
        if (at == null) { entry = EntryRef(id, null); return } // nothing open: an extra changes the stock, so it is asked first
        Engine.confirm(ctx, id, Action.TAKEN, at)
        refresh()
        toast(ctx.getString(R.string.done_now_toast, timeFmt.format(java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()))))
    }

    fun logExtra(id: Long, at: Long, edit: (LogEntry) -> LogEntry) {
        Engine.logExtra(ctx, id, at, edit)
        refresh()
        toast(ctx.getString(R.string.done_now_extra))
    }

    private fun toast(text: String) = android.widget.Toast.makeText(ctx, text, android.widget.Toast.LENGTH_SHORT).show()

    /** Takes a confirmation back (tap on a ticked box); a taken dose returns to the stock. */
    fun unanswer(id: Long, scheduledAt: Long) {
        Engine.unanswer(ctx, id, scheduledAt)
        refresh()
    }

    fun changeDiscreet(v: Boolean) { discreet = v; prefs.discreet = v }
    fun changeAccent(v: Int) { accent = v; prefs.accent = v }

    /** "+30" on an overdue row: counts from now. */
    fun snooze(id: Long, scheduledAt: Long, minutes: Int) = postpone(id, scheduledAt, System.currentTimeMillis() + minutes * 60_000L)

    fun postpone(id: Long, scheduledAt: Long, until: Long) {
        // Only the alert that is showing is silenced; another time of the same reminder goes on.
        if (store.pending(id)?.scheduledAt == scheduledAt) Engine.snoozeUntil(ctx, id, until) else Engine.postpone(ctx, id, scheduledAt, until)
        refresh()
    }

    /** One-off reminder in a minute: it runs the real path (scheduler, receiver, notification or alarm screen). */
    fun test(title: String, alert: Alert, ongoing: Boolean = false) {
        val at = java.time.LocalDateTime.now().plusMinutes(1).withSecond(0).withNano(0) // may be after midnight
        save(Reminder(title = title, times = listOf(at.toLocalTime()), repeat = Repeat.ONCE, startDate = at.toLocalDate(), alert = alert, ongoing = ongoing, nagMinutes = 0, isPrivate = false))
    }

    fun changeTheme(v: Int) { theme = v; prefs.theme = v }
}
