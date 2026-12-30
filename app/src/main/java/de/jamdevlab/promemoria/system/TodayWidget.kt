package de.jamdevlab.promemoria.system

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.core.Action
import de.jamdevlab.promemoria.core.Reminder
import de.jamdevlab.promemoria.core.Stats
import de.jamdevlab.promemoria.core.answer
import de.jamdevlab.promemoria.data.Prefs
import de.jamdevlab.promemoria.data.Store
import de.jamdevlab.promemoria.ui.MainActivity
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Home screen widget: progress ring at 1x1, next reminder at 2x2, today's list when larger. */
open class TodayWidget : AppWidgetProvider() {
    /** The "next" widget always shows the single next reminder as a card, whatever its size. */
    protected open val nextCard = false

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        ids.forEach { manager.updateAppWidget(it, render(context, manager.getAppWidgetOptions(it), nextCard)) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        manager.updateAppWidget(id, render(context, options, nextCard))

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CHECK) return super.onReceive(context, intent)
        val id = intent.getLongExtra(EXTRA_ID, 0)
        val at = intent.getLongExtra(EXTRA_AT, 0)
        val store = Store.of(context)
        if (store.log().answer(id, at) != null) Engine.unanswer(context, id, at)
        else Engine.confirm(context, id, Action.TAKEN, at)
        refresh(context)
    }

    companion object {
        const val ACTION_CHECK = "de.jamdevlab.promemoria.WIDGET_CHECK"
        const val EXTRA_AT = "at"

        fun refresh(ctx: Context) {
            // A widget problem must never break saving data or firing an alarm.
            runCatching {
                val m = AppWidgetManager.getInstance(ctx) ?: return
                for (cls in listOf(TodayWidget::class.java, TodayWidgetRing::class.java, TodayWidgetNext::class.java))
                    for (id in m.getAppWidgetIds(ComponentName(ctx, cls))) m.updateAppWidget(id, render(ctx, m.getAppWidgetOptions(id), cls == TodayWidgetNext::class.java))
            }
        }

        /** The home screen is visible to bystanders: private reminders never show their real title. */
        fun title(ctx: Context, r: Reminder) = if (r.isPrivate || Prefs(ctx).discreet) Notifier.publicTitle(ctx, r) else r.title

        fun render(ctx: Context, options: Bundle, nextCard: Boolean = false): RemoteViews {
            val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160)
            val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160)
            val store = Store.of(ctx)
            val now = ZonedDateTime.now()
            val log = store.log()
            val all = store.reminders().flatMap { r -> Stats.planned(r, log, now.toLocalDate(), now.zone).map { r to it } }.sortedBy { it.second }
            fun done(r: Reminder, at: ZonedDateTime) = log.answer(r.id, at.toInstant().toEpochMilli()) != null
            val (finished, open) = all.partition { done(it.first, it.second) }

            val v = RemoteViews(ctx.packageName, R.layout.widget)
            v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            val small = !nextCard && w < 110 && h < 130
            v.setViewVisibility(R.id.ring, if (small) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.next, if (nextCard) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.list, if (small || nextCard) View.GONE else View.VISIBLE)
            if (nextCard) {
                val n = open.firstOrNull()
                v.setTextViewText(R.id.next_label, if (n == null) ctx.getString(R.string.widget_empty) else ctx.getString(R.string.widget_next_label, open.size))
                v.setTextViewText(R.id.next_time, n?.second?.let { DateTimeFormatter.ofPattern("HH:mm").format(it) } ?: "✓")
                v.setTextViewText(R.id.next_title, n?.let { title(ctx, it.first) } ?: "")
                v.setViewVisibility(R.id.next_check, if (n == null) View.GONE else View.VISIBLE)
                if (n != null) {
                    v.setImageViewResource(R.id.next_check, R.drawable.widget_box)
                    v.setContentDescription(R.id.next_check, title(ctx, n.first))
                    v.setOnClickPendingIntent(R.id.next_check, checkIntent(ctx, n.first, n.second.toInstant().toEpochMilli()))
                    v.setOnClickPendingIntent(R.id.next_info, openIntent(ctx, n.first.id, n.second.toInstant().toEpochMilli()))
                }
                return v
            }
            if (small) {
                v.setImageViewBitmap(R.id.ring, ring(ctx, finished.size, all.size))
                return v
            }
            val header = h >= 130
            v.setViewVisibility(R.id.header, if (header) View.VISIBLE else View.GONE)
            v.setTextViewText(R.id.header, if (open.isEmpty()) ctx.getString(R.string.widget_empty) else "${ctx.getString(R.string.nav_today)} · ${finished.size}/${all.size}")
            if (!header && open.isEmpty()) {
                v.setViewVisibility(R.id.header, View.VISIBLE)
            }
            val max = if (w < 230 && h < 230) 1 else maxOf(1, (h - 34) / 44)
            v.removeAllViews(R.id.rows)
            for ((r, at) in (open + finished).take(if (max == 1) minOf(1, open.size) else max)) {
                val ms = at.toInstant().toEpochMilli()
                val row = RemoteViews(ctx.packageName, R.layout.widget_row)
                row.setTextViewText(R.id.title, title(ctx, r))
                row.setTextViewText(R.id.time, DateTimeFormatter.ofPattern("HH:mm").format(at))
                row.setImageViewResource(R.id.check, if (done(r, at)) R.drawable.widget_box_done else R.drawable.widget_box)
                row.setContentDescription(R.id.check, title(ctx, r))
                row.setOnClickPendingIntent(R.id.check, checkIntent(ctx, r, ms))
                row.setOnClickPendingIntent(R.id.info, openIntent(ctx, r.id, ms))
                v.addView(R.id.rows, row)
            }
            return v
        }

        private fun checkIntent(ctx: Context, r: Reminder, ms: Long): PendingIntent {
            val i = Intent(ctx, TodayWidget::class.java).setAction(ACTION_CHECK)
                .setData(Uri.parse("promemoria://check/${r.id}/$ms")) // makes each row's PendingIntent distinct
                .putExtra(EXTRA_ID, r.id).putExtra(EXTRA_AT, ms)
            return PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        /** Tapping a row's text opens that entry in the app. */
        private fun openIntent(ctx: Context, id: Long, at: Long): PendingIntent {
            val i = Intent(ctx, MainActivity::class.java).putExtra(EXTRA_EDIT, id).putExtra(EXTRA_AT, at).setData(Uri.parse("promemoria://entry/$id/$at"))
            return PendingIntent.getActivity(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        private fun ring(ctx: Context, done: Int, total: Int): Bitmap {
            val s = 192
            val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 18f; strokeCap = Paint.Cap.ROUND }
            p.color = ctx.getColor(R.color.widget_muted); p.alpha = 60
            c.drawArc(20f, 20f, s - 20f, s - 20f, 0f, 360f, false, p)
            p.color = ctx.getColor(R.color.widget_accent)
            if (total > 0 && done > 0) c.drawArc(20f, 20f, s - 20f, s - 20f, -90f, 360f * done / total, false, p)
            p.style = Paint.Style.FILL; p.color = ctx.getColor(R.color.widget_text)
            p.textAlign = Paint.Align.CENTER; p.textSize = 52f; p.typeface = Typeface.DEFAULT_BOLD
            c.drawText("$done/$total", s / 2f, s / 2f - (p.ascent() + p.descent()) / 2, p)
            return b
        }
    }
}

/** Separate entries in the widget picker; they share the rendering and differ only in default size. */
class TodayWidgetRing : TodayWidget()
class TodayWidgetNext : TodayWidget() { override val nextCard = true }
