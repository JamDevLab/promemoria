package de.jamdevlab.promemoria.ui

import android.app.KeyguardManager
import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.togetherWith
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import java.time.LocalDate
import java.util.Locale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.*
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.core.Action
import de.jamdevlab.promemoria.core.Kind
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.data.Prefs
import de.jamdevlab.promemoria.data.Store
import de.jamdevlab.promemoria.system.EXTRA_ID
import de.jamdevlab.promemoria.system.Engine
import de.jamdevlab.promemoria.system.Notifier
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Full-screen alarm. Shows a neutral text while the phone is locked and the reminder is private. */
class AlarmActivity : ComponentActivity() {
    private var reminder by mutableStateOf<Reminder?>(null)
    private var scheduledAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Prefs(this).secureScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        load(intent.getLongExtra(EXTRA_ID, -1))
        if (reminder == null) { finish(); return }
        val theme = Prefs(this).theme
        val accent = Prefs(this).accent
        setContent { PmTheme(theme, accent) {
            // The next alarm slides in as a fresh screen, so its slider and "silenced" state start over.
            androidx.compose.animation.AnimatedContent(reminder?.let { it to scheduledAt }, contentKey = { it?.first?.id to it?.second }, label = "next",
                transitionSpec = {
                    (androidx.compose.animation.slideInHorizontally { it } + androidx.compose.animation.fadeIn()) togetherWith
                        (androidx.compose.animation.slideOutHorizontally { -it / 3 } + androidx.compose.animation.fadeOut())
                }) { cur -> cur?.let { (r, at) -> AlarmScreen(r, at, ::answer) } }
        } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        load(intent.getLongExtra(EXTRA_ID, -1))
        if (reminder == null) finish()
    }

    private fun load(id: Long) {
        val store = Store.of(this)
        val p = store.pending(id)
        // Already answered (e.g. from the notification button): nothing left to show.
        reminder = if (p == null) null else store.reminder(id)
        scheduledAt = p?.scheduledAt ?: 0
    }

    private fun answer(what: String) {
        val id = reminder?.id ?: return finish()
        when (what) {
            "taken" -> Engine.confirm(this, id, Action.TAKEN)
            "skip" -> Engine.confirm(this, id, Action.SKIPPED)
            "30" -> Engine.snooze(this, id, 30)
            "60" -> Engine.snooze(this, id, 60)
        }
        // A second alarm may have replaced this screen via onNewIntent; show the one still open before closing.
        val store = Store.of(this)
        val next = store.pending().firstOrNull { p ->
            p.reminderId != id && p.snoozedUntil <= System.currentTimeMillis() &&
                store.reminder(p.reminderId)?.isAlarmAt(p.escalateBase, System.currentTimeMillis()) == true
        }
        if (next != null) load(next.reminderId) else finish()
    }
}

@Composable
fun AlarmScreen(r: Reminder, at: Long, onAnswer: (String) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val keyguard = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    // Set once the user unlocked via the button below; the alarm stays open and shows its details.
    var revealed by remember(r.id, at) { mutableStateOf(false) }
    val neutral = !revealed && keyguard.isKeyguardLocked && (r.isPrivate || Prefs(ctx).neutralLock)
    val accent = Color(r.color)
    val white = Color(0xFFFEFEFE)
    val soft = Color(0xFFC9DDEC)
    var silencedRing by remember(r.id, at) { mutableStateOf(-1) }
    val silenced = silencedRing == de.jamdevlab.promemoria.system.RingService.rings
    // Every tap counts, also after "silenced": the reminder may have started ringing again meanwhile.
    // Tapping the screen stops the sound at once; the alarm itself stays open until answered.
    // Taps in the first 2 s are ignored, so the alarm can't be silenced by the same touch that woke the screen.
    val shownAt = remember(r.id, at) { android.os.SystemClock.elapsedRealtime() }
    val silence = { if (android.os.SystemClock.elapsedRealtime() - shownAt >= 2000) { silencedRing = de.jamdevlab.promemoria.system.RingService.rings; Engine.silence(ctx) } }
    val pulse = rememberInfiniteTransition(label = "rings")
    val p1s = pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "p1")
    val p2s = pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, 1300, LinearEasing), RepeatMode.Restart), label = "p2")
    // Other open alerts at the same planned time (e.g. several tablets at 08:00).
    val alsoNow = remember(r.id, at) {
        val s = de.jamdevlab.promemoria.data.Store.of(ctx); val log = s.log(); val z = ZoneId.systemDefault()
        s.reminders().filter { o -> o.id != r.id && de.jamdevlab.promemoria.core.Schedule.occurrences(o, java.time.LocalDate.now(z), z).any { it.toInstant().toEpochMilli() == at } && log.none { it.reminderId == o.id && it.scheduledAt == at } }.map { it.title }
    }
    val top = androidx.compose.ui.graphics.lerp(accent, white, 0.12f)
    val mid = accent.copy(alpha = 1f).compositeOver(Color.Black).let { androidx.compose.ui.graphics.lerp(accent, Color.Black, 0.35f) }
    val bottom = androidx.compose.ui.graphics.lerp(accent, Color.Black, 0.55f)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, mid, bottom)))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { silence() }) {
        Column(Modifier.fillMaxSize().systemBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
          // Scrolls on small screens or with large fonts; the answer buttons below stay fixed.
          Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            val kindLabel = stringResource(if (r.kind == Kind.MEDICATION) R.string.alarm_kind_med else R.string.alarm_kind_task)
            Text(localFmt("EEEdMMMM").format(java.time.LocalDate.now()) + " · $kindLabel",
                Modifier.padding(top = 28.dp), color = soft, fontSize = 14.sp, letterSpacing = 0.6.sp)
            Box(Modifier.padding(top = 8.dp).height(210.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                // Two slow, expanding rings around the icon; a static ring stays as the base.
                Box(Modifier.size(208.dp).border(1.5.dp, white.copy(alpha = 0.10f), CircleShape))
                Box(Modifier.size(154.dp).border(1.5.dp, white.copy(alpha = 0.16f), CircleShape))
                for (p in listOf({ p1s.value }, { p2s.value })) Box(Modifier.size(104.dp).graphicsLayer { val s = 1f + p() * 0.95f; scaleX = s; scaleY = s; alpha = 1f - p() }.border(1.5.dp, white.copy(alpha = 0.35f), CircleShape))
                Box(Modifier.size(104.dp).clip(CircleShape).background(white.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { ReminderIcon(r.icon, r.kind, white, 48.dp) }
            }
            Text(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())),
                color = white, fontSize = 76.sp, fontWeight = FontWeight.Bold, letterSpacing = (-2).sp, lineHeight = 76.sp)
            Text(if (neutral) Notifier.publicTitle(ctx, r) else r.title, Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp), color = white, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (!neutral && r.dose.isNotBlank()) Text(r.dose, color = soft, fontSize = 17.sp)
            if (neutral) {
                val act = ctx as? android.app.Activity
                if (act == null) Text(stringResource(R.string.neutral_text), color = soft, fontSize = 17.sp)
                else run {
                    // Solid white so it stands out from the translucent answer buttons.
                    Row(Modifier.padding(top = 16.dp).widthIn(min = 260.dp).heightIn(min = 52.dp).clip(R16).background(white).clickable {
                        keyguard.requestDismissKeyguard(act, object : KeyguardManager.KeyguardDismissCallback() {
                            override fun onDismissSucceeded() { revealed = true }
                        })
                    }.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        MdiIcon("lock-open-variant", mid, 22.dp)
                        Text(stringResource(R.string.alarm_reveal), Modifier.padding(start = 10.dp), color = mid, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
            if (!neutral && r.note.isNotBlank()) Text(r.note, Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp).fillMaxWidth().clip(R16).background(white.copy(alpha = 0.12f)).padding(horizontal = 16.dp, vertical = 12.dp),
                color = white, fontSize = 15.sp, textAlign = TextAlign.Center)
            // Shown even while neutral (count only), so a second alarm at the same time is never a surprise; it opens after this one is answered.
            if (alsoNow.isNotEmpty()) Text(pluralStringResource(R.plurals.also_now, alsoNow.size, alsoNow.size) + if (neutral) "" else ": " + alsoNow.joinToString(", "),
                Modifier.padding(top = 16.dp, start = 24.dp, end = 24.dp).clip(CircleShape).background(white.copy(alpha = 0.18f)).padding(horizontal = 14.dp, vertical = 6.dp),
                color = white, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
          }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Only a hint: the whole screen silences on tap, so it sits small and quiet above the answers.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    MdiIcon("volume-off", soft, 16.dp)
                    Text(stringResource(if (silenced) R.string.alarm_silenced else R.string.alarm_tap_hint), Modifier.padding(start = 6.dp), color = soft, fontSize = 13.sp)
                }
                SlideToConfirm(stringResource(if (r.kind == Kind.MEDICATION) R.string.action_taken else R.string.action_done), white, mid) { onAnswer("taken") }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Secondary(stringResource(R.string.action_snooze, 30), Modifier.weight(1f), true) { onAnswer("30") }
                    Secondary(stringResource(R.string.action_snooze, 60), Modifier.weight(1f), true) { onAnswer("60") }
                    Secondary(stringResource(R.string.action_skip), Modifier.weight(1f), false) { onAnswer("skip") }
                }
            }
        }
    }
}

@Composable
private fun Secondary(text: String, modifier: Modifier, filled: Boolean, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 52.dp).clip(R16).let { if (filled) it.background(Color.White.copy(alpha = 0.16f)) else it.border(1.5.dp, Color.White.copy(alpha = 0.4f), R16) }.clickable(onClick = onClick),
        contentAlignment = Alignment.Center) { Text(text, color = Color(0xFFFEFEFE), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1) }
}

/** Drag the knob across to confirm; a plain tap does nothing, so a pocket touch cannot answer the alarm. TalkBack gets a click action instead. */
@Composable
private fun SlideToConfirm(label: String, white: Color, mid: Color, onDone: () -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val knob = 56.dp
    var widthPx by remember { mutableStateOf(0) }
    var x by remember { mutableStateOf(0f) }
    val maxX = (widthPx - with(density) { knob.toPx() + 8.dp.toPx() }).coerceAtLeast(1f)
    Box(Modifier.fillMaxWidth().height(64.dp).clip(R24).background(white.copy(alpha = 0.22f)).onSizeChanged { widthPx = it.width }
        .semantics { onClick(label) { onDone(); true } }, contentAlignment = Alignment.CenterStart) {
        Text(label, Modifier.fillMaxWidth().padding(start = 40.dp), color = white, fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Box(Modifier.padding(4.dp).offset { androidx.compose.ui.unit.IntOffset(x.toInt(), 0) }.size(knob).clip(CircleShape).background(white)
            .draggable(rememberDraggableState { x = (x + it).coerceIn(0f, maxX) }, Orientation.Horizontal, onDragStopped = { if (x > maxX * 0.8f) onDone() else x = 0f }),
            contentAlignment = Alignment.Center) { CheckMark(mid, 24.dp) }
    }
}
