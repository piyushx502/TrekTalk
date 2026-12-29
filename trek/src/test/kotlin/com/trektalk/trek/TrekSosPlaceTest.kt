package com.trektalk.trek

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Insets
import android.location.LocationManager
import android.view.WindowInsets as ViewInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.LocalTabRoom
import com.trektalk.design.components.SosTouch
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.needsRail
import com.trektalk.design.components.panelWidth
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.MarkerLook
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.trek.Company
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.view.components.LocationOffSheet
import com.trektalk.trek.view.components.TrekCheckKey
import com.trektalk.trek.view.screens.TrekScreen
import java.io.File
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LONG_NAME = "Sahyadri weekend trekkers of Pune"
private const val PERSON = "Meera Balasubramanian of Kolhapur"
private const val MY_LOCATION = "Show my location"

/** The page and every window over it, as they are seen. */
internal fun ComposeTestRule.drawWindows(): Bitmap {
    val windows = onAllNodes(isRoot()).fetchSemanticsNodes().map { (it.root as ViewRootForTest).view.rootView }
    val all = Bitmap.createBitmap(windows[0].width, windows[0].height, Bitmap.Config.ARGB_8888)
    runOnUiThread { for (window in windows) window.draw(Canvas(all)) }
    return all
}

/** Opens the card of a person as a screen reader does, because no map is drawn here on which a finger could tap. */
internal fun ComposeTestRule.openPerson(name: String) {
    val about = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)).fetchSemanticsNodes()
        .flatMap { it.config[SemanticsActions.CustomActions] }.first { it.label == "About $name" }
    runOnUiThread { about.action() }
    waitForIdle()
}

private fun trek(hasHeights: Boolean, hasPosition: Boolean = true) = TrekView(
    Trek(1, System.currentTimeMillis() - 10_030_000, null, TrackingMode.Endurance),
    List(if (hasPosition) 200 else 0) {
        val height = if (hasHeights) 3_000.0 + it else null
        TrackPoint(it + 1L, 1, it * 12_000L, 32.2 + it * 0.0001, 77.3, 5f, height, null, null)
    },
    if (hasPosition) TrackStats(8_430.0, 642.0) else TrackStats(0.0, 0.0),
)

/** On the Trek tab, SOS is always at the same place, and nothing ever lies over it. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class TrekSosPlaceTest(
    private val window: String, private val qualifiers: String, private val fontScale: Float,
    private val direction: LayoutDirection,
) {
    @get:Rule
    val rule = createComposeRule()

    private val around = Whereabouts(
        340, TrackPoint(1, 1, 0, 32.2, 77.3, 5f, null, null, null),
        listOf(Marker(7, PERSON, 32.21, 77.3, null, 64, 0, MarkerLook.Fresh)),
    )
    private val company =
        Company(listOf(squad("1", LONG_NAME, 6), squad("2", "Family", 4, 1)), TrekCompany.OneSquad("1"))
    private val before = TrekState(whereabouts = around, company = company)
    private val recording = before.copy(current = trek(hasHeights = true), isRecording = true)
    private val whileRecording = mapOf(
        "recording" to recording,
        "waiting" to recording.copy(current = trek(hasHeights = false, hasPosition = false)),
        "no-heights" to recording.copy(current = trek(hasHeights = false)),
        "location-off" to recording.copy(isGpsOn = false),
        "no-connection" to recording.copy(isSquadUnreachable = true),
        "own-sos" to recording.copy(isSosActive = true),
        "alone" to recording.copy(company = company.copy(chosen = TrekCompany.OnlyMe)),
        "together" to recording.copy(company = withFamily(familyTrek(isMine = true), TrekCompany.OneSquad("f"))),
    )
    private val atHome = before.copy(company = withFamily(familyTrek(isMine = false)))
    private val interrupted = recording.copy(isRecording = false)
    private val saved =
        before.copy(saved = trek(hasHeights = true).run { copy(trek.copy(endedAt = System.currentTimeMillis())) })

    private var state by mutableStateOf(before)
    private var isAllowed by mutableStateOf(true)
    private var isDenied by mutableStateOf(false)
    private var isLocationOff by mutableStateOf(false)
    private var hasBars by mutableStateOf(false)
    private var isTopUsed by mutableStateOf(false)
    private var density = 1f
    private var isBeside = false

    @After
    fun lift() {
        while (SosTouch.isHeld) SosTouch.ended()
    }

    /** As large as the real one, which grows with the text. */
    @Composable
    private fun Sos(modifier: Modifier) {
        val size = if (fontScale > 1f) DpSize(124.dp, 64.dp) else DpSize(TouchSize.sos, TouchSize.sosHeight)
        Box(modifier.testTag("SOS").size(size).background(SosRed, CircleShape))
    }

    /** Tells the page how much the phone's own bars cover at the left, the top, the right and the bottom. */
    @Composable
    private fun Bars() {
        val view = LocalView.current
        val pixels = with(LocalDensity.current) { listOf(20.dp, 30.dp, 24.dp, 16.dp).map { it.roundToPx() } }
        LaunchedEffect(hasBars) {
            val (left, top, right, bottom) = if (hasBars) pixels else List(4) { 0 }
            val bars = ViewInsets.Builder()
                .setInsets(ViewInsets.Type.systemBars(), Insets.of(left, top, right, bottom)).build()
            view.dispatchApplyWindowInsets(bars)
        }
    }

    @Composable
    private fun Page() {
        val size = LocalWindowInfo.current.containerDpSize
        density = LocalDensity.current.density
        isBeside = isPanelBeside(size.width, size.height)
        val tabs = WindowInsets(bottom = if (needsRail(size.width, size.height)) 0.dp else 117.dp)
        val beside = if (needsRail(size.width, size.height)) Modifier.besideTabs() else Modifier
        CompositionLocalProvider(LocalTabRoom provides tabs) {
            Box(beside) {
                TrekScreen(
                    state, isAllowed, isDenied, sosButton = { Sos(it) }, checkButton = { TrekCheckKey(2) {} },
                    onAllow = {}, onSettings = {}, onFollowPhone = {}, onStart = { _, _, _ -> }, onFinish = {},
                    onFinishInterrupted = {}, onCompany = { _, _ -> }, hasContact = false, onContact = {},
                    background = Dispatchers.Unconfined,
                )
            }
            LocationOffSheet(isLocationOff, state.isSosActive, { Sos(it) }, onClose = { isLocationOff = false })
        }
    }

    /** Shows the page before a trek, and says where SOS is. */
    private fun show(): Rect {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction, LocalInspectionMode provides true) {
                Bars()
                // The frame of the app keeps the top free only below a red bar.
                val top = WindowInsets.systemBars.only(WindowInsetsSides.Top)
                val frame = if (isTopUsed) Modifier.windowInsetsPadding(top) else Modifier
                TrekTalkTheme { Surface { Box(frame) { Page() } } }
            }
        }
        rule.waitForIdle()
        return buttons().single()
    }

    private fun show(next: TrekState) {
        state = next
        rule.waitForIdle()
    }

    private fun buttons(): List<Rect> = rule.onAllNodesWithTag("SOS").fetchSemanticsNodes().map { it.boundsInWindow }

    private fun press(text: String) {
        rule.onAllNodes(hasText(text) and hasClickAction()).onLast()
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun pressSign(description: String) {
        rule.onNodeWithContentDescription(description).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun sign(): Rect = rule.onNodeWithContentDescription(MY_LOCATION).fetchSemanticsNode().boundsInWindow

    /** SOS is at its [place], every part of it can be seen in its full colour, and only one can be touched. */
    private fun checkSos(name: String, place: Rect) {
        val seen = rule.drawWindows()
        val file = File("build/pictures/sos", "$name-$window.png").apply { parentFile?.mkdirs() }
        file.outputStream().use { seen.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals("$name on $window", setOf(place), buttons().toSet())
        val side = Offset(place.width / 2 - 6 * density, 0f)
        val end = Offset(0f, place.height / 2 - 3 * density)
        for (spot in listOf(Offset.Zero, side, -side, end, -end).map { place.center + it }) {
            val color = seen.getPixel(spot.x.toInt(), spot.y.toInt())
            assertEquals("$name covers it at $spot on $window", SosRed.toArgb(), color)
        }
        // The highest window takes every touch, so the button of a page below a sheet cannot be reached.
        val highest = rule.onAllNodes(isRoot()).fetchSemanticsNodes().last().root
        val owners = rule.onAllNodesWithTag("SOS").fetchSemanticsNodes().map { it.root }
        assertEquals("$name has one to touch on $window", 1, owners.count { it === highest })
        assertEquals("$name has one in each window on $window", owners.distinct().size, owners.size)
    }

    /** Nothing lies below SOS either, because it could not be read or touched there. The [keys] are in sight. */
    private fun checkPage(name: String, place: Rect, vararg keys: String) {
        checkSos(name, place)
        val hasMeaning = SemanticsMatcher("has words or can be touched") { node ->
            SemanticsProperties.Text in node.config || SemanticsProperties.ContentDescription in node.config ||
                SemanticsActions.OnClick in node.config
        }
        for (node in rule.onAllNodes(hasMeaning, useUnmergedTree = true).fetchSemanticsNodes()) {
            // SOS lies on the map.
            if (node.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Map")) continue
            val seen = node.boundsInWindow
            assertFalse("$name: ${node.words()} is at SOS on $window", !seen.isEmpty && seen.overlaps(place))
        }
        for (key in keys) checkWhole(name, key)
    }

    private fun SemanticsNode.words() = config.getOrNull(SemanticsProperties.ContentDescription)
        ?: config.getOrNull(SemanticsProperties.Text)

    /** Whole in sight without scrolling, and large enough to touch. */
    private fun checkWhole(name: String, words: String) {
        val called = hasText(words) or hasContentDescription(words, substring = true)
        // A step on the page may name the button too.
        val node = rule.onNode(called and hasClickAction()).fetchSemanticsNode()
        val seen = node.boundsInWindow
        assertTrue("$name: $words is cut on $window: $seen", seen.height >= node.size.height - 1)
        assertTrue("$name: $words is cut on $window: $seen", seen.width >= node.size.width - 1)
        assertTrue("$name: $words is small on $window: $seen", seen.height >= TouchSize.least.value * density - 1)
    }

    private fun checkSheet(name: String, place: Rect) {
        checkSos(name, place)
        val panes = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)).fetchSemanticsNodes()
        assertTrue("$name is there on $window", panes.isNotEmpty())
        for (pane in panes) {
            assertFalse("$name covers it on $window", pane.boundsInWindow.overlaps(place))
            assertTrue("$name has room on $window", pane.size.height > 100 * density)
        }
    }

    @Test
    fun `it stays at one place before, during and after a trek, and nothing covers it`() {
        val place = show()
        checkPage("before", place, "Start trek", MY_LOCATION)
        for ((name, next) in whileRecording) {
            show(next)
            checkPage(name, place, "Finish trek", MY_LOCATION, "Trekking with")
        }
        show(interrupted)
        checkPage("interrupted", place, "Continue", "Finish trek", MY_LOCATION)
        show(saved)
        checkPage("saved", place, "Look at this trek", "Close", MY_LOCATION)
        show(before)
        checkPage("before-again", place, "Start trek", MY_LOCATION)
    }

    @Test
    fun `it is at the top right, and below it is room for the own location`() {
        val place = show()
        if (!isBeside) {
            val isLtr = direction == LayoutDirection.Ltr
            val width = rule.onAllNodes(isRoot()).fetchSemanticsNodes().first().size.width
            assertEquals("top on $window", 16f, place.top / density, 0.5f)
            assertEquals("side on $window", 16f, (if (isLtr) width - place.right else place.left) / density, 0.5f)
        }
        for (next in whileRecording.values + interrupted + before) {
            show(next)
            assertTrue("$MY_LOCATION is too high on $window", sign().top >= place.bottom)
        }
    }

    @Test
    fun `it is at the same place on the page that asks for the location`() {
        val place = show()
        isAllowed = false
        rule.waitForIdle()
        checkPage("permission-first", place, "Allow")
        isDenied = true
        rule.waitForIdle()
        checkPage("permission", place, "Allow", "Open settings")
        isAllowed = true
        rule.waitForIdle()
        checkPage("allowed", place, "Start trek", MY_LOCATION)
    }

    @Test
    fun `the phone's own bars move it on every page alike, whether the frame has used them or not`() {
        val without = show()
        hasBars = true
        rule.waitForIdle()
        val place = buttons().single()
        assertEquals("$window", without.top + 30 * density, place.top, 1f)
        for (isUsed in listOf(false, true)) {
            isTopUsed = isUsed
            rule.waitForIdle()
            checkPage("bars-before-$isUsed", place, "Start trek", MY_LOCATION)
            isAllowed = false
            rule.waitForIdle()
            checkPage("bars-permission-$isUsed", place, "Allow")
            isAllowed = true
            show(recording)
            checkPage("bars-recording-$isUsed", place, "Finish trek", MY_LOCATION)
            rule.mainClock.advanceTimeBy(1_000)
            press("Finish trek")
            checkSheet("bars-finish-$isUsed", place)
            pressSign("Close sheet")
            show(before)
        }
    }

    @Test
    fun `nothing of the page lies behind the tabs at the side`() {
        show()
        show(recording)
        if (!isBeside) return
        val width = rule.onAllNodes(isRoot()).fetchSemanticsNodes().first().size.width
        val name = rule.onNode(hasContentDescription("Trekking with", substring = true)).fetchSemanticsNode()
        val card = name.boundsInWindow
        val gap = if (direction == LayoutDirection.Ltr) card.left else width - card.right
        assertEquals("$window", TabsBeside.value + 16, gap / density, 0.5f)
        // The sheet has two fifths of the whole window.
        val sheet = panelWidth((width / density).dp).value
        val sos = buttons().single()
        val end = if (direction == LayoutDirection.Ltr) width - sos.right else sos.left
        assertEquals("$window", sheet + 16, end / density, 1f)
    }

    @Test
    fun `the card of a person ends before it and takes the place of the name`() {
        val place = show()
        show(recording)
        val sign = sign()
        rule.openPerson(PERSON)
        checkPage("person", place, "Finish trek", MY_LOCATION, "Close")
        assertEquals("$MY_LOCATION on $window", sign, sign())
        val name = hasContentDescription("Trekking with", substring = true)
        assertTrue(rule.onAllNodes(name).fetchSemanticsNodes().isEmpty())
        pressSign("Close")
        checkPage("person-closed", place, "Trekking with")
    }

    @Test
    fun `it keeps its place and its colour over every sheet`() {
        val place = show()
        press("Start trek")
        checkSheet("start", place)
        press("Only me")
        press("Start trek")
        checkSheet("contact", place)
        pressSign("Close sheet")
        show(recording)
        pressSign("Trekking with: $LONG_NAME. Change")
        checkSheet("change", place)
        pressSign("Close sheet")
        press("Finish trek")
        checkSheet("finish", place)
        pressSign("Close sheet")
        shadowOf(RuntimeEnvironment.getApplication().getSystemService(Context.LOCATION_SERVICE) as LocationManager)
            .setLocationEnabled(false)
        isLocationOff = true
        rule.waitForIdle()
        checkSheet("location-off-sheet", place)
    }

    @Test
    fun `it keeps its place while a squad is on a trek, and over every question about it`() {
        val place = show()
        show(atHome)
        checkPage("at-home", place, "Start trek", MY_LOCATION, "Family. 2 on the trek")
        show(atHome.copy(company = withFamily(familyTrek(isMine = false, silentSince = 1_000))))
        checkPage("at-home-silent", place, "Start trek", MY_LOCATION)
        show(atHome)
        pressSign("Family. 2 on the trek. Who is on the trek")
        checkSheet("who-at-home", place)
        press("Done")
        press("Start trek")
        checkSheet("start-while-running", place)
        pressSign("Close sheet")
        show(atHome.copy(joiningRoomId = "f"))
        checkSheet("join", place)
        show(interrupted.copy(company = atHome.company, joiningRoomId = "f"))
        checkSheet("join-unfinished", place)
        show(whileRecording.getValue("together"))
        pressSign("Trekking with: Family. 3 on the trek. Who is on the trek")
        checkSheet("who", place)
    }

    @Test
    fun `it stands still while the page changes and while a sheet rises and sinks`() {
        val place = show()
        rule.mainClock.autoAdvance = false
        fun watch(what: String) = repeat(14) {
            rule.mainClock.advanceTimeBy(50)
            assertEquals("$what on $window", setOf(place), buttons().toSet())
        }
        for (next in listOf(recording, interrupted, recording, before, atHome, before)) {
            state = next
            watch("the page")
        }
        rule.onAllNodes(hasText("Start trek") and hasClickAction()).onLast()
            .performSemanticsAction(SemanticsActions.OnClick)
        watch("a rising sheet")
        rule.onNodeWithContentDescription("Close sheet").performSemanticsAction(SemanticsActions.OnClick)
        watch("a sinking sheet")
    }

    /** Holding SOS starts a recording by itself, so the page changes exactly then. */
    @Test
    fun `nothing moves while a finger is on it`() {
        val place = show()
        val sign = sign()
        rule.runOnUiThread { SosTouch.began() }
        for (next in listOf(recording, interrupted, before, recording)) {
            show(next)
            assertEquals("SOS on $window", setOf(place), buttons().toSet())
            assertEquals("$MY_LOCATION on $window", sign, sign())
        }
        rule.runOnUiThread { SosTouch.ended() }
        rule.waitForIdle()
        checkPage("lifted", place, "Finish trek", MY_LOCATION)
    }

    @Test
    fun `messages do not change the height of the sheet during a recording`() {
        show()
        show(recording)
        val sign = sign()
        val finish = finish()
        for ((name, next) in whileRecording) {
            show(next)
            assertEquals("$MY_LOCATION, $name on $window", sign, sign())
            // With very large text the sheet is full, and only the reason makes the button higher, inside the sheet.
            if (fontScale > 1f) {
                assertEquals("Finish trek, $name on $window", finish.bottom, finish().bottom)
            } else {
                assertEquals("Finish trek, $name on $window", finish, finish())
            }
        }
    }

    private fun finish() = rule.onNode(hasText("Finish trek") and hasClickAction()).fetchSemanticsNode().boundsInWindow

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun windows() = listOf(
            arrayOf<Any>("light", "w390dp-h844dp-notnight-xhdpi", 1f, LayoutDirection.Ltr),
            arrayOf<Any>("dark", "w390dp-h844dp-night-xhdpi", 1f, LayoutDirection.Ltr),
            arrayOf<Any>("large", "w390dp-h844dp-notnight-xhdpi", 2f, LayoutDirection.Ltr),
            arrayOf<Any>("small", "w360dp-h640dp-notnight-xhdpi", 1f, LayoutDirection.Ltr),
            arrayOf<Any>("small-large", "w360dp-h640dp-notnight-xhdpi", 2f, LayoutDirection.Ltr),
            arrayOf<Any>("sideways", "w800dp-h360dp-land-notnight-xhdpi", 1f, LayoutDirection.Ltr),
            arrayOf<Any>("sideways-usual", "w844dp-h390dp-land-notnight-xhdpi", 1f, LayoutDirection.Ltr),
            arrayOf<Any>("sideways-large", "w800dp-h360dp-land-notnight-xhdpi", 2f, LayoutDirection.Ltr),
            arrayOf<Any>("rtl", "w390dp-h844dp-notnight-xhdpi", 1f, LayoutDirection.Rtl),
            arrayOf<Any>("large-rtl", "w390dp-h844dp-notnight-xhdpi", 2f, LayoutDirection.Rtl),
            arrayOf<Any>("sideways-rtl", "w800dp-h360dp-land-notnight-xhdpi", 1f, LayoutDirection.Rtl),
            arrayOf<Any>("tablet", "w1000dp-h800dp-land-notnight-xhdpi", 1f, LayoutDirection.Ltr),
            arrayOf<Any>("tablet-upright", "w800dp-h1280dp-port-notnight-xhdpi", 1f, LayoutDirection.Ltr),
        )
    }
}

/** With the phone's animations off, a trek must not begin with something half gone. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp")
class TrekWithoutAnimationsTest {
    private val before = TrekState(whereabouts = Whereabouts(0))
    private var state by mutableStateOf(before)

    @Composable
    private fun Page() = CompositionLocalProvider(LocalInspectionMode provides true) {
        TrekTalkTheme {
            TrekScreen(
                state, isAllowed = true, isDenied = false,
                sosButton = { Box(it.testTag("SOS").size(TouchSize.sos, TouchSize.sosHeight)) }, checkButton = {},
                onAllow = {}, onSettings = {}, onFollowPhone = {}, onStart = { _, _, _ -> }, onFinish = {},
                onFinishInterrupted = {}, onCompany = { _, _ -> }, hasContact = true, onContact = {},
                background = Dispatchers.Unconfined,
            )
        }
    }

    /** A few pictures of the screen, far less than the 0.46 seconds of the movement. */
    private fun ComposeUiTest.advance(frames: Int) = repeat(frames) {
        Snapshot.sendApplyNotifications()
        mainClock.advanceTimeByFrame()
        waitForIdle()
    }

    private fun ComposeUiTest.has(text: String) = onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.places() = listOf(
        onNodeWithContentDescription(MY_LOCATION).fetchSemanticsNode().boundsInWindow,
        onAllNodesWithTag("SOS").fetchSemanticsNodes().single().boundsInWindow,
    )

    @Test
    fun `with animations off everything is there at once`() {
        val off = object : MotionDurationScale {
            override val scaleFactor = 0f
        }
        runComposeUiTest(effectContext = off) {
            mainClock.autoAdvance = false
            setContent { Page() }
            advance(frames = 30)
            val first = places()
            for ((next, gone, there) in listOf(
                Triple(before.copy(current = trek(hasHeights = true), isRecording = true), "Start trek", "Finish trek"),
                Triple(
                    before.copy(saved = trek(hasHeights = true).run { copy(trek.copy(endedAt = 1)) }), "Finish trek",
                    "Trek saved",
                ),
                Triple(before, "Trek saved", "Start trek"),
            )) {
                state = next
                advance(frames = 8)
                assertFalse("$gone is gone", has(gone))
                assertTrue("$there is there", has(there))
                val now = places()
                advance(frames = 60)
                assertEquals("nothing moves any more", places(), now)
                assertEquals("SOS", first.last(), now.last())
            }
            assertEquals("as at the beginning", first, places())
        }
    }
}
