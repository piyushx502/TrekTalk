package com.trektalk.app.widget

import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.trektalk.app.R
import com.trektalk.app.StartedByTest
import com.trektalk.app.push.Tap
import com.trektalk.app.push.tapOf
import com.trektalk.app.push.widgetIntent
import com.trektalk.app.stopApp
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = StartedByTest::class)
class TrekWidgetTest {
    private val app = RuntimeEnvironment.getApplication()

    @After
    fun stop() = stopApp()

    private fun view(endedAt: Long?) =
        TrekView(Trek(1, 1_000, endedAt, TrackingMode.Endurance), emptyList(), TrackStats(8_430.0, 0.0))

    @Test
    fun `only a trek that is recorded now is shown`() {
        assertEquals(WidgetTrek(1_000, 8_430.0), widgetTrek(isRecording = true) { view(null) })
        assertNull("no trek", widgetTrek(isRecording = true) { null })
        assertNull("ended", widgetTrek(isRecording = true) { view(2_000) })
        assertNull("interrupted, or after a restart", widgetTrek(isRecording = false) { view(null) })
    }

    private fun shown(trek: WidgetTrek?) = widgetViews(app, trek).apply(app, FrameLayout(app))

    @Test
    fun `without a trek it offers a start, during one it shows the trek, and SOS is always there`() {
        val idle = shown(null)
        assertEquals(View.VISIBLE, idle.findViewById<View>(R.id.widget_start).visibility)
        assertEquals(View.GONE, idle.findViewById<View>(R.id.widget_running).visibility)
        assertEquals(View.VISIBLE, idle.findViewById<View>(R.id.widget_sos).visibility)
        val running = shown(WidgetTrek(System.currentTimeMillis() - 60_000, 8_430.0))
        assertEquals(View.GONE, running.findViewById<View>(R.id.widget_start).visibility)
        assertEquals("8.43 km", running.findViewById<TextView>(R.id.widget_distance).text.toString())
        assertEquals(View.VISIBLE, running.findViewById<View>(R.id.widget_sos).visibility)
    }

    @Test
    fun `its SOS only opens the Trek page`() {
        val sos = widgetIntent(app, isSos = true)
        assertNull(sos.action)
        assertEquals(Tap.TrekTab, tapOf(sos))
        assertEquals(Tap.TrekTab, tapOf(widgetIntent(app, isSos = false)))
        shown(null).findViewById<View>(R.id.widget_sos).performClick()
        val opened = shadowOf(app).nextStartedActivity
        assertEquals(Tap.TrekTab, tapOf(opened))
        assertNull(shadowOf(app).nextStartedService)
    }
}
