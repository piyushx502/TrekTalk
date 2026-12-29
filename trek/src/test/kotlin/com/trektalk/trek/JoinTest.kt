package com.trektalk.trek

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.MarkerLook
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.squad.SquadLook
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.SquadTrek
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.squad.TrekPerson
import com.trektalk.shared.domain.squad.TrekStatus
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.trek.Company
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.view.components.JoinWays
import com.trektalk.trek.view.screens.TrekScreen
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val ME = 100L

private fun today(hour: Int, minute: Int) =
    LocalDate.now().atTime(hour, minute).atZone(ZoneId.systemDefault()).toEpochSecond()

private val start = today(7, 40)

/** As on the drawings: Ravi and Meera are on the trek, and this phone too if [isMine]. */
internal fun familyTrek(isMine: Boolean, silentSince: Long? = null, asked: TrekStatus = TrekStatus.NoAnswer) =
    SquadTrek(
        start, 0,
        listOfNotNull(
            TrekPerson(0, false, TrekStatus.OnTrek, start, silentSince),
            TrekPerson(1, false, TrekStatus.OnTrek, today(7, 44), silentSince),
            TrekPerson(ME, true, TrekStatus.OnTrek, today(7, 46)).takeIf { isMine },
            TrekPerson(2, false, TrekStatus.NotComing, today(7, 52)),
            TrekPerson(3, false, TrekStatus.NoAnswer, start),
            TrekPerson(ME, true, asked, start).takeIf { !isMine },
            TrekPerson(4, false, TrekStatus.NotAsked),
        ),
    )

internal fun family(trek: SquadTrek?) = SquadSummary(
    "f", Invite.create(), SquadLook("Family", 0), LinkState.Connected, Role.Member,
    listOf("Ravi", "Meera", "Sana", "Arjun", "Dev").mapIndexed { i, name ->
        Member("f", "f$i", i.toLong(), name, Role.Member, null, 100)
    },
    trek = trek,
)

internal fun withFamily(trek: SquadTrek?, chosen: TrekCompany? = null) =
    Company(listOf(family(trek), squad("2", "Sunday hikers", 8, 1)), chosen, TrekCompany.OneSquad("f"))

internal val withPeople = Whereabouts(
    130, TrackPoint(1, 1, 0, 32.2, 77.3, 5f, null, null, null),
    listOf(
        Marker(0, "Ravi", 32.2036, 77.3, null, 64, 100, MarkerLook.Fresh),
        Marker(1, "Meera", 32.2, 77.3, null, 64, 0, MarkerLook.Grey),
    ),
)

/** One trek for the squad: the ticks at the start, joining, and who is there. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class JoinTest {
    @get:Rule
    val rule = createComposeRule()

    private var state by mutableStateOf(TrekState(whereabouts = withPeople, company = withFamily(null)))
    private var usualMode by mutableStateOf<TrackingMode?>(TrackingMode.Performance)
    private var mayStart = true
    private val done = mutableListOf<String>()
    private val withThem = TrekCompany.OneSquad("f")
    private val own = TrekView(Trek(1, 0, null, TrackingMode.Endurance), emptyList(), TrackStats(1_240.0, 0.0))

    private fun TrekCompany.short() = if (this is TrekCompany.OneSquad) roomId else "alone"

    private fun show() = rule.setContent {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            TrekTalkTheme {
                TrekScreen(
                    state, isAllowed = true, isDenied = false, sosButton = { Text("SOS", it) }, checkButton = {},
                    onAllow = {}, onSettings = {}, onFollowPhone = {},
                    onStart = { _, company, asked -> done += "start ${company.short()} ${asked?.sorted()}" },
                    onFinish = {}, onFinishInterrupted = { done += "finish old" },
                    onCompany = { company, asked -> done += "change ${company.short()} ${asked?.sorted()}" },
                    hasContact = true, onContact = {}, mayStart = { mayStart }, usualMode = usualMode,
                    background = Dispatchers.Unconfined,
                    joinWays = JoinWays(
                        onAsk = { state = state.copy(joiningRoomId = it) },
                        onJoin = { roomId, mode -> done += "join $roomId $mode" },
                        onNotComing = { done += "not coming $it" },
                        onAnswered = { state = state.copy(joiningRoomId = null) },
                    ),
                )
            }
        }
    }

    /** The one that came last, because the button of the page has the same words as the one in the sheet. */
    private fun press(text: String) {
        rule.onAllNodes(hasText(text) and hasClickAction()).onLast()
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun tick(name: String) = rule.onNode(hasText(name) and isToggleable())

    @Test
    fun `everybody has a tick, and only those who keep it are asked`() {
        show()
        press("Start trek")
        tick("Dev").assertIsOn()
        press("Dev")
        tick("Dev").assertIsOff()
        press("Start trek")
        assertEquals(listOf("start f [0, 1, 2, 3]"), done)
    }

    @Test
    fun `nobody has to be asked, and a tick can come back`() {
        show()
        press("Start trek")
        for (name in listOf("Ravi", "Meera", "Sana", "Arjun", "Dev", "Meera")) press(name)
        press("Start trek")
        assertEquals(listOf("start f [1]"), done)
    }

    @Test
    fun `while a trek runs, starting is joining and asks nobody`() {
        state = state.copy(company = withFamily(familyTrek(isMine = false)))
        show()
        press("Start trek")
        rule.onNodeWithText("Family is on a trek already.", substring = true).assertExists()
        rule.onNodeWithText("Ravi and Meera are on the trek").assertExists()
        tick("Dev").assertDoesNotExist()
        press("Join the trek")
        assertEquals(listOf("start f []"), done)
    }

    @Test
    fun `the card before a trek asks once more, and nothing starts before the answer`() {
        state = state.copy(company = withFamily(familyTrek(isMine = false)))
        show()
        rule.onNodeWithText("Family is on a trek").assertExists()
        rule.onNodeWithText("Seen just now").assertExists()
        press("Join")
        rule.onNodeWithText("Join the trek with Family?").assertExists()
        assertTrue(done.isEmpty())
        press("Join the trek")
        assertEquals(listOf("join f Performance"), done)
        rule.onNodeWithText("Join the trek with Family?").assertDoesNotExist()
    }

    @Test
    fun `not now is told to the squad, but closing the question is no answer`() {
        state = state.copy(company = withFamily(familyTrek(isMine = false)), joiningRoomId = "f")
        show()
        rule.onNodeWithContentDescription("Close sheet").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertTrue(done.isEmpty())
        press("Join")
        press("Not now")
        assertEquals(listOf("not coming f"), done)
    }

    @Test
    fun `without a usual mode the question has both modes`() {
        usualMode = null
        state = state.copy(company = withFamily(familyTrek(isMine = false)), joiningRoomId = "f")
        show()
        press("Performance")
        press("Join the trek")
        assertEquals(listOf("join f Performance"), done)
    }

    @Test
    fun `with location off nothing is joined`() {
        mayStart = false
        state = state.copy(company = withFamily(familyTrek(isMine = false)), joiningRoomId = "f")
        show()
        press("Join the trek")
        assertTrue(done.isEmpty())
    }

    @Test
    fun `a recording that runs goes on, and the question says who loses the position`() {
        state = state.copy(
            current = own, isRecording = true, joiningRoomId = "f",
            company = withFamily(familyTrek(isMine = false), TrekCompany.OneSquad("2")),
        )
        show()
        rule.onNodeWithText("Your recording goes on.", substring = true)
            .assertExists()
        rule.onNodeWithText("Sunday hikers no longer does.", substring = true).assertExists()
        press("Join the trek")
        assertEquals(listOf("join f Performance"), done)
    }

    @Test
    fun `an interrupted trek comes first, and then the question goes on`() {
        state = state.copy(
            current = own, joiningRoomId = "f",
            company = withFamily(familyTrek(isMine = false), TrekCompany.OneSquad("2")),
        )
        show()
        rule.onNodeWithText("First, your own trek").assertExists()
        press("Finish trek")
        press("Finish trek")
        assertEquals("a second tap does nothing", listOf("finish old"), done)
        state = state.copy(current = null, company = state.company.copy(chosen = null))
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText("Join the trek with Family?").assertExists()
        press("Join the trek")
        assertEquals("join f Performance", done.last())
    }

    @Test
    fun `an interrupted trek that goes on leads to the question too`() {
        state = state.copy(
            current = own, joiningRoomId = "f",
            company = withFamily(familyTrek(isMine = false), TrekCompany.OneSquad("2")),
        )
        show()
        press("Continue")
        assertEquals(listOf("start 2 null"), done)
        state = state.copy(isRecording = true)
        rule.waitForIdle()
        rule.onNodeWithText("Your recording goes on.", substring = true).assertExists()
    }

    @Test
    fun `a trek that is over cannot be joined`() {
        state = state.copy(joiningRoomId = "f")
        show()
        rule.onNodeWithText("This trek is over").assertExists()
        press("OK")
        rule.onNodeWithText("This trek is over").assertDoesNotExist()
        assertTrue(done.isEmpty())
    }

    @Test
    fun `an own SOS closes the question`() {
        state = state.copy(company = withFamily(familyTrek(isMine = false)), joiningRoomId = "f")
        show()
        state = state.copy(isSosActive = true)
        rule.waitForIdle()
        rule.onNodeWithText("Join the trek with Family?").assertDoesNotExist()
        assertEquals(null, state.joiningRoomId)
        assertTrue(done.isEmpty())
    }

    @Test
    fun `it waits until the squads are read`() {
        state = state.copy(company = Company(isKnown = false), joiningRoomId = "f")
        show()
        state = state.copy(company = withFamily(familyTrek(isMine = false)))
        rule.waitForIdle()
        rule.onNodeWithText("Join the trek with Family?").assertExists()
    }

    @Test
    fun `the name on the map tells how many are there, and a tap shows who`() {
        state = state.copy(
            current = own, isRecording = true, company = withFamily(familyTrek(isMine = true), withThem),
        )
        show()
        rule.onNodeWithContentDescription("Trekking with: Family. 3 on the trek. Who is on the trek")
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("Trek with Family").assertExists()
        rule.onNodeWithText("Started by Ravi", substring = true).assertExists()
        rule.onNode(hasText("Ravi") and hasText("400 m away") and hasText("On the trek")).assertExists()
        // Where Meera was long ago says nothing.
        rule.onNode(hasText("Meera") and hasText("Since", substring = true)).assertExists()
        rule.onNode(hasText("You") and hasText("1.24 km so far")).assertExists()
        rule.onNode(hasText("Sana") and hasText("Not coming")).assertExists()
        rule.onNode(hasText("Arjun") and hasText("No answer yet")).assertExists()
        rule.onNode(hasText("Dev") and hasText("Not asked") and hasText("Can still join")).assertExists()
        press("Change squad")
        rule.onNodeWithText("Who are you trekking with?").assertExists()
    }

    @Test
    fun `without news for long, the card says since when`() {
        state = state.copy(company = withFamily(familyTrek(isMine = false, silentSince = today(0, 1))))
        show()
        rule.onNodeWithText("No news since", substring = true).assertExists()
    }
}
