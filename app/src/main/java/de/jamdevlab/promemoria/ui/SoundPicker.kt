package de.jamdevlab.promemoria.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.IntentCompat
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.system.RingService

/** Display name of a sound URI, or [fallback] when empty or unreadable (e.g. a file that was deleted). */
fun soundName(ctx: Context, uri: String, fallback: String): String {
    if (uri.isBlank()) return fallback
    if (uri == RingService.SILENT) return ctx.getString(R.string.sound_none)
    val u = Uri.parse(uri)
    return runCatching { ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()
        ?: runCatching { RingtoneManager.getRingtone(ctx, u)?.getTitle(ctx) }.getOrNull()
        ?: fallback
}

/** Only files on the phone: an alarm must not wait for a download. */
private class LocalAudio : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>) = super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

/** Default, a system sound, any audio file or (per reminder only) no sound; [default] names what the empty choice means here. */
@Composable
fun SoundDialog(current: String, default: String, onPick: (String) -> Unit, allowSilent: Boolean = false, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var preview by remember { mutableStateOf<MediaPlayer?>(null) }
    fun stopPreview() { preview?.runCatching { stop(); release() }; preview = null }
    DisposableEffect(Unit) { onDispose { stopPreview() } }
    // The dialog stays open while a picker runs, otherwise its result callback would be gone.
    val system = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = res.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
        if (res.resultCode == Activity.RESULT_OK && uri != null) onPick(uri.toString())
        onDismiss()
    }
    val file = rememberLauncherForActivityResult(LocalAudio()) { uri ->
        if (uri != null) {
            // Without a persisted grant the file is unreadable after the next reboot.
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            onPick(uri.toString())
        }
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss, shape = R24,
        title = { Text(stringResource(R.string.sound_title)) },
        text = {
            Column {
                Text(soundName(ctx, current, default), color = LocalPm.current.mu)
                TextButton({ onPick(""); onDismiss() }) { Text(default) }
                if (allowSilent) TextButton({ onPick(RingService.SILENT); onDismiss() }) { Text(stringResource(R.string.sound_none)) }
                TextButton({
                    stopPreview()
                    system.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current.takeIf { it.isNotBlank() && it != RingService.SILENT }?.let(Uri::parse)))
                }) { Text(stringResource(R.string.sound_system)) }
                TextButton({ stopPreview(); file.launch(arrayOf("audio/*")) }) { Text(stringResource(R.string.sound_file)) }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.btn_ok)) } },
        dismissButton = {
            if (current != RingService.SILENT) TextButton({ if (preview != null) stopPreview() else preview = RingService.play(ctx, current, loop = false) { stopPreview() } }) {
                Text(stringResource(if (preview != null) R.string.sound_stop else R.string.sound_preview))
            }
        },
    )
}
