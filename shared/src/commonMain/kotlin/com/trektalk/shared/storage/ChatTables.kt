package com.trektalk.shared.storage

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.message.MessageId

/** What a line of a chat is. The names are saved. */
enum class ChatKind {
    Text,
    Voice,
    LiveTalk,
    Joined,
    Left,
    TrekStarted,
    TrekEnded,
    Gap,
    Photo,
    Place,
    TrekJoined,

    /** There was no news from somebody on a trek for so long that another trek could start. */
    TrekSilent,
    ;

    /** Somebody wrote or said it. The others are the quiet lines in the middle. */
    val isMessage: Boolean
        get() = this == Text || this == Voice || this == LiveTalk || this == Photo || this == Place
}

/** How far a message got. The names are saved. */
enum class ChatState {
    /** Made by somebody else, or on this phone only. */
    Here,

    /** Made before this phone had a squad key, so it is not in the outbox yet. */
    NoKey,

    /** In the outbox. If it is not there any more, it was dropped without being sent. */
    Queued,
    Stored,

    /** The server will never take it. */
    Refused,
}

/** The names are saved. */
enum class Heard { New, Playing, Heard }

/** One line of a chat. Times are in Unix seconds. */
@Entity(
    tableName = "chat_messages",
    primaryKeys = ["roomId", "senderId", "session", "seq"],
    indices = [Index("roomId", "time", "session", "seq"), Index("isRead", "roomId"), Index("deleteAt")],
)
data class ChatRow(
    val roomId: String,
    @Embedded val id: MessageId,
    val kind: ChatKind,
    val time: Long,
    val deleteAt: Long,
    val isMine: Boolean = false,
    val state: ChatState = ChatState.Here,
    val outboxId: Long? = null,
    /** When the server got it. Only for own messages. */
    val sentAt: Long? = null,
    /** The words, or the name of the person who joined or left. */
    val text: String? = null,
    @Embedded(prefix = "reply_") val replyTo: MessageId? = null,
    val lengthMillis: Int = 0,
    /** Only for a live talk. */
    val talkId: Long? = null,
    /** The loudness from 0 to 255. Null until it was worked out, and empty if that failed. */
    val bars: ByteArray? = null,
    val heard: Heard = Heard.New,
    /** It was on the screen, or there is nothing to read. */
    val isRead: Boolean = true,
    /** For everyone. */
    val isDeleted: Boolean = false,
)

/** A [ChatRow] with what other tables know about it. */
data class ChatLine(
    @Embedded val row: ChatRow,
    val isInOutbox: Boolean,
    val hasSound: Boolean,
    /** Somebody else has read it. */
    val hasReader: Boolean,
    @Embedded(prefix = "photo_") val photo: PhotoLine? = null,
    @Embedded(prefix = "place_") val place: PlaceLine? = null,
)

/** A [ChatPhotoRow] without the picture. */
data class PhotoLine(
    val width: Int, val height: Int, val bytes: Int, val storedId: String?, val isGone: Boolean, val isHere: Boolean,
)

data class PlaceLine(val latitude: Double, val longitude: Double, val accuracy: Float?)

/** A photo that is still only on the server. It must have this size, and as many [bytes]. */
data class PhotoOnServer(
    val roomId: String, @Embedded val id: MessageId, val storedId: String, val width: Int, val height: Int,
    val bytes: Int,
)

class UnsavedPhoto(@Embedded val id: MessageId, val time: Long, val isHere: Boolean)

/** A message that nobody has read on this phone. [name] is null if this phone does not know the sender. */
data class UnreadMessage(val roomId: String, @Embedded val id: MessageId, val kind: ChatKind, val name: String?)

/** Kept apart, so that opening a chat does not load it. It goes away with its message. */
@Entity(
    tableName = "chat_sounds",
    primaryKeys = ["roomId", "senderId", "session", "seq"],
    foreignKeys = [
        ForeignKey(
            entity = ChatRow::class,
            parentColumns = ["roomId", "senderId", "session", "seq"],
            childColumns = ["roomId", "senderId", "session", "seq"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
class ChatSound(val roomId: String, @Embedded val id: MessageId, val sound: ByteArray)

/** The photo of a message. It goes away with it. Questions about many photos must leave out the [jpeg]. */
@Entity(
    tableName = "chat_photos",
    primaryKeys = ["roomId", "senderId", "session", "seq"],
    foreignKeys = [
        ForeignKey(
            entity = ChatRow::class,
            parentColumns = ["roomId", "senderId", "session", "seq"],
            childColumns = ["roomId", "senderId", "session", "seq"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
class ChatPhotoRow(
    val roomId: String,
    @Embedded val id: MessageId,
    val width: Int,
    val height: Int,
    val bytes: Int,
    /** Where the server keeps it. Null for an own photo that is not there yet. */
    val storedId: String? = null,
    /** An own one that is in the gallery anyway. */
    val isFromGallery: Boolean = false,
    /** What the gallery calls the copy that the user has saved. */
    val savedAs: String? = null,
    /** The server does not have it any more, or never had the right one. */
    val isGone: Boolean = false,
    /** Null until it is loaded. The last column, so that reading the others does not touch it. */
    val jpeg: ByteArray? = null,
)

@Entity(
    tableName = "chat_places",
    primaryKeys = ["roomId", "senderId", "session", "seq"],
    foreignKeys = [
        ForeignKey(
            entity = ChatRow::class,
            parentColumns = ["roomId", "senderId", "session", "seq"],
            childColumns = ["roomId", "senderId", "session", "seq"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
class ChatPlaceRow(
    val roomId: String,
    @Embedded val id: MessageId,
    val latitude: Double,
    val longitude: Double,
    /** In metres. */
    val accuracy: Float?,
)

/** The words of a message as the search compares them. */
@Entity(
    tableName = "chat_words",
    primaryKeys = ["roomId", "senderId", "session", "seq"],
    foreignKeys = [
        ForeignKey(
            entity = ChatRow::class,
            parentColumns = ["roomId", "senderId", "session", "seq"],
            childColumns = ["roomId", "senderId", "session", "seq"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
class ChatWords(val roomId: String, @Embedded val id: MessageId, val words: String)

/**
 * The newest reaction of one person to one message, which may not have arrived yet. Kept without a [reaction] after it
 * was taken away, so that an older one cannot bring it back.
 */
@Entity(
    tableName = "chat_reactions",
    primaryKeys = ["roomId", "senderId", "session", "seq", "personId"],
    indices = [Index("savedAt")],
)
data class ChatReactionRow(
    val roomId: String,
    /** The message it belongs to. */
    @Embedded val target: MessageId,
    val personId: Long,
    val isMine: Boolean,
    val reaction: Reaction?,
    /** Decide which of two is newer. */
    val ownSession: Int,
    val ownSeq: Int,
    val time: Long,
    val savedAt: Long,
)

/** Somebody has read this phone's own message. */
@Entity(
    tableName = "chat_receipts",
    primaryKeys = ["roomId", "senderId", "session", "seq", "readerId"],
    foreignKeys = [
        ForeignKey(
            entity = ChatRow::class,
            parentColumns = ["roomId", "senderId", "session", "seq"],
            childColumns = ["roomId", "senderId", "session", "seq"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ChatReceipt(val roomId: String, @Embedded val id: MessageId, val readerId: Long)

/** A message that was deleted for everyone before it arrived here. */
@Entity(
    tableName = "chat_deletions",
    primaryKeys = ["roomId", "senderId", "session", "seq"],
    indices = [Index("savedAt")],
)
class ChatDeletion(val roomId: String, @Embedded val id: MessageId, val savedAt: Long)

/** The names of people, also after they left. */
@Entity(tableName = "chat_people", primaryKeys = ["roomId", "senderId"])
data class ChatPersonRow(
    val roomId: String,
    val senderId: Long,
    val name: String,
    /** When this phone noticed that they joined, or 0 if they were there before. */
    val joinedAt: Long = 0,
)

@Entity(tableName = "chat_rooms", primaryKeys = ["roomId"])
data class ChatRoom(
    val roomId: String,
    @ColumnInfo(defaultValue = "") val draft: String = "",
    /** The others were not told yet what was read here. */
    val isReadDue: Boolean = false,
    /** The squad was told that this phone has started a trek with it. */
    val isOnTrek: Boolean = false,
    /** From now on, a new member is somebody who joined. */
    val knowsMembers: Boolean = false,
    /** The title of a squad that has removed this phone. The chat stays until the user has chosen about its photos. */
    val leftTitle: String? = null,
)
