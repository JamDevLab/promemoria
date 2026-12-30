package de.jamdevlab.promemoria.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jamdevlab.promemoria.R
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Arrows step by month; tapping the title opens a month/year grid. Future months are locked. */
@Composable
internal fun MonthHeader(month: YearMonth, today: LocalDate, onChange: (YearMonth) -> Unit) {
    val c = LocalPm.current
    val max = YearMonth.from(today).plusMonths(24) // planned days are browsable too
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Arrow(R.string.prev, back = true, enabled = true) { onChange(month.minusMonths(1)) }
        Row(Modifier.weight(1f).clip(R12).clickable { open = true }.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Text(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()).format(month.atDay(1)), color = c.tx, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            MdiIcon("chevron-down", c.mu, 20.dp)
        }
        Arrow(R.string.next, back = false, enabled = month < max) { onChange(month.plusMonths(1)) }
    }
    if (open) {
        var year by remember { mutableIntStateOf(month.year) }
        AlertDialog(
            onDismissRequest = { open = false }, shape = R24, confirmButton = {},
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Arrow(R.string.prev, back = true, enabled = true) { year-- }
                        Text("$year", Modifier.weight(1f), color = c.tx, fontWeight = FontWeight.Bold, fontSize = 20.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Arrow(R.string.next, back = false, enabled = year < max.year) { year++ }
                    }
                    for (row in Month.entries.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (mo in row) {
                            val ym = YearMonth.of(year, mo)
                            val on = ym == month
                            Box(Modifier.weight(1f).height(44.dp).alpha(if (ym > max) 0.35f else 1f).clip(R12).background(if (on) c.pri else c.soft).clickable(enabled = ym <= max) { onChange(ym); open = false }, contentAlignment = Alignment.Center) {
                                Text(mo.getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault()), color = if (on) (if (c.dark) c.bg else Color.White) else c.tx, fontSize = 14.sp, maxLines = 1)
                            }
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun Arrow(label: Int, back: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val text = stringResource(label)
    Box(Modifier.size(40.dp).alpha(if (enabled) 1f else 0.3f).clip(CircleShape).clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = text }, contentAlignment = Alignment.Center) {
        MdiIcon("chevron-right", LocalPm.current.pri, 26.dp, if (back) Modifier.rotate(180f) else Modifier)
    }
}
