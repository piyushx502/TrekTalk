package com.trektalk.squad

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.res.painterResource
import com.trektalk.design.InApp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Chevron
import com.trektalk.design.components.InfoRow
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.MemberCard
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.domain.voice.RecordingState
import com.trektalk.shared.domain.voice.Speaker
import com.trektalk.shared.domain.voice.TalkId
import com.trektalk.shared.domain.voice.TalkStatus
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.view.screens.SquadActions
import com.trektalk.squad.view.screens.SquadScreen
import org.junit.Test

internal val noActions = SquadActions({}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}, {})

private val now get() = System.currentTimeMillis() / 1000

internal fun member(name: String, minutesAgo: Int?, battery: Int? = 71, role: Role = Role.Member) =
    Member("room", name, name.hashCode().toLong(), name, role, battery, minutesAgo?.let { now - it * 60 })

private fun missed(name: String, id: Long, millis: Int, state: RecordingState) =
    MissedTalk("room", id, id, name, 1_780_000_000 - id * 1000, millis, state)

private val four get() = listOf(
    member("Meera", 0, 64, Role.Admin), member("Tenzin Wangchuk", 6, 18), member("Ishaan", 134, 48),
    member("Ravi", null, null),
)
private val twelve get() = four + listOf(
    member("Lakshmi Venkataraman", 3), member("Bo", 0, 100), member("Karma Dorje Sherpa Lama", 14, 9, Role.Admin),
    member("Priya", 0, 55), member("Sonam", 11, 83), member("Zoya", 60 * 24 * 3, 5), member("Arjun", 2, 90),
)
private val invite = Invite.create()
private val squad get() = SquadState(
    name = "Asha", invite = invite, link = LinkState.Connected, role = Role.Creator, members = four,
    isRecording = true,
)
private val newTalk = missed("Meera", 1, 7_300, RecordingState.New)
private val playedTalk = missed("Tenzin Wangchuk", 2, 14_800, RecordingState.Played)
private val full get() = squad.copy(
    members = twelve, missed = listOf(newTalk, playedTalk, missed("Bo", 3, 900, RecordingState.Played)),
)

private val waitingState = SquadState(name = "Asha", waitingNumber = "0821")

class SquadPictures : Pictures() {
    private fun squad(name: String, state: SquadState, voice: VoiceState = VoiceState(), look: Look = Look.Light) =
        picture("squad-$name", look) {
            InApp(look) { Screen(state, voice) }
        }

    @Test
    fun notSetUp() = squad("not-set-up", SquadState(isSetUp = false))

    @Test
    fun none() = squad("none", SquadState(name = "Asha"))

    @Test
    fun noneWithoutName() = squad("none-no-name", SquadState())

    @Test
    fun noneDark() = squad("none", SquadState(name = "Asha"), look = Look.Dark)

    @Test
    fun noneLarge() = squad("none", SquadState(name = "Asha"), look = Look.LargeText)

    @Test
    fun noneSideways() = squad("none", SquadState(name = "Asha"), look = Look.Sideways)

    @Test
    fun waiting() = squad("waiting", waitingState)

    @Test
    fun waitingLarge() = squad("waiting", waitingState, look = Look.LargeText)

    @Test
    fun waitingSideways() =
        squad("waiting", waitingState, look = Look.Sideways)

    @Test
    fun few() = squad("few", squad)

    @Test
    fun fewDark() = squad("few", squad, look = Look.Dark)

    @Test
    fun fewLarge() = squad("few", squad, look = Look.LargeText)

    @Test
    fun fewSideways() = squad("few", squad, look = Look.Sideways)

    @Test
    fun many() = squad("many", full)

    @Test
    fun manyDark() = squad("many", full, look = Look.Dark)

    @Test
    fun manyLarge() = squad("many", full, look = Look.LargeText)

    @Test
    fun manySideways() = squad("many", full, look = Look.Sideways)

    @Test
    fun nobody() = squad(
        "nobody", squad.copy(members = emptyList(), isRecording = false, link = LinkState.Connecting),
    )

    @Test
    fun suggestAdmin() = squad(
        "suggest-admin",
        squad.copy(members = listOf(member("Tenzin Wangchuk", 6)), isRecording = false, link = LinkState.NoConnection),
        VoiceState(status = TalkStatus.NotSent),
    )

    @Test
    fun gone() = squad("gone", squad.copy(link = LinkState.SquadGone))

    private val asked get() = squad.copy(
        requests = listOf(JoinRequest("1", MemberCard(ByteArray(32) { 7 }, 9, "Lakshmi Venkataraman"))),
        role = Role.Admin,
    )

    @Test
    fun request() = squad("request", asked)

    @Test
    fun requestDark() = squad("request", asked, look = Look.Dark)

    @Test
    fun requestLarge() = squad("request", asked, look = Look.LargeText)

    @Test
    fun requestSideways() = squad("request", asked, look = Look.Sideways)

    @Test
    fun ownRequest() = squad("own-request", squad.copy(waitingNumber = "0821"))

    @Test
    fun talking() = squad("talking", squad, VoiceState(secondsLeft = 9))

    @Test
    fun talkingDark() = squad("talking", squad, VoiceState(secondsLeft = 9), Look.Dark)

    @Test
    fun talkingLarge() = squad("talking", squad, VoiceState(secondsLeft = 12), Look.LargeText)

    @Test
    fun talkingSideways() = squad("talking", squad, VoiceState(secondsLeft = 12), Look.Sideways)

    @Test
    fun talkingOverMissed() = picture("squad-talking-missed", Look.Light) {
        // As on a phone, the talk begins after the deck was there.
        var voice by remember { mutableStateOf(VoiceState()) }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            voice = VoiceState(secondsLeft = 3)
        }
        Screen(full, voice)
    }

    @Test
    fun listening() = squad(
        "listening", squad, VoiceState(speaker = Speaker("Tenzin Wangchuk"), isBusy = true),
    )

    @Test
    fun sent() = squad("sent", squad.copy(missed = listOf(newTalk)), VoiceState(status = TalkStatus.Sent))

    @Test
    fun playing() = squad("playing", full, VoiceState(playing = TalkId(1, 1)))
}

@Composable
private fun Screen(state: SquadState, voice: VoiceState) = SquadScreen(
    state, voice, noActions,
    sosButton = { Box(it.size(TouchSize.sos, TouchSize.sosHeight).background(SosRed, CircleShape)) },
    emergencyContact = {
        InfoRow(
            "Emergency contact", it, "Add a phone number",
            leading = { Icon(painterResource(DesignR.drawable.ic_contact), null) }, trailing = { Chevron() },
        )
    },
)
