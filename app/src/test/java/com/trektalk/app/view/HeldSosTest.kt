package com.trektalk.app.view

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.trektalk.app.StartedByTest
import com.trektalk.app.view.components.AppFrame
import com.trektalk.app.view.components.TalkTabs
import com.trektalk.app.view.components.behindClock
import com.trektalk.app.view.navigation.BottomNavOptions
import com.trektalk.app.view.navigation.HomeNavGraph
import com.trektalk.app.view.navigation.open
import com.trektalk.design.components.MapAndSheet
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.maps.OfflineMaps
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.view.components.SosBars
import com.trektalk.sos.view.components.SosButton
import com.trektalk.squad.view.components.TalkKey
import com.trektalk.squad.view.components.TalkLook
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The real SOS button and the real red bar in the frame, and the real screens of the tabs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = StartedByTest::class, qualifiers = "w390dp-h844dp-mdpi")
class HeldSosTest {
    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<ComponentActivity>()

    /** The activity still needs it while it is closed. */
    @get:Rule(order = 0)
    val koin = object : ExternalResource() {
        override fun after() = stopKoin()
    }

    private fun showClock() {
        rule.runOnUiThread { rule.activity.showClock(24) }
        rule.waitForIdle()
    }

    private fun hasBar() = rule.onAllNodes(hasText("Your SOS", substring = true)).fetchSemanticsNodes().isNotEmpty()

    /** What is saved in the background needs real time. */
    private fun waitFor(what: () -> Boolean): Boolean {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            rule.mainClock.advanceTimeByFrame()
            if (what()) return true
            Thread.sleep(5)
        }
        return false
    }

    @Test
    fun `a red bar waits for the finger on SOS, and the SOS does not`() {
        val sos = GlobalContext.get().get<SosViewModel>()
        rule.setContent {
            TrekTalkTheme {
                AppFrame(remember { SnackbarHostState() }, sosBars = { SosBars(sos) }, tabs = {}) {
                    Box(Modifier.behindClock(), propagateMinConstraints = true) {
                        MapAndSheet(
                            map = { Box(Modifier.fillMaxSize().testTag("map")) },
                            sheet = {},
                            actions = { Box(Modifier.fillMaxWidth().height(56.dp).testTag("actions")) },
                            sosButton = { SosButton(sos, onMessage = {}, it.testTag("sos")) },
                        )
                    }
                }
            }
        }
        showClock()
        fun places() = listOf("map", "sos", "actions").map { rule.onNodeWithTag(it).getUnclippedBoundsInRoot() }
        val before = places()
        assertEquals(40.dp, before[1].top)

        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("sos").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(3_200)
        val center = GlobalContext.get().get<SosCenter>()
        assertTrue("sent while the finger is still there", waitFor { sos.state.value.isOwnShown })
        assertNotNull(center.own.value)
        repeat(30) {
            rule.mainClock.advanceTimeByFrame()
            assertEquals(before, places())
        }
        assertEquals(false, hasBar())

        rule.onNodeWithTag("sos").performTouchInput { up() }
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertTrue("at once after it", hasBar())
        assertTrue("${places()}", places()[0].top >= 80.dp && places()[1].top >= 96.dp)
    }

    @Test
    fun `the Trek tab knows about the frame, and the other tabs begin below the clock`() {
        val koin = GlobalContext.get()
        koin.loadModules(listOf(module { single<OfflineMaps> { NoMaps } }))
        var place: IntRect? = null
        var nav: NavHostController? = null
        rule.setContent {
            TrekTalkTheme {
                AppFrame(remember { SnackbarHostState() }, sosBars = {}, tabs = {}) {
                    val talk = TalkKey(TalkLook.Ready, "", null, {}, {}, {})
                    HomeNavGraph(
                        rememberNavController().also { nav = it }, koin.get(), koin.get(), koin.get(), koin.get(),
                        koin.get(), koin.get(), { talk }, { TrackingMode.Endurance }, onMessage = {},
                        onMapSos = { place = it }, Modifier.testTag("pages").padding(0.dp),
                    )
                }
            }
        }
        showClock()
        // The location is not allowed here, so this is the page that explains why it is needed.
        assertTrue("$place", checkNotNull(place).top >= 40)
        for (tab in BottomNavOptions.entries.reversed()) {
            rule.runOnUiThread { checkNotNull(nav).open(tab) }
            rule.waitForIdle()
            assertEquals(24.dp, rule.onNodeWithTag("pages").getUnclippedBoundsInRoot().top)
        }
    }
}

/** A low window on a split screen: what is above and below SOS leaves it whole. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = StartedByTest::class, qualifiers = "w411dp-h267dp-land-mdpi")
class LowWindowSosTest {
    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule(order = 0)
    val koin = object : ExternalResource() {
        override fun after() = stopKoin()
    }

    /** [head] is what the page of the Squad tab has around its SOS button, or null for the map. */
    private fun check(font: Float, bars: Int, head: Boolean) {
        RuntimeEnvironment.setFontScale(font)
        rule.activityRule.scenario.recreate()
        val sos = GlobalContext.get().get<SosViewModel>()
        rule.setContent {
            TrekTalkTheme {
                AppFrame(
                    remember { SnackbarHostState() },
                    sosBars = {
                        // As high as real ones, which also scroll and keep the room of the clock.
                        Column(Modifier.testTag("bars").statusBarsPadding().verticalScroll(rememberScrollState())) {
                            Box(Modifier.fillMaxWidth().height((bars * 56).dp))
                        }
                    },
                    tabs = { areBeside ->
                        val talk = TalkKey(TalkLook.Ready, "Hold to talk", null, {}, {}, {})
                        Box(Modifier.testTag("tabs")) {
                            TalkTabs(BottomNavOptions.Trek, isSomeoneWaiting = false, talk, onOpen = {}, areBeside)
                        }
                    },
                ) {
                    if (head) {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).height(80.dp), Alignment.Center) {
                            SosButton(sos, onMessage = {}, Modifier.testTag("sos"))
                        }
                    } else {
                        Box(Modifier.behindClock(), propagateMinConstraints = true) {
                            MapAndSheet(
                                map = { Box(Modifier.fillMaxSize()) }, sheet = {},
                                actions = { Box(Modifier.fillMaxWidth().height(56.dp)) },
                                sosButton = { SosButton(sos, onMessage = {}, it.testTag("sos")) },
                            )
                        }
                    }
                }
            }
        }
        rule.runOnUiThread { rule.activity.showClock(24) }
        rule.waitForIdle()
        fun place(tag: String) = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        val all = "text $font, $bars bars, Squad $head: ${place("bars")} ${place("sos")} ${place("tabs")}"
        assertTrue(all, place("bars").bottom >= 72.dp)
        assertTrue(all, place("sos").top >= place("bars").bottom)
        assertTrue(all, place("sos").bottom <= place("tabs").top)
        assertTrue(all, place("sos").bottom - place("sos").top >= 56.dp)
    }

    @Test
    fun `red bars never push SOS under the tabs`() {
        for (head in listOf(false, true)) for (font in listOf(1f, 1.3f, 2f)) for (bars in 1..3) check(font, bars, head)
    }
}

/** The real map needs code that runs only on a phone. */
private object NoMaps : OfflineMaps {
    override val areas = MutableStateFlow<List<Area>?>(emptyList())
    override suspend fun expectedBytes(bounds: Bounds) = 0L
    override fun isOnMobileData() = false
    override suspend fun freeBytes() = 0L
    override fun download(name: String, bounds: Bounds, onError: () -> Unit) = Unit
    override fun resume(id: Long) = Unit
    override fun delete(id: Long) = Unit
}
