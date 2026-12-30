package de.jamdevlab.promemoria.data

import android.content.Context
import de.jamdevlab.promemoria.core.LogEntry
import de.jamdevlab.promemoria.core.Pending
import de.jamdevlab.promemoria.core.Past
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.core.Template
import de.jamdevlab.promemoria.core.withIds
import org.json.JSONArray
import android.util.AtomicFile
import java.io.File

/**
 * Tiny local store: three JSON files in the app's private folder (no server, no account).
 * Writes go to a temp file first and are then renamed, so a crash cannot leave a half-written file.
 * shortcut: whole-file rewrite on each change, fine for hundreds of reminders; switch to SQLite beyond that.
 */
class Store(private val dir: File) {
    private val remindersFile = File(dir, "reminders.json")
    private val logFile = File(dir, "log.json")
    private val pendingFile = File(dir, "pending.json")
    private val postponedFile = File(dir, "postponed.json")

    @Synchronized fun reminders(): List<Reminder> = read(remindersFile, Json::reminder, Json::toJson)
    @Synchronized fun reminder(id: Long): Reminder? = reminders().firstOrNull { it.id == id }

    /** Inserts (id == 0) or replaces; returns the saved reminder with its id. */
    @Synchronized fun save(r: Reminder, now: Long = System.currentTimeMillis()): Reminder {
        val all = reminders().toMutableList()
        // Logs of older versions still hold entries of deleted reminders; never reuse them, or a new reminder inherits that history.
        var saved = if (r.id == 0L) r.copy(id = maxOf(all.maxOfOrNull { it.id } ?: 0L, log().maxOfOrNull { it.reminderId } ?: 0L) + 1) else r
        val i = all.indexOfFirst { it.id == saved.id }
        all.getOrNull(i)?.let { old ->
            saved = saved.copy(past = if (old.sameSchedule(saved)) old.past else old.past + Past(now, old.copy(past = emptyList())))
        }
        if (i >= 0) all[i] = saved else all += saved
        write(remindersFile, all, Json::toJson)
        return saved
    }

    /** Deletes the reminder with its history; the returned entries are needed to undo that. */
    @Synchronized fun delete(id: Long): List<LogEntry> {
        val (gone, kept) = log().partition { it.reminderId == id }
        write(remindersFile, reminders().filter { it.id != id }, Json::toJson)
        write(pendingFile, pending().filter { it.reminderId != id }, Json::toJson)
        dropPostponed { it.reminderId == id }
        if (gone.isNotEmpty()) write(logFile, kept, Json::toJson)
        return gone
    }
    @Synchronized fun addLog(entries: List<LogEntry>) = write(logFile, log() + entries, Json::toJson)

    private val templatesFile = File(dir, "templates.json")
    // Old files and backups have no template ids: withIds fills them in, deterministically, until the next save stores them.
    @Synchronized fun templates(): List<Template> = read(templatesFile, Json::template, Json::toJson).withIds()
    @Synchronized fun saveTemplates(t: List<Template>) = write(templatesFile, t.withIds(), Json::toJson)

    @Synchronized fun log(): List<LogEntry> = read(logFile, Json::logEntry, Json::toJson)
    @Synchronized fun removeLog(id: Long, scheduledAt: Long) = write(logFile, log().filterNot { it.reminderId == id && it.scheduledAt == scheduledAt }, Json::toJson)
    @Synchronized fun replaceLog(old: LogEntry, new: LogEntry) = write(logFile, log().map { if (it == old) new else it }, Json::toJson)
    @Synchronized fun addLog(e: LogEntry) = write(logFile, log() + e, Json::toJson)

    private fun openDose(o: org.json.JSONObject) = Json.pending(o, wallClock = reminder(o.optLong("id"))?.afterConfirmHours == 0)
    @Synchronized fun pending(): List<Pending> = read(pendingFile, ::openDose, Json::toJson)
    @Synchronized fun pending(id: Long): Pending? = pending().firstOrNull { it.reminderId == id }
    @Synchronized fun setPending(p: Pending) =
        write(pendingFile, pending().filter { it.reminderId != p.reminderId } + p, Json::toJson)
    @Synchronized fun clearPending(id: Long) =
        write(pendingFile, pending().filter { it.reminderId != id }, Json::toJson)

    /** Times put off until later while no alert of theirs is showing, so another time of the same reminder can ring meanwhile. */
    @Synchronized fun postponed(): List<Pending> = read(postponedFile, ::openDose, Json::toJson)
    @Synchronized fun postpone(p: Pending) =
        write(postponedFile, postponed().filterNot { it.reminderId == p.reminderId && it.scheduledAt == p.scheduledAt } + p, Json::toJson)
    @Synchronized fun dropPostponed(which: (Pending) -> Boolean) { if (postponed().any(which)) write(postponedFile, postponed().filterNot(which), Json::toJson) }

    /** Whole backup as one JSON document, for moving to a new phone. */
    @Synchronized fun exportJson(): String = org.json.JSONObject()
        .put("app", "promemoria").put("version", 1)
        .put("reminders", JSONArray(reminders().map(Json::toJson)))
        .put("log", JSONArray(log().map(Json::toJson)))
        .put("templates", JSONArray(templates().map(Json::toJson))).toString(2)

    /** Replaces all reminders and the log. Parses everything first, so a bad file changes nothing. Returns the reminder count. */
    @Synchronized fun importJson(text: String): Int {
        val o = org.json.JSONObject(text)
        require(o.optString("app") == "promemoria") { "not a ProMemoria backup" }
        val rs0 = o.getJSONArray("reminders").let { a -> (0 until a.length()).map { Json.reminder(a.getJSONObject(it)) } }
        // Missing or duplicate ids would make reminders share one alarm slot: give those new ids.
        val seen = mutableSetOf<Long>()
        val ls = o.optJSONArray("log")?.let { a -> (0 until a.length()).map { Json.logEntry(a.getJSONObject(it)) } } ?: emptyList()
        var next = maxOf(0L, rs0.maxOfOrNull { it.id } ?: 0L, ls.maxOfOrNull { it.reminderId } ?: 0L) + 1
        val rs = rs0.map { if (it.id > 0 && seen.add(it.id)) it else it.copy(id = next++).also { n -> seen.add(n.id) } }
        val ts = o.optJSONArray("templates")?.let { a -> (0 until a.length()).map { Json.template(a.getJSONObject(it)) } }
        write(remindersFile, rs, Json::toJson)
        write(logFile, ls, Json::toJson)
        ts?.let(::saveTemplates)
        write(pendingFile, emptyList<Pending>(), Json::toJson)
        dropPostponed { true }
        return rs.size
    }

    // Parsed files, so a screen or an alarm does not re-read the whole log each time. Log and open doses depend on the time zone (see Json).
    private val cache = HashMap<File, List<*>>()
    private var cacheZone = java.time.ZoneId.systemDefault()

    private fun <T> read(f: File, parse: (org.json.JSONObject) -> T, toJson: (T) -> org.json.JSONObject): List<T> {
        val zone = java.time.ZoneId.systemDefault()
        if (zone != cacheZone) { cache.clear(); cacheZone = zone }
        @Suppress("UNCHECKED_CAST")
        (cache[f] as List<T>?)?.let { return it }
        // Before Android 11 an interrupted write leaves only the backup; openRead restores it.
        if (!f.exists() && !File(f.path + ".bak").exists()) return emptyList()
        val bad = File(dir, f.name + "." + System.currentTimeMillis() + ".corrupt")
        val items = try {
            val a = JSONArray(AtomicFile(f).openRead().use { it.readBytes().decodeToString() })
            val good = (0 until a.length()).mapNotNull { i -> runCatching { parse(a.getJSONObject(i)) }.getOrNull() }
            // One unreadable entry must not take the others with it.
            if (good.size < a.length()) { f.copyTo(bad); corruptFile = f.name; write(f, good, toJson) }
            good
        } catch (e: Exception) {
            // A corrupt file must not crash alarms; keep it for inspection and start empty.
            f.renameTo(bad)
            corruptFile = f.name
            emptyList()
        }
        cache[f] = items
        return items
    }

    private fun <T> write(f: File, items: List<T>, toJson: (T) -> org.json.JSONObject) {
        dir.mkdirs()
        // AtomicFile syncs to disk and keeps a backup, so a power cut cannot leave an empty file.
        val af = AtomicFile(f)
        val out = af.startWrite()
        try { out.write(JSONArray(items.map(toJson)).toString().toByteArray()); af.finishWrite(out) } catch (e: Exception) { af.failWrite(out); throw e }
        cache[f] = items
        onChange?.invoke()
        onScreen?.invoke()
    }

    companion object {
        @Volatile private var instance: Store? = null
        @Volatile var onChange: (() -> Unit)? = null
        /** Set while the app is open, so an answer given in a notification or widget shows up at once. */
        @Volatile var onScreen: (() -> Unit)? = null
        fun of(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(deviceDir(context)).also { instance = it }
        }

        /** Shown once on Today when a data file could not be read (it is kept as *.corrupt). */
        @Volatile var corruptFile: String? = null

        /**
         * Device-protected storage is readable after boot before the first unlock, so alarms work then.
         * Old data from the credential-protected folder is moved over once the user is unlocked.
         */
        private fun deviceDir(context: Context): File {
            val app = context.applicationContext
            val dp = app.createDeviceProtectedStorageContext().filesDir
            val um = app.getSystemService(android.os.UserManager::class.java)
            if (um == null || um.isUserUnlocked) {
                app.filesDir.listFiles { f -> f.name.endsWith(".json") || f.name.endsWith(".bak") }?.forEach {
                    dp.mkdirs()
                    if (!File(dp, it.name).exists()) it.copyTo(File(dp, it.name))
                    it.delete()
                }
            }
            return dp
        }
    }
}
