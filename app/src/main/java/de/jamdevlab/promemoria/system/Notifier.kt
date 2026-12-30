package de.jamdevlab.promemoria.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.data.Store
import de.jamdevlab.promemoria.core.Alert
import de.jamdevlab.promemoria.core.Kind
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.core.ageIn
import de.jamdevlab.promemoria.data.Prefs
import de.jamdevlab.promemoria.ui.AlarmActivity
import de.jamdevlab.promemoria.ui.MainActivity

const val CH_ALARM = "alarm_v3" // silent: RingService plays the sound; channels cannot be changed once created, hence a new id
const val CH_LOUD = "alarm_loud_v1" // rings by itself; only used when RingService is not allowed to run
const val CH_NOTE = "reminder_v1"
const val CH_INFO = "info_v1"
const val ACTION_TAKEN = "de.jamdevlab.promemoria.TAKEN"
const val ACTION_SNOOZE = "de.jamdevlab.promemoria.SNOOZE"
const val ACTION_SILENCE = "de.jamdevlab.promemoria.SILENCE"
const val ACTION_SKIP = "de.jamdevlab.promemoria.SKIP"
const val SNOOZE_MINUTES = 30
const val EXTRA_EDIT = "de.jamdevlab.promemoria.EDIT"
const val EXTRA_STOCK = "de.jamdevlab.promemoria.STOCK"

object Notifier {
    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("alarm_v1")
        nm.deleteNotificationChannel("alarm_v2")
        nm.createNotificationChannel(NotificationChannel(CH_ALARM, ctx.getString(R.string.channel_alarm), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        })
        nm.createNotificationChannel(NotificationChannel(CH_LOUD, ctx.getString(R.string.channel_loud), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        })
        nm.createNotificationChannel(NotificationChannel(CH_NOTE, ctx.getString(R.string.channel_reminder), NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        })
        nm.createNotificationChannel(NotificationChannel(CH_INFO, ctx.getString(R.string.channel_info), NotificationManager.IMPORTANCE_DEFAULT))
    }

    /** Title as the user typed it; the dose is appended for medication. */
    fun fullTitle(ctx: Context, r: Reminder, year: Int) = when {
        r.kind == Kind.MEDICATION && r.dose.isNotBlank() -> "${r.title} · ${r.dose}"
        else -> r.ageIn(year)?.let { "${r.title} · " + ctx.getString(R.string.age_turns, it) } ?: r.title
    }

    /** What lock screen and alarm may show without unlock: the cover name, or a neutral word. */
    fun publicTitle(ctx: Context, r: Reminder) = r.alias.ifBlank { ctx.getString(R.string.neutral_title) }

    /** Last resort when [RingService] could not go to the foreground after it was started. */
    fun showLoud(ctx: Context, id: Long) {
        val store = Store.of(ctx)
        show(ctx, store.reminder(id) ?: return, store.pending(id)?.scheduledAt ?: return, loud = true)
    }

    fun show(ctx: Context, r: Reminder, scheduledAt: Long, loud: Boolean = false) {
        // Never (re)post for an occurrence that was answered meanwhile, e.g. a nag racing with a confirmation.
        if (Store.of(ctx).pending(r.id) == null) return
        ensureChannels(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val alarm = r.isAlarmAt(Store.of(ctx).pending(r.id)?.escalateBase ?: scheduledAt, System.currentTimeMillis())
        // Alarms loop until answered; "through Do Not Disturb" notifications ring once.
        val channel = when {
            !alarm && !r.bypassDnd -> CH_NOTE
            loud || !RingService.start(ctx, r.id, r.sound, loop = alarm) -> if (r.sound == RingService.SILENT) CH_ALARM else CH_LOUD
            else -> CH_ALARM
        }
        val neutral = r.isPrivate || Prefs(ctx).neutralLock
        val open = open(ctx, r, alarm)
        val pub = NotificationCompat.Builder(ctx, channel).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(publicTitle(ctx, r)).setContentText(ctx.getString(R.string.neutral_text)).setColor(r.color).build()
        val b = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(fullTitle(ctx, r, java.time.Instant.ofEpochMilli(scheduledAt).atZone(java.time.ZoneId.systemDefault()).year))
            .setContentText(ctx.getString(if (r.kind == Kind.MEDICATION) R.string.notif_text_med else R.string.notif_text_task))
            .setColor(r.color)
            .setCategory(if (alarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(if (neutral) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
            .setPublicVersion(pub)
            .setWhen(minOf(scheduledAt, System.currentTimeMillis())).setShowWhen(true)
            // An alarm stays until answered; a notification only if the user asked for "not swipe-away-able".
            // Android 14 lets users dismiss even ongoing ones, so the nag re-posts it.
            .setOngoing(alarm || r.ongoing)
            .setAutoCancel(false)
            .setContentIntent(open)
            .addAction(confirmAction(ctx, r))
            .addAction(0, ctx.getString(R.string.action_snooze, SNOOZE_MINUTES), action(ctx, r, ACTION_SNOOZE, 2))
            .addAction(0, ctx.getString(R.string.action_skip), action(ctx, r, ACTION_SKIP, 3))
        if (alarm) b.setFullScreenIntent(open, true)
        val n = b.build()
        if (channel == CH_LOUD && alarm) n.flags = n.flags or Notification.FLAG_INSISTENT
        nm.notify(r.id.toInt(), n)
    }

    fun cancel(ctx: Context, id: Long) {
        RingService.stop(id)
        ctx.getSystemService(NotificationManager::class.java).cancel(id.toInt())
    }

    fun showRefill(ctx: Context, r: Reminder) {
        ensureChannels(ctx)
        val neutral = r.isPrivate || Prefs(ctx).neutralLock
        val name = if (neutral) publicTitle(ctx, r) else r.title
        val open = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java).putExtra(EXTRA_STOCK, true), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CH_INFO).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(ctx.getString(R.string.refill_title))
            .setContentText(ctx.getString(R.string.refill_text, name, r.stock ?: 0))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(open).build()
        ctx.getSystemService(NotificationManager::class.java).notify(100000 + r.id.toInt(), n)
    }

    /** Closing word for a series with an end date, e.g. "26 of 28 done". */
    fun showEnded(ctx: Context, r: Reminder, done: Int, planned: Int, quiet: Boolean) {
        ensureChannels(ctx)
        val name = if (r.isPrivate || Prefs(ctx).neutralLock) publicTitle(ctx, r) else r.title
        val open = PendingIntent.getActivity(ctx, r.id.toInt() * 8 + 6, Intent(ctx, MainActivity::class.java).putExtra(EXTRA_EDIT, r.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun note(title: String) = NotificationCompat.Builder(ctx, CH_INFO).setSmallIcon(R.drawable.ic_stat).setColor(r.color)
            .setContentTitle(ctx.getString(R.string.ended_title, title)).setContentText(ctx.getString(R.string.ended_text, done, planned))
        val n = note(r.title).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(note(name).build()).setAutoCancel(true).setSilent(quiet).setContentIntent(open).build()
        ctx.getSystemService(NotificationManager::class.java).notify(200000 + r.id.toInt(), n)
    }

    fun open(ctx: Context, r: Reminder, alarm: Boolean): PendingIntent = PendingIntent.getActivity(
        ctx, r.id.toInt() * 8 + 5,
        Intent(ctx, if (alarm) AlarmActivity::class.java else MainActivity::class.java)
            .putExtra(EXTRA_ID, r.id).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun confirmAction(ctx: Context, r: Reminder) = NotificationCompat.Action(
        0, ctx.getString(if (r.kind == Kind.MEDICATION) R.string.action_taken else R.string.action_done), action(ctx, r, ACTION_TAKEN, 1),
    )

    private fun action(ctx: Context, r: Reminder, action: String, n: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, r.id.toInt() * 8 + n,
        Intent(ctx, ActionReceiver::class.java).setAction(action).putExtra(EXTRA_ID, r.id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
