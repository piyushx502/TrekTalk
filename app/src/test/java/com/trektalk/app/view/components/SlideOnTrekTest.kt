package com.trektalk.app.view.components

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.trektalk.app.view.navigation.BottomNavOptions
import com.trektalk.design.components.*
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A slide on the sheet of the Trek tab changes the tab, and one on the map never does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class SlideOnTrekTest {
    @get:Rule
    val rule = createComposeRule()

    private val slide = TabSlide()
    private val sheet = SheetPlace()
    private val opened = mutableListOf<BottomNavOptions>()
    private var isSmall by mutableStateOf(false)
    private var hasMap by mutableStateOf(true)
    private var taps = 0

    private fun show() = rule.setContent {
        TrekTalkTheme {
            CompositionLocalProvider(LocalSheetPlace provides sheet) {
                Box(
                    Modifier.fillMaxSize().testTag("page").slidingTabs(
                        slide, { BottomNavOptions.Trek }, { !SosTouch.isHeld }, { opened += it }, sheet::isOnMap,
                    ),
                    propagateMinConstraints = true,
                ) { if (hasMap) Parts() }
            }
        }
    }

    @Composable
    private fun Parts() = MapAndSheet(
        map = { Box(Modifier.fillMaxSize().pointerInput(Unit) { }) },
        sheet = { Box(Modifier.fillMaxWidth().height(180.dp).testTag("sheet")) },
        actions = { Box(Modifier.fillMaxWidth().height(64.dp).testTag("finish").clickable { taps++ }) },
        sosButton = { Box(it.size(TouchSize.sos, TouchSize.sosHeight).testTag("SOS")) },
        sign = { Box(Modifier.size(52.dp).testTag("sign")) },
        slide = SheetSlide(isSmall, { isSmall = it }) { Box(Modifier.fillMaxWidth().height(40.dp).testTag("strip")) },
    )

    private fun slideOn(tag: String, x: Float, y: Float = 0f): List<BottomNavOptions> {
        opened.clear()
        val from = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.center
        rule.onNodeWithTag("page").performTouchInput { swipe(from, from + Offset(x, y), 300) }
        rule.waitForIdle()
        return opened.toList()
    }

    @Test
    fun `it works on the whole sheet, and presses nothing`() {
        show()
        for (tag in listOf("sheet", "finish")) {
            assertEquals(tag, listOf(BottomNavOptions.Squad), slideOn(tag, -180f))
            assertEquals(tag, listOf(BottomNavOptions.Profile), slideOn(tag, 180f))
        }
        assertEquals(0, taps)
        isSmall = true
        rule.waitForIdle()
        assertEquals(listOf(BottomNavOptions.Squad), slideOn("strip", -180f))
        assertEquals(true, isSmall)
    }

    @Test
    fun `it never begins on the map or on what lies on it, also if it goes on over the sheet`() {
        show()
        for (tag in listOf("SOS", "sign")) assertEquals(tag, emptyList<BottomNavOptions>(), slideOn(tag, -180f))
        opened.clear()
        rule.onNodeWithTag("page").performTouchInput { swipe(Offset(300f, 300f), Offset(80f, 300f), 300) }
        rule.onNodeWithTag("page").performTouchInput { swipe(Offset(380f, 440f), Offset(20f, 640f), 300) }
        rule.waitForIdle()
        assertEquals(emptyList<BottomNavOptions>(), opened)
    }

    @Test
    fun `up, down and slanting stay with the sheet`() {
        show()
        assertEquals(emptyList<BottomNavOptions>(), slideOn("sheet", 0f, -150f))
        assertEquals(emptyList<BottomNavOptions>(), slideOn("sheet", -120f, 110f))
        val top = rule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top
        opened.clear()
        rule.onNodeWithTag("page").performTouchInput { swipe(Offset(195f, top), Offset(120f, top + 150f), 300) }
        rule.waitForIdle()
        assertEquals(true, isSmall)
        assertEquals(emptyList<BottomNavOptions>(), opened)
    }

    @Test
    fun `not while SOS is held`() {
        show()
        SosTouch.began()
        try {
            assertEquals(emptyList<BottomNavOptions>(), slideOn("sheet", -180f))
        } finally {
            SosTouch.ended()
        }
    }

    @Test
    fun `without the map, it works everywhere`() {
        show()
        hasMap = false
        rule.waitForIdle()
        rule.onNodeWithTag("page").performTouchInput { swipe(Offset(300f, 300f), Offset(80f, 300f), 300) }
        assertEquals(listOf(BottomNavOptions.Squad), opened)
    }

    @Test
    @Config(qualifiers = "w1000dp-h700dp-land-mdpi")
    fun `beside the map it is the same`() {
        show()
        assertEquals(listOf(BottomNavOptions.Squad), slideOn("sheet", -180f))
        opened.clear()
        rule.onNodeWithTag("page").performTouchInput { swipe(Offset(300f, 300f), Offset(80f, 300f), 300) }
        rule.waitForIdle()
        assertEquals(emptyList<BottomNavOptions>(), opened)
    }
}
