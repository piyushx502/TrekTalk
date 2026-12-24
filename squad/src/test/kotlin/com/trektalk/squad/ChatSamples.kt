package com.trektalk.squad

import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.chat.ChatPerson
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.chat.EventKind
import com.trektalk.shared.domain.chat.Quote
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReactionCount
import com.trektalk.shared.domain.chat.SendState
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.presentation.chat.ChatLine
import com.trektalk.shared.presentation.chat.ChatListState
import com.trektalk.shared.presentation.chat.ChatState
import com.trektalk.shared.presentation.chat.FoundMessages
import java.time.LocalDate
import java.time.ZoneId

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
        ChatEntry.Event(noon + 120, EventKind.TrekStarted, "Meera"),
        message(6, tenzin, ChatBody.Deleted, 3),
        message(7, me, ChatBody.Text("At the bridge now"), 4, quote = Quote(idOf(99), null, null)),
        message(8, meera, voice(40, isMissing = true), 5),
        text(9, me, "We wait for you at the temple", 6, SendState.Waiting),
        text(10, me, "Bring the rope", 7, SendState.Failed),
        text(11, me, "And the small bag", 8, SendState.WaitingForAllowance),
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
