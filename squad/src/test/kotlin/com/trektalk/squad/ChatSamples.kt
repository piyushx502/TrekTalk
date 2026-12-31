package com.trektalk.squad

import android.graphics.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.domain.chat.*
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.presentation.chat.*
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.view.components.SquadNews
import com.trektalk.squad.view.components.chat.*
import com.trektalk.squad.view.components.chat.ChatPhotos as RealChatPhotos
import com.trektalk.squad.view.components.chat.PhotoActions as RealPhotoActions
import com.trektalk.squad.view.components.photos.*
import com.trektalk.squad.view.components.photos.PlaceSearch as RealPlaceSearch
import com.trektalk.squad.view.components.talk.RecordWays
import com.trektalk.squad.view.components.talk.TalkKey
import com.trektalk.squad.view.screens.*
import com.trektalk.squad.view.screens.ChatActions as RealChatActions
import com.trektalk.squad.view.screens.ChatScreen as RealChatScreen
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers

internal val me = ChatPerson(0, "Asha", isMe = true)
internal val meera = ChatPerson("Meera".hashCode().toLong(), "Meera")
internal val ravi = ChatPerson("Ravi".hashCode().toLong(), "Ravi")
internal val tenzin = ChatPerson("Tenzin Wangchuk".hashCode().toLong(), "Tenzin Wangchuk")

/** The same clock time in every picture. */
private val noon: Long = LocalDate.now().atTime(14, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

internal fun idOf(seq: Int) = MessageId(5, 1, seq)

internal fun message(
    seq: Int, person: ChatPerson, body: ChatBody, minute: Int = seq,
    state: SendState? = if (person.isMe) SendState.Read else null,
    quote: Quote? = null, reactions: List<ReactionCount> = emptyList(),
) = ChatEntry.Message(
    idOf(seq), noon + minute * 60L, person, body, quote, reactions, state, canDeleteForAll = person.isMe,
)

internal fun text(
    seq: Int, person: ChatPerson, text: String, minute: Int = seq,
    state: SendState? = if (person.isMe) SendState.Read else null,
) = message(seq, person, ChatBody.Text(text), minute, state)

internal fun voice(seconds: Int, isLive: Boolean = false, isNew: Boolean = false, isMissing: Boolean = false) =
    ChatBody.Voice(seconds, List(30) { 0.25f + 0.7f * ((it * 7 + it * it % 11) % 10) / 10f }, isLive, isNew, isMissing)

private val water = ChatBody.Text("Water break at the big tree?")

/** As on the drawing of the chat. */
internal val entries = listOf(
    message(1, meera, water, 20),
    message(
        2, me, ChatBody.Text("Yes, five minutes"), 21, quote = Quote(idOf(1), meera, water),
        reactions = listOf(ReactionCount(Reaction.Thumb, listOf(meera, ravi))),
    ),
    message(3, ravi, voice(12, isLive = true, isNew = true), 32),
    text(4, ravi, "Path is wet after the bridge, go slowly.", 33),
    message(5, me, voice(34), 35, SendState.Sent),
)

internal fun linesOf(entries: List<ChatEntry>, newBefore: Int? = null, newCount: Int = 0) = buildList {
    add(ChatLine.Start)
    if (entries.isNotEmpty()) add(ChatLine.Day(entries[0].time))
    var above: Long? = null
    entries.forEachIndexed { i, entry ->
        if (entry is ChatEntry.Message) {
            if (newBefore != null && entry.id == idOf(newBefore)) add(ChatLine.New(newCount))
            add(ChatLine.Message(entry, isFirst = above != entry.person.key))
            above = entry.person.key
        } else if (entry is ChatEntry.Event) {
            add(ChatLine.Event(entry, "event $i"))
            above = null
        } else if (entry is ChatEntry.Sos) {
            add(ChatLine.Sos(entry))
            above = null
        }
    }
}

internal fun chatOf(entries: List<ChatEntry>, newBefore: Int? = null, unread: Int = 0) =
    ChatState(isKnown = true, linesOf(entries, newBefore, unread), entries.isEmpty(), unread)

internal val talked = chatOf(entries)

/** Everything that can go wrong or happen besides messages. */
internal val eventful = chatOf(
    listOf(
        ChatEntry.Event(noon, EventKind.Gap),
        ChatEntry.Event(noon + 60, EventKind.Joined, "Ravi"),
        ChatEntry.Event(noon + 120, EventKind.TrekStarted, null),
        message(6, tenzin, ChatBody.Deleted, 3),
        message(7, me, ChatBody.Text("At the bridge now"), 4, quote = Quote(idOf(99), null, null)),
        message(8, meera, voice(40, isMissing = true), 5),
        text(9, me, "We wait for you at the temple", 6, SendState.Waiting),
        text(10, me, "Bring the rope", 7, SendState.Failed),
        text(11, me, "And the small bag", 8, SendState.WaitingForAllowance),
    ),
)

/** [lastSign] counts from now, because the page tells how long ago it was. */
internal fun sosOf(name: String?, minute: Int = 25, over: Boolean = false, lastSign: Long = 70) = ChatEntry.Sos(
    noon + minute * 60L, "trek", 7, minute.toLong(), name, System.currentTimeMillis() / 1000 - lastSign,
    endedAt = if (over) noon + (minute + 23) * 60L else null, canOpen = !over,
)

/** An SOS between messages, one that is over, and both of the own phone. */
internal val withSos = chatOf(
    listOf(
        text(1, meera, "We are at the bridge", 20),
        sosOf("Ravi", 21, over = true),
        sosOf(null, 22, over = true),
        text(4, me, "All well again", 23),
        sosOf("Tenzin Wangchuk", 24),
        sosOf(null, 25),
        text(5, meera, "I am on my way", 26),
    ),
)

private fun preview(roomId: String, last: ChatEntry?, unread: Int = 0) = roomId to ChatPreview(roomId, last, unread)

internal val listed = ChatListState(
    mapOf(
        preview("trek", message(3, ravi, voice(12), 32), 3),
        preview("family", text(20, meera, "Are you back by six?", -55), 1),
        preview("climbers", text(21, me, "See you at the bridge", -1500)),
        preview("nameless", null),
    ),
)
internal val found = listed.copy(
    found = FoundMessages(
        "bridge",
        listOf(
            ChatHit("trek", text(4, ravi, "Path is wet after the bridge, go slowly.", 33)),
            ChatHit("climbers", text(21, me, "See you at the bridge", -1500)),
            ChatHit(
                "family",
                text(
                    22, meera,
                    "We left the car near the station, walked for an hour along the river and are now at the " +
                        "old bridge below the fort.",
                    -4400,
                ),
            ),
        ),
    ),
)

/** A landscape, because a plain area would hide how a photo is cut. */
internal fun scene(width: Int, height: Int, sky: Int = 0xFF9FC4D8.toInt()): ByteArray {
    val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(image)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    canvas.drawColor(sky)
    fun hill(color: Int, peak: Float, top: Float) {
        paint.color = color
        val path = Path().apply {
            moveTo(0f, height * 0.75f)
            lineTo(width * peak, height * top)
            lineTo(width.toFloat(), height * 0.8f)
            lineTo(width.toFloat(), height.toFloat())
            lineTo(0f, height.toFloat())
            close()
        }
        canvas.drawPath(path, paint)
    }
    hill(0xFF5E8A78.toInt(), 0.65f, 0.3f)
    hill(0xFF2F6049.toInt(), 0.25f, 0.5f)
    paint.color = 0xFFF2C14E.toInt()
    canvas.drawCircle(width * 0.8f, height * 0.2f, minOf(width, height) * 0.08f, paint)
    return ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
}

internal fun photo(text: String = "", width: Int = 1200, height: Int = 900, state: PhotoState = PhotoState.Here) =
    ChatBody.Photo(text, width, height, 68_000, state)

internal val camp = ChatBody.Place("Camp for tonight", 18.5204, 73.8567, 8f)

/** As on the drawing of a chat with photos. */
internal val withPhotos = chatOf(
    listOf(
        message(30, ravi, photo("The view from the top"), 40),
        message(31, meera, photo(state = PhotoState.NotLoaded), 41),
        message(32, ravi, camp, 42),
        message(33, me, photo(width = 720, height = 1280), 43, SendState.Waiting),
    ),
)

/** Every other state of a photo or a place. */
internal val otherPhotos = chatOf(
    listOf(
        message(34, meera, photo(state = PhotoState.Loading), 44),
        message(35, meera, photo("At the river", state = PhotoState.Gone), 45),
        message(36, me, photo("Look at this"), 46, SendState.Failed),
        message(37, me, camp.copy(text = ""), 47, SendState.WaitingForAllowance),
        message(
            38, me, ChatBody.Text("On my way"), 48, quote = Quote(idOf(32), ravi, camp),
            reactions = listOf(ReactionCount(Reaction.Thumb, listOf(meera))),
        ),
        message(39, meera, ChatBody.Text("Beautiful"), 49, quote = Quote(idOf(30), ravi, photo())),
    ),
)

/** The photo of every message, without waiting for another thread. */
internal fun scenes() = PhotoPictures(
    { if (it.seq in listOf(33)) scene(720, 1280) else scene(1200, 900) }, Dispatchers.Main.immediate,
)

internal fun toSave(seq: Int, time: Long) = PhotoToSave(idOf(seq), time, isHere = true)

// In the app, every button of a chat has to be named. A test names only those that it is about, so these have the name
// of the real ones and a default for everything else.

internal fun ChatActions(
    onSend: (String) -> Unit = {}, onDraft: (String, Boolean) -> Unit = { _, _ -> },
    onReply: (MessageId?) -> Unit = {}, onTryAgain: (MessageId) -> Unit = {},
    onReact: (MessageId, Reaction?) -> Unit = { _, _ -> }, onDeleteForMe: (MessageId) -> Unit = {},
    onDeleteForAll: (MessageId) -> Unit = {}, onPlayOrStop: (MessageId) -> Unit = {},
    onLookAt: (MessageId?) -> Unit = {}, onOnScreen: (Boolean) -> Unit = {}, onVisible: (MessageId?) -> Unit = {},
    onRecord: (Boolean) -> Unit = {}, record: RecordWays = RecordWays({}, {}, {}, {}, {}), onBack: () -> Unit = {},
    onOpen: (String) -> Unit = {}, onGone: () -> Unit = {}, onSos: (ChatEntry.Sos) -> Unit = {},
    onJoinTrek: () -> Unit = {},
) = RealChatActions(
    MessageActions(onTryAgain, onReact, onDeleteForMe, onDeleteForAll, onPlayOrStop), onSend, onDraft, onReply,
    onLookAt, onOnScreen, onVisible, onRecord, record, onBack, onOpen, onGone, onSos, onJoinTrek,
)

internal fun PhotoActions(
    pictures: PhotoPictures = PhotoPictures(),
    onSendPhotos: suspend (List<OutgoingPhoto>, String, String) -> PhotosSent =
        { _, _, _ -> PhotosSent(emptyList()) },
    onSendPlace: suspend (FoundPlace, String, String) -> PlaceSent = { _, _, _ -> PlaceSent.Sent },
    onLoad: (MessageId) -> Unit = {}, onSave: (suspend (ChatEntry.Message, String) -> Boolean?)? = null,
    findPlace: suspend () -> PlaceFinder.Result = { PlaceFinder.Result.NotFound },
) = RealPhotoActions(pictures, onSendPhotos, onSendPlace, onLoad, onSave, findPlace)

internal fun PlaceSearch(
    found: PlaceFinder.Result? = null, look: () -> Unit = {}, lookAgain: () -> Unit = {}, stop: () -> Unit = {},
) = RealPlaceSearch(found, look, lookAgain, stop)

internal fun ChatPhotos(
    actions: RealPhotoActions = PhotoActions(), saving: SaveWays = SaveWays(), search: RealPlaceSearch = PlaceSearch(),
    soon: ExpiringPhotos? = null, left: LeftChat? = null, isLeftKnown: Boolean = true,
) = RealChatPhotos(actions, saving, search, soon, left, isLeftKnown)

@Composable
internal fun ChatScreen(
    roomId: String, state: SquadState, chat: ChatState, sounds: ChatSounds, readBy: ReadBy?,
    squadActions: SquadActions, actions: RealChatActions, sosButton: @Composable (Modifier) -> Unit,
    onMessage: (String) -> Unit, talk: TalkKey? = null, at: MessageId? = null, growth: ChatGrowth = ChatGrowth(),
    news: SquadNews = remember { SquadNews() }, place: ChatPlace = rememberChatPlace(), first: ChatPart? = null,
    photos: RealChatPhotos = ChatPhotos(), drafts: ChatDrafts = chatDrafts(roomId),
) = RealChatScreen(
    ChatData(roomId, state, chat, sounds, readBy, photos, ownBattery = null, talk), actions, squadActions, news,
    ChatStart(at, first, growth), sosButton, onMessage, place, drafts,
)
