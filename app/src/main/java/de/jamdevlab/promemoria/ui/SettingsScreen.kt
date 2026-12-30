package de.jamdevlab.promemoria.ui

import androidx.compose.material3.Slider
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.core.*
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

private data class Check(val label: Int, val ok: Boolean, val fix: () -> Unit)
private enum class Sub { LOOK, BACKUP, ABOUT, TEMPLATES }

@Composable
fun SettingsScreen(m: AppModel, askNotifications: () -> Unit, onStock: () -> Unit = {}) {
    var sub by remember { mutableStateOf<Sub?>(null) }
    // Hoisted so the list keeps its position when a sub page is closed.
    val scroll = rememberScrollState()
    BackHandler(sub != null) { sub = null }
    AnimatedContent(sub, Modifier.fillMaxSize(), transitionSpec = {
        if (targetState != null) (slideInHorizontally { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 6 } + fadeOut())
        else (slideInHorizontally { -it / 6 } + fadeIn()) togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
    }, label = "settings") { s ->
        when (s) {
            Sub.LOOK -> LookPage(m) { sub = null }
            Sub.BACKUP -> BackupPage(m) { sub = null }
            Sub.ABOUT -> AboutPage { sub = null }
            Sub.TEMPLATES -> TemplatesScreen(m) { sub = null }
            null -> SettingsRoot(m, askNotifications, onStock, scroll) { sub = it }
        }
    }
}

@Composable
private fun SettingsRoot(m: AppModel, askNotifications: () -> Unit, onStock: () -> Unit, scroll: androidx.compose.foundation.ScrollState, open: (Sub) -> Unit) {
    val c = LocalPm.current
    val ctx = LocalContext.current
    val prefs = m.prefs
    var confirmDel by remember { mutableStateOf(prefs.confirmDelete) }
    var clockMode by remember { mutableStateOf(prefs.alarmClockMode) }
    var neutral by remember { mutableStateOf(prefs.neutralLock) }
    var secure by remember { mutableStateOf(prefs.secureScreen) }
    var testSet by remember { mutableStateOf(false) }
    var alarmSound by remember { mutableStateOf(prefs.alarmSound) }
    var soundDialog by remember { mutableStateOf(false) }
    var volume by remember { mutableStateOf(prefs.alarmVolume) }
    m.tick // re-read the permission states after returning from system settings
    val pkg = Uri.parse("package:${ctx.packageName}")
    fun launch(i: Intent) = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    val nm = ctx.getSystemService(NotificationManager::class.java)
    val notifGranted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, "android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED
    val channelOk = nm.getNotificationChannel(de.jamdevlab.promemoria.system.CH_ALARM).let { it == null || it.importance >= NotificationManager.IMPORTANCE_HIGH }
    val checks = listOf(
        Check(R.string.health_exact, m.scheduler.canExact()) { if (Build.VERSION.SDK_INT >= 31) launch(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg)) },
        Check(R.string.health_notifications, notifGranted && nm.areNotificationsEnabled()) {
            if (!notifGranted) askNotifications() else launch(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) },
        Check(R.string.health_fullscreen, Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent()) {
            if (Build.VERSION.SDK_INT >= 34) launch(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg)) },
        Check(R.string.health_sound, channelOk &&
            ctx.getSystemService(android.media.AudioManager::class.java).getStreamVolume(android.media.AudioManager.STREAM_ALARM) > 0) {
            de.jamdevlab.promemoria.system.Notifier.ensureChannels(ctx)
            if (channelOk) launch(Intent(Settings.ACTION_SOUND_SETTINGS)) // the alarm volume is at 0
            else launch(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, de.jamdevlab.promemoria.system.CH_ALARM)) },
        Check(R.string.health_battery, ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)) {
            launch(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg)) },
    )
    val missing = checks.count { !it.ok }
    val amber = if (c.dark) Color(0xFFE0A84A) else Color(0xFF8A5A12)

    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 16.dp)) {
        Header(stringResource(R.string.nav_settings))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PmCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.health_title), Modifier.weight(1f), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(if (missing == 0) stringResource(R.string.health_all_ok) else stringResource(R.string.health_open_n, missing), color = if (missing == 0) c.pri else amber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                checks.forEach { ch ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (ch.ok) c.pri else amber), contentAlignment = Alignment.Center) {
                            if (ch.ok) CheckMark(if (c.dark) c.bg else Color.White, 14.dp) else Text("!", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Text(stringResource(ch.label), Modifier.padding(start = 12.dp).weight(1f), color = c.tx, fontSize = 16.sp)
                        if (!ch.ok) Text(stringResource(R.string.health_setup), Modifier.heightIn(min = 40.dp).clickable(onClick = ch.fix).padding(horizontal = 8.dp, vertical = 10.dp), color = c.pri, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                // These vendors kill background apps beyond Android's own battery rules; no API can detect it.
                val vendor = Build.MANUFACTURER.lowercase()
                if (vendor in setOf("samsung", "xiaomi", "huawei", "honor", "oppo", "vivo", "oneplus", "realme", "meizu", "asus", "sony", "nokia", "tecno", "infinix"))
                    NavRow(stringResource(R.string.vendor_hint, Build.MANUFACTURER.replaceFirstChar { it.uppercase() }), stringResource(R.string.vendor_hint_sub), divider = true) {
                        launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://dontkillmyapp.com/$vendor")))
                    }
                val sysDefault = stringResource(R.string.sound_system_default)
                NavRow(stringResource(R.string.alarm_sound), soundName(ctx, alarmSound, sysDefault), divider = false) { soundDialog = true }
                if (soundDialog) SoundDialog(alarmSound, sysDefault, { alarmSound = it; prefs.alarmSound = it }) { soundDialog = false }
                Text(stringResource(R.string.alarm_volume, volume), color = c.tx, fontSize = 15.sp)
                Slider(volume.toFloat(), { volume = it.toInt() }, valueRange = 10f..100f, steps = 8, onValueChangeFinished = { prefs.alarmVolume = volume })
                SwitchRow(stringResource(R.string.alarm_clock_mode), stringResource(R.string.alarm_clock_mode_sub), clockMode) { clockMode = it; prefs.alarmClockMode = it; de.jamdevlab.promemoria.system.Scheduler(ctx).rescheduleAll() }
                Box(Modifier.fillMaxWidth().clip(R12).background(c.pric).clickable {
                    m.test(ctx.getString(R.string.test_alarm_title), Alert.ALARM)
                    testSet = true
                }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(if (testSet) R.string.test_alarm_set else R.string.test_alarm), color = c.pri, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
            PmCard {
                Text(stringResource(R.string.privacy_title), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                SwitchRow(stringResource(R.string.confirm_delete_setting), "", confirmDel) { confirmDel = it; prefs.confirmDelete = it }
                SwitchRow(stringResource(R.string.priv_neutral), "", neutral) { neutral = it; prefs.neutralLock = it }
                SwitchRow(stringResource(R.string.priv_secure), "", secure) { secure = it; prefs.secureScreen = it }
                Text(stringResource(R.string.priv_footer), color = c.mu, fontSize = 12.sp)
            }
            Column(Modifier.fillMaxWidth().clip(R16).background(c.card).padding(horizontal = 14.dp)) {
                NavRow(stringResource(R.string.nav_look), stringResource(R.string.nav_look_sub, accentName(m.accent), Locale.getDefault().displayLanguage)) { open(Sub.LOOK) }
                NavRow(stringResource(R.string.tpl_title), stringResource(R.string.tpl_sub)) { open(Sub.TEMPLATES) }
                NavRow(stringResource(R.string.stock_title), stringResource(R.string.stock_sub), onClick = onStock)
                NavRow(stringResource(R.string.nav_backup), stringResource(R.string.nav_backup_sub)) { open(Sub.BACKUP) }
                NavRow(stringResource(R.string.nav_about), stringResource(R.string.nav_about_sub), divider = false) { open(Sub.ABOUT) }
            }
        }
    }
}

@Composable
private fun accentName(i: Int) = stringResource(listOf(R.string.color_blue, R.string.color_teal, R.string.color_amber, R.string.color_plum)[i])

@Composable
private fun NavRow(title: String, sub: String, divider: Boolean = true, onClick: () -> Unit) {
    val c = LocalPm.current
    SettingRow(title, sub, divider, onClick) { Text("›", color = c.mu, fontSize = 22.sp) }
}

@Composable
fun SwitchRow(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalPm.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = c.tx, fontSize = 16.sp)
            if (sub.isNotEmpty()) Text(sub, color = c.mu, fontSize = 13.sp)
        }
        Switch(on, onChange)
    }
}

@Composable
private fun LookPage(m: AppModel, back: () -> Unit) {
    val c = LocalPm.current
    val ctx = LocalContext.current
    var defaultColor by remember { mutableIntStateOf(m.prefs.defaultColor) }
    var custom by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Header(stringResource(R.string.look_title), onBack = back)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PmCard {
                Text(stringResource(R.string.preview), color = c.pri, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                Row(Modifier.fillMaxWidth().clip(R16).background(c.soft).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    KindTile(Kind.MEDICATION, DEFAULT_COLOR.let { PRESET_COLORS[m.accent] }, 40.dp)
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text("Vitamin D", color = c.tx, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("20:30", color = c.mu, fontSize = 12.sp)
                    }
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(c.pri), contentAlignment = Alignment.Center) { CheckMark(if (c.dark) c.bg else Color.White) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).clip(R16).background(c.pri).padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.btn_save), color = if (c.dark) c.bg else Color.White, fontWeight = FontWeight.Bold)
                    }
                    Switch(true, {})
                }
            }
            Seg(listOf(stringResource(R.string.theme_light), stringResource(R.string.theme_dark), stringResource(R.string.theme_system)),
                when (m.theme) { 1 -> 0; 2 -> 1; else -> 2 }, { m.changeTheme(when (it) { 0 -> 1; 1 -> 2; else -> 0 }) })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PRESET_COLORS.forEachIndexed { i, col ->
                    val on = m.accent == i
                    Column(Modifier.weight(1f).clip(R16).background(c.card).border(if (on) 2.dp else 1.dp, if (on) c.pri else c.line, R16).clickable { m.changeAccent(i) }.padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(Color(col)))
                        Text(accentName(i), color = c.tx, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().clip(R16).background(c.card).padding(horizontal = 14.dp)) {
                SettingRow(stringResource(R.string.default_color), stringResource(R.string.default_color_sub)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PRESET_COLORS.forEach { p -> ColorDot(p, 24, selected = defaultColor == p) { defaultColor = p; m.prefs.defaultColor = p } }
                        if (defaultColor !in PRESET_COLORS) ColorDot(defaultColor, 24, selected = true) { custom = true }
                        RainbowDot { custom = true }
                    }
                }
                SettingRow(stringResource(R.string.language), divider = false, onClick = {
                    if (Build.VERSION.SDK_INT >= 33) runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    else Toast.makeText(ctx, R.string.language_note, Toast.LENGTH_LONG).show()
                }) { Text(stringResource(R.string.language_value) + " ›", color = c.mu, fontSize = 15.sp) }
            }
        }
    }
    if (custom) CustomColorDialog(defaultColor, { defaultColor = it; m.prefs.defaultColor = it; custom = false }) { custom = false }
}

@Composable
fun RainbowDot(size: Int = 24, onClick: () -> Unit) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
        .clickable(onClick = onClick), contentAlignment = Alignment.Center) { Text("+", color = Color.White, fontSize = (size / 2 + 2).sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun BackupPage(m: AppModel, back: () -> Unit) {
    val c = LocalPm.current
    val ctx = LocalContext.current
    var importUri by remember { mutableStateOf<Uri?>(null) }
    val csvHeader = listOf(R.string.csv_date, R.string.csv_planned, R.string.csv_title, R.string.csv_dose, R.string.csv_status, R.string.csv_done_at, R.string.csv_delay, R.string.extra_note).map { stringResource(it) }
    val csvStatus = listOf(R.string.csv_done, R.string.csv_skipped, R.string.legend_missed, R.string.csv_extra).map { stringResource(it) }
    val csv = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(("\uFEFF" /* tells Excel the file is UTF-8, else umlauts break */ + de.jamdevlab.promemoria.core.Csv.history(m.reminders, m.log, java.time.ZoneId.systemDefault(), java.time.ZonedDateTime.now(), csvHeader) { s -> csvStatus[s.ordinal] }).toByteArray()) } }
            .onSuccess { android.widget.Toast.makeText(ctx, R.string.csv_saved, android.widget.Toast.LENGTH_SHORT).show() }
            .onFailure { android.widget.Toast.makeText(ctx, R.string.backup_failed, android.widget.Toast.LENGTH_LONG).show() }
    }
    // "wt": replacing a longer file would otherwise leave its old end behind and break the backup.
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(m.export().toByteArray()) } }
            .onSuccess { Toast.makeText(ctx, R.string.backup_saved, Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(ctx, R.string.backup_failed, Toast.LENGTH_LONG).show() }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { importUri = it }
    importUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { importUri = null },
            text = { Text(stringResource(R.string.backup_confirm)) },
            confirmButton = { TextButton({
                runCatching { m.import(ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }) }
                    .onSuccess { Toast.makeText(ctx, ctx.resources.getQuantityString(R.plurals.backup_imported, it, it), Toast.LENGTH_SHORT).show() }
                    .onFailure { Toast.makeText(ctx, R.string.backup_failed, Toast.LENGTH_LONG).show() }
                importUri = null
            }) { Text(stringResource(R.string.backup_import), color = c.red) } },
            dismissButton = { TextButton({ importUri = null }) { Text(stringResource(R.string.btn_cancel)) } },
        )
    }
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.nav_backup), onBack = back)
        Column(Modifier.padding(horizontal = 16.dp)) {
            PmCard {
                Text(stringResource(R.string.backup_text), color = c.mu, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ export.launch("promemoria-backup.json") }, Modifier.weight(1f), shape = R12) { Text(stringResource(R.string.backup_export)) }
                    OutlinedButton({ pick.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }, Modifier.weight(1f), shape = R12) { Text(stringResource(R.string.backup_import)) }
                }
            }
            Spacer(Modifier.height(12.dp))
            PmCard {
                Text(stringResource(R.string.csv_text), color = c.mu, fontSize = 14.sp)
                OutlinedButton({ csv.launch("promemoria-history-${java.time.LocalDate.now()}.csv") }, Modifier.fillMaxWidth(), shape = R12) { Text(stringResource(R.string.csv_export)) }
            }
        }
    }
}

private const val REPO = "https://github.com/JamDevLab/promemoria"

@Composable
private fun AboutPage(back: () -> Unit) {
    val c = LocalPm.current
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.nav_about), onBack = back)
        Column(Modifier.padding(horizontal = 16.dp)) {
            PmCard {
                Text("ProMemoria ${ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName}", color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.about_text), color = c.mu, fontSize = 14.sp)
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().clip(R16).background(c.card).padding(horizontal = 14.dp)) {
                val open = { path: String -> runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(REPO + path))) }; Unit } // no browser: nothing to open
                NavRow(stringResource(R.string.about_source), REPO.removePrefix("https://")) { open("") }
                NavRow(stringResource(R.string.about_bug), stringResource(R.string.about_bug_sub)) { open("/issues/new?template=bug_report.yml") }
                NavRow(stringResource(R.string.about_idea), stringResource(R.string.about_idea_sub), divider = false) { open("/issues/new?template=feature_request.yml") }
            }
        }
    }
}
