package de.jamdevlab.promemoria.system

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.data.Prefs
import de.jamdevlab.promemoria.data.Store

/**
 * Plays the alarm sound itself instead of the notification channel, so every reminder can have its own sound
 * and "silence" stops it for sure. Runs as a foreground service so the sound survives the app being in the background.
 */
class RingService : Service() {
    private var player: MediaPlayer? = null
    private var playing: Long? = null
    private var lastStart = 0
    private val stopper = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        instance = this
        lastStart = startId
        val ok = runCatching {
            ServiceCompat.startForeground(this, NOTE_ID, note(), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else 0)
        }.isSuccess
        if (!ok) { val open = queue.keys.toList(); queue.clear(); open.forEach { Notifier.showLoud(this, it) } }
        sync()
        return START_NOT_STICKY
    }

    /** Names the reminder that rings, so its confirm button is never a guess when several are open. */
    private fun note(): Notification {
        val silence = PendingIntent.getBroadcast(this, 0, Intent(this, ActionReceiver::class.java).setAction(ACTION_SILENCE), PendingIntent.FLAG_IMMUTABLE)
        fun base(title: String) = NotificationCompat.Builder(this, CH_ALARM).setSmallIcon(R.drawable.ic_stat).setSilent(true)
            .setContentTitle(title).setContentText(getString(R.string.ring_running))
        val id = queue.keys.lastOrNull()
        val r = id?.let { Store.of(this).reminder(it) }
            ?: return base(getString(R.string.app_name)).addAction(0, getString(R.string.ring_stop), silence).build()
        return base(r.title)
            .setVisibility(if (r.isPrivate || Prefs(this).neutralLock) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
            .setPublicVersion(base(Notifier.publicTitle(this, r)).addAction(0, getString(R.string.ring_stop), silence).build())
            .setContentIntent(Notifier.open(this, r, alarm = queue.getValue(id).loop))
            .addAction(Notifier.confirmAction(this, r))
            .addAction(0, getString(R.string.ring_stop), silence).build()
    }

    /** Plays the newest ringing reminder; the older ones wait in [queue] and take over once it is answered. */
    private fun sync() {
        val next = queue.keys.lastOrNull()
        if (next == playing && next != null) return
        val takeover = playing != null
        stopSound()
        // With the id a start that is already on its way keeps the service alive.
        val ring = queue[next] ?: return stopSelf(lastStart)
        playing = next
        if (takeover) getSystemService(NotificationManager::class.java).notify(NOTE_ID, note())
        if (ring.sound != SILENT) player = play(this, ring.sound, ring.loop) {
            // A short sound must not cut the vibration off; a looping one only ends here on a playback error, and then the vibration goes on.
            if (!ring.loop) stopper.postDelayed({ stop(next!!) }, PATTERN.sum())
        }
        vibrator().vibrate(VibrationEffect.createWaveform(PATTERN, if (ring.loop) 0 else -1), ALARM_ATTRS)
        // Safety net: never ring forever if nobody answers; the notification and nag stay.
        stopper.postDelayed({ stopAll() }, if (ring.loop) MAX_RING_MS else 15_000L)
    }

    override fun onDestroy() {
        stopSound()
        if (instance === this) instance = null
    }

    private fun stopSound() {
        stopper.removeCallbacksAndMessages(null)
        player?.runCatching { stop(); release() }
        player = null
        playing = null
        vibrator().cancel()
    }

    @Suppress("DEPRECATION") // VibratorManager needs API 31; this works on all versions.
    private fun vibrator() = getSystemService(Vibrator::class.java)

    private data class Ring(val sound: String, val loop: Boolean)

    companion object {
        /** [Reminder.sound][de.jamdevlab.promemoria.core.Reminder.sound] value for "vibrate only". */
        const val SILENT = "silent"
        private const val NOTE_ID = 99_999
        private const val MAX_RING_MS = 10 * 60_000L
        private val PATTERN = longArrayOf(0, 500, 300, 500, 300, 500, 1200)
        private val ALARM_ATTRS = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

        // Main thread only (receivers, screens and the service all run there). Kept outside the service, so an
        // answer that arrives before the service is up still takes effect.
        private val queue = LinkedHashMap<Long, Ring>()
        private var instance: RingService? = null

        /** Reminder whose sound is playing (or about to); null when quiet. */
        val ringingId: Long? get() = queue.keys.lastOrNull()

        /** Goes up with every ring, so an open alarm screen notices that "silenced" is no longer true. */
        var rings by mutableIntStateOf(0)
            private set

        /** False when Android does not let the service run; the caller then needs another way to be heard. */
        fun start(ctx: Context, id: Long, sound: String, loop: Boolean): Boolean {
            rings++
            // From Android 14 this service type is reserved for apps that may set exact alarms.
            if (Build.VERSION.SDK_INT >= 34 && !Scheduler(ctx).canExact()) return false
            if (!loop && queue.values.any { it.loop }) return true // a single ring adds nothing to a running alarm
            if (loop) queue.values.removeAll { !it.loop }
            queue.remove(id)
            queue[id] = Ring(sound, loop)
            return runCatching { ctx.startForegroundService(Intent(ctx, RingService::class.java)) }.onFailure { queue.remove(id) }.isSuccess
        }

        fun stop(id: Long) { if (queue.remove(id) != null) instance?.sync() }

        fun stopAll() { queue.clear(); instance?.sync() }

        /** First sound that plays: the reminder's, the app default, then the system alarm, ringtone and notification sound. */
        fun play(ctx: Context, sound: String, loop: Boolean, onDone: () -> Unit): MediaPlayer? {
            val prefs = Prefs(ctx)
            val volume = prefs.alarmVolume / 100f
            val candidates = listOf(sound, prefs.alarmSound).filter { it.isNotBlank() }.map(Uri::parse) +
                listOf(RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION).mapNotNull { RingtoneManager.getDefaultUri(it) }
            for (uri in candidates) {
                val mp = MediaPlayer()
                val ok = runCatching {
                    mp.setAudioAttributes(ALARM_ATTRS)
                    mp.setDataSource(ctx, uri)
                    mp.isLooping = loop
                    mp.setVolume(volume, volume)
                    mp.setOnCompletionListener { onDone() }
                    mp.prepare()
                    mp.start()
                }.isSuccess
                if (ok) return mp
                mp.release()
            }
            return null
        }
    }
}
