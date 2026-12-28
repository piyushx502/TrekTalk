package com.trektalk.profile

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.profile.view.components.UNKNOWN
import com.trektalk.profile.view.components.dayText
import com.trektalk.profile.view.screens.AboutScreen
import com.trektalk.profile.view.screens.ProfileChanges
import com.trektalk.profile.view.screens.ProfileScreen
import com.trektalk.profile.view.screens.ProfileWays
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

    private fun show(canRename: Boolean = true) = rule.setContent {
        TrekTalkTheme {
            ProfileScreen(
                state, name, canRename, number, openPoints, maps, "0.8.0",
                ProfileWays(
                    onStart = { done += "start" }, onHistory = { done += "history" },
                    onTrek = { done += "trek $it" }, onMaps = { done += "maps" },
                    onCheck = { done += "check" },
                    onPrivacy = { done += "privacy" }, onAbout = { done += "about" },
                ),
                ProfileChanges(
                    onName = {
                        done += "name $it"
                        name = it
                    },
                    onContacts = {
                        done += "contacts " + it.joinToString { contact -> contact.number }
                        number = it.firstOrNull()?.number.orEmpty()
                    },
                    onMode = { state = state.copy(usualMode = it) },
                    onAppearance = { state = state.copy(appearance = it) },
                    onTexts = { done += "texts" },
                    onPhotos = { state = state.copy(photoLoading = it) },
                ),
                textAbility = ability,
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
    fun `the totals and the records stand on the page`() {
        show()
        find(both("214.3 km", "in all your treks"))
        find(both("Treks", "23"))
        find(both("Time", "61:40 h") and hasContentDescription("61 hours, 40 minutes"))
        find(both("Climb", "8,420 m"))
        find(both("Longest trek", "18.4 km") and hasText(dayText(longest.startedAt)))
        find(both("Most climb", "1,140 m"))
        find(both("Highest place", "2,875 m") and hasText(dayText(highest.startedAt)))
    }

    @Test
    fun `the number of treks leads to History`() {
        show()
        find(both("Treks", "23")).performClick()
        find(both("Time", "61:40 h")).performClick()
        assertEquals(listOf("history"), done)
    }

    @Test
    fun `a record opens its trek`() {
        show()
        find(both("Longest trek", "18.4 km")).performClick()
        find(both("Highest place", "2,875 m")).performClick()
        assertEquals(listOf("trek 7", "trek 4"), done)
    }

    @Test
    fun `a record that is not known opens nothing`() {
        state = ProfileState(totals.copy(sums = null))
        show()
        find(both("Longest trek", UNKNOWN)).performClick()
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun `until every trek is worked out a dash stands in the place of a sum`() {
        state = ProfileState(totals.copy(sums = null))
        show()
        find(both(UNKNOWN, "in all your treks") and hasContentDescription("not known"))
        find(both("Treks", "23"))
        find(both("Climb", UNKNOWN))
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
        find(both("Longest trek", "18.4 km"))
        find(both("Most climb", UNKNOWN))
        find(both("Highest place", UNKNOWN))
    }

    @Test
    fun `before the first trek a button leads to the Trek tab`() {
        state = ProfileState(TrekTotals(0, 0, null))
        show()
        rule.onNodeWithText("No treks yet").assertIsDisplayed()
        for (gone in listOf("in all your treks", "Your records", "Climb")) {
            rule.onNode(hasText(gone)).assertDoesNotExist()
        }
        rule.onNodeWithText("Go to the Trek tab").performClick()
        assertEquals(listOf("start"), done)
    }

    @Test
    fun `a month opens into its days, and the arrow leads back to the year`() {
        show()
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
        show()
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
        show()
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
        show()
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
    fun `a new name is saved without the spaces around it`() {
        show()
        open("Asha")
        field.performTextReplacement("  Ravi ")
        assertEquals("nothing changes before it is saved", emptyList<String>(), done)
        tap("Save name")
        assertEquals(listOf("name Ravi"), done)
        rule.onNodeWithText("Save name").assertDoesNotExist()
        rule.onNode(both("Ravi", "Your squad sees this name")).assertIsDisplayed()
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
        rule.onNodeWithText("Your squad sees this name").assertDoesNotExist()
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
        show()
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
        show()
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
        show()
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
        show()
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
        show()
        open("Trek check")
        open("Privacy")
        open("About TrekTalk")
        assertEquals(listOf("check", "privacy", "about"), done)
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
