package com.trektalk.profile

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyIsDefined
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.Density
import com.trektalk.design.sampleFaceFile
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.profile.view.components.UNKNOWN
import com.trektalk.profile.view.components.dayText
import com.trektalk.profile.view.screens.AboutScreen
import com.trektalk.profile.view.screens.ProfileChanges
import com.trektalk.profile.view.screens.ProfileScreen
import com.trektalk.profile.view.screens.ProfileWays
import com.trektalk.profile.view.screens.SettingsChanges
import com.trektalk.profile.view.screens.SettingsScreen
import com.trektalk.profile.view.screens.StatisticsScreen
import com.trektalk.shared.data.settings.Appearance
import com.trektalk.shared.data.settings.PhotoLoading
import com.trektalk.shared.domain.maps.AreaState
import com.trektalk.shared.domain.sos.TextAbility
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.TrekCalendar
import com.trektalk.shared.domain.trek.TrekTotals
import com.trektalk.shared.presentation.maps.OfflineMapsState
import com.trektalk.shared.presentation.profile.ProfileState
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class ProfileScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private var state by mutableStateOf(ProfileState(totals))
    private var name by mutableStateOf("Asha")
    private var number by mutableStateOf("98000 00000")
    private var maps by mutableStateOf(OfflineMapsState(areas))
    private var openPoints by mutableStateOf(2)
    private var ability by mutableStateOf(TextAbility.NotAllowed)
    private val done = mutableListOf<String>()

    private val ways = ProfileWays(
        onStart = { done += "start" }, onHistory = { done += "history" }, onTrek = { done += "trek $it" },
        onMaps = { done += "maps" }, onCheck = { done += "check" }, onPrivacy = { done += "privacy" },
        onAbout = { done += "about" }, onStatistics = { done += "statistics" }, onSettings = { done += "settings" },
    )

    private fun show(canRename: Boolean = true, picture: ByteArray? = null) = rule.setContent {
        TrekTalkTheme {
            ProfileScreen(
                state.totals, name, canRename, number, openPoints, ways,
                ProfileChanges(
                    onName = {
                        done += "name $it"
                        name = it
                    },
                    onContacts = {
                        done += "contacts " + it.joinToString { contact -> contact.number }
                        number = it.firstOrNull()?.number.orEmpty()
                    },
                    onTexts = { done += "texts" },
                    onPicture = { done += if (it == null) "no picture" else "picture" },
                ),
                textAbility = ability, picture = picture,
            )
        }
    }

    private fun showStatistics() = rule.setContent { TrekTalkTheme { StatisticsScreen(state.totals, ways) } }

    private fun showSettings() = rule.setContent {
        TrekTalkTheme {
            SettingsScreen(
                state, maps, "0.8.0", ways,
                SettingsChanges(
                    onMode = { state = state.copy(usualMode = it) },
                    onAppearance = { state = state.copy(appearance = it) },
                    onPhotos = { state = state.copy(photoLoading = it) },
                ),
            )
        }
    }

    /** The page itself. The years and the days move from side to side. */
    private val upAndDown = keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    /** Brings a card into sight. While a sheet is open there is more than one thing to scroll. */
    private fun find(what: SemanticsMatcher) = rule.onNode(what).also {
        rule.onNode(upAndDown).performScrollToNode(what)
        it.assertIsDisplayed()
    }

    private fun both(first: String, second: String) = hasText(first) and hasText(second)

    @Test
    fun `the totals are places on the way to the name`() {
        show()
        find(hasText("Asha"))
        find(both("All your treks", "214.3 km"))
        find(both("Treks", "23"))
        find(both("Climb", "8,420 m"))
    }

    @Test
    fun `the time and the records stand on the page Statistics`() {
        showStatistics()
        find(both("Time on all your treks", "61:40 h") and hasContentDescription("61 hours, 40 minutes"))
        find(both("Longest trek", "18.4 km") and hasText(dayText(longest.startedAt)))
        find(both("Most climb", "1,140 m"))
        find(both("Highest place", "2,875 m") and hasText(dayText(highest.startedAt)))
    }

    @Test
    fun `only the number of treks leads to History`() {
        show()
        find(both("Treks", "23")).performClick()
        find(both("Climb", "8,420 m")).assertHasNoClickAction()
        assertEquals(listOf("history"), done)
    }

    @Test
    fun `the two tiles lead to Statistics and Settings`() {
        show()
        open("Statistics")
        open("Settings")
        assertEquals(listOf("statistics", "settings"), done)
    }

    @Test
    @Config(qualifiers = "w320dp-h510dp")
    fun `long names and large numbers do not cover each other on a small phone`() {
        name = "Venkatanarasimha Rajuvaripeta"
        val large = sums.copy(distanceMeters = 123_456_700.0, climbMeters = 9_876_543.0)
        state = ProfileState(TrekTotals(12_345, 0, large))
        show()
        expectApart(listOf(hasText(name), hasText("9,876,543 m"), hasText("12,345"), hasText("123,456.7 km")))
    }

    @Test
    fun `with large text the places stand below each other`() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                TrekTalkTheme { ProfileScreen(totals, "Asha", canRename = true, "", openPoints = 0) }
            }
        }
        expectApart(listOf(hasText("Asha"), hasText("214.3 km"), both("Treks", "23"), hasText("8,420 m")))
    }

    /** Each of them begins below the one before it, or beside it. */
    private fun expectApart(parts: List<SemanticsMatcher>) {
        val places = parts.map { rule.onNode(it).fetchSemanticsNode().boundsInRoot }
        for ((index, place) in places.withIndex()) {
            for (other in places.drop(index + 1)) assertFalse("$place covers $other", place.overlaps(other))
        }
    }

    @Test
    fun `a record opens its trek`() {
        showStatistics()
        find(both("Longest trek", "18.4 km")).performClick()
        find(both("Highest place", "2,875 m")).performClick()
        assertEquals(listOf("trek 7", "trek 4"), done)
    }

    @Test
    fun `a record that is not known opens nothing`() {
        state = ProfileState(totals.copy(sums = null))
        showStatistics()
        find(both("Longest trek", UNKNOWN)).performClick()
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun `until every trek is worked out a dash stands in the place of a sum`() {
        state = ProfileState(totals.copy(sums = null))
        show()
        find(both(UNKNOWN, "All your treks") and hasContentDescription("not known"))
        find(both("Treks", "23"))
        find(both("Climb", UNKNOWN))
    }

    @Test
    fun `until every trek is worked out Statistics has dashes too`() {
        state = ProfileState(totals.copy(sums = null))
        showStatistics()
        find(both("Time on all your treks", "61:40 h"))
        find(hasContentDescription("October: not known"))
        for (record in listOf("Longest trek", "Most climb", "Highest place")) find(both(record, UNKNOWN))
    }

    @Test
    fun `while the treks are loading nobody is told that there are none`() {
        state = ProfileState(totals = null)
        show()
        find(both("Treks", UNKNOWN))
        rule.onNodeWithText("No treks yet").assertDoesNotExist()
    }

    @Test
    fun `without heights the climb and the highest place are not known`() {
        state = ProfileState(totals.copy(sums = sums.copy(climbMeters = null, mostClimb = null, highest = null)))
        show()
        find(both("Climb", UNKNOWN))
    }

    @Test
    fun `without heights the records of the climb are not known`() {
        state = ProfileState(totals.copy(sums = sums.copy(climbMeters = null, mostClimb = null, highest = null)))
        showStatistics()
        find(both("Longest trek", "18.4 km"))
        find(both("Most climb", UNKNOWN))
        find(both("Highest place", UNKNOWN))
    }

    @Test
    fun `before the first trek a button leads to the Trek tab`() {
        state = ProfileState(TrekTotals(0, 0, null))
        show()
        rule.onNodeWithText("No treks yet").assertIsDisplayed()
        for (gone in listOf("All your treks", "Climb")) {
            rule.onNode(hasText(gone)).assertDoesNotExist()
        }
        rule.onNodeWithText("Go to the Trek tab").performClick()
        assertEquals(listOf("start"), done)
    }

    @Test
    fun `before the first trek Statistics leads to the Trek tab too`() {
        state = ProfileState(TrekTotals(0, 0, null))
        showStatistics()
        rule.onNodeWithText("Your records").assertDoesNotExist()
        rule.onNodeWithText("Go to the Trek tab").performClick()
        assertEquals(listOf("start"), done)
    }

    @Test
    fun `a month opens into its days, and the arrow leads back to the year`() {
        showStatistics()
        find(hasContentDescription("October: 32.6 km"))
        rule.onNodeWithText("December: 14.2 km").assertIsDisplayed()
        rule.onNodeWithContentDescription("October: 32.6 km").performClick()
        rule.onNodeWithText("October 2026").assertIsDisplayed()
        // It opens on the day of its last trek.
        rule.onNodeWithText("Oct 11: 32.6 km").assertIsDisplayed()
        rule.onNodeWithContentDescription("October 11: 32.6 km").assertIsSelected()
        rule.onNodeWithContentDescription("October 12: 0.0 km").performClick().assertIsSelected()
        rule.onNodeWithText("Oct 12: 0.0 km").assertIsDisplayed()
        rule.onNodeWithContentDescription("December: 14.2 km").assertDoesNotExist()

        rule.onNodeWithText("October 2026").performClick()
        rule.onNodeWithText("2026, 148.6 km").assertIsDisplayed()
        rule.onNodeWithText("October: 32.6 km").assertIsDisplayed()
        rule.onNodeWithContentDescription("October 12: 0.0 km").assertDoesNotExist()
    }

    @Test
    fun `the days can be moved from the first to the last`() {
        showStatistics()
        find(hasContentDescription("December: 14.2 km")).performClick()
        rule.onNodeWithContentDescription("December 24: 0.0 km").assertIsSelected()
        val days = rule.onNode(keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
        repeat(4) { days.performTouchInput { swipeRight() } }
        rule.onNodeWithContentDescription("December 1: 0.0 km").assertIsDisplayed()
        repeat(4) { days.performTouchInput { swipeLeft() } }
        rule.onNodeWithContentDescription("December 31: 0.0 km").assertIsDisplayed()
    }

    @Test
    fun `sliding leads to the year before, and 2026 is the first`() {
        val next = year.copy(year = 2027, dayMeters = year.dayMeters.map { days -> days.map { it / 2 } })
        state = ProfileState(totals.copy(sums = sums.copy(calendar = TrekCalendar(listOf(year, next), 0, 5))))
        showStatistics()
        find(hasText("2027, 74.3 km"))
        val years = rule.onNode(keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
        years.performTouchInput { swipeRight() }
        rule.onNodeWithText("2026, 148.6 km").assertIsDisplayed()
        years.performTouchInput { swipeRight() }
        rule.onNodeWithText("2026, 148.6 km").assertIsDisplayed()
        rule.onNodeWithContentDescription("October: 32.6 km").performClick()
        rule.onNodeWithText("October 2026").assertIsDisplayed()
    }

    @Test
    fun `a month that is not known does not open`() {
        state = ProfileState(totals.copy(sums = null))
        showStatistics()
        find(hasContentDescription("October: not known")).assertHasNoClickAction()
    }

    private val field get() = rule.onNode(hasSetTextAction())

    private fun open(what: String) {
        find(hasText(what) and hasClickAction()).performClick()
        rule.waitForIdle()
    }

    private fun tap(what: String) {
        rule.onNodeWithText(what).performClick()
        rule.waitForIdle()
    }

    @Test
    fun `a tap on the letter offers a photo, and nothing to remove`() {
        show()
        rule.onNodeWithContentDescription("Edit your picture").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Choose a photo").assertIsDisplayed()
        rule.onNodeWithText("Take a photo").assertIsDisplayed()
        rule.onNodeWithText("Remove photo").assertDoesNotExist()
        rule.onNodeWithText("All your squads see this picture.").assertIsDisplayed()
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun `a picture can be removed`() {
        show(picture = sampleFaceFile())
        rule.onNodeWithContentDescription("Edit your picture").performClick()
        rule.waitForIdle()
        tap("Remove photo")
        assertEquals(listOf("no picture"), done)
    }

    @Test
    fun `a new name is saved without the spaces around it`() {
        show()
        open("Asha")
        field.performTextReplacement("  Ravi ")
        assertEquals("nothing changes before it is saved", emptyList<String>(), done)
        tap("Save name")
        assertEquals(listOf("name Ravi"), done)
        rule.onNodeWithText("Save name").assertDoesNotExist()
        rule.onNode(hasText("Ravi") and hasClickAction()).assertIsDisplayed()
    }

    @Test
    fun `a name that is empty or too long says so and is not saved`() {
        show()
        open("Asha")
        field.performTextClearance()
        rule.onNodeWithText("Enter a name first.").assertIsDisplayed()
        tap("Save name")
        field.performTextReplacement("आ".repeat(17))
        rule.onNodeWithText("This name is too long.").assertIsDisplayed()
        tap("Save name")
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun `without a name nobody is blamed before trying to save`() {
        name = ""
        show()
        find(both("Your name", "Tap to add your name"))
        open("Tap to add your name")
        rule.onNodeWithText("Enter a name first.").assertDoesNotExist()
        tap("Save name")
        rule.onNodeWithText("Enter a name first.").assertIsDisplayed()
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun `without a squad server the name cannot be changed, and no squad is promised`() {
        name = ""
        show(canRename = false)
        rule.onNodeWithText("Your name").assertIsDisplayed()
        rule.onAllNodes(hasText("Your name") and hasClickAction()).assertCountEquals(0)
        rule.onNodeWithText("Tap to add your name").assertDoesNotExist()
        rule.onNodeWithText("Squads are not set up", substring = true).assertIsDisplayed()
    }

    @Test
    fun `the emergency contact takes only a phone number, and removing the only one asks first`() {
        show()
        // The number has invisible signs around it, which keep it from left to right.
        find(hasText("Emergency contact") and hasText("98000 00000", substring = true))
        open("Emergency contact")
        rule.onNode(hasContentDescription("Change ", substring = true)).performClick()
        rule.onNodeWithContentDescription("Phone number").performTextReplacement("+91 12345x")
        tap("Save number")
        rule.onNode(hasContentDescription("Remove ", substring = true)).performClick()
        rule.onNodeWithText("This is your only contact. Without one, an SOS texts nobody.").assertIsDisplayed()
        assertEquals("nothing is removed before the answer", listOf("contacts +91 12345"), done)
        tap("Remove")
        assertEquals(listOf("contacts +91 12345", "contacts "), done)
        rule.onNodeWithText("+ Add a contact").assertIsDisplayed()
    }

    @Test
    fun `it says whether the text during an SOS sends itself`() {
        show()
        find(both("Text during an SOS", "You must press send yourself")).performClick()
        assertEquals(listOf("texts"), done)
        ability = TextAbility.Allowed
        find(both("Text during an SOS", "Sends itself"))
        ability = TextAbility.Impossible
        rule.onNodeWithText("Text during an SOS").assertDoesNotExist()
        ability = TextAbility.Allowed
        number = ""
        rule.onNodeWithText("Text during an SOS").assertDoesNotExist()
    }

    @Test
    fun `the usual mode is chosen at once, and Done closes the sheet`() {
        state = state.copy(usualMode = TrackingMode.Endurance)
        showSettings()
        open("Tracking mode")
        rule.onNode(hasText("Endurance") and isSelectable()).assertIsSelected()
        rule.onNode(hasText("Performance") and isSelectable()).assertIsNotSelected().performClick()
        rule.waitForIdle()
        assertEquals(TrackingMode.Performance, state.usualMode)
        rule.onNode(hasText("Performance") and isSelectable()).assertIsSelected()
        tap("Done")
        rule.onAllNodes(isSelectable() and hasText("Performance")).assertCountEquals(0)
        find(both("Tracking mode", "Performance"))
    }

    @Test
    fun `light or dark is chosen at once`() {
        showSettings()
        find(both("Light or dark", "Like the phone"))
        open("Light or dark")
        rule.onNode(hasText("Always dark") and isSelectable()).performClick()
        rule.waitForIdle()
        assertEquals(Appearance.Dark, state.appearance)
        tap("Done")
        find(both("Light or dark", "Always dark"))
    }

    @Test
    fun `when photos load is chosen at once`() {
        showSettings()
        find(both("Loading photos", "Wi-Fi and mobile data"))
        open("Loading photos")
        rule.onNodeWithText("When photos in your chats are loaded.").assertIsDisplayed()
        rule.onNode(both("Wi-Fi and mobile data", "Photos load by themselves") and isSelectable()).assertIsSelected()
        rule.onNode(both("Only after a tap", "Nothing loads by itself") and isSelectable()).assertIsNotSelected()
        rule.onNode(both("Only on Wi-Fi", "On mobile data you tap each photo") and isSelectable()).performClick()
        rule.waitForIdle()
        assertEquals(PhotoLoading.OnlyWifi, state.photoLoading)
        rule.onNode(hasText("Only on Wi-Fi") and isSelectable()).assertIsSelected()
        tap("Done")
        find(both("Loading photos", "Only on Wi-Fi"))
    }

    /** A screen reader reads the whole card at once. */
    private fun expectMaps(spoken: String) = find(hasContentDescription(spoken)).assertHasClickAction()

    @Test
    fun `the card of the offline maps says how they stand`() {
        showSettings()
        expectMaps("Offline maps. 3 areas, 64 MB. Downloading Triund, 46%").performClick()
        assertEquals(listOf("maps"), done)
        maps = OfflineMapsState(listOf(area(1, "Triund", AreaState.WaitingForSignal)))
        expectMaps("Offline maps. 1 area, 17 MB. Triund: Waiting for signal")
        maps = OfflineMapsState(listOf(area(1, "Triund", AreaState.Paused)))
        expectMaps("Offline maps. 1 area, 17 MB. Triund: Paused")
        maps = OfflineMapsState(listOf(area(1, "Triund", AreaState.TooLarge, 50)))
        expectMaps("Offline maps. 1 area, 50 MB. Triund: Over the limit of 50 MB")
        maps = OfflineMapsState(listOf(area(1, "Triund", AreaState.Complete)))
        expectMaps("Offline maps. 1 area, 17 MB. Ready without signal")
        maps = OfflineMapsState(emptyList())
        expectMaps("Offline maps. No areas yet. For treks without signal")
        maps = OfflineMapsState(areas = null)
        expectMaps("Offline maps. For treks without signal")
    }

    @Test
    fun `the trek check says how much is open`() {
        show()
        find(both("Trek check", "2 points to look at"))
        openPoints = 1
        find(both("Trek check", "1 point to look at"))
        openPoints = 0
        find(both("Trek check", "Everything is ready"))
    }

    @Test
    fun `the rows lead to their pages`() {
        showSettings()
        open("Does this phone ring?")
        open("Privacy")
        open("About TrekTalk")
        assertEquals(listOf("check", "privacy", "about"), done)
    }

    @Test
    fun `the trek check opens from the first page`() {
        show()
        open("Trek check")
        assertEquals(listOf("check"), done)
    }

    @Test
    fun `About shows the version, the source of the map and the licences`() {
        rule.setContent { TrekTalkTheme { AboutScreen("0.8.0", Dispatchers.Unconfined) } }
        rule.onNode(both("TrekTalk", "Version 0.8.0")).assertIsDisplayed()
        rule.onNode(hasText("OpenStreetMap", substring = true)).assertIsDisplayed()
        rule.onNode(hasText("does not replace the emergency services", substring = true)).assertIsDisplayed()
        tap("Licences")
        rule.onNodeWithText("Anek Latin").assertIsDisplayed()
    }
}
