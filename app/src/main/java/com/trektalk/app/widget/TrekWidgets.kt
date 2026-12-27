package com.trektalk.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.trektalk.app.R
import com.trektalk.app.push.widgetIntent
import com.trektalk.design.components.formatDistance
import com.trektalk.shared.data.trek.TrekRecorder
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.domain.trek.TrekView
import kotlin.concurrent.thread
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** What the widget shows during a trek. No position and no names, because others can see the home screen. */
data class WidgetTrek(val startedAt: Long, val distanceMeters: Double)

/** Null shows the way to a new trek: none is recorded now, also if one was interrupted. */
internal fun widgetTrek(isRecording: Boolean, unfinished: () -> TrekView?): WidgetTrek? {
    if (!isRecording) return null
    val view = unfinished()?.takeIf { it.trek.endedAt == null } ?: return null
    return WidgetTrek(view.trek.startedAt, view.stats.distanceMeters)
}

/** Draws the widgets on the home screen. Without one, nothing is read. */
class TrekWidgets(private val context: Context, private val recorder: TrekRecorder, private val treks: TrekRepository) {
    /** Blocks. One after the other, so that an older picture never replaces a newer one. */
    @Synchronized
    fun refresh() {
        try {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, TrekWidget::class.java))
            if (ids.isEmpty()) return
            val trek = widgetTrek(recorder.isRecording.value, treks::unfinishedNow)
            manager.updateAppWidget(ids, widgetViews(context, trek))
        } catch (e: RuntimeException) {
            // A widget must never get in the way of a recording.
            Log.w("TrekWidgets", "Could not draw the widget: ${e::class.simpleName}")
        }
    }
}

internal fun widgetViews(context: Context, trek: WidgetTrek?, now: Long = System.currentTimeMillis()): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_trek)
    val idle = if (trek == null) View.VISIBLE else View.GONE
    views.setViewVisibility(R.id.widget_logo, idle)
    views.setViewVisibility(R.id.widget_start, idle)
    views.setViewVisibility(R.id.widget_running, if (trek == null) View.GONE else View.VISIBLE)
    if (trek != null) {
        views.setTextViewText(R.id.widget_distance, formatDistance(trek.distanceMeters))
        // It counts by itself, so the widget needs no drawing for the time.
        val base = SystemClock.elapsedRealtime() - (now - trek.startedAt).coerceAtLeast(0)
        views.setChronometer(R.id.widget_time, base, null, true)
    } else {
        views.setChronometer(R.id.widget_time, SystemClock.elapsedRealtime(), null, false)
    }
    val open = { isSos: Boolean ->
        PendingIntent.getActivity(
            context, 0, widgetIntent(context, isSos),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
    views.setOnClickPendingIntent(R.id.widget_logo, open(false))
    views.setOnClickPendingIntent(R.id.widget_start, open(false))
    views.setOnClickPendingIntent(R.id.widget_running, open(false))
    views.setOnClickPendingIntent(R.id.widget_sos, open(true))
    return views
}

/** Android asks for it when a widget is added and after the phone restarts. */
class TrekWidget : AppWidgetProvider(), KoinComponent {
    private val widgets: TrekWidgets by inject()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        thread {
            widgets.refresh()
            pending?.finish()
        }
    }
}
