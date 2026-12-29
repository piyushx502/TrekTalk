package com.trektalk.app.view.components

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.trektalk.app.view.navigation.BottomNavOptions
import com.trektalk.app.view.navigation.slidingTab
import com.trektalk.design.components.SosTouch
import com.trektalk.history.view.navigation.HistoryHome
import com.trektalk.history.view.navigation.TrekDetails
import com.trektalk.profile.view.navigation.About
import com.trektalk.profile.view.navigation.ProfileHome
import com.trektalk.profile.view.navigation.Settings
import com.trektalk.profile.view.navigation.Statistics
import com.trektalk.squad.view.navigation.SquadChat
import com.trektalk.squad.view.navigation.SquadHome
import com.trektalk.trek.view.navigation.TrekHome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h800dp")
class TabSlideTest {
    @get:Rule
    val rule = createComposeRule()

    private val slide = TabSlide()
    private var open by mutableStateOf<BottomNavOptions?>(BottomNavOptions.Squad)
    private var direction = LayoutDirection.Ltr
    private val opened = mutableListOf<BottomNavOptions>()

    private fun show() = rule.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Box(
                Modifier.fillMaxSize().testTag("page")
                    .slidingTabs(slide, { open }, { !SosTouch.isHeld }, { opened += it }),
            ) {
                Box(Modifier.fillMaxWidth().height(400.dp).verticalScroll(rememberScrollState())) {
                    Box(Modifier.size(390.dp, 2000.dp))
                }
                Box(
                    Modifier.fillMaxWidth().height(100.dp).testTag("sideways")
                        .horizontalScroll(rememberScrollState()),
                ) { Box(Modifier.size(2000.dp, 100.dp)) }
            }
        }
    }

    private fun drag(x: Float, y: Float = 0f, millis: Long = 1000, from: Float = 300f) {
        rule.onNodeWithTag("page").performTouchInput {
            val start = Offset(if (x < 0) from else width - from, 600f)
            swipe(start, start + Offset(x, y), millis)
        }
        rule.waitForIdle()
    }

    @Test
    fun `a slide opens the tab beside, on each tab that can be left like that`() {
        show()
        for (tab in listOf(BottomNavOptions.Squad, BottomNavOptions.History, BottomNavOptions.Profile)) {
            open = tab
            rule.waitForIdle()
            drag(-200f)
            drag(200f)
        }
        assertEquals(
            listOf(
                BottomNavOptions.History, BottomNavOptions.Trek, BottomNavOptions.Profile, BottomNavOptions.Squad,
                BottomNavOptions.History,
            ),
            opened,
        )
    }

    @Test
    fun `a quick short swipe is enough, and a finger that lets go early stays`() {
        show()
        drag(-50f, millis = 1000)
        assertEquals(emptyList<BottomNavOptions>(), opened)
        assertNull(slide.to)
        drag(-80f, millis = 60)
        assertEquals(listOf(BottomNavOptions.History), opened)
    }

    @Test
    fun `a slide behind the last tab does nothing, also to a button below the finger`() {
        var taps = 0
        rule.setContent {
            Box(
                Modifier.fillMaxSize().testTag("page").slidingTabs(slide, { open }, { true }, { opened += it })
                    .clickable { taps++ },
            )
        }
        open = BottomNavOptions.Profile
        rule.waitForIdle()
        drag(-200f)
        assertEquals(0, taps)
        assertEquals(emptyList<BottomNavOptions>(), opened)
        rule.onNodeWithTag("page").performClick()
        assertEquals(1, taps)
    }

    @Test
    fun `from right to left it is mirrored`() {
        direction = LayoutDirection.Rtl
        show()
        drag(200f)
        assertEquals(listOf(BottomNavOptions.History), opened)
    }

    @Test
    fun `scrolling up and down, and what moves sideways, keep their finger`() {
        show()
        drag(0f, -300f)
        drag(-100f, -150f)
        rule.onNodeWithTag("sideways").performTouchInput { swipe(Offset(300f, 50f), Offset(50f, 50f), 200) }
        rule.waitForIdle()
        assertEquals(emptyList<BottomNavOptions>(), opened)
    }

    @Test
    fun `nothing slides while SOS or Talk is held, or on a page without sliding`() {
        show()
        SosTouch.began()
        try {
            drag(-250f)
        } finally {
            SosTouch.ended()
        }
        slide.isTalkHeld = true
        drag(-250f)
        slide.isTalkHeld = false
        open = null
        rule.waitForIdle()
        drag(-250f)
        assertEquals(emptyList<BottomNavOptions>(), opened)
    }

    @Test
    fun `only the first page of a tab slides, and never the map`() {
        lateinit var pages: NavHostController
        rule.setContent {
            pages = rememberNavController()
            NavHost(pages, startDestination = TrekHome) {
                composable<TrekHome> { }
                composable<SquadHome> { }
                composable<SquadChat> { }
                composable<HistoryHome> { }
                composable<TrekDetails> { }
                composable<ProfileHome> { }
                composable<About> { }
                composable<Statistics> { }
                composable<Settings> { }
            }
        }
        val screens = listOf(
            TrekHome to null, SquadHome to BottomNavOptions.Squad, SquadChat("room") to null,
            HistoryHome to BottomNavOptions.History, TrekDetails(1) to null,
            ProfileHome to BottomNavOptions.Profile, About to null, Statistics to null, Settings to null,
        )
        for ((screen, tab) in screens) {
            rule.runOnIdle { pages.navigate(screen) }
            rule.runOnIdle { assertEquals("$screen", tab, slidingTab(pages.currentBackStackEntry)) }
        }
    }
}
