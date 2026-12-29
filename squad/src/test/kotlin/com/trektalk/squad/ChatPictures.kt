package com.trektalk.squad

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.components.SheetContent
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.shared.data.chat.Playing
import com.trektalk.shared.data.chat.Recording
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.ChatPerson
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.chat.EventKind
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReactionCount
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.presentation.chat.ChatState
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.view.components.ChatGrowth
import com.trektalk.squad.view.components.ChatTrekContent
import com.trektalk.squad.view.components.DeleteContent
import com.trektalk.squad.view.components.Me
import com.trektalk.squad.view.components.MicrophoneContent
import com.trektalk.squad.view.components.ReactionsContent
import com.trektalk.squad.view.components.ReadContent
import com.trektalk.squad.view.components.SheetBody
import com.trektalk.squad.view.components.SheetHead
import com.trektalk.squad.view.components.SquadRow
import com.trektalk.squad.view.components.TalkKey
import com.trektalk.squad.view.components.TalkLook
import com.trektalk.squad.view.screens.ChatActions
import com.trektalk.squad.view.screens.ChatScreen
import com.trektalk.squad.view.screens.ChatSounds
import com.trektalk.squad.view.screens.SquadActions
import com.trektalk.squad.view.screens.SquadScreen
import org.junit.Test

private val Ready = TalkKey(TalkLook.Ready, "Hold to talk", null, {}, {}, {})

/** The room of a chat in the app: the tabs are gone, and only the bars of the phone are left. */
@Composable
private fun Around(look: Look, content: @Composable () -> Unit) =
    Box(Modifier.padding(start = if (look == Look.Sideways) 114.dp else 0.dp, top = 24.dp)) { content() }

class ChatPictures : Pictures() {
    private fun chat(
        name: String, look: Look = Look.Light, chat: ChatState = talked, state: SquadState = asha,
        sounds: ChatSounds = ChatSounds(), roomId: String = "trek", talk: TalkKey? = Ready, readBy: ReadBy? = null,
    ) = picture("chat-$name", look) {
        Around(look) {
            ChatScreen(
                roomId, state, chat, sounds, readBy, SquadActions(), ChatActions(), { SosStandIn(it) }, {}, talk,
            )
        }
    }

    @Test
    fun chat() = chat("main", sounds = ChatSounds(playing = { Playing("trek", idOf(3), 0.4f) }))

    private val trekLines = chatOf(
        listOf(
            text(1, meera, "I have the lunch with me"),
            ChatEntry.Event(now - 3_600, EventKind.TrekStarted, "Meera"),
            ChatEntry.Event(now - 3_360, EventKind.TrekJoined, "Ishaan"),
            ChatEntry.Event(now - 3_300, EventKind.TrekJoined, null),
            ChatEntry.Event(now - 3_000, EventKind.TrekEnded, "Ishaan"),
            ChatEntry.Event(now - 2_900, EventKind.TrekSilent, "Ravi"),
        ),
    )
    private val toJoin get() = onTrek(trekOf(isMine = false), resting)

    @Test
    fun trek() = chat("trek", chat = trekLines, state = toJoin, talk = null)

    @Test
    fun trekDark() = chat("trek", Look.Dark, trekLines, toJoin, talk = null)

    @Test
    fun trekLarge() = chat("trek", Look.LargeText, trekLines, toJoin, talk = null)

    @Test
    fun trekSideways() = chat("trek", Look.Sideways, trekLines, toJoin, talk = null)

    @Test
    fun trekOwn() = chat("trek-own", chat = trekLines, state = onTrek(trekOf(isMine = true)))

    @Test
    fun trekSilent() = chat(
        "trek-silent", chat = trekLines, state = onTrek(trekOf(isMine = false, silentSince = now - 9_000), resting),
        talk = null,
    )

    private fun trekSheet(look: Look, isMine: Boolean) = picture("sheet-trek", look) {
        Box(Modifier.fillMaxWidth().background(LocalPageColors.current.ground).padding(top = 31.dp)) {
            SheetContent("Trek with Sahyadri group") {
                ChatTrekContent(trek, trekOf(isMine), Me("Asha"), {}, {})
            }
        }
    }

    @Test
    fun trekSheet() = trekSheet(Look.Light, isMine = false)

    @Test
    fun trekSheetDark() = trekSheet(Look.Dark, isMine = true)

    @Test
    fun trekSheetLarge() = trekSheet(Look.LargeText, isMine = false)

    @Test
    fun chatDark() = chat("main", Look.Dark, sounds = ChatSounds(playing = { Playing("trek", idOf(3), 0.4f) }))

    @Test
    fun chatLarge() = chat("main", Look.LargeText)

    @Test
    fun chatSideways() = chat("main", Look.Sideways)

    @Test
    fun rightToLeft() = picture("chat-rtl", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Around(Look.Light) {
                ChatScreen(
                    "trek", asha, talked, ChatSounds(playing = { Playing("trek", idOf(5), 0.4f) }), null,
                    SquadActions(), ChatActions(), { SosStandIn(it) }, {}, Ready,
                )
            }
        }
    }

    @Test
    fun smallPhone() = picture("chat-small", Look.Light) {
        Box(Modifier.size(320.dp, 510.dp)) {
            ChatScreen(
                "trek", asha, talked, ChatSounds(), null, SquadActions(), ChatActions(), { SosStandIn(it) }, {}, Ready,
            )
        }
    }

    private val asked get() = asha.copy(squads = listOf(trek.copy(requests = listOf(request("Lakshmi"))), climbers))

    @Test
    fun events() = chat("events", chat = eventful, state = asked, sounds = ChatSounds(waitingIn = "climbers"))

    @Test
    fun eventsDark() = chat("events", Look.Dark, eventful)

    @Test
    fun eventsLarge() = chat("events", Look.LargeText, eventful)

    @Test
    fun sos() = chat("sos", chat = withSos)

    @Test
    fun sosDark() = chat("sos", Look.Dark, withSos)

    @Test
    fun sosLarge() = chat("sos", Look.LargeText, withSos)

    @Test
    fun sosSideways() = chat("sos", Look.Sideways, withSos)

    private fun sosRows(look: Look) = picture("squad-row-sos", look) {
        Column(Modifier.fillMaxWidth().background(LocalPageColors.current.ground)) {
            for (last in listOf(sosOf("Ravi"), sosOf("Ravi", over = true), sosOf(null))) {
                SquadRow(family, ChatPreview("family", last), false, false, { now }, hasLine = true)
            }
        }
    }

    @Test
    fun sosRows() = sosRows(Look.Light)

    @Test
    fun sosRowsDark() = sosRows(Look.Dark)

    private val many get() = chatOf(
        List(24) {
            val person = when {
                it % 5 == 0 -> me
                it % 3 == 0 -> ravi
                else -> meera
            }
            text(it + 1, person, "Message $it on the way")
        },
        newBefore = 20, unread = 5,
    )

    @Test
    fun unread() = chat("unread", chat = many)

    @Test
    fun older() {
        chat("older", chat = many)
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        save("chat-older", Look.Light)
    }

    private val alone get() = asha.copy(squads = listOf(nameless))

    @Test
    fun empty() = chat("empty", chat = chatOf(emptyList()), state = alone, roomId = "nameless", talk = null)

    @Test
    fun emptyDark() =
        chat("empty", Look.Dark, chatOf(emptyList()), state = alone, roomId = "nameless", talk = null)

    @Test
    fun emptyLarge() =
        chat("empty", Look.LargeText, chatOf(emptyList()), state = alone, roomId = "nameless", talk = null)

    @Test
    fun emptySideways() =
        chat("empty", Look.Sideways, chatOf(emptyList()), state = alone, roomId = "nameless", talk = null)

    @Test
    fun gone() = chat(
        "gone", state = asha.copy(squads = listOf(trek.copy(link = LinkState.SquadGone))), talk = null,
    )

    private fun write(look: Look, text: String, name: String = "write") {
        chat(name, look, talked.copy(reply = entries[0]))
        rule.onNode(hasSetTextAction()).performTextInput(text)
        save("chat-$name", look)
    }

    @Test
    fun write() = write(Look.Light, "Good, I will wait there")

    @Test
    fun writeDark() = write(Look.Dark, "Good, I will wait there")

    @Test
    fun writeLarge() = write(Look.LargeText, "Good, I will wait there")

    @Test
    fun writeSideways() = write(Look.Sideways, "Good, I will wait there")

    @Test
    fun writeLong() = write(Look.Light, "Long words. ".repeat(80), "write-long")

    private fun record(look: Look, recording: Recording, name: String = "record") =
        chat(name, look, sounds = ChatSounds(recording = { recording }))

    private val locked = Recording("trek", 18, 0.6f, isLocked = true, isStopped = false)

    @Test
    fun record() = record(Look.Light, locked)

    @Test
    fun recordDark() = record(Look.Dark, locked)

    @Test
    fun recordLarge() = record(Look.LargeText, locked)

    @Test
    fun recordSideways() = record(Look.Sideways, locked)

    @Test
    fun recorded() = record(Look.Light, locked.copy(isStopped = true), "recorded")

    @Test
    fun recordHeld() = record(Look.Light, locked.copy(isLocked = false), "record-held")

    @Test
    fun recordHeldLarge() = record(Look.LargeText, locked.copy(isLocked = false), "record-held")

    private val read = ReadBy(listOf(meera, ravi), listOf(tenzin, ChatPerson(77, "Meera")))

    private val hasLongClick = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun hold(look: Look, words: String = "Yes, five minutes", name: String = "hold") {
        chat(name, look, readBy = read)
        rule.onNode(hasContentDescription(words, substring = true) and hasLongClick)
            .performSemanticsAction(SemanticsActions.OnLongClick)
        rule.waitForIdle()
        save("chat-$name", look)
    }

    @Test
    fun hold() = hold(Look.Light)

    @Test
    fun holdDark() = hold(Look.Dark)

    @Test
    fun holdLarge() = hold(Look.LargeText)

    @Test
    fun holdSideways() = hold(Look.Sideways, "34 seconds")

    @Test
    fun holdVoice() = hold(Look.Light, "Live talk", "hold-voice")

    private fun sheet(name: String, look: Look, title: String, content: @Composable () -> Unit) =
        picture("sheet-$name", look) {
            Box(Modifier.fillMaxWidth().background(LocalPageColors.current.ground).padding(top = 31.dp)) {
                SheetContent(null) { SheetBody({ SheetHead(title) }) { content() } }
            }
        }

    private fun read(look: Look) =
        sheet("read", look, "Your message, 14:21") { ReadContent(read, trek.members) { now } }

    @Test
    fun read() = read(Look.Light)

    @Test
    fun readDark() = read(Look.Dark)

    @Test
    fun readLarge() = read(Look.LargeText)

    @Test
    fun reactions() = sheet("reactions", Look.Light, "Reactions") {
        ReactionsContent(listOf(ReactionCount(Reaction.Thumb, listOf(meera, me)))) {}
    }

    @Test
    fun delete() = sheet("delete", Look.Light, "Delete this message for everyone?") {
        DeleteContent(entries[1], isForAll = true, {}, {})
    }

    @Test
    fun microphone() = microphone(Look.Light)

    @Test
    fun microphoneDark() = microphone(Look.Dark)

    @Test
    fun microphoneLarge() = microphone(Look.LargeText)

    @Test
    fun microphoneRefused() = microphone(Look.Light, isRefused = true)

    private fun microphone(look: Look, isRefused: Boolean = false) =
        picture(if (isRefused) "sheet-microphone-refused" else "sheet-microphone", look) {
            Box(Modifier.fillMaxWidth().background(LocalPageColors.current.ground).padding(top = 31.dp)) {
                SheetContent("Allow the microphone?") { MicrophoneContent(isRefused, {}, {}) }
            }
        }

    /** Half way between the row and the page. */
    @Test
    fun growing() = picture("chat-growing", Look.Light) {
        Around(Look.Light) {
            Box(Modifier.fillMaxSize()) {
                SquadScreen(asha, VoiceState(), listed, SquadActions(), { SosStandIn(it) })
                val density = LocalDensity.current.density
                val from = Rect(0f, 226 * density, 411 * density, 306 * density)
                ChatScreen(
                    "family", asha, talked, ChatSounds(), null, SquadActions(), ChatActions(), { SosStandIn(it) }, {},
                    growth = ChatGrowth(from, { 0.45f }, ground = { Color.Transparent }) {
                        SquadRow(family, listed.previews["family"], false, false, { now })
                    },
                )
            }
        }
    }
}
