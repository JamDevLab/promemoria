package de.jamdevlab.promemoria.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jamdevlab.promemoria.R
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.data.Prefs
import de.jamdevlab.promemoria.system.Engine
import kotlinx.coroutines.launch
import java.time.LocalDate

private val SETTLE = spring<Float>(stiffness = Spring.StiffnessMediumLow) // no bounce: it would flash the menu on the other side

/** Swipe right: delete. Swipe left: activate or pause, archive, done. [onDone] null hides "done" (already answered). */
@Composable
fun SwipeRow(m: AppModel, r: Reminder, openId: Long?, setOpen: (Long?) -> Unit, askDelete: (() -> Unit)?, modifier: Modifier = Modifier, onDone: (() -> Unit)? = { m.doneNow(r.id) }, onEdit: (() -> Unit)? = null, onUndo: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val c = LocalPm.current
    val today = LocalDate.now()
    val paused = r.pausedUntil?.isAfter(today) ?: false
    var askPause by remember { mutableStateOf(false) }
    if (askPause) PauseDialog({ m.save(r.copy(pausedUntil = it)); askPause = false }) { askPause = false }
    // With everything of today done, "done" would add an extra entry, so it says so.
    val extra = remember(r, m.tick) { Engine.openTime(m.ctx, r.id) == null }
    // Where a tap opens the entry ([onEdit] is set), the reminder itself is reached from here; archiving then stays in "All".
    // A finished reminder has nothing to pause or tick.
    val acts = buildList {
        if (onEdit != null) add(Triple("pencil" to R.string.swipe_edit, c.soft to c.tx) { onEdit() })
        if (r.isOver(today)) return@buildList
        if (!r.enabled || paused) add(Triple("play-circle-outline" to R.string.swipe_activate, (if (c.dark) Color(0xFF1F3D2B) to Color(0xFF8FD6A8) else Color(0xFFDDF1E3) to Color(0xFF1F6B3D))) { m.save(r.copy(enabled = true, pausedUntil = null)) })
        if (r.enabled && !paused) add(Triple("pause-circle-outline" to R.string.swipe_pause, (if (c.dark) Color(0xFF3D3118) to Color(0xFFE3B15B) else Color(0xFFFBEBCB) to Color(0xFF805000))) { askPause = true })
        if (r.enabled && onEdit == null) add(Triple("archive-outline" to R.string.swipe_archive, c.soft to c.mu) { m.save(r.copy(enabled = false)) })
        if (r.enabled && onDone != null) add(Triple((if (extra) "plus" to R.string.swipe_extra else "check" to R.string.swipe_done), c.pric to c.pri) { onDone() })
    }
    val wPx = with(LocalDensity.current) { (66.dp * acts.size).toPx() }
    // To the right: "All" deletes the reminder. A row that stands for one entry only takes that entry back, never the reminder.
    val right = when {
        askDelete != null -> Triple("delete" to R.string.cd_delete, c.redc to c.red) { if (Prefs(m.ctx).confirmDelete) askDelete() else m.delete(r.id) }
        onUndo != null -> Triple("restore" to R.string.entry_undo, c.soft to c.tx) { onUndo() }
        else -> null
    }
    val delPx = if (right == null) 0f else with(LocalDensity.current) { 66.dp.toPx() }
    val dx = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(openId) { if (openId != r.id) dx.animateTo(0f, SETTLE) }
    Box(modifier) {
        if (dx.value > 0f && right != null) Box(Modifier.matchParentSize()) {
            Box(Modifier.width(66.dp).fillMaxHeight().background(right.second.first).clickable { setOpen(null); right.third() }, contentAlignment = Alignment.Center) { MdiIcon(right.first.first, right.second.second, 22.dp, desc = stringResource(right.first.second)) }
        }
        if (dx.value < 0f) Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.End) {
            for ((lab, col, act) in acts) Column(Modifier.width(66.dp).fillMaxHeight().background(col.first).clickable { act(); setOpen(null) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                MdiIcon(lab.first, col.second, 20.dp)
                Text(stringResource(lab.second), color = col.second, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        // Swipes are invisible to TalkBack, so the same actions are offered in its actions menu.
        val labels = acts.map { stringResource(it.first.second) }
        val rightLabel = right?.let { stringResource(it.first.second) }
        Box(Modifier.semantics { customActions = acts.mapIndexed { i, a -> CustomAccessibilityAction(labels[i]) { a.third(); true } } +
                listOfNotNull(right?.let { CustomAccessibilityAction(rightLabel!!) { it.third(); true } }) }
            .offset { IntOffset(dx.value.toInt(), 0) }.draggable(rememberDraggableState { d -> scope.launch { dx.snapTo((dx.value + d).coerceIn(-wPx, delPx)) } }, Orientation.Horizontal,
            onDragStopped = { speed ->
                // Where the finger was heading counts, so a short quick flick opens (or closes) the row too.
                val v = dx.value + speed * 0.12f
                val tgt = when { dx.value < 0f && v < -wPx / 2 -> -wPx; dx.value > 0f && v > delPx / 2 -> delPx; else -> 0f }
                setOpen(if (tgt != 0f) r.id else null)
                scope.launch { dx.animateTo(tgt, SETTLE) }
            })) { content() }
    }
}

@Composable
fun DeleteDialog(m: AppModel, id: Long?, onDeleted: () -> Unit = {}, dismiss: () -> Unit) {
    if (id == null) return
    AlertDialog(onDismissRequest = dismiss, text = { Text(stringResource(R.string.delete_confirm)) },
        confirmButton = { TextButton({ m.delete(id); dismiss(); onDeleted() }) { Text(stringResource(R.string.btn_delete), color = LocalPm.current.red) } },
        dismissButton = { TextButton(dismiss) { Text(stringResource(R.string.btn_cancel)) } })
}

internal val PAUSE_DAYS = listOf(7, 14, 30)

/** Asks how long to pause: three common lengths or any date. */
@Composable
internal fun PauseDialog(onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val today = LocalDate.now()
    var other by remember { mutableStateOf(false) }
    if (other) return DateDialog(today.plusDays(7), { if (it > today) onPick(it) else onDismiss() }, onDismiss)
    AlertDialog(onDismissRequest = onDismiss, shape = R24,
        title = { Text(stringResource(R.string.pause_title)) },
        text = {
            Column {
                for (n in PAUSE_DAYS) TextButton({ onPick(today.plusDays(n.toLong())) }) {
                    Text(stringResource(R.string.pause_days, n, localFmt("dMMM").format(today.plusDays(n.toLong()))), fontSize = 16.sp)
                }
                TextButton({ other = true }) { Text(stringResource(R.string.pause_other), fontSize = 16.sp) }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.btn_cancel)) } })
}
