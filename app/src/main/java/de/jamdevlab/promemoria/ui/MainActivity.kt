package de.jamdevlab.promemoria.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.data.Store
import de.jamdevlab.promemoria.system.EXTRA_EDIT
import de.jamdevlab.promemoria.system.EXTRA_STOCK
import de.jamdevlab.promemoria.system.TodayWidget
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var model: AppModel
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { model.refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = AppModel(applicationContext)
        enableEdgeToEdge()
        if (model.prefs.secureScreen) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        model.stockRequest = intent.getBooleanExtra(EXTRA_STOCK, false)
        if (savedInstanceState == null) open(intent)
        if (savedInstanceState == null) model.shortcut = intent.getStringExtra(EXTRA_SHORTCUT)
        // Rows turn overdue and the day changes while the app stays open.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(60_000 - System.currentTimeMillis() % 60_000); model.refreshSoon() } }
        }
        setContent {
            PmTheme(model.theme, model.accent) {
                val c = LocalPm.current
                Box(Modifier.fillMaxSize().background(c.bg).systemBarsPadding(), contentAlignment = Alignment.TopCenter) { Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) { Root(model) { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) } } }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_STOCK, false)) model.stockRequest = true
        open(intent)
        intent.getStringExtra(EXTRA_SHORTCUT)?.let { model.shortcut = it }
    }

    /** A widget row carries its planned time and opens that entry; without one the reminder itself opens. */
    private fun open(intent: android.content.Intent) {
        val id = intent.getLongExtra(EXTRA_EDIT, 0).takeIf { it != 0L } ?: return
        val at = intent.getLongExtra(TodayWidget.EXTRA_AT, 0)
        if (at == 0L) model.editRequest = id else model.entry = EntryRef(id, at)
    }

    override fun onResume() { super.onResume(); model.refresh() }

    override fun onStart() {
        super.onStart()
        Store.onScreen = model::refreshSoon
    }

    override fun onStop() { Store.onScreen = null; super.onStop() }
}

/** Set by the launcher shortcuts in res/xml/shortcuts.xml. */
private const val EXTRA_SHORTCUT = "de.jamdevlab.promemoria.SHORTCUT"

/** Simple state-based routing: four tabs plus the editor (id null = new). */
private const val FROM_STOCK = -1 // Edit.back value: return to the stock screen

private sealed interface Route {
    data class Tab(val index: Int) : Route
    data class Edit(val id: Long?, val back: Int, val restart: Boolean = false, val details: Boolean = false) : Route
    data object Stock : Route
    data class Entries(val only: Long?, val back: Route) : Route
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun Root(m: AppModel, askNotifications: () -> Unit) {
    var route by remember { mutableStateOf<Route>(Route.Tab(0)) }
    var stockBack by remember { mutableIntStateOf(3) } // tab the stock screen returns to
    EntrySheet(m, (route as? Route.Tab)?.let { tab -> { id -> route = Route.Edit(id, tab.index) } })
    LaunchedEffect(m.editRequest) { m.editRequest?.let { route = Route.Edit(it, 0); m.editRequest = null } }
    LaunchedEffect(m.shortcut) {
        when (m.shortcut) { "new" -> route = Route.Edit(null, 0); "today" -> route = Route.Tab(0); "history" -> route = Route.Tab(2); "stock" -> { stockBack = 0; route = Route.Stock } }
        m.shortcut = null
    }
    LaunchedEffect(m.stockRequest) { if (m.stockRequest) { route = Route.Stock; m.stockRequest = false } }
    AnimatedContent(route, Modifier.fillMaxSize(), transitionSpec = {
        val to = targetState; val from = initialState
        when {
            // "Use again" turns the archive page into the editor in place.
            to is Route.Edit && from is Route.Edit -> fadeIn() togetherWith fadeOut()
            to is Route.Entries || to is Route.Stock && from is Route.Tab -> (slideInHorizontally { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 6 } + fadeOut())
            from is Route.Entries || to is Route.Tab && from is Route.Stock -> (slideInHorizontally { -it / 6 } + fadeIn()) togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
            to is Route.Edit -> (slideInVertically { it / 8 } + fadeIn()) togetherWith fadeOut(tween(120))
            from is Route.Edit -> fadeIn() togetherWith (slideOutVertically { it / 8 } + fadeOut())
            to is Route.Tab && from is Route.Tab -> {
                val dir = if (to.index > from.index) 1 else -1
                (slideInHorizontally { it / 4 * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 * dir } + fadeOut())
            }
            else -> fadeIn() togetherWith fadeOut()
        }
    }, label = "route") { r ->
        if (r is Route.Stock) {
            BackHandler { route = Route.Tab(stockBack) }
            StockScreen(m, { route = Route.Tab(stockBack) }) { route = Route.Edit(it, FROM_STOCK) }
        } else if (r is Route.Entries) {
            BackHandler { route = r.back }
            EntriesScreen(m, r.only) { route = r.back }
        } else if (r is Route.Edit) {
            val back = if (r.back == FROM_STOCK) Route.Stock else Route.Tab(r.back)
            BackHandler { route = back }
            // Decided once per visit, so archiving from the editor does not swap the page under the user.
            val archived = remember(r) { if (r.restart || r.details) null else r.id?.let { m.store.reminder(it) }?.takeIf { it.isArchived(java.time.LocalDate.now()) } }
            if (archived != null) ArchiveScreen(m, archived, { route = r.copy(restart = true) }, { route = r.copy(details = true) }, { route = Route.Entries(r.id, r) }) { route = back }
            else EditorScreen(m, r.id, r.restart, r.details) { route = if (r.details) r.copy(details = false) else back }
        } else {
            val tab = (r as Route.Tab).index
            Column(Modifier.fillMaxSize()) {
                // Horizontal swipe on free space switches tabs; rows that swipe themselves consume the drag first.
                Box(Modifier.weight(1f).pointerInput(tab) {
                    var dx = 0f
                    detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
                        if (dx < -150f && tab < 3) route = Route.Tab(tab + 1) else if (dx > 150f && tab > 0) route = Route.Tab(tab - 1)
                    }) { _, d -> dx += d }
                }) {
                    when (tab) {
                        0 -> TodayScreen(m, { route = Route.Tab(3) }) { route = Route.Edit(it, 0) }
                        1 -> AllScreen(m, { stockBack = 1; route = Route.Stock }) { route = Route.Edit(it, 1) }
                        2 -> HistoryScreen(m) { route = Route.Entries(it, r) }
                        else -> SettingsScreen(m, askNotifications) { stockBack = 3; route = Route.Stock }
                    }
                }
                Box(Modifier.animateContentSize()) { UndoBar(m) }
                BottomNav(tab, { route = Route.Tab(it) }, { route = Route.Edit(null, tab) })
            }
        }
    }
}

@Composable
private fun UndoBar(m: AppModel) {
    val gone = m.deleted ?: return
    val c = LocalPm.current
    LaunchedEffect(gone) { kotlinx.coroutines.delay(5000); m.deleted = null }
    Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(R12).background(c.soft).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.deleted), Modifier.weight(1f), color = c.tx, fontSize = 14.sp)
        androidx.compose.material3.TextButton({ m.undoDelete() }) { Text(stringResource(R.string.undo), color = c.pri, fontWeight = FontWeight.Bold) }
    }
}

/** "+" sits in the middle of the bar on every tab, so there is no floating button to cover content. */
@Composable
private fun BottomNav(selected: Int, onTab: (Int) -> Unit, onAdd: () -> Unit) {
    val c = LocalPm.current
    Column {
        HorizontalDivider(color = c.line)
        Row(Modifier.fillMaxWidth().background(c.card).padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            NavItem(R.string.nav_today, selected == 0, { onTab(0) }) { col -> MdiIcon("calendar-today", col) }
            NavItem(R.string.nav_all, selected == 1, { onTab(1) }) { col -> MdiIcon("format-list-bulleted", col) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val press = remember { MutableInteractionSource() }
                val pressed by press.collectIsPressedAsState()
                val scale by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "add")
                Box(Modifier.scale(scale).size(60.dp, 46.dp).clip(R16).background(c.pri).clickable(press, LocalIndication.current, onClick = onAdd), contentAlignment = Alignment.Center) {
                    MdiIcon("plus", if (c.dark) c.bg else Color.White, 30.dp, desc = stringResource(R.string.nav_add))
                }
            }
            NavItem(R.string.nav_history, selected == 2, { onTab(2) }) { col -> MdiIcon("chart-bar", col) }
            NavItem(R.string.nav_settings, selected == 3, { onTab(3) }) { col -> MdiIcon("tune-variant", col) }
        }
    }
}

@Composable
private fun RowScope.NavItem(label: Int, on: Boolean, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    val c = LocalPm.current
    val col by animateColorAsState(if (on) c.pri else c.mu, label = "nav")
    val pill by animateColorAsState(if (on) c.pric else c.pric.copy(alpha = 0f), label = "pill")
    Column(Modifier.weight(1f).clip(R12).clickable(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.clip(CircleShape).background(pill).padding(horizontal = 14.dp, vertical = 3.dp)) { icon(col) }
        Text(stringResource(label), color = col, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
    }
}
