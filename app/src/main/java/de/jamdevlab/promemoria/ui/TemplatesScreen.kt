package de.jamdevlab.promemoria.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.core.*

/** Editor presets: a list, and a detail page built like the reminder editor. */
@Composable
fun TemplatesScreen(m: AppModel, onBack: () -> Unit) {
    // Template id, not list index: a new template gets a fresh id, so its page never shares state with another one.
    var open by remember { mutableStateOf<Long?>(null) }
    BackHandler(open != null) { open = null }
    AnimatedContent(open, Modifier.fillMaxSize(), transitionSpec = {
        if (targetState != null) (slideInHorizontally { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 6 } + fadeOut())
        else (slideInHorizontally { -it / 6 } + fadeIn()) togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
    }, label = "templates") { id ->
        if (id == null) TemplateList(m, onBack) { open = it } else TemplateDetail(m, id) { open = null }
    }
}

@Composable
private fun TemplateList(m: AppModel, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val c = LocalPm.current
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.tpl_title), onBack = onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(m.templates, key = { it.id }) { t ->
                Row(Modifier.animateItem().fillMaxWidth().clip(R16).pressClick { onOpen(t.id) }.background(c.card).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(R12).background(c.pric), contentAlignment = Alignment.Center) { ReminderIcon(t.icon ?: "", t.kind, c.pri, 20.dp) }
                    Column(Modifier.padding(horizontal = 12.dp).weight(1f)) {
                        Text(t.name, color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((listOf(repeatLabel(t.repeat), stringResource(when { t.alert == Alert.ALARM -> R.string.level_alarm; t.ongoing -> R.string.level_sticky; else -> R.string.level_quiet })) + t.fields).joinToString(" · "),
                            color = c.mu, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    MdiIcon("chevron-right", c.mu, 20.dp)
                }
            }
        }
        Box(Modifier.padding(horizontal = 16.dp)) { TemplateExamples(m) }
        PrimaryButton(stringResource(R.string.tpl_new), { onOpen(blankTemplate().id) }, Modifier.padding(16.dp, 8.dp, 16.dp, 12.dp))
    }
}

@Composable
internal fun TemplateDetail(m: AppModel, id: Long, onClose: () -> Unit) {
    val c = LocalPm.current
    var t by remember(id) { mutableStateOf(m.templates.firstOrNull { it.id == id } ?: blankTemplate(id)) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var newField by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var icons by remember { mutableStateOf(false) }
    val stored = m.templates.any { it.id == id }
    // A new template is stored with its first non-blank name; every later change replaces only the one with this id.
    fun set(n: Template) {
        t = n
        if (n.name.isNotBlank()) m.saveTemplates(m.templates.upsert(n))
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Header(stringResource(R.string.tpl_edit), big = false, onBack = onClose) {
            if (stored && !t.builtin) IconButton({ confirmDelete = true }) { MdiIcon("delete", c.red, desc = stringResource(R.string.cd_delete)) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EditCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val tint = t.color?.let { Color(it) } ?: c.pri
                    Box(Modifier.size(46.dp).clip(R12).background(tint.copy(alpha = 0.18f)).clickable { icons = true }, contentAlignment = Alignment.Center) {
                        ReminderIcon(t.icon ?: "", t.kind, tint, 24.dp)
                    }
                    Box(Modifier.weight(1f)) {
                        if (t.builtin) Text(t.name, color = c.tx, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        else InlineField("", t.name, { set(t.copy(name = it.take(30))) }, bold = true, hint = stringResource(R.string.tpl_name))
                    }
                }
            }
            RowGroup {
                if (!t.builtin) OptionRow("flag", R.string.row_type, stringResource(if (t.kind == Kind.MEDICATION) R.string.kind_med else R.string.kind_task)) { sheet = "kind" }
                OptionRow("repeat", R.string.row_repeat, repeatLabel(t.repeat)) { sheet = "repeat" }
                OptionRow("bell", R.string.row_notify, stringResource(when { t.alert == Alert.ALARM -> R.string.level_alarm; t.ongoing -> R.string.level_sticky; else -> R.string.level_quiet })) { sheet = "alert" }
            }
            PresetRows(t) { sheet = it }
            EditCard {
                SectionLabel(R.string.tpl_fields)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    t.fields.forEach { f -> TimeChip("$f ×", true) { set(t.copy(fields = t.fields - f)) } }
                    TimeChip("+ " + stringResource(R.string.tpl_field), false) { newField = true }
                }
            }
            Spacer(Modifier.height(48.dp))
        }
    }
    sheet?.let { which ->
        if (which in PRESET_SHEETS) { PresetSheet(which, t, ::set) { sheet = null }; return@let }
        EditorSheet(when (which) { "kind" -> R.string.row_type; "repeat" -> R.string.row_repeat; else -> R.string.row_notify }, { sheet = null }) {
            when (which) {
                "kind" -> listOf(Kind.TASK to R.string.kind_task, Kind.MEDICATION to R.string.kind_med).forEach { (k, s) -> RadioLine(stringResource(s), t.kind == k) { set(t.copy(kind = k)) } }
                "repeat" -> Repeat.entries.forEach { r -> RadioLine(repeatLabel(r), t.repeat == r) { set(t.copy(repeat = r)) } }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LevelTile(R.string.level_quiet, R.string.level_quiet_sub, t.alert == Alert.NOTIFICATION && !t.ongoing, Modifier.weight(1f)) { set(t.copy(alert = Alert.NOTIFICATION, ongoing = false)) }
                    LevelTile(R.string.level_sticky, R.string.level_sticky_sub, t.alert == Alert.NOTIFICATION && t.ongoing, Modifier.weight(1f)) { set(t.copy(alert = Alert.NOTIFICATION, ongoing = true)) }
                    LevelTile(R.string.level_alarm, R.string.level_alarm_sub, t.alert == Alert.ALARM, Modifier.weight(1f)) { set(t.copy(alert = Alert.ALARM, ongoing = false)) }
                }
            }
        }
    }
    if (icons) IconDialog(t.icon ?: "", { set(t.copy(icon = it.ifEmpty { null })); icons = false }) { icons = false }
    if (newField) NameDialog(R.string.field_name, "", { n -> if (n !in t.fields) set(t.copy(fields = t.fields + n)); newField = false }) { newField = false }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        text = { Text(stringResource(R.string.tpl_delete_confirm)) },
        confirmButton = { TextButton({ m.saveTemplates(m.templates.filter { it.id != id }); onClose() }) { Text(stringResource(R.string.btn_delete), color = c.red) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(R.string.btn_cancel)) } },
    )
}
