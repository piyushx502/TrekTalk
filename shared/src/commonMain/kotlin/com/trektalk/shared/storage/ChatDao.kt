package com.trektalk.shared.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.trektalk.shared.domain.chat.ExpiringPhotos
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.message.MessageId
import kotlinx.coroutines.flow.Flow

private const val LINES =
    "SELECT m.*, EXISTS (SELECT 1 FROM outbox o WHERE o.id = m.outboxId) AS isInOutbox, " +
        "EXISTS (SELECT 1 FROM chat_sounds s WHERE s.roomId = m.roomId AND s.senderId = m.senderId " +
        "AND s.session = m.session AND s.seq = m.seq) AS hasSound, " +
        "EXISTS (SELECT 1 FROM chat_receipts r WHERE r.roomId = m.roomId AND r.senderId = m.senderId " +
        "AND r.session = m.session AND r.seq = m.seq) AS hasReader, " +
        "p.width AS photo_width, p.height AS photo_height, p.bytes AS photo_bytes, p.storedId AS photo_storedId, " +
        "p.isGone AS photo_isGone, CASE WHEN p.width IS NOT NULL THEN p.jpeg IS NOT NULL END AS photo_isHere, " +
        "l.latitude AS place_latitude, l.longitude AS place_longitude, l.accuracy AS place_accuracy " +
        "FROM chat_messages m LEFT JOIN chat_photos p ON p.roomId = m.roomId AND p.senderId = m.senderId " +
        "AND p.session = m.session AND p.seq = m.seq LEFT JOIN chat_places l ON l.roomId = m.roomId " +
        "AND l.senderId = m.senderId AND l.session = m.session AND l.seq = m.seq "

private const val PHOTOS =
    "FROM chat_photos p JOIN chat_messages m ON m.roomId = p.roomId AND m.senderId = p.senderId " +
        "AND m.session = p.session AND m.seq = p.seq "

private const val NOT_LOADED = "p.jpeg IS NULL AND p.isGone = 0 AND p.storedId IS NOT NULL AND m.deleteAt > :now"

/** See [PhotoOnServer]. */
private const val ON_SERVER = "SELECT p.roomId, p.senderId, p.session, p.seq, p.storedId, p.width, p.height, p.bytes " +
    "$PHOTOS WHERE $NOT_LOADED"

/** Squads that have removed this phone. */
private const val LEFT = "(SELECT roomId FROM chat_rooms WHERE leftTitle IS NOT NULL)"

/** What the user would lose. From a squad that has removed this phone, nothing can be loaded any more. */
private const val UNSAVED =
    "$PHOTOS WHERE p.savedAs IS NULL AND p.isGone = 0 AND NOT (m.isMine = 1 AND p.isFromGallery = 1) " +
        "AND m.deleteAt > :now AND (p.jpeg IS NOT NULL OR p.roomId NOT IN $LEFT)"

/** The same for squads that were deleted. The user has not left them yet, so the database does not know it. */
private const val NOT_LOST = "AND (p.jpeg IS NOT NULL OR p.roomId NOT IN (:gone))"

/** One message. */
private const val THIS = "roomId = :roomId AND senderId = :senderId AND session = :session AND seq = :seq"

/** Not after the message at this place. The order of a chat is by time, then session, then counter. */
private const val UP_TO =
    "(time < :time OR (time = :time AND (session < :session OR (session = :session AND seq <= :seq))))"

/** What became of a live talk, as the chat calls it. */
private const val TALK_HEARD =
    "CASE (SELECT v.state FROM voice_messages v WHERE v.roomId = chat_messages.roomId " +
        "AND v.senderId = chat_messages.senderId AND v.talkId = chat_messages.talkId) " +
        "WHEN 'Heard' THEN 'Heard' WHEN 'Played' THEN 'Heard' WHEN 'Arriving' THEN 'Playing' ELSE 'New' END"

/** Functions that do not return a Flow block. */
@Dao
interface ChatDao {
    // Messages

    /** Returns -1 and does nothing if it is already there. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun add(row: ChatRow): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun add(sound: ChatSound)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun add(words: ChatWords)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun add(photo: ChatPhotoRow)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun add(place: ChatPlaceRow)

    @Query("SELECT * FROM chat_messages WHERE $THIS")
    fun find(roomId: String, senderId: Long, session: Int, seq: Int): ChatRow?
    fun find(roomId: String, id: MessageId) = find(roomId, id.senderId, id.session, id.seq)

    @Query("SELECT * FROM chat_messages WHERE roomId = :roomId AND kind = :kind")
    fun ofKind(roomId: String, kind: ChatKind): List<ChatRow>

    /** What was sent from one draft. */
    @Query("SELECT * FROM chat_messages WHERE roomId = :roomId AND senderId = :senderId AND session = :session")
    fun ofSession(roomId: String, senderId: Long, session: Int): List<ChatRow>

    @Query("$LINES WHERE m.roomId = :roomId AND m.senderId = :senderId AND m.session = :session AND m.seq = :seq")
    fun line(roomId: String, senderId: Long, session: Int, seq: Int): ChatLine?
    fun line(roomId: String, id: MessageId) = line(roomId, id.senderId, id.session, id.seq)

    @Query("$LINES WHERE m.roomId = :roomId AND m.deleteAt > :now ORDER BY m.time, m.session, m.seq")
    fun lines(roomId: String, now: Long): List<ChatLine>

    /** The newest first. */
    @Query(
        "$LINES WHERE m.roomId = :roomId AND m.deleteAt > :now " +
            "ORDER BY m.time DESC, m.session DESC, m.seq DESC LIMIT :most",
    )
    fun newestLines(roomId: String, now: Long, most: Int): List<ChatLine>

    @Query("SELECT COUNT(*) FROM chat_messages WHERE roomId = :roomId AND deleteAt > :now")
    fun count(roomId: String, now: Long): Int

    @Query("SELECT COUNT(*) FROM chat_messages WHERE isRead = 0 AND roomId = :roomId AND deleteAt > :now")
    fun countUnread(roomId: String, now: Long): Int

    @Query("SELECT sound FROM chat_sounds WHERE $THIS")
    fun sound(roomId: String, senderId: Long, session: Int, seq: Int): ByteArray?
    fun sound(roomId: String, id: MessageId) = sound(roomId, id.senderId, id.session, id.seq)

    /** Every word must be in it. An empty one always is. The newest first. */
    @Query(
        "$LINES JOIN chat_words w ON w.roomId = m.roomId AND w.senderId = m.senderId AND w.session = m.session " +
            "AND w.seq = m.seq WHERE instr(w.words, :first) > 0 AND instr(w.words, :second) > 0 " +
            "AND instr(w.words, :third) > 0 AND m.deleteAt > :now AND m.roomId NOT IN $LEFT " +
            "ORDER BY m.time DESC, m.session DESC, m.seq DESC LIMIT :most",
    )
    fun search(first: String, second: String, third: String, now: Long, most: Int): List<ChatLine>

    @Query("DELETE FROM chat_messages WHERE $THIS")
    fun delete(roomId: String, senderId: Long, session: Int, seq: Int)
    fun delete(roomId: String, id: MessageId) = delete(roomId, id.senderId, id.session, id.seq)

    @Query("DELETE FROM chat_sounds WHERE $THIS")
    fun deleteSound(roomId: String, senderId: Long, session: Int, seq: Int)

    @Query("DELETE FROM chat_words WHERE $THIS")
    fun deleteWords(roomId: String, senderId: Long, session: Int, seq: Int)

    @Query("DELETE FROM chat_photos WHERE $THIS")
    fun deletePhoto(roomId: String, senderId: Long, session: Int, seq: Int)

    @Query("DELETE FROM chat_places WHERE $THIS")
    fun deletePlace(roomId: String, senderId: Long, session: Int, seq: Int)

    @Query(
        "UPDATE chat_messages SET isDeleted = 1, isRead = 1, text = NULL, bars = NULL, reply_senderId = NULL, " +
            "reply_session = NULL, reply_seq = NULL WHERE $THIS",
    )
    fun markDeleted(roomId: String, senderId: Long, session: Int, seq: Int)

    /** The place stays, but nothing of the message. */
    @Transaction
    fun empty(roomId: String, id: MessageId) {
        markDeleted(roomId, id.senderId, id.session, id.seq)
        deleteSound(roomId, id.senderId, id.session, id.seq)
        deleteWords(roomId, id.senderId, id.session, id.seq)
        deletePhoto(roomId, id.senderId, id.session, id.seq)
        deletePlace(roomId, id.senderId, id.session, id.seq)
        deleteReactions(roomId, id.senderId, id.session, id.seq)
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun add(deletion: ChatDeletion)

    @Query("SELECT EXISTS (SELECT 1 FROM chat_deletions WHERE $THIS)")
    fun isDeletedEarly(roomId: String, senderId: Long, session: Int, seq: Int): Boolean
    fun isDeletedEarly(roomId: String, id: MessageId) = isDeletedEarly(roomId, id.senderId, id.session, id.seq)

    // Sending

    @Query("UPDATE chat_messages SET state = 'Queued', outboxId = :outboxId WHERE $THIS")
    fun setQueued(roomId: String, senderId: Long, session: Int, seq: Int, outboxId: Long)
    fun setQueued(roomId: String, id: MessageId, outboxId: Long) =
        setQueued(roomId, id.senderId, id.session, id.seq, outboxId)

    @Query(
        "UPDATE chat_messages SET state = :state, sentAt = :sentAt " +
            "WHERE roomId = :roomId AND outboxId = :outboxId AND state = 'Queued'",
    )
    fun setSent(roomId: String, outboxId: Long, state: ChatState, sentAt: Long?)

    @Query("SELECT * FROM chat_messages WHERE state = 'NoKey' AND roomId = :roomId ORDER BY time, session, seq")
    fun withoutKey(roomId: String): List<ChatRow>

    // Photos

    @Query("SELECT jpeg FROM chat_photos WHERE $THIS")
    fun photo(roomId: String, senderId: Long, session: Int, seq: Int): ByteArray?
    fun photo(roomId: String, id: MessageId) = photo(roomId, id.senderId, id.session, id.seq)

    /** The own photo whose data is this message of the outbox. Null if the user has taken it back. */
    @Query(
        "SELECT * FROM chat_messages WHERE roomId = :roomId AND outboxId = :outboxId AND state = 'Queued' " +
            "AND kind = 'Photo' AND isDeleted = 0",
    )
    fun photoInOutbox(roomId: String, outboxId: Long): ChatRow?

    @Query("UPDATE chat_photos SET storedId = :storedId WHERE $THIS")
    fun setStoredId(roomId: String, senderId: Long, session: Int, seq: Int, storedId: String)
    fun setStoredId(roomId: String, id: MessageId, storedId: String) =
        setStoredId(roomId, id.senderId, id.session, id.seq, storedId)

    /** The newest first. */
    @Query(
        "$ON_SERVER ORDER BY m.time DESC, m.session DESC, m.seq DESC",
    )
    fun photosToLoad(now: Long): List<PhotoOnServer>

    @Query(
        "$ON_SERVER AND p.roomId = :roomId AND p.senderId = :senderId AND p.session = :session AND p.seq = :seq",
    )
    fun photoToLoad(roomId: String, senderId: Long, session: Int, seq: Int, now: Long): PhotoOnServer?
    fun photoToLoad(roomId: String, id: MessageId, now: Long) =
        photoToLoad(roomId, id.senderId, id.session, id.seq, now)

    /** Does nothing if the message was deleted while it was loading. */
    @Query("UPDATE chat_photos SET jpeg = :jpeg WHERE $THIS")
    fun setJpeg(roomId: String, senderId: Long, session: Int, seq: Int, jpeg: ByteArray)
    fun setJpeg(roomId: String, id: MessageId, jpeg: ByteArray) =
        setJpeg(roomId, id.senderId, id.session, id.seq, jpeg)

    @Query("UPDATE chat_photos SET isGone = 1 WHERE $THIS AND jpeg IS NULL")
    fun setGone(roomId: String, senderId: Long, session: Int, seq: Int)
    fun setGone(roomId: String, id: MessageId) = setGone(roomId, id.senderId, id.session, id.seq)

    @Query("UPDATE chat_photos SET savedAs = :savedAs WHERE $THIS")
    fun setSavedAs(roomId: String, senderId: Long, session: Int, seq: Int, savedAs: String)
    fun setSavedAs(roomId: String, id: MessageId, savedAs: String) =
        setSavedAs(roomId, id.senderId, id.session, id.seq, savedAs)

    @Query("SELECT savedAs FROM chat_photos WHERE $THIS")
    fun savedAs(roomId: String, senderId: Long, session: Int, seq: Int): String?
    fun savedAs(roomId: String, id: MessageId) = savedAs(roomId, id.senderId, id.session, id.seq)

    @Query(
        "SELECT p.senderId, p.session, p.seq, m.time, p.jpeg IS NOT NULL AS isHere $UNSAVED $NOT_LOST " +
            "AND p.roomId = :roomId ORDER BY m.time, m.session, m.seq",
    )
    fun unsavedPhotos(roomId: String, now: Long, gone: Set<String>): List<UnsavedPhoto>

    @Query(
        "SELECT p.roomId, COUNT(*) AS count, MIN(m.deleteAt) AS deleteAt, SUM(m.deleteAt < :tomorrow) AS today " +
            "$UNSAVED $NOT_LOST AND m.deleteAt < :until GROUP BY p.roomId ORDER BY MIN(m.deleteAt), p.roomId",
    )
    fun expiringPhotos(now: Long, tomorrow: Long, until: Long, gone: Set<String>): List<ExpiringPhotos>

    // Squads that have removed this phone

    @Query("SELECT COUNT(*) $UNSAVED AND p.roomId = :roomId AND p.jpeg IS NOT NULL")
    fun countUnsavedHere(roomId: String, now: Long): Int

    /** The chat can still be read, but nothing in it is news, and nothing leaves this phone any more. */
    @Transaction
    fun keepLeft(roomId: String, title: String) {
        addRoom(ChatRoom(roomId))
        setLeft(roomId, title)
        deleteTrekNotes(roomId)
        readAll(roomId)
        stopSending(roomId)
    }

    @Query(
        "UPDATE chat_rooms SET leftTitle = :title, draft = '', isReadDue = 0, isOnTrek = 0, knowsMembers = 0 " +
            "WHERE roomId = :roomId",
    )
    fun setLeft(roomId: String, title: String)

    @Query("UPDATE chat_messages SET isRead = 1 WHERE roomId = :roomId AND isRead = 0")
    fun readAll(roomId: String)

    @Query("UPDATE chat_messages SET state = 'Refused' WHERE roomId = :roomId AND state IN ('NoKey', 'Queued')")
    fun stopSending(roomId: String)

    /** The phone is in this squad again. */
    @Query("UPDATE chat_rooms SET leftTitle = NULL WHERE roomId = :roomId")
    fun setJoined(roomId: String)

    @Query("SELECT roomId FROM chat_rooms WHERE leftTitle IS NOT NULL")
    fun leftRooms(): List<String>

    @Query("SELECT EXISTS (SELECT 1 FROM chat_rooms WHERE roomId = :roomId AND leftTitle IS NOT NULL)")
    fun observeIsLeft(roomId: String): Flow<Boolean>

    @Query(
        "SELECT r.roomId, r.leftTitle AS title, (SELECT COUNT(*) $UNSAVED AND p.roomId = r.roomId) AS photos " +
            "FROM chat_rooms r WHERE r.leftTitle IS NOT NULL ORDER BY r.roomId",
    )
    fun leftChats(now: Long): List<LeftChat>

    /** Everything in them is over 15 days old, so there is nothing to choose any more. */
    @Query(
        "SELECT roomId FROM chat_rooms WHERE leftTitle IS NOT NULL " +
            "AND roomId NOT IN (SELECT roomId FROM chat_messages)",
    )
    fun emptyLeftRooms(): List<String>

    // Sound

    @Query("SELECT * FROM chat_messages WHERE kind IN ('Voice', 'LiveTalk') AND bars IS NULL AND isDeleted = 0 LIMIT 1")
    fun withoutBars(): ChatRow?

    @Query("UPDATE chat_messages SET bars = :bars WHERE $THIS AND isDeleted = 0")
    fun setBars(roomId: String, senderId: Long, session: Int, seq: Int, bars: ByteArray)
    fun setBars(roomId: String, id: MessageId, bars: ByteArray) =
        setBars(roomId, id.senderId, id.session, id.seq, bars)

    @Query("UPDATE chat_messages SET heard = 'Heard' WHERE $THIS")
    fun setHeard(roomId: String, senderId: Long, session: Int, seq: Int)
    fun setHeard(roomId: String, id: MessageId) = setHeard(roomId, id.senderId, id.session, id.seq)

    /**
     * Takes over what became of the live talks, before [VoiceMessage] is deleted after 24 hours. Leaves out those that
     * stay the same, because every row that is written makes the open chat read all its messages again.
     */
    @Query(
        "UPDATE chat_messages SET heard = $TALK_HEARD " +
            "WHERE kind = 'LiveTalk' AND isMine = 0 AND heard != 'Heard' AND heard != $TALK_HEARD",
    )
    fun takeOverHeard()

    @Query(
        "SELECT EXISTS (SELECT 1 FROM chat_messages " +
            "WHERE roomId = :roomId AND senderId = :senderId AND talkId = :talkId)",
    )
    fun hasTalk(roomId: String, senderId: Long, talkId: Long): Boolean

    // Reactions

    @Query("SELECT * FROM chat_reactions WHERE $THIS AND personId = :personId")
    fun reaction(roomId: String, senderId: Long, session: Int, seq: Int, personId: Long): ChatReactionRow?
    fun reaction(roomId: String, target: MessageId, personId: Long) =
        reaction(roomId, target.senderId, target.session, target.seq, personId)

    @Upsert
    fun save(reaction: ChatReactionRow)

    @Query("SELECT * FROM chat_reactions WHERE roomId = :roomId AND reaction IS NOT NULL ORDER BY time, personId")
    fun reactions(roomId: String): List<ChatReactionRow>

    @Query("SELECT * FROM chat_reactions WHERE $THIS AND reaction IS NOT NULL ORDER BY time, personId")
    fun reactions(roomId: String, senderId: Long, session: Int, seq: Int): List<ChatReactionRow>

    @Query("DELETE FROM chat_reactions WHERE $THIS")
    fun deleteReactions(roomId: String, senderId: Long, session: Int, seq: Int)

    // Reading

    /** Returns how many became read. */
    @Query("UPDATE chat_messages SET isRead = 1 WHERE roomId = :roomId AND isRead = 0 AND $UP_TO")
    fun markRead(roomId: String, time: Long, session: Int, seq: Int): Int

    @Query("SELECT * FROM chat_messages WHERE roomId = :roomId AND isRead = 0 ORDER BY time, session, seq LIMIT 1")
    fun firstUnread(roomId: String): ChatRow?

    /** What others wrote or recorded and nobody has read here. Live talks are not among it. */
    @Query(
        "SELECT m.roomId, m.senderId, m.session, m.seq, m.kind, COALESCE(" +
            "(SELECT p.name FROM members p WHERE p.roomId = m.roomId AND p.senderId = m.senderId LIMIT 1), " +
            "(SELECT q.name FROM chat_people q WHERE q.roomId = m.roomId AND q.senderId = m.senderId)) AS name " +
            "FROM chat_messages m WHERE m.isRead = 0 AND m.isMine = 0 AND m.isDeleted = 0 " +
            "AND m.kind IN ('Text', 'Voice', 'Photo', 'Place') ORDER BY m.time, m.session, m.seq",
    )
    fun observeUnread(): Flow<List<UnreadMessage>>

    /** The newest message of somebody else up to this place. */
    @Query(
        "SELECT * FROM chat_messages WHERE roomId = :roomId AND isRead = 1 AND isMine = 0 " +
            "AND kind IN ('Text', 'Voice', 'LiveTalk', 'Photo', 'Place') AND $UP_TO " +
            "ORDER BY time DESC, session DESC, seq DESC LIMIT 1",
    )
    fun lastReadUpTo(roomId: String, time: Long, session: Int, seq: Int): ChatRow?

    /**
     * Somebody has read everything up to this place. That can only be what the server had by then: a message that
     * waited for a signal may be older than others which were read before it arrived. As long as the outbox has the
     * data of a photo (17), nobody has heard of the photo.
     */
    @Query(
        "INSERT OR IGNORE INTO chat_receipts (roomId, senderId, session, seq, readerId) " +
            "SELECT roomId, senderId, session, seq, :readerId FROM chat_messages m " +
            "WHERE roomId = :roomId AND isMine = 1 " +
            "AND kind IN ('Text', 'Voice', 'LiveTalk', 'Photo', 'Place') AND $UP_TO " +
            "AND ((state = 'Stored' AND sentAt <= :storedBy) OR (:isLive AND state = 'Queued' " +
            "AND EXISTS (SELECT 1 FROM outbox o WHERE o.id = m.outboxId AND o.tried = 1 AND o.type != 17)))",
    )
    fun addReceipts(
        roomId: String, readerId: Long, time: Long, session: Int, seq: Int, storedBy: Long, isLive: Boolean,
    )

    @Query("SELECT readerId FROM chat_receipts WHERE $THIS")
    fun readers(roomId: String, senderId: Long, session: Int, seq: Int): List<Long>
    fun readers(roomId: String, id: MessageId) = readers(roomId, id.senderId, id.session, id.seq)

    // People

    @Query("SELECT * FROM chat_people")
    fun observePeople(): Flow<List<ChatPersonRow>>

    @Query("SELECT * FROM chat_people WHERE roomId = :roomId")
    fun people(roomId: String): List<ChatPersonRow>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun add(person: ChatPersonRow): Long

    @Query("UPDATE chat_people SET name = :name WHERE roomId = :roomId AND senderId = :senderId AND name != :name")
    fun rename(roomId: String, senderId: Long, name: String)

    @Transaction
    fun setName(roomId: String, senderId: Long, name: String) {
        if (add(ChatPersonRow(roomId, senderId, name)) == -1L) rename(roomId, senderId, name)
    }

    @Upsert
    fun save(person: ChatPersonRow)

    // Rooms. Every change needs addRoom before it.

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun addRoom(room: ChatRoom)

    @Query("SELECT * FROM chat_rooms WHERE roomId = :roomId")
    fun room(roomId: String): ChatRoom?

    @Query("SELECT draft FROM chat_rooms WHERE roomId = :roomId")
    fun observeDraft(roomId: String): Flow<String?>

    @Query("UPDATE chat_rooms SET draft = :draft WHERE roomId = :roomId")
    fun setDraft(roomId: String, draft: String)

    @Query("SELECT roomId FROM chat_rooms WHERE isReadDue = 1")
    fun observeReadDue(): Flow<List<String>>

    @Query("UPDATE chat_rooms SET isReadDue = :isDue WHERE roomId = :roomId")
    fun setReadDue(roomId: String, isDue: Boolean)

    @Query("SELECT roomId FROM chat_rooms WHERE isOnTrek = 1")
    fun roomsOnTrek(): List<String>

    @Query("UPDATE chat_rooms SET isOnTrek = :isOnTrek WHERE roomId = :roomId")
    fun setOnTrek(roomId: String, isOnTrek: Boolean)

    @Query("UPDATE chat_rooms SET knowsMembers = 1 WHERE roomId = :roomId")
    fun setKnowsMembers(roomId: String)

    @Query(
        "SELECT roomId FROM chat_messages UNION SELECT roomId FROM chat_rooms UNION SELECT roomId FROM chat_people " +
            "UNION SELECT roomId FROM sos_lines",
    )
    fun roomIds(): List<String>

    // Deleting

    @Query("DELETE FROM chat_messages WHERE deleteAt <= :now")
    fun deleteOld(now: Long)

    @Query("DELETE FROM chat_reactions WHERE savedAt <= :time")
    fun deleteOldReactions(time: Long)

    @Query("DELETE FROM chat_deletions WHERE savedAt <= :time")
    fun deleteOldDeletions(time: Long)

    /** Made while the clock of this phone was fast, the newest first. They would stay too long. */
    @Query("SELECT * FROM chat_messages WHERE time > :latest ORDER BY time DESC, session DESC, seq DESC")
    fun after(latest: Long): List<ChatRow>

    fun setTime(roomId: String, id: MessageId, time: Long, deleteAt: Long) =
        setTime(roomId, id.senderId, id.session, id.seq, time, deleteAt)

    @Query("UPDATE chat_messages SET time = :time, deleteAt = :deleteAt WHERE $THIS")
    fun setTime(roomId: String, senderId: Long, session: Int, seq: Int, time: Long, deleteAt: Long)

    @Query("UPDATE chat_reactions SET savedAt = :now WHERE savedAt > :latest")
    fun bringBackReactions(latest: Long, now: Long)

    @Query("UPDATE chat_deletions SET savedAt = :now WHERE savedAt > :latest")
    fun bringBackDeletions(latest: Long, now: Long)

    /** Sounds, photos, places, words and receipts go away with their messages. */
    @Transaction
    fun deleteRoom(roomId: String) {
        deleteMessages(roomId)
        deleteReactions(roomId)
        deleteDeletions(roomId)
        deletePeople(roomId)
        deleteSosLines(roomId)
        deleteTrekNotes(roomId)
        deleteRoomItself(roomId)
    }

    @Query("DELETE FROM chat_messages WHERE roomId = :roomId")
    fun deleteMessages(roomId: String)

    @Query("DELETE FROM chat_reactions WHERE roomId = :roomId")
    fun deleteReactions(roomId: String)

    @Query("DELETE FROM chat_deletions WHERE roomId = :roomId")
    fun deleteDeletions(roomId: String)

    @Query("DELETE FROM sos_lines WHERE roomId = :roomId")
    fun deleteSosLines(roomId: String)

    @Query("DELETE FROM trek_notes WHERE roomId = :roomId")
    fun deleteTrekNotes(roomId: String)

    @Query("DELETE FROM chat_people WHERE roomId = :roomId")
    fun deletePeople(roomId: String)

    @Query("DELETE FROM chat_rooms WHERE roomId = :roomId")
    fun deleteRoomItself(roomId: String)
}
