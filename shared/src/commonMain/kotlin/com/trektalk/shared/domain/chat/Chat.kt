package com.trektalk.shared.domain.chat

import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.squad.Portrait

const val MAX_CHAT_TEXT = 1_000
const val MAX_VOICE_MESSAGE_SECONDS = 60
const val MAX_PHOTOS_AT_ONCE = 5

/** A sent photo aims at 70,000 bytes, has at most this many, and its longer side at most [MAX_PHOTO_SIDE] dots. */
const val MAX_PHOTO_BYTES = 90_000
const val MAX_PHOTO_SIDE = 1_280

/** Every message is deleted this long after it was sent: on the server and on every phone. */
const val KEEP_CHAT_SECONDS = 15 * 24 * 60 * 60L
const val DELETE_FOR_ALL_SECONDS = 24 * 60 * 60L

/** The numbers are sent, so they must never change. */
enum class Reaction(val code: Byte) { Thumb(1), Heart(2), Smile(3), Sun(4), Flag(5), Warning(6) }

/** Who wrote something. [key] stays the same for a person in a squad and chooses the colour. */
data class ChatPerson(val key: Long, val name: String, val isMe: Boolean = false, val picture: Portrait? = null)

/** [Gone] means that the server does not have it any more. */
enum class PhotoState { NotLoaded, Loading, Here, Gone }

enum class SendState { Waiting, WaitingForAllowance, Sent, Read, Failed }

sealed interface ChatBody {
    data class Text(val text: String) : ChatBody

    /** [bars] are the loudness of the real sound from 0 to 1. [isNew] until this phone has played it. */
    data class Voice(
        val seconds: Int,
        val bars: List<Float>,
        val isLiveTalk: Boolean,
        val isNew: Boolean,
        val isMissing: Boolean = false,
    ) : ChatBody

    /** [text] may be empty. The picture itself comes from Chats.photo once the [state] is Here. */
    data class Photo(
        val text: String,
        val width: Int,
        val height: Int,
        val bytes: Int,
        val state: PhotoState,
    ) : ChatBody

    /** [accuracy] is in metres, and [text] may be empty. */
    data class Place(val text: String, val latitude: Double, val longitude: Double, val accuracy: Float?) : ChatBody

    /** Deleted for everyone. */
    data object Deleted : ChatBody
}

/** What a reply shows of its original. [body] is null if this phone does not have it. */
data class Quote(val id: MessageId, val person: ChatPerson?, val body: ChatBody?)

data class ReactionCount(val reaction: Reaction, val people: List<ChatPerson>)

sealed interface ChatEntry {
    /** Unix seconds. */
    val time: Long

    data class Message(
        val id: MessageId,
        override val time: Long,
        val person: ChatPerson,
        val body: ChatBody,
        val quote: Quote? = null,
        val reactions: List<ReactionCount> = emptyList(),
        /** Null for the messages of others. */
        val state: SendState? = null,
        val canDeleteForAll: Boolean = false,
    ) : ChatEntry

    /** A quiet line in the middle. */
    data class Event(override val time: Long, val kind: EventKind, val name: String? = null) : ChatEntry

    /**
     * An SOS that this squad got. It is one line, which changes when the person is safe. [time] is when it began, and
     * [name] is null for the own SOS.
     */
    data class Sos(
        override val time: Long,
        val roomId: String,
        val senderId: Long,
        val sosId: Long,
        val name: String?,
        /** When the last sign of it was sent. */
        val lastSign: Long = time,
        /** Null until "I am safe" has arrived. */
        val endedAt: Long? = null,
        /** The page of this SOS can be opened. */
        val canOpen: Boolean = false,
    ) : ChatEntry
}

/** [Gap] says that older messages are gone, because this phone was offline for too long. */
enum class EventKind {
    Joined,
    Left,
    TrekStarted,
    TrekJoined,
    TrekEnded,

    /** There was no news from this person on a trek after this time. */
    TrekSilent,
    Gap,
}

data class ReadBy(val read: List<ChatPerson>, val notYet: List<ChatPerson>)

/** One open chat. [entries] are in order, the oldest first. */
data class ChatContent(
    val entries: List<ChatEntry> = emptyList(),
    val firstUnread: MessageId? = null,
    val unread: Int = 0,
    val draft: String = "",
    val isKnown: Boolean = true,
    /** False while only the newest messages of a long chat are here. All of them follow at once. */
    val isWhole: Boolean = true,
)

/** What a row of the squad list shows. [last] is null while the chat is empty. */
data class ChatPreview(val roomId: String, val last: ChatEntry? = null, val unread: Int = 0)

data class ChatHit(val roomId: String, val message: ChatEntry.Message)
