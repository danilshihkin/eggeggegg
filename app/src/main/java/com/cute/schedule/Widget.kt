package com.cute.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDateTime
import java.time.ZoneId

/* ---------------- Провайдеры виджетов ---------------- */

open class ScheduleWidgetBase : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.updateAll(context)
    }

    override fun onEnabled(context: Context) {
        WidgetUpdater.updateAll(context)
    }

    override fun onDisabled(context: Context) {
        if (!WidgetUpdater.hasWidgets(context)) WidgetUpdater.cancel(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?
    ) {
        WidgetUpdater.updateAll(context)
    }
}

class ScheduleWidgetSmall : ScheduleWidgetBase()
class ScheduleWidgetLarge : ScheduleWidgetBase()

/* ---------------- Ресиверы ---------------- */

class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WidgetUpdater.updateAll(context)
    }
}

class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WidgetUpdater.updateAll(context)
    }
}

/* ---------------- Обновление + AlarmManager ---------------- */

object WidgetUpdater {
    private const val ACTION_TICK = "com.cute.schedule.TICK"
    private const val ACTION_REFRESH = "com.cute.schedule.REFRESH"

    private fun ids(ctx: Context, cls: Class<*>): IntArray =
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, cls))

    fun hasWidgets(context: Context): Boolean {
        val ctx = context.applicationContext
        return ids(ctx, ScheduleWidgetSmall::class.java).isNotEmpty() ||
            ids(ctx, ScheduleWidgetLarge::class.java).isNotEmpty()
    }

    fun updateAll(context: Context) {
        val ctx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(ctx)
        val small = ids(ctx, ScheduleWidgetSmall::class.java)
        val large = ids(ctx, ScheduleWidgetLarge::class.java)
        if (small.isEmpty() && large.isEmpty()) {
            cancel(ctx)
            return
        }

        val repo = ScheduleRepository(ctx)
        val cfg = repo.loadConfig()
        val now = repo.now()
        val state = ScheduleEngine.compute(now, cfg)

        if (small.isNotEmpty()) mgr.updateAppWidget(small, WidgetRenderer.build(ctx, state, cfg, large = false))
        if (large.isNotEmpty()) mgr.updateAppWidget(large, WidgetRenderer.build(ctx, state, cfg, large = true))

        schedule(ctx, ScheduleEngine.nextUpdate(now, cfg, state), repo.offsetMs())
    }

    private fun schedule(ctx: Context, next: LocalDateTime, offsetMs: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val wanted = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() - offsetMs
        val trigger = maxOf(wanted, System.currentTimeMillis() + 1_000L) // никогда не в прошлое
        val pi = tickIntent(ctx)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (canExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC, trigger, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC, trigger, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC, trigger, pi)
        }
    }

    fun cancel(context: Context) {
        val ctx = context.applicationContext
        ctx.getSystemService(AlarmManager::class.java)?.cancel(tickIntent(ctx))
    }

    private fun tickIntent(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 1,
            Intent(ctx, WidgetTickReceiver::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    fun refreshIntent(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 2,
            Intent(ctx, WidgetTickReceiver::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    fun openAppIntent(ctx: Context): PendingIntent =
        PendingIntent.getActivity(
            ctx, 3,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
}

/* ---------------- Отрисовка ---------------- */

object WidgetRenderer {
    private val ROWS = intArrayOf(R.id.row_0, R.id.row_1, R.id.row_2)
    private val NUMS = intArrayOf(R.id.tv_row_0_num, R.id.tv_row_1_num, R.id.tv_row_2_num)
    private val NAMES = intArrayOf(R.id.tv_row_0_name, R.id.tv_row_1_name, R.id.tv_row_2_name)
    private val TIMES = intArrayOf(R.id.tv_row_0_time, R.id.tv_row_1_time, R.id.tv_row_2_time)
    private val GAPS = intArrayOf(R.id.tv_row_0_gap, R.id.tv_row_1_gap, R.id.tv_row_2_gap)

    private val WHITE = 0xFFF8FAFC.toInt()
    private val SOFT_WHITE = 0xFFE2E8F0.toInt()
    private val NORMAL_TEXT = 0xFFCBD5E1.toInt()
    private val DIM = 0x66FFFFFF

    fun build(ctx: Context, state: DayState, cfg: ScheduleConfig, large: Boolean): RemoteViews {
        val p = Presenter.present(state, withSeconds = false)
        val v = RemoteViews(ctx.packageName, if (large) R.layout.widget_large else R.layout.widget_small)

        v.setInt(R.id.root, "setBackgroundResource", p.mood.bg)
        v.setTextViewText(R.id.tv_date, "🎀 " + Ru.date(state.now.toLocalDate()))
        v.setTextViewText(R.id.tv_badge, p.badge)
        v.setTextViewText(R.id.tv_title, p.title)
        v.setTextViewText(R.id.tv_sub, p.sub)
        v.setTextViewText(R.id.tv_timer, p.timer)
        v.setTextColor(R.id.tv_timer, p.mood.soft)
        v.setTextViewText(R.id.tv_next, p.next)
        v.setTextColor(R.id.tv_next, if (state is DayState.Break) p.mood.soft else SOFT_WHITE)

        v.setViewVisibility(R.id.pb_lesson, View.GONE)
        v.setViewVisibility(R.id.pb_break, View.GONE)
        val pbId = when (p.mood) {
            Mood.LESSON -> R.id.pb_lesson
            Mood.BREAK -> R.id.pb_break
            else -> 0
        }
        val progress = p.progress
        if (pbId != 0 && progress != null) {
            v.setViewVisibility(R.id.progress_box, View.VISIBLE)
            v.setViewVisibility(pbId, View.VISIBLE)
            v.setProgressBar(pbId, 1000, (progress * 1000).toInt().coerceIn(0, 1000), false)
        } else {
            v.setViewVisibility(R.id.progress_box, View.GONE)
        }

        if (large) fillFeed(v, state, cfg, p.mood)

        v.setOnClickPendingIntent(R.id.root, WidgetUpdater.openAppIntent(ctx))
        v.setOnClickPendingIntent(R.id.btn_refresh, WidgetUpdater.refreshIntent(ctx))
        return v
    }

    private fun fillFeed(v: RemoteViews, state: DayState, cfg: ScheduleConfig, mood: Mood) {
        val feed = Presenter.feed(state, cfg)
        v.setTextViewText(R.id.tv_feed_title, feed.title)
        val rows = feed.rows
        val start = if (rows.size <= ROWS.size) 0
        else (feed.focus - 1).coerceIn(0, rows.size - ROWS.size)

        for (slot in ROWS.indices) {
            val r = rows.getOrNull(start + slot)
            if (r == null) {
                v.setViewVisibility(ROWS[slot], View.GONE)
                continue
            }
            v.setViewVisibility(ROWS[slot], View.VISIBLE)
            v.setTextViewText(NUMS[slot], "${r.index + 1}")
            v.setTextViewText(NAMES[slot], r.name)
            v.setTextViewText(TIMES[slot], Ru.hm(r.start))
            v.setTextViewText(GAPS[slot], r.gapAfter?.let { "☕$it" } ?: "🏁")

            val bg: Int
            val color: Int
            when (r.status) {
                RowStatus.PAST -> { bg = R.drawable.row_past; color = DIM }
                RowStatus.CURRENT -> { bg = R.drawable.row_current; color = WHITE }
                RowStatus.NEXT -> {
                    bg = if (mood == Mood.BREAK) R.drawable.row_next_break else R.drawable.row_next_before
                    color = WHITE
                }
                RowStatus.NORMAL -> { bg = R.drawable.row_normal; color = NORMAL_TEXT }
            }
            v.setInt(ROWS[slot], "setBackgroundResource", bg)
            v.setTextColor(NAMES[slot], color)
            v.setTextColor(TIMES[slot], color)
        }
    }
}
