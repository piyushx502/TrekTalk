package com.trektalk.app

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.trektalk.design.components.LocalMapStyle
import com.trektalk.design.components.MapPoint
import com.trektalk.design.components.RouteLook
import com.trektalk.design.components.RouteMap
import com.trektalk.design.components.RouteOnMap
import com.trektalk.design.components.RoutePiece
import com.trektalk.design.components.RouteTop
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.MapLibre

/** Needs the real map. Run it on a virtual phone only: afterwards the app and its treks are deleted. */
@RunWith(AndroidJUnit4::class)
class RouteMapTest {
    private val phone = InstrumentationRegistry.getInstrumentation()
    private val app = phone.targetContext
    private val route = RouteOnMap(
        points = List(20) { MapPoint(30.05 + it * 0.001, 79.2) }, pieces = listOf(RoutePiece(0f, 1f, Color.Black)),
        top = RouteTop(0.5f, "2,100 m"),
    )

    /** An error while the page goes away would end the app, and this test with it. */
    @Test
    fun aRouteOnTheMapCanBeLeft() {
        val style = File(app.cacheDir, "empty-style.json")
        style.writeText("""{"version":8,"sources":{},"layers":[]}""")
        val isOpen = mutableStateOf(true)
        val shown = CountDownLatch(1)
        val gone = CountDownLatch(1)
        val start = Intent(app, ComponentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val page = phone.startActivitySync(start) as ComponentActivity
        try {
            phone.runOnMainSync {
                MapLibre.getInstance(app)
                page.setContent {
                    CompositionLocalProvider(LocalMapStyle provides "file://${style.path}") {
                        if (isOpen.value) {
                            RouteMap(route, { RouteLook() }, Modifier.fillMaxSize(), onShown = shown::countDown)
                            DisposableEffect(Unit) { onDispose(gone::countDown) }
                        }
                    }
                }
            }
            assertTrue("the route is on the map", shown.await(30, TimeUnit.SECONDS))
            phone.runOnMainSync { isOpen.value = false }
            assertTrue("the map is gone", gone.await(10, TimeUnit.SECONDS))
            // What was going on in the map ends only after this.
            repeat(5) { phone.runOnMainSync { } }
        } finally {
            phone.runOnMainSync { page.finish() }
        }
    }
}
