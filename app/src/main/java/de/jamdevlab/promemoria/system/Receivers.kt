package de.jamdevlab.promemoria.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.jamdevlab.promemoria.core.Action

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1)
        when (intent.action) {
            ACTION_FIRE -> Engine.fire(ctx, id, intent.getLongExtra(EXTRA_AT, System.currentTimeMillis()))
            ACTION_NAG -> Engine.nag(ctx, id)
            ACTION_POSTPONED -> Engine.firePostponed(ctx, id)
            ACTION_MIDNIGHT -> Engine.restore(ctx)
        }
    }
}

/** Buttons of the notification: taken / snooze / skip. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1)
        when (intent.action) {
            ACTION_TAKEN -> Engine.confirm(ctx, id, Action.TAKEN)
            ACTION_SKIP -> Engine.confirm(ctx, id, Action.SKIPPED)
            ACTION_SNOOZE -> Engine.snooze(ctx, id)
            ACTION_SILENCE -> Engine.silence(ctx)
        }
    }
}

/** Boot, app update, clock and time zone changes: all alarms are lost or shifted, so plan them again. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        // Exported for system broadcasts only: ignore anything else another app may send.
        val boot = setOf(Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED, "android.intent.action.QUICKBOOT_POWERON", Intent.ACTION_MY_PACKAGE_REPLACED)
        val other = setOf(Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED, "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED")
        when (intent.action) {
            in boot -> Engine.restore(ctx, repost = true)
            in other -> Engine.restore(ctx)
        }
    }
}
