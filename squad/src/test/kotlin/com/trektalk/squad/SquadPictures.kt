package com.trektalk.squad

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.InApp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.components.SheetContent
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.voice.Speaker
import com.trektalk.shared.domain.voice.TalkStatus
import com.trektalk.shared.presentation.chat.ChatListState
import com.trektalk.shared.presentation.chat.FoundMessages
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.view.components.RowOptions
import com.trektalk.squad.view.components.SheetBody
import com.trektalk.squad.view.components.SheetHead
import com.trektalk.squad.view.screens.SquadActions
import com.trektalk.squad.view.screens.SquadScreen
import org.junit.Test

class SquadPictures : Pictures() {
    private fun squad(name: String, state: SquadState, voice: VoiceState = VoiceState(), look: Look = Look.Light) =
        picture("squad-$name", look) { InApp(look) { Screen(state, voice) } }

    private val offline get() = asha.copy(squads = asha.squads.map { it.copy(link = LinkState.NoConnection) })
    private val mixed get() = asha.copy(
        squads = listOf(
            trek.copy(requests = listOf(request("Lakshmi"))), family.copy(link = LinkState.NoConnection),
            climbers.copy(link = LinkState.SquadGone), nameless.copy(link = LinkState.Connecting),
        ),
        waitingNumber = "0821",
    )

    @Test
    fun trekRunning() = squad("trek", onTrek(trekOf(isMine = true)))

    @Test
    fun trekRunningDark() = squad("trek", onTrek(trekOf(isMine = false), resting), look = Look.Dark)

    @Test
    fun trekRunningLarge() = squad("trek", onTrek(trekOf(isMine = false), resting), look = Look.LargeText)

    @Test
    fun notSetUp() = squad("not-set-up", SquadState(isSetUp = false))

    @Test
    fun none() = squad("none", SquadState())

    @Test
    fun noneDark() = squad("none", SquadState(), look = Look.Dark)

    @Test
    fun noneLarge() = squad("none", SquadState(), look = Look.LargeText)

    @Test
    fun noneSideways() = squad("none", SquadState(), look = Look.Sideways)

    @Test
    fun waiting() = squad("waiting", waiting)

    @Test
    fun waitingDark() = squad("waiting", waiting, look = Look.Dark)

    @Test
    fun waitingLarge() = squad("waiting", waiting, look = Look.LargeText)

    @Test
    fun waitingSideways() = squad("waiting", waiting, look = Look.Sideways)

    @Test
    fun list() = squad("list", asha)

    @Test
    fun listDark() = squad("list", asha, look = Look.Dark)

    @Test
    fun listLarge() = squad("list", asha, look = Look.LargeText)

    @Test
    fun listSideways() = squad("list", asha, look = Look.Sideways)

    @Test
    fun resting() = squad("resting", resting)

    @Test
    fun offline() = squad("offline", offline)

    @Test
    fun offlineLarge() = squad("offline", offline, look = Look.LargeText)

    @Test
    fun mixed() = squad("mixed", mixed)

    @Test
    fun mixedDark() = squad("mixed", mixed, look = Look.Dark)

    @Test
    fun listening() = squad("listening", asha, VoiceState(speaker = Speaker("Tenzin Wangchuk"), isBusy = true))

    @Test
    fun notSent() = squad("not-sent", asha, VoiceState(status = TalkStatus.NotSent))

    @Test
    fun notSentLarge() = squad("not-sent", asha, VoiceState(status = TalkStatus.NotSent), Look.LargeText)

    @Test
    fun recordingWaits() = picture("squad-recording-waits", Look.Light) {
        InApp(Look.Light) { Screen(asha, VoiceState(), listed.copy(recordingIn = "climbers")) }
    }

    private val nothing = listed.copy(found = FoundMessages("yeti", emptyList()))

    private fun search(name: String, look: Look, words: String, chats: ChatListState = found) {
        picture("find-$name", look) { InApp(look) { Screen(asha, VoiceState(), chats) } }
        rule.onNodeWithText("Search in chats").performClick()
        rule.onNode(hasSetTextAction()).performTextInput(words)
        save("find-$name", look)
    }

    @Test
    fun find() = search("bridge", Look.Light, "bridge")

    @Test
    fun findDark() = search("bridge", Look.Dark, "bridge")

    @Test
    fun findLarge() = search("bridge", Look.LargeText, "bridge")

    @Test
    fun findSideways() = search("bridge", Look.Sideways, "bridge")

    @Test
    fun findNothing() = search("nothing", Look.Light, "yeti", nothing)

    @Test
    fun findNothingDark() = search("nothing", Look.Dark, "yeti", nothing)

    @Test
    fun findNothingLarge() = search("nothing", Look.LargeText, "yeti", nothing)

    @Test
    fun findNothingSideways() = search("nothing", Look.Sideways, "yeti", nothing)

    @Test
    fun findHint() = search("hint", Look.Light, "")

    @Test
    fun options() = picture("sheet-options", Look.Light) {
        Box(Modifier.background(LocalPageColors.current.ground)) {
            SheetContent(null) { SheetBody({ SheetHead("Family") }) { RowOptions(family, {}, {}) } }
        }
    }

    @Test
    fun smallPhone() = picture("squad-small", Look.Light) {
        Box(Modifier.size(320.dp, 510.dp)) { Screen(asha, VoiceState()) }
    }

    @Test
    fun rightToLeft() = picture("squad-rtl", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Screen(asha, VoiceState()) }
    }
}

@Composable
internal fun SosStandIn(modifier: Modifier) =
    Box(modifier.size(TouchSize.sos, TouchSize.sosHeight).background(SosRed, CircleShape))

@Composable
private fun Screen(state: SquadState, voice: VoiceState, chats: ChatListState = listed) =
    SquadScreen(state, voice, chats, SquadActions(), sosButton = { SosStandIn(it) })
