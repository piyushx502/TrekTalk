package com.trektalk.trek

import android.app.Application
import android.graphics.Insets
import android.view.WindowInsets as ViewInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.trektalk.design.components.LocalTabRoom
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.needsRail
import com.trektalk.design.components.panelWidth
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.trek.view.components.ModeChoice
import com.trektalk.trek.view.components.PermissionExplanation
import com.trektalk.trek.view.components.TrekCheckKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SOS = "SOS"
private val TabRoom = 117.dp
private val SosSize = DpSize(TouchSize.sos, TouchSize.sosHeight)
private val LargeSos = DpSize(124.dp, 64.dp)

/** Tells the page that the phone's own bar covers this much of its top. */
@Composable
private fun StatusBar(height: Dp) {
    val view = LocalView.current
    val pixels = with(LocalDensity.current) { height.roundToPx() }
    LaunchedEffect(pixels) {
        val type = ViewInsets.Type.statusBars()
        view.dispatchApplyWindowInsets(
            ViewInsets.Builder().setInsets(type, Insets.of(0, pixels, 0, 0)).setVisible(type, true).build(),
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Otherwise texts have no real width.
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class BeforeTrekTest {
    @get:Rule
    val rule = createComposeRule()

    private var mode by mutableStateOf(TrackingMode.Endurance)
    private val chosen = mutableListOf<TrackingMode>()
    private val felt = mutableListOf<HapticFeedbackType>()
    private var denied by mutableStateOf(false)
    private val taps = mutableListOf<String>()

    private fun show(content: @Composable () -> Unit) = rule.setContent { TrekTalkTheme { content() } }

    private fun bounds(text: String): DpRect = rule.onNodeWithText(text).getUnclippedBoundsInRoot()

    private fun showModes() = show {
        val haptics = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                felt += hapticFeedbackType
            }
        }
        CompositionLocalProvider(LocalHapticFeedback provides haptics) {
            ModeChoice(
                mode,
                {
                    chosen += it
                    mode = it
                },
            )
        }
    }

    @Test
    fun `the check counts what is open and can be tapped in both looks`() {
        var open by mutableStateOf(2)
        var checks = 0
        show { TrekCheckKey(open) { checks++ } }
        val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        rule.onNodeWithText("Trek check: 2 to\u00A0fix").assert(isButton).performClick()
        assertTrue(bounds("Trek check: 2 to\u00A0fix").height >= TouchSize.least)
        open = 0
        rule.onNodeWithText("Trek check: ready").assert(isButton).performClick()
        assertTrue(bounds("Trek check: ready").height >= TouchSize.least)
        assertEquals(2, checks)
    }

    @Test
    fun `the modes stand side by side and a tap chooses one`() {
        showModes()
        val isRadioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        val endurance = rule.onNodeWithText("Endurance").assert(isRadioButton).assertIsSelected()
        val performance = rule.onNodeWithText("Performance").assert(isRadioButton).assertIsNotSelected()
        endurance.assert(hasContentDescription("Best for long treks", substring = true))
        performance.assert(hasContentDescription("more battery use", substring = true))
        assertEquals(bounds("Endurance").top, bounds("Performance").top)
        assertEquals(bounds("Endurance").height, bounds("Performance").height)
        assertTrue(bounds("Endurance").right < bounds("Performance").left)
        performance.performClick()
        performance.assertIsSelected()
        endurance.assertIsNotSelected()
        // The chosen one again changes nothing and is not felt.
        performance.performClick()
        assertEquals(listOf(TrackingMode.Performance), chosen)
        assertEquals(listOf(HapticFeedbackType.SegmentTick), felt)
        rule.onAllNodes(isSelectable()).assertCountEquals(2)
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp")
    fun `the modes stand below each other with large text`() {
        RuntimeEnvironment.setFontScale(2f)
        showModes()
        assertTrue(bounds("Performance").top >= bounds("Endurance").bottom)
        assertEquals(bounds("Performance").left, bounds("Endurance").left)
    }

    private val hasRail
        get() = RuntimeEnvironment.getApplication().resources.configuration
            .run { needsRail(screenWidthDp.dp, screenHeightDp.dp) }

    /** The page as in the app: with tabs over its bottom, or beside it. */
    private fun showPage(
        direction: LayoutDirection = LayoutDirection.Ltr, sos: DpSize = SosSize, bar: Dp = 0.dp,
    ) = show {
        StatusBar(bar)
        CompositionLocalProvider(
            LocalLayoutDirection provides direction,
            LocalTabRoom provides WindowInsets(bottom = if (hasRail) 0.dp else TabRoom),
        ) {
            Box(Modifier.fillMaxSize()) {
                PermissionExplanation(
                    { Box(it.size(sos).testTag(SOS)) }, denied, { taps += "allow" }, { taps += "settings" },
                )
            }
        }
    }

    private fun sos() = rule.onNodeWithTag(SOS).getUnclippedBoundsInRoot()

    private fun near(expected: Dp, real: Dp) = assertEquals(expected.value, real.value, 1f)

    private fun touch(a: DpRect, b: DpRect): Boolean {
        val pixel = 0.5.dp
        return a.left < b.right - pixel && b.left < a.right - pixel && a.top < b.bottom - pixel &&
            b.top < a.bottom - pixel
    }

    private fun checkSos(size: DpSize) {
        val page = rule.onRoot().getUnclippedBoundsInRoot()
        val panel = if (isPanelBeside(page.width, page.height)) panelWidth(page.width) else 0.dp
        near(16.dp, sos().top)
        near(page.width - panel - 16.dp, sos().right)
        near(size.height, sos().height)
    }

    private fun checkNothingOverSos() {
        val hasText = SemanticsMatcher("has a text") { SemanticsProperties.Text in it.config }
        for (node in rule.onAllNodes(hasText).fetchSemanticsNodes()) {
            val density = node.layoutInfo.density.density
            // Only what can be seen counts. The rest is cut off where the text scrolls.
            val seen = node.boundsInRoot.run {
                DpRect((left / density).dp, (top / density).dp, (right / density).dp, (bottom / density).dp)
            }
            assertTrue("${node.config[SemanticsProperties.Text]} touches SOS", !touch(sos(), seen))
        }
    }

    private fun checkButtons() {
        val lowest = rule.onRoot().getUnclippedBoundsInRoot().bottom - if (hasRail) 0.dp else TabRoom
        val names = if (denied) listOf("Allow", "Open settings") else listOf("Allow")
        for (name in names) {
            rule.onNodeWithText(name).assertIsDisplayed().assertHasClickAction()
            assertTrue("$name is too low", bounds(name).bottom <= lowest)
            assertTrue("$name is too small", bounds(name).height >= TouchSize.least)
        }
        if (denied) assertTrue(!touch(bounds(names[0]), bounds(names[1])))
    }

    /** Before and after the page was scrolled to its end. */
    private fun checkPage(size: DpSize = SosSize) {
        for (isDenied in listOf(false, true)) {
            denied = isDenied
            for (words in listOf("TrekTalk needs your", "Notifications show you")) {
                rule.onNodeWithText(words, substring = true).performScrollTo().assertIsDisplayed()
                checkSos(size)
                checkNothingOverSos()
                checkButtons()
            }
        }
    }

    @Test
    fun `on a phone nothing is over SOS`() {
        showPage()
        checkPage()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp")
    fun `on a small phone nothing is over SOS`() {
        showPage()
        checkPage()
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp")
    fun `with very large text both buttons stay in sight`() {
        RuntimeEnvironment.setFontScale(2f)
        showPage(sos = LargeSos)
        checkPage(LargeSos)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp")
    fun `on a small phone with very large text both buttons stay in sight`() {
        RuntimeEnvironment.setFontScale(2f)
        showPage(sos = LargeSos)
        checkPage(LargeSos)
    }

    @Test
    @Config(qualifiers = "w730dp-h366dp-land")
    fun `on its side the buttons are beside the text`() {
        showPage()
        checkPage()
        assertTrue(bounds("Allow").left >= sos().right)
    }

    @Test
    @Config(qualifiers = "w640dp-h336dp-land")
    fun `on its side with very large text everything can be reached`() {
        RuntimeEnvironment.setFontScale(2f)
        showPage(sos = LargeSos)
        checkPage(LargeSos)
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp")
    fun `on a tablet nothing is over SOS`() {
        showPage()
        checkPage()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land")
    fun `on a tablet on its side nothing is over SOS`() {
        showPage()
        checkPage()
    }

    @Test
    fun `from right to left SOS is at the left`() {
        showPage(LayoutDirection.Rtl)
        for (isDenied in listOf(false, true)) {
            denied = isDenied
            near(16.dp, sos().left)
            checkNothingOverSos()
        }
    }

    @Test
    fun `below the phone's own bar SOS and the title keep their distance`() {
        showPage(bar = 40.dp)
        near(56.dp, sos().top)
        denied = true
        near(56.dp, sos().top)
        assertTrue(bounds("Before your first trek").top >= 55.dp)
        checkNothingOverSos()
    }

    @Test
    fun `a bar that the frame already left free does not count twice`() {
        // The frame's own room is 40 too, so SOS stays at the same place in the window.
        show {
            StatusBar(40.dp)
            Box(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                PermissionExplanation({ Box(it.size(SosSize).testTag(SOS)) }, denied, {}, {})
            }
        }
        near(56.dp, sos().top)
    }

    @Test
    fun `only a refusal is explained and offers the settings`() {
        showPage()
        rule.onAllNodesWithText("Location not allowed").assertCountEquals(0)
        rule.onAllNodesWithText("Open settings").assertCountEquals(0)
        rule.onNodeWithText("Allow").performClick()
        denied = true
        rule.onNodeWithText("Location not allowed").assertIsDisplayed()
        rule.onNodeWithText("Allow").performClick()
        rule.onNodeWithText("Open settings").performClick()
        assertEquals(listOf("allow", "allow", "settings"), taps)
    }
}
