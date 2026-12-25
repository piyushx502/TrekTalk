package com.trektalk.squad

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.trektalk.design.InApp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.components.SheetContent
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.shared.data.chat.PhotoSaver
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.chat.ExpiringPhotos
import com.trektalk.shared.domain.chat.FoundPlace
import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.chat.PhotoState
import com.trektalk.shared.domain.chat.SendState
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.presentation.chat.ChatLine
import com.trektalk.shared.presentation.chat.ChatState
import com.trektalk.shared.presentation.chat.SavingState
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.view.components.AddToChatContent
import com.trektalk.squad.view.components.AddToChatHead
import com.trektalk.squad.view.components.ChatPhotos
import com.trektalk.squad.view.components.LeavePhotosContent
import com.trektalk.squad.view.components.LeftChatContent
import com.trektalk.squad.view.components.LocalPhotoPictures
import com.trektalk.squad.view.components.MyPlaceContent
import com.trektalk.squad.view.components.PhotoActions
import com.trektalk.squad.view.components.PhotoDraft
import com.trektalk.squad.view.components.PhotoPageContent
import com.trektalk.squad.view.components.PhotoWays
import com.trektalk.squad.view.components.PlaceHead
import com.trektalk.squad.view.components.ReadyPhoto
import com.trektalk.squad.view.components.SendPhotosPage
import com.trektalk.squad.view.components.SheetBody
import com.trektalk.squad.view.components.SheetHead
import com.trektalk.squad.view.components.SoonDeletedContent
import com.trektalk.squad.view.components.SoonDeletedHead
import com.trektalk.squad.view.screens.ChatActions
import com.trektalk.squad.view.screens.ChatScreen
import com.trektalk.squad.view.screens.ChatSounds
import com.trektalk.squad.view.screens.SquadActions
import com.trektalk.squad.view.screens.SquadScreen
import java.io.File
import org.junit.Test
import org.robolectric.shadows.ShadowLooper

private const val DAY = 24 * 60 * 60L

/** Photos and places in the chat, their pages and their sheets. */
class PhotoScreenPictures : Pictures() {
    private val here = FoundPlace(18.5204, 73.8467, 12f, 0)
    private val actions = PhotoActions(
        scenes(), onSave = { _, _ -> true }, findPlace = { PlaceFinder.Result.Found(here) },
    )

    /** Pictures are read on another thread. */
    private fun settle() = repeat(12) {
        Thread.sleep(40)
        ShadowLooper.idleMainLooper()
        rule.waitForIdle()
    }

    private fun drawn(name: String, look: Look, content: @Composable () -> Unit) {
        picture(name, look, content)
        settle()
        save(name, look)
    }

    @Composable
    private fun InChat(look: Look, content: @Composable () -> Unit) =
        Box(Modifier.padding(start = if (look == Look.Sideways) 114.dp else 0.dp, top = 24.dp)) { content() }

    private fun chat(
        name: String, look: Look, chat: ChatState = withPhotos, photos: ChatPhotos = ChatPhotos(actions),
        state: SquadState = asha,
    ) = drawn("photo-$name", look) {
        InChat(look) {
            ChatScreen(
                "trek", state, chat, ChatSounds(), null, SquadActions(), ChatActions(), { SosStandIn(it) }, {},
                photos = photos,
            )
        }
    }

    @Test
    fun chat() = chat("chat", Look.Light)

    @Test
    fun chatDark() = chat("chat", Look.Dark)

    @Test
    fun chatLarge() = chat("chat", Look.LargeText)

    @Test
    fun chatSideways() = chat("chat", Look.Sideways)

    @Test
    fun chatTop() {
        chat("chat-top", Look.Light)
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        settle()
        save("photo-chat-top", Look.Light)
    }

    @Test
    fun states() = chat("states", Look.Light, otherPhotos)

    @Test
    fun statesDark() = chat("states", Look.Dark, otherPhotos)

    @Test
    fun statesLarge() = chat("states", Look.LargeText, otherPhotos)

    private val hasLongClick = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun hold(look: Look, words: String, name: String) {
        chat(name, look, chatOf(withPhotos.lines.messages().filter { it.id.seq == if (name == "hold") 30 else 32 }))
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        settle()
        rule.onAllNodes(hasContentDescription(words, substring = true) and hasLongClick)[0]
            .performSemanticsAction(SemanticsActions.OnLongClick)
        settle()
        save("photo-$name", look)
    }

    private fun List<ChatLine>.messages(): List<ChatEntry.Message> =
        filterIsInstance<ChatLine.Message>().map { it.message }

    @Test
    fun holdPhoto() = hold(Look.Light, "Ravi: Photo", "hold")

    @Test
    fun holdPhotoSideways() = hold(Look.Sideways, "Ravi: Photo", "hold")

    @Test
    fun holdPlace() = hold(Look.Dark, "Ravi: Place", "hold-place")

    private fun page(name: String, look: Look, message: ChatEntry.Message, open: String) {
        chat(name, look, chatOf(listOf(message)))
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        settle()
        rule.onNode(hasContentDescription(open)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        save("photo-$name", look)
    }

    private fun full(look: Look) =
        page("full", look, message(30, ravi, photo("The view from the top"), 40), "Open the photo")

    @Test
    fun full() = full(Look.Light)

    @Test
    fun fullLarge() = full(Look.LargeText)

    @Test
    fun fullSideways() = full(Look.Sideways)

    @Test
    fun fullLong() = drawn("photo-full-long", Look.Light) {
        val message = message(33, ravi, photo("Long words about the way. ".repeat(38), 720, 1280), 40)
        InChat(Look.Light) {
            Box {
                CompositionLocalProvider(LocalPhotoPictures provides actions.pictures) {
                    PhotoPageContent(message, { now }, PhotoWays({ true }, {}, {}))
                }
            }
        }
    }

    private fun place(look: Look, text: String = "Camp for tonight", name: String = "place") =
        page(name, look, message(32, ravi, camp.copy(text = text, accuracy = 80f), 42), "Show it on the map")

    @Test
    fun place() = place(Look.Light)

    @Test
    fun placeDark() = place(Look.Dark)

    @Test
    fun placeLarge() = place(Look.LargeText)

    @Test
    fun placeSideways() = place(Look.Sideways)

    @Test
    fun placeLong() = place(Look.Light, "Long words about the camp. ".repeat(37), "place-long")

    private fun send(look: Look, count: Int = 4, name: String = "send", unreadable: List<Int> = emptyList()) {
        val folder = File("build/tmp/photos").apply { mkdirs() }
        val skies = listOf(0xFF9FC4D8, 0xFFE9B87A, 0xFFB8C6A0, 0xFFC7B4D6, 0xFF7FA6C9)
        val ready = List(count) {
            val file = File(folder, "$it.jpg").apply { writeBytes(scene(900, 1200, skies[it].toInt())) }
            ReadyPhoto(file.absolutePath, 900, 1200, true, it + 1)
        }
        drawn("photo-$name", look) {
            InChat(look) {
                Box {
                    SendPhotosPage(PhotoDraft(ready, unreadable = unreadable), "Sahyadri group", {}, {}, {}, {})
                    // It belongs to the chat below, and lies over every page.
                    SosStandIn(
                        Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(top = 16.dp, end = 16.dp),
                    )
                }
            }
        }
    }

    @Test
    fun send() = send(Look.Light)

    @Test
    fun sendDark() = send(Look.Dark)

    @Test
    fun sendLarge() = send(Look.LargeText)

    @Test
    fun sendSideways() = send(Look.Sideways)

    @Test
    fun sendMost() = send(Look.Light, 5, "send-most", listOf(6))

    // Sheets

    private fun sheet(name: String, look: Look, head: @Composable () -> Unit, content: @Composable () -> Unit) =
        drawn("sheet-$name", look) {
            Box(Modifier.fillMaxWidth().background(LocalPageColors.current.ground).padding(top = 31.dp)) {
                SheetContent(null) { SheetBody(head) { content() } }
            }
        }

    private fun add(look: Look) = sheet("chat-add", look, { AddToChatHead() }) { AddToChatContent({}, {}, {}) }

    @Test
    fun add() = add(Look.Light)

    @Test
    fun addDark() = add(Look.Dark)

    @Test
    fun addLarge() = add(Look.LargeText)

    private fun mine(look: Look, found: PlaceFinder.Result?, name: String = "my-place") =
        sheet(name, look, { PlaceHead(found) }) { MyPlaceContent(found, TextFieldValue(), {}, false, {}, {}, {}, {}) }

    @Test
    fun mine() = mine(Look.Light, PlaceFinder.Result.Found(here))

    @Test
    fun mineDark() = mine(Look.Dark, PlaceFinder.Result.Found(here))

    @Test
    fun mineLarge() = mine(Look.LargeText, PlaceFinder.Result.Found(here))

    @Test
    fun mineSideways() = mine(Look.Sideways, PlaceFinder.Result.Found(here))

    @Test
    fun mineLooking() = mine(Look.Light, null, "my-place-looking")

    @Test
    fun mineNotAllowed() = mine(Look.Light, PlaceFinder.Result.NotAllowed, "my-place-not-allowed")

    @Test
    fun mineNotFound() = mine(Look.Dark, PlaceFinder.Result.NotFound, "my-place-not-found")

    private val skies = listOf(0xFF9FC4D8, 0xFFE9B87A, 0xFFB8C6A0, 0xFFC7B4D6)
    private fun toSave(count: Int = 4) = List(count) { toSave(it, now + DAY - KEEP_CHAT_SECONDS) }

    /** The last one is not on this phone yet. */
    private val read: suspend (MessageId) -> ByteArray? = {
        if (it.seq == 3) null else scene(400, 300, skies[it.seq].toInt())
    }

    private fun soon(look: Look, state: SavingState = SavingState(toSave()), name: String = "soon") = sheet(
        name, look, { SoonDeletedHead(state.photos.orEmpty(), state.result, "Sahyadri group", now) },
    ) { SoonDeletedContent(state.photos.orEmpty(), state, "Sahyadri group", read, {}, {}) }

    @Test
    fun soon() = soon(Look.Light)

    @Test
    fun soonDark() = soon(Look.Dark)

    @Test
    fun soonLarge() = soon(Look.LargeText)

    @Test
    fun soonSideways() = soon(Look.Sideways)

    @Test
    fun soonPart() = soon(Look.Light, SavingState(toSave(2), result = PhotoSaver.Result(5, 2)), "soon-part")

    @Test
    fun soonDone() = soon(Look.Light, SavingState(emptyList(), result = PhotoSaver.Result(4, 0)), "soon-done")

    private fun left(look: Look) = sheet(
        "left", look,
        {
            SheetHead(
                "You are no longer in College friends",
                "This chat is deleted from your phone. Do you want to save its 9 photos first?",
            )
        },
    ) { LeftChatContent(toSave(9), SavingState(toSave(9)), "College friends", read, {}, {}) }

    @Test
    fun left() = left(Look.Light)

    @Test
    fun leftDark() = left(Look.Dark)

    @Test
    fun leftLarge() = left(Look.LargeText)

    private fun leave(look: Look) = sheet("leave-photos", look, { SheetHead("Leave Sahyadri group?") }) {
        LeavePhotosContent(
            listOf("Only somebody in the squad can let you in again."), toSave(), SavingState(toSave()),
            "Sahyadri group", read, {}, {}, {},
        )
    }

    @Test
    fun leave() = leave(Look.Light)

    @Test
    fun leaveLarge() = leave(Look.LargeText)

    private val gone = LeftChat("college", "College friends", 9)

    @Test
    fun leftChat() = chat(
        // Nothing can be loaded or sent there any more.
        "left-chat", Look.Light,
        chatOf(
            listOf(
                message(30, ravi, photo("The view from the top"), 40),
                message(31, meera, photo(state = PhotoState.Gone), 41),
                message(32, ravi, camp, 42),
                message(33, me, ChatBody.Text("On my way"), 43, SendState.Failed),
            ),
        ),
        ChatPhotos(
            actions, left = gone.copy(roomId = "trek"),
            soon = ExpiringPhotos("trek", 4, System.currentTimeMillis() / 1000 + DAY),
        ),
        asha.copy(squads = listOf(family)),
    )

    @Test
    fun soonStrip() = chat(
        "soon-strip", Look.Light, talked,
        ChatPhotos(actions, soon = ExpiringPhotos("trek", 4, System.currentTimeMillis() / 1000 + DAY)),
    )

    private fun list(look: Look) = drawn("photo-left-list", look) {
        val chats = listed.copy(
            previews = listed.previews + mapOf(
                "trek" to ChatPreview("trek", message(30, ravi, photo("The view from the top"), 40), 2),
                "family" to ChatPreview("family", message(32, meera, camp.copy(text = ""), 42), 0),
            ),
        )
        InApp(look) { SquadScreen(asha, VoiceState(), chats, SquadActions(), { SosStandIn(it) }, left = listOf(gone)) }
    }

    @Test
    fun list() = list(Look.Light)

    @Test
    fun listLarge() = list(Look.LargeText)
}
