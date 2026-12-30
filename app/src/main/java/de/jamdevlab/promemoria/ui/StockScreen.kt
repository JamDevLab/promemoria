package de.jamdevlab.promemoria.ui

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.core.Schedule
import de.jamdevlab.promemoria.data.parsePackSizes
import java.time.LocalDate

/** Everything with a counted stock in one place; the refill notification opens this. Rows open the reminder. */
@Composable
fun StockScreen(m: AppModel, onBack: () -> Unit, onEdit: (Long) -> Unit = {}) {
    val c = LocalPm.current
    val today = LocalDate.now()
    // Needs-refill first, then healthy, then paused, then archived; the lowest stock leads each group.
    val tracked = m.reminders.filter { it.stock != null }.sortedWith(
        compareBy<Reminder> { r -> when { r.isArchived(today) -> 3; r.isPaused(today) -> 2; (r.stock ?: 0) <= r.stockWarnAt -> 0; else -> 1 } }.thenBy { it.stock })
    var addTo by remember { mutableStateOf<Reminder?>(null) }
    addTo?.let { r -> NumberDialog(m, R.string.stock_add_pack, shownTitle(m, r), R.string.stock_pack_size, r.packSize?.toString() ?: "", false, { n -> m.save(r.copy(stock = (r.stock ?: 0) + n, packSize = n)); addTo = null }) { addTo = null } }
    var fixOf by remember { mutableStateOf<Reminder?>(null) }
    fixOf?.let { r -> StockDialog(shownTitle(m, r), r.stock ?: 0, r.stockWarnAt, { n, w -> m.save(r.copy(stock = n, stockWarnAt = w)); fixOf = null }) { fixOf = null } }
    var restore by remember { mutableStateOf<Reminder?>(null) }
    restore?.let { r -> AlertDialog(
        onDismissRequest = { restore = null }, shape = R24,
        text = { Text(stringResource(R.string.stock_restore_confirm, shownTitle(m, r))) },
        confirmButton = { TextButton({ m.save(r.copy(enabled = true, pausedUntil = null)); restore = null }) { Text(stringResource(R.string.menu_activate)) } },
        dismissButton = { TextButton({ restore = null }) { Text(stringResource(R.string.btn_cancel)) } },
    ) }
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.stock_title), onBack = onBack)
        if (tracked.isEmpty()) EmptyState("pill", R.string.stock_none, R.string.stock_none_hint)
        else LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val lowCount = tracked.count { !it.isArchived(today) && !it.isPaused(today) && (it.stock ?: 0) <= it.stockWarnAt }
            if (lowCount > 0) item {
                Row(Modifier.padding(start = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    MdiIcon("alert-circle-outline", c.red, 18.dp)
                    Text(pluralStringResource(R.plurals.stock_to_refill, lowCount, lowCount), Modifier.padding(start = 6.dp), color = c.red, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            items(tracked, key = { it.id }) { r -> StockRow(Modifier.animateItem(), m, r, today, onEdit, { fixOf = r }, { addTo = r }, { if (r.isOver(today)) onEdit(r.id) else restore = r }) }
        }
    }
}

@Composable
private fun StockRow(mod: Modifier, m: AppModel, r: Reminder, today: LocalDate, onEdit: (Long) -> Unit, onFix: () -> Unit, onAdd: () -> Unit, onRestore: () -> Unit) {
    val c = LocalPm.current
    val archived = r.isArchived(today)
    val paused = r.isPaused(today)
    val low = !archived && !paused && (r.stock ?: 0) <= r.stockWarnAt
    val stock = r.stock ?: 0
    val days = Schedule.daysOfStock(r)
    Column(mod.fillMaxWidth().clip(R16).pressClick { onEdit(r.id) }.background(c.card)
        .padding(horizontal = 14.dp, vertical = 10.dp).alpha(if (archived || paused) 0.7f else 1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KindTile(r.kind, r.color, 36.dp, r.icon)
            Column(Modifier.padding(horizontal = 12.dp).weight(1f)) {
                Text(shownTitle(m, r), color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = when {
                    archived -> stringResource(R.string.seg_archive)
                    paused -> stringResource(R.string.seg_paused) + " · " + stringResource(R.string.until_short, localFmt("ddMM").format(r.pausedUntil))
                    days != null -> pluralStringResource(R.plurals.stock_lasts, days, days, localFmt("ddMM").format(today.plusDays(days.toLong())))
                    else -> stringResource(R.string.stock_ok, r.stockWarnAt)
                }
                Text(sub, color = if (low) c.red else c.mu, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // Tapping the number corrects it; the separate pencil button is gone.
            Text(stock.toString(), Modifier.clip(R12).clickable(enabled = !archived) { onFix() }.widthIn(min = 40.dp).padding(horizontal = 6.dp, vertical = 4.dp),
                color = if (low) c.red else c.tx, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            // Same shape and size as the kind tile on the left; the touch target still grows to 48 dp.
            if (archived) Box(Modifier.minimumInteractiveComponentSize().size(36.dp).clip(R12).clickable { onRestore() }, contentAlignment = Alignment.Center) { MdiIcon("restore", c.pri, 22.dp, desc = stringResource(R.string.menu_activate)) }
            else Box(Modifier.minimumInteractiveComponentSize().size(36.dp).clip(R12).background(c.pric).clickable { onAdd() }, contentAlignment = Alignment.Center) {
                MdiIcon("plus", c.pri, 20.dp, desc = stringResource(R.string.stock_add_pack))
            }
        }
        // Fill level against one pack (or twice the warning level), so "almost empty" is visible at a glance.
        val full = maxOf(r.packSize ?: 0, r.stockWarnAt * 2, 1)
        Box(Modifier.padding(start = 48.dp, end = 6.dp, top = 8.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(c.line)) {
            Box(Modifier.fillMaxWidth((stock.toFloat() / full).coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(if (low) c.red else Color(r.color)))
        }
    }
}

/** Global pack-size suggestions as chips; long-press a chip or tap the pencil to edit the list for all medicines. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PackChips(m: AppModel, selected: Int?, onPick: (Int) -> Unit) {
    val c = LocalPm.current
    var sizes by remember { mutableStateOf(m.prefs.packSizes) }
    var editing by remember { mutableStateOf(false) }
    if (editing) PackSizesDialog(sizes, { sizes = it; m.prefs.packSizes = it; editing = false }) { editing = false }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        sizes.forEach { n ->
            val on = n == selected
            Box(Modifier.clip(CircleShape).background(if (on) c.pric else c.card).border(1.dp, if (on) c.pri else c.line, CircleShape)
                .combinedClickable(onLongClick = { editing = true }) { onPick(n) }.heightIn(min = 32.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Text(n.toString(), color = if (on) c.pri else c.tx, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
            }
        }
        Box(Modifier.size(32.dp).clip(CircleShape).clickable { editing = true }, contentAlignment = Alignment.Center) {
            MdiIcon("pencil", c.mu, 16.dp, desc = stringResource(R.string.pack_sizes))
        }
    }
}

@Composable
private fun PackSizesDialog(sizes: List<Int>, onDone: (List<Int>) -> Unit, onDismiss: () -> Unit) {
    var v by remember { mutableStateOf(sizes.joinToString(", ")) }
    AlertDialog(
        onDismissRequest = onDismiss, shape = R24,
        title = { Text(stringResource(R.string.pack_sizes)) },
        text = {
            Column {
                Text(stringResource(R.string.pack_sizes_hint), color = LocalPm.current.mu, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
                OutlinedTextField(v, { v = it.take(60) }, singleLine = true, shape = R12, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
        },
        confirmButton = { TextButton({ onDone(parsePackSizes(v)) }) { Text(stringResource(R.string.btn_ok)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.btn_cancel)) } },
    )
}

/** Number prompt: adding a pack (must be > 0) or correcting the stock directly (0 allowed). */
@Composable
private fun NumberDialog(m: AppModel, title: Int, sub: String, label: Int, initial: String, allowZero: Boolean, onDone: (Int) -> Unit, onDismiss: () -> Unit) {
    var v by remember { mutableStateOf(initial) }
    val n = v.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss, shape = R24,
        title = { Text(stringResource(title)) },
        text = {
            Column {
                Text(sub, color = LocalPm.current.mu, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
                OutlinedTextField(v, { v = it.filter(Char::isDigit).take(4) }, label = { Text(stringResource(label)) }, singleLine = true, shape = R12,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Box(Modifier.padding(top = 8.dp)) { PackChips(m, n) { v = it.toString() } }
            }
        },
        confirmButton = { TextButton({ onDone(n ?: 0) }, enabled = n != null && (allowZero || n > 0)) { Text(stringResource(R.string.btn_ok)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.btn_cancel)) } },
    )
}

/** Direct correction of the count and of the refill-warning threshold. */
@Composable
private fun StockDialog(sub: String, stock: Int, warn: Int, onDone: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var s by remember { mutableStateOf(stock.toString()) }
    var w by remember { mutableStateOf(warn.toString()) }
    fun num(label: Int, v: String, set: (String) -> Unit) = @Composable {
        OutlinedTextField(v, { set(it.filter(Char::isDigit).take(4)) }, label = { Text(stringResource(label)) }, singleLine = true, shape = R12,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
    }
    AlertDialog(
        onDismissRequest = onDismiss, shape = R24,
        title = { Text(stringResource(R.string.stock_correct)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(sub, color = LocalPm.current.mu, fontSize = 13.sp)
                num(R.string.stock_label, s) { s = it }()
                num(R.string.field_stock_warn, w) { w = it }()
            }
        },
        confirmButton = { TextButton({ onDone(s.toInt(), w.toInt()) }, enabled = s.toIntOrNull() != null && w.toIntOrNull() != null) { Text(stringResource(R.string.btn_ok)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.btn_cancel)) } },
    )
}
