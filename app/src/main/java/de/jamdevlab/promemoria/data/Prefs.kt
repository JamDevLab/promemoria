package de.jamdevlab.promemoria.data

import android.content.Context

/** App-wide switches (privacy defaults are on). */
class Prefs(ctx: Context) {
    private val p = ctx.applicationContext.createDeviceProtectedStorageContext().also { dp ->
        // One-time move of the old (credential-protected) prefs; only possible once unlocked.
        if (!moved && ctx.getSystemService(android.os.UserManager::class.java)?.isUserUnlocked != false) { dp.moveSharedPreferencesFrom(ctx.applicationContext, "prefs"); moved = true }
    }.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    var confirmDelete: Boolean
        get() = p.getBoolean("confirmDelete", true)
        set(v) = p.edit().putBoolean("confirmDelete", v).apply()
    /** Alarms via setAlarmClock: most reliable in Doze, but Android shows an alarm icon in the status bar. */
    var alarmClockMode: Boolean
        get() = p.getBoolean("alarmClockMode", false)
        set(v) = p.edit().putBoolean("alarmClockMode", v).apply()
    /** Lock screen shows only a neutral text for every reminder, not only for private ones. */
    var neutralLock: Boolean
        get() = p.getBoolean("neutralLock", true)
        set(v) = p.edit().putBoolean("neutralLock", v).apply()

    /** Blocks screenshots and the recent-apps preview (FLAG_SECURE). */
    var secureScreen: Boolean
        get() = p.getBoolean("secureScreen", true)
        set(v) = p.edit().putBoolean("secureScreen", v).apply()

    /** Hides names in the lists until switched off again (the eye button). */
    var discreet: Boolean
        get() = p.getBoolean("discreet", false)
        set(v) = p.edit().putBoolean("discreet", v).apply()

    /** 0 = system, 1 = light, 2 = dark. */
    var theme: Int
        get() = p.getInt("theme", 0)
        set(v) = p.edit().putInt("theme", v).apply()

    /** Last time the app planned/caught up alarms; occurrences between this and now were missed (phone off). */
    var lastSeen: Long
        get() = p.getLong("lastSeen", System.currentTimeMillis())
        set(v) = p.edit().putLong("lastSeen", v).apply()

    /** Index into PRESET_COLORS used as the app accent. */
    var accent: Int
        get() = p.getInt("accent", 0)
        set(v) = p.edit().putInt("accent", v).apply()

    /** Colour preselected for new reminders. */
    var defaultColor: Int
        get() = p.getInt("defaultColor", de.jamdevlab.promemoria.core.DEFAULT_COLOR)
        set(v) = p.edit().putInt("defaultColor", v).apply()

    /** Filters of the "All" list, kept between visits: kind chip (0 all, 1 medication, 2 task) and status chips. */
    var allKind: Int
        get() = p.getInt("allKind", 0)
        set(v) = p.edit().putInt("allKind", v).apply()
    var showActive: Boolean
        get() = p.getBoolean("showActive", true)
        set(v) = p.edit().putBoolean("showActive", v).apply()
    var showPaused: Boolean
        get() = p.getBoolean("showPaused", true)
        set(v) = p.edit().putBoolean("showPaused", v).apply()
    var showArchive: Boolean
        get() = p.getBoolean("showArchive", false)
        set(v) = p.edit().putBoolean("showArchive", v).apply()

    /** Pack sizes offered as one-tap chips when entering a pack; edited globally from any chip row. */
    var packSizes: List<Int>
        get() = parsePackSizes(p.getString("packSizes", null) ?: "20, 50, 100")
        set(v) = p.edit().putString("packSizes", v.joinToString(", ")).apply()

    /** Default alarm sound as content URI; empty = system alarm sound. Device-specific, so not in the backup. */
    var alarmSound: String
        get() = p.getString("alarmSound", null) ?: ""
        set(v) = p.edit().putString("alarmSound", v).apply()
    /** Alarm volume in percent of the system alarm volume. */
    var alarmVolume: Int
        get() = p.getInt("alarmVolume", 100)
        set(v) = p.edit().putInt("alarmVolume", v).apply()

    // Device-specific state (lastSeen, list filters) stays out of the backup.
    private val flags = setOf("confirmDelete", "alarmClockMode", "neutralLock", "secureScreen", "discreet")
    private val numbers = mapOf("theme" to 0..2, "accent" to de.jamdevlab.promemoria.core.PRESET_COLORS.indices, "defaultColor" to Int.MIN_VALUE..Int.MAX_VALUE, "alarmVolume" to 0..100)
    private val backupKeys = flags + numbers.keys + "packSizes"
    private companion object { @Volatile var moved = false }

    fun toJson() = org.json.JSONObject().apply { p.all.filterKeys { it in backupKeys }.forEach { (k, v) -> put(k, v) } }
    /** Skips values of the wrong type or range: stored once, they would crash the app at every start. */
    fun fromJson(o: org.json.JSONObject) = p.edit().apply {
        flags.forEach { k -> (o.opt(k) as? Boolean)?.let { putBoolean(k, it) } }
        numbers.forEach { (k, range) -> (o.opt(k) as? Int)?.takeIf { it in range }?.let { putInt(k, it) } }
        (o.opt("packSizes") as? String)?.let { putString("packSizes", it) }
    }.apply()
}

/** Free text like "20, 50 100" to a clean, sorted list; junk and duplicates are dropped. */
fun parsePackSizes(text: String) = text.split(Regex("\\D+")).mapNotNull { it.toIntOrNull()?.takeIf { n -> n in 1..9999 } }.distinct().sorted().take(8)
