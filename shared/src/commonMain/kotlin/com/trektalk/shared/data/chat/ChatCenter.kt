package com.trektalk.shared.data.chat

import com.trektalk.shared.data.squad.FollowUp
import com.trektalk.shared.data.squad.SquadListener
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.squad.SquadStore
import com.trektalk.shared.data.voice.Loudness
import com.trektalk.shared.domain.chat.ChatContent
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.chat.DELETE_FOR_ALL_SECONDS
import com.trektalk.shared.domain.chat.ExpiringPhotos
import com.trektalk.shared.domain.chat.FoundPlace
import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.chat.MAX_PHOTOS_AT_ONCE
import com.trektalk.shared.domain.chat.MAX_PHOTO_BYTES
import com.trektalk.shared.domain.chat.MAX_PHOTO_SIDE
import com.trektalk.shared.domain.chat.OutgoingPhoto
import com.trektalk.shared.domain.chat.PhotoToSave
import com.trektalk.shared.domain.chat.PhotosSent
import com.trektalk.shared.domain.chat.PlaceSent
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.chat.cleanChatText
import com.trektalk.shared.domain.chat.foldForSearch
import com.trektalk.shared.domain.chat.jpegSize
import com.trektalk.shared.domain.crypto.randomInt
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MAX_NAME_BYTES
import com.trektalk.shared.domain.message.MAX_VOICE_MESSAGE_BYTES
import com.trektalk.shared.domain.message.MAX_VOICE_MESSAGE_PACKETS
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.Moment
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.message.PhotoNote
import com.trektalk.shared.domain.message.ReceivedMessage
import com.trektalk.shared.domain.message.opusPacketsFrom
import com.trektalk.shared.domain.message.toBytes
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.voice.MAX_TALK_PACKETS
import com.trektalk.shared.domain.voice.OPUS_PACKET_MILLIS
import com.trektalk.shared.domain.voice.RecordingState
import com.trektalk.shared.storage.ChatDeletion
import com.trektalk.shared.storage.ChatKind
import com.trektalk.shared.storage.ChatPersonRow
import com.trektalk.shared.storage.ChatPhotoRow
import com.trektalk.shared.storage.ChatPlaceRow
import com.trektalk.shared.storage.ChatReactionRow
import com.trektalk.shared.storage.ChatRoom
import com.trektalk.shared.storage.ChatRow
import com.trektalk.shared.storage.ChatSound
import com.trektalk.shared.storage.ChatState
import com.trektalk.shared.storage.ChatWords
import com.trektalk.shared.storage.Heard
import com.trektalk.shared.storage.Lane
import com.trektalk.shared.storage.MemberEntity
import com.trektalk.shared.storage.OutboxMessage
import com.trektalk.shared.storage.TrekDatabase
import com.trektalk.shared.storage.inTransaction
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone

private const val CLEAN_UP_MILLIS = 10 * 60_000L

/** Clocks of two phones may differ by this without anybody noticing. */
private const val CLOCK_SLACK_SECONDS = 10L

/** An older place would be shown as if the person were there now. */
private const val PLACE_LASTS_SECONDS = 60L

/** December 2026. A phone that shows an earlier time was just switched on, and must not delete by it. */
private const val EARLIEST_TIME = 1_798_000_000L

/**
 * Keeps the chats of all squads. Everything is saved before it is sent, and an own message in the same step in which it
 * is put into the outbox, so closing the app loses and doubles nothing. Never writes the words of a message to a log.
 */
class ChatCenter(
    private val database: TrekDatabase,
    private val squads: () -> SquadRepository?,
    private val store: SquadStore,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
    private val isRecording: StateFlow<Boolean>,
    private val loudness: Loudness?,
    /** See [loadsPhotos]. */
    loadsPhotos: Flow<Boolean>,
    private val now: () -> Long = ::secondsNow,
    zone: () -> TimeZone = TimeZone::currentSystemDefault,
) : SquadListener,
    Chats {
    private val dao = database.chatDao()
    private val usedUp = MutableStateFlow(emptySet<Pair<String, Lane>>())
    private val mutableIsServerOld = MutableStateFlow(false)
    override val isServerOld: StateFlow<Boolean> = mutableIsServerOld.asStateFlow()

    @Volatile
    private var knowsPhotos = true
    private val drafts = Drafts(dao, store, now)

    /** Squads that were deleted, but that the user has not left yet. */
    private val goneRooms = MutableStateFlow(emptySet<String>())
    private val loader = PhotoLoader(database, squads, loadsPhotos, scope, io, now)
    private val reader = ChatReader(database, store, usedUp, loader.loading, goneRooms, { knowsPhotos }, io, now, zone)

    private val readNotes = ReadNotes(database, squads, isServerOld, scope, io, now)

    /** Keeps two at once from sending the same message again. */
    private val againLock = Mutex()

    override val previews: StateFlow<Map<String, ChatPreview>> =
        reader.previews.stateIn(scope, SharingStarted.Eagerly, emptyMap())
    override val expiringPhotos: Flow<List<ExpiringPhotos>> = reader.expiringPhotos
    override val leftChats: Flow<List<LeftChat>> = reader.leftChats

    init {
        scope.launch {
            withContext(io) {
                // Android may have closed the app while it was leaving a squad.
                val rooms = store.knownRooms
                database.inTransaction {
                    // Or it was closed while it was removed from one or joined it again.
                    rooms.forEach(dao::setJoined)
                    for (gone in dao.roomIds() - rooms.toSet() - dao.leftRooms().toSet()) dao.deleteRoom(gone)
                }
                takeOverMissedTalks(rooms)
            }
            for (roomId in store.knownRooms) sendWithoutKey(roomId)
            while (true) {
                withContext(io) { deleteOld() }
                delay(CLEAN_UP_MILLIS)
            }
        }
        scope.launch {
            database.invalidationTracker.createFlow("voice_messages").collect {
                withContext(io) { dao.takeOverHeard() }
            }
        }
        if (loudness != null) {
            scope.launch { database.invalidationTracker.createFlow("chat_sounds").collect { addBars(loudness) } }
        }
        scope.launch { readNotes.run() }
        scope.launch { tellAboutTreks() }
        scope.launch { squads()?.goneRooms?.collect { goneRooms.value = it } }
    }

    // What the screens show

    override fun content(roomId: String): Flow<ChatContent> = combine(
        reader.content(roomId), dao.observeDraft(roomId),
        flow { emitAll(squads()?.rooms ?: flowOf(emptyList())) }, dao.observeIsLeft(roomId),
    ) { content, draft, rooms, isLeft ->
        content.copy(draft = draft.orEmpty(), isKnown = isLeft || roomId in rooms)
    }.distinctUntilChanged()

    override fun readBy(roomId: String, id: MessageId): Flow<ReadBy> = reader.readBy(roomId, id)

    override suspend fun search(words: String): List<ChatHit> = reader.search(words)

    override suspend fun sound(roomId: String, id: MessageId): List<OpusPacket>? = withContext(io) {
        dao.sound(roomId, id)?.let(::opusPacketsFrom)?.ifEmpty { null }
    }

    // What the user does

    /** Goes on if the screen that asked for it is closed. */
    private suspend fun <T> lasting(action: suspend () -> T): T = scope.async { action() }.await()

    private suspend fun saving(action: () -> Unit) = lasting { withContext(io) { database.inTransaction(action) } }

    override suspend fun send(roomId: String, text: String, replyTo: MessageId?) {
        val clean = cleanChatText(text)
        if (clean.isNotEmpty()) lasting { send(roomId, Content.ChatText(clean, ownName(), replyTo)) }
    }

    override suspend fun sendVoice(roomId: String, packets: List<OpusPacket>, replyTo: MessageId?) {
        var bytes = 0
        val fitting = packets.take(MAX_VOICE_MESSAGE_PACKETS).takeWhile {
            bytes += Short.SIZE_BYTES + it.bytes.size
            bytes <= MAX_VOICE_MESSAGE_BYTES
        }
        if (fitting.isNotEmpty()) lasting { send(roomId, Content.ChatVoice(fitting, ownName(), replyTo)) }
    }

    override suspend fun sendPhotos(
        roomId: String, photos: List<OutgoingPhoto>, text: String, replyTo: MessageId?, draft: String,
    ): PhotosSent {
        if (roomId !in squads()?.livingRoomIds.orEmpty()) return PhotosSent(photos.indices.toList(), isInSquad = false)
        val sent = photos.indices.filter { photos[it].canBeSent() }.take(MAX_PHOTOS_AT_ONCE)
        if (sent.isNotEmpty()) {
            lasting {
                withContext(io) {
                    database.inTransaction {
                        drafts.add(roomId, sent.map(photos::get), cleanChatText(text), replyTo, draft)
                    }
                }
                sendWithoutKey(roomId)
            }
        }
        return PhotosSent(photos.indices - sent.toSet())
    }

    /** The others check the same. */
    private fun OutgoingPhoto.canBeSent() = jpeg.size <= MAX_PHOTO_BYTES && width <= MAX_PHOTO_SIDE &&
        height <= MAX_PHOTO_SIDE && jpegSize(jpeg) == width to height

    override suspend fun sendPlace(
        roomId: String, place: FoundPlace, text: String, replyTo: MessageId?, draft: String,
    ): PlaceSent {
        val isPlace = place.latitude in -90.0..90.0 && place.longitude in -180.0..180.0
        val isNew = now() - place.time in -CLOCK_SLACK_SECONDS..PLACE_LASTS_SECONDS
        if (roomId !in squads()?.livingRoomIds.orEmpty()) return PlaceSent.NotInSquad
        val content =
            Content.ChatPlace(place.latitude, place.longitude, place.accuracy, cleanChatText(text), ownName(), replyTo)
        val result = lasting {
            withContext(io) {
                database.inTransaction {
                    val id = drafts.newPlace(roomId, draft)
                    when {
                        id == null -> PlaceSent.Sent

                        !isPlace || !isNew -> PlaceSent.TooOld

                        else -> {
                            addMessage(roomId, ReceivedMessage(id, now(), content), ChatState.NoKey, null)
                            PlaceSent.Sent
                        }
                    }
                }
            }.also { sendWithoutKey(roomId) }
        }
        return result
    }

    private suspend fun send(roomId: String, content: Content) {
        val squads = squads() ?: return
        val time = now()
        if (squads.queue(roomId, content, time) != null || roomId !in squads.roomIds) return
        // Right after joining. It is locked and sent as soon as this phone has the squad key.
        val id = MessageId(store.senderId(roomId), randomInt(), 0)
        withContext(io) {
            database.inTransaction { addMessage(roomId, ReceivedMessage(id, time, content), ChatState.NoKey, null) }
        }
        // The key may have come in this moment.
        sendWithoutKey(roomId)
    }

    private suspend fun sendWithoutKey(roomId: String) = againLock.withLock {
        val waiting = withContext(io) { dao.withoutKey(roomId) }
        for (row in waiting) sendAgain(row)
    }

    /** It keeps its identity and its time, so that replies still fit and nobody gets it twice. */
    private suspend fun sendAgain(row: ChatRow) {
        if (row.kind == ChatKind.Photo && withContext(io) { dao.line(row.roomId, row.id) }?.photo?.storedId == null) {
            return sendPhotoData(row)
        }
        val content = withContext(io) { contentOf(row) } ?: return
        squads()?.queue(row.roomId, content, row.time, row.id)
    }

    /** Its note follows once the server has it, see [followUp]. */
    private suspend fun sendPhotoData(row: ChatRow) {
        val jpeg = withContext(io) { dao.photo(row.roomId, row.id) } ?: return
        squads()?.queue(row.roomId, Content.ChatPhotoData(jpeg), row.time) { outboxId ->
            queueAgain(row.roomId, row.id, outboxId)
        }
    }

    /** The user may have deleted it while it was being locked. */
    private fun queueAgain(roomId: String, id: MessageId, outboxId: Long) {
        if (dao.find(roomId, id)?.isDeleted == false) {
            dao.setQueued(roomId, id, outboxId)
        } else {
            database.messageDao().removeFromOutbox(outboxId)
        }
    }

    private fun contentOf(row: ChatRow): Content? {
        when (row.kind) {
            ChatKind.Text -> return row.text?.let { Content.ChatText(it, ownName(), row.replyTo) }

            ChatKind.Photo -> return dao.line(row.roomId, row.id)?.photo?.let { photo ->
                val storedId = photo.storedId ?: return null
                val note = PhotoNote(storedId, photo.width, photo.height, photo.bytes)
                Content.ChatPhoto(note, row.text.orEmpty(), ownName(), row.replyTo)
            }

            ChatKind.Place -> return dao.line(row.roomId, row.id)?.place?.let {
                Content.ChatPlace(
                    it.latitude, it.longitude, it.accuracy, row.text.orEmpty(), ownName(), row.replyTo,
                )
            }

            else -> Unit
        }
        val packets = dao.sound(row.roomId, row.id)?.let(::opusPacketsFrom)?.ifEmpty { null } ?: return null
        val talkId = row.talkId ?: return Content.ChatVoice(packets, ownName(), row.replyTo)
        return Content.VoiceClip(talkId, packets)
    }

    private fun ownName(): String {
        var name = store.name
        while (name.encodeToByteArray().size > MAX_NAME_BYTES) name = name.dropLast(1)
        return name
    }

    override suspend fun tryAgain(roomId: String, id: MessageId) = lasting {
        // First, or a photo could leave before a voice message that waits for the same tap.
        squads()?.tryNow(roomId)
        againLock.withLock {
            val row = withContext(io) { dao.line(roomId, id) }
                ?.takeIf { it.row.isMine && it.row.kind.isMessage && isLost(it.row, it.isInOutbox) }?.row
            when {
                row == null -> Unit
                row.isDeleted -> squads()?.queue(roomId, Content.ChatDelete(id.session, id.seq), now())
                else -> sendAgain(row)
            }
        }
        Unit
    }

    private fun isLost(row: ChatRow, isInOutbox: Boolean) =
        row.state == ChatState.Refused || (row.state == ChatState.Queued && !isInOutbox)

    override suspend fun react(roomId: String, id: MessageId, reaction: Reaction?) = lasting {
        val isNew = withContext(io) {
            val line = dao.line(roomId, id)
            line != null && line.row.kind.isMessage && !line.row.isDeleted && line.row.state != ChatState.NoKey &&
                !isLost(line.row, line.isInOutbox) &&
                dao.reaction(roomId, id, store.senderId(roomId))?.reaction != reaction
        }
        if (isNew) squads()?.queue(roomId, Content.ChatReaction(id, reaction), now())
        Unit
    }

    override suspend fun deleteForMe(roomId: String, id: MessageId) = lasting {
        // What still waits is not wanted by anybody any more.
        if (!takeBack(roomId, id)) {
            val row = withContext(io) { dao.find(roomId, id) }?.takeIf { it.isMine && !it.isDeleted }
            if (row?.state == ChatState.Queued) tellDeleted(roomId, id)
        }
        withContext(io) { database.inTransaction { remove(roomId, id) } }
    }

    override suspend fun deleteForAll(roomId: String, id: MessageId) = lasting {
        val row = withContext(io) { dao.find(roomId, id) }
        val isAllowed = row != null && row.isMine && row.kind.isMessage && !row.isDeleted &&
            now() - row.time < DELETE_FOR_ALL_SECONDS
        if (isAllowed && !takeBack(roomId, id)) tellDeleted(roomId, id)
    }

    private suspend fun tellDeleted(roomId: String, id: MessageId) {
        squads()?.queue(roomId, Content.ChatDelete(id.session, id.seq), now())
    }

    /** Removes an own message that has surely not left this phone. Returns false for any other. */
    private suspend fun takeBack(roomId: String, id: MessageId): Boolean = withContext(io) {
        database.inTransaction {
            val row = dao.find(roomId, id)?.takeIf { it.isMine && !it.isDeleted }
            val outboxId = row?.outboxId
            val isHere = when (row?.state) {
                ChatState.NoKey, ChatState.Refused -> true

                // Nobody hears of a photo before its note, even if the server has it already.
                ChatState.Queued -> isWithoutNote(row) ||
                    (outboxId != null && database.messageDao().wasTried(outboxId) == false)
                else -> false
            }
            if (isHere) {
                outboxId?.let(database.messageDao()::removeFromOutbox)
                remove(roomId, id)
            }
            isHere
        }
    }

    private fun isWithoutNote(row: ChatRow) =
        dao.line(row.roomId, row.id)?.photo.let { it != null && it.storedId == null }

    /** From this phone. A copy cannot come back, because its ID stays among the accepted ones. */
    private fun remove(roomId: String, id: MessageId) {
        val row = dao.find(roomId, id) ?: return
        row.talkId?.let { database.voiceDao().delete(roomId, id.senderId, it) }
        dao.deleteReactions(roomId, id.senderId, id.session, id.seq)
        dao.delete(roomId, id)
    }

    override suspend fun seen(roomId: String, id: MessageId) = saving {
        val row = dao.find(roomId, id)
        if (row != null && dao.markRead(roomId, row.time, id.session, id.seq) > 0) {
            dao.addRoom(ChatRoom(roomId))
            dao.setReadDue(roomId, true)
        }
    }

    override suspend fun saveDraft(roomId: String, text: String) = saving {
        if (roomId in store.knownRooms) {
            dao.addRoom(ChatRoom(roomId))
            dao.setDraft(roomId, text)
        }
    }

    override suspend fun played(roomId: String, id: MessageId) = saving {
        val row = dao.find(roomId, id)
        dao.setHeard(roomId, id)
        row?.talkId?.let {
            database.voiceDao().change(roomId, id.senderId, it, RecordingState.New, RecordingState.Played)
        }
    }

    // Photos

    override suspend fun photo(roomId: String, id: MessageId): ByteArray? = withContext(io) { dao.photo(roomId, id) }

    override suspend fun loadPhoto(roomId: String, id: MessageId) = lasting { loader.load(roomId, id) }

    override suspend fun photosToSave(roomId: String): List<PhotoToSave> = withContext(io) {
        dao.unsavedPhotos(roomId, now(), goneRooms.value).map { PhotoToSave(it.id, it.time, it.isHere) }
    }

    override suspend fun photoSaved(roomId: String, id: MessageId, saved: String) =
        saving { dao.setSavedAs(roomId, id, saved) }

    override suspend fun savedPhoto(roomId: String, id: MessageId): String? =
        withContext(io) { dao.savedAs(roomId, id) }

    /** Only if the phone has not joined this squad again meanwhile. */
    override suspend fun forgetLeftChat(roomId: String) =
        saving { if (roomId in dao.leftRooms()) dao.deleteRoom(roomId) }

    // What arrives, and what this phone sends itself. Always inside a transaction.

    override fun received(roomId: String, message: ReceivedMessage, live: Boolean) {
        // The phone has just left, and the chat is deleted.
        if (squads()?.roomIds?.contains(roomId) == false) return
        val id = message.id
        when (val content = message.content) {
            is Content.ChatText, is Content.ChatVoice, is Content.ChatPhoto, is Content.ChatPlace ->
                addMessage(roomId, message, ChatState.Here, null)

            is Content.VoiceClip ->
                if (
                    content.opusPackets.size in 1..MAX_TALK_PACKETS &&
                    !dao.hasTalk(roomId, id.senderId, content.talkId)
                ) {
                    addMessage(roomId, message, ChatState.Here, null)
                }

            is Content.ChatReaction -> addReaction(roomId, message, content, isMine = false)

            is Content.ChatRead -> {
                // The place on this phone counts, because the time of a message can differ if a clock is wrong.
                val time = dao.find(roomId, content.upTo)?.time ?: content.time
                dao.addReceipts(
                    roomId, id.senderId, time, content.upTo.session, content.upTo.seq,
                    if (live) Long.MAX_VALUE else message.time + CLOCK_SLACK_SECONDS, live,
                )
            }

            is Content.ChatDelete -> deleted(roomId, MessageId(id.senderId, content.session, content.seq))

            is Content.ChatTrek -> {
                learnName(roomId, id.senderId, content.name)
                addTrek(roomId, message, content.isStarted, isMine = false)
            }

            else -> Unit
        }
    }

    override fun queued(roomId: String, message: ReceivedMessage, outboxId: Long) {
        when (val content = message.content) {
            is Content.ChatPhoto -> queueAgain(roomId, message.id, outboxId)

            is Content.ChatText, is Content.ChatVoice, is Content.VoiceClip, is Content.ChatPlace ->
                if (dao.find(roomId, message.id) != null) {
                    dao.setQueued(roomId, message.id, outboxId)
                } else {
                    addMessage(roomId, message, ChatState.Queued, outboxId)
                    // Together with the message, so that the text is never in both places.
                    val draft = cleanChatText(dao.room(roomId)?.draft.orEmpty())
                    if (content is Content.ChatText && draft == content.text) {
                        dao.setDraft(roomId, "")
                    }
                }

            is Content.ChatReaction -> addReaction(roomId, message, content, isMine = true)

            is Content.ChatRead -> {
                // Something else may have been read while this was being locked.
                if (readNotes.readUpTo(roomId)?.id == content.upTo) dao.setReadDue(roomId, false)
                database.messageDao().dropOthers(MessageType.ChatRead.code, roomId, outboxId)
            }

            is Content.ChatDelete -> {
                val target = MessageId(message.id.senderId, content.session, content.seq)
                dao.find(roomId, target)?.outboxId?.let(database.messageDao()::removeFromOutbox)
                deleted(roomId, target)
                // The ticks are now those of the deletion.
                dao.setQueued(roomId, target, outboxId)
            }

            is Content.ChatTrek -> {
                dao.addRoom(ChatRoom(roomId))
                dao.setOnTrek(roomId, content.isStarted)
                addTrek(roomId, message, content.isStarted, isMine = true)
            }

            else -> Unit
        }
    }

    private fun addMessage(roomId: String, message: ReceivedMessage, state: ChatState, outboxId: Long?) {
        val id = message.id
        val isMine = state != ChatState.Here
        val content = message.content
        val packets = when (content) {
            is Content.ChatVoice -> content.opusPackets
            is Content.VoiceClip -> content.opusPackets
            else -> emptyList()
        }
        val text = content.words
        val (name, replyTo) = content.nameAndReply
        if (!isMine) learnName(roomId, id.senderId, name.orEmpty())
        val row = ChatRow(
            roomId, id,
            kind = when (content) {
                is Content.ChatText -> ChatKind.Text
                is Content.VoiceClip -> ChatKind.LiveTalk
                is Content.ChatPhoto -> ChatKind.Photo
                is Content.ChatPlace -> ChatKind.Place
                else -> ChatKind.Voice
            },
            time = message.time, deleteAt = message.time + KEEP_CHAT_SECONDS, isMine = isMine,
            state = state, outboxId = outboxId, text = text,
            replyTo = replyTo,
            lengthMillis = packets.size * OPUS_PACKET_MILLIS,
            talkId = (content as? Content.VoiceClip)?.talkId,
            heard = if (content is Content.VoiceClip) heard(roomId, id.senderId, content.talkId) else Heard.New,
            isRead = isMine,
        )
        if (dao.add(row) == -1L) return
        if (dao.isDeletedEarly(roomId, id)) return deleted(roomId, id)
        if (text != null) dao.add(ChatWords(roomId, id, foldForSearch(text)))
        if (packets.isNotEmpty()) dao.add(ChatSound(roomId, id, packets.toBytes()))
        if (content is Content.ChatPhoto) {
            val photo = content.photo
            dao.add(ChatPhotoRow(roomId, id, photo.width, photo.height, photo.bytes, photo.storedId))
        }
        if (content is Content.ChatPlace) {
            dao.add(ChatPlaceRow(roomId, id, content.latitude, content.longitude, content.accuracy))
        }
    }

    /** What was heard live is not new. Voice has already saved it, because it gets each message first. */
    private fun heard(roomId: String, senderId: Long, talkId: Long): Heard =
        when (database.voiceDao().state(roomId, senderId, talkId)) {
            RecordingState.Heard, RecordingState.Played -> Heard.Heard
            RecordingState.Arriving -> Heard.Playing
            RecordingState.New, null -> Heard.New
        }

    /** For somebody this phone has never met, because they left again while it was offline. */
    private fun learnName(roomId: String, senderId: Long, name: String) {
        if (name.isEmpty() || database.memberDao().all(roomId).any { it.senderId == senderId }) return
        dao.setName(roomId, senderId, name)
    }

    private fun addReaction(
        roomId: String, message: ReceivedMessage, content: Content.ChatReaction, isMine: Boolean,
    ) {
        val id = message.id
        val known = dao.reaction(roomId, content.target, id.senderId)
        if (known != null && !message.moment.isNewerThan(Moment(known.ownSession, known.ownSeq, known.time))) return
        dao.save(
            ChatReactionRow(
                roomId, content.target, id.senderId, isMine, content.reaction, id.session, id.seq, message.time, now(),
            ),
        )
    }

    /** Only the sender of a message can have asked for this. */
    private fun deleted(roomId: String, id: MessageId) {
        val row = dao.find(roomId, id)
        if (row == null) {
            dao.add(ChatDeletion(roomId, id, now()))
        } else if (row.kind.isMessage) {
            row.talkId?.let { database.voiceDao().delete(roomId, id.senderId, it) }
            dao.empty(roomId, id)
        }
    }

    private fun addTrek(roomId: String, message: ReceivedMessage, isStarted: Boolean, isMine: Boolean) {
        val kind = if (isStarted) ChatKind.TrekStarted else ChatKind.TrekEnded
        dao.add(ChatRow(roomId, message.id, kind, message.time, message.time + KEEP_CHAT_SECONDS, isMine))
    }

    override fun sent(message: OutboxMessage) {
        // Nobody knows of a photo before its note is there too.
        if (message.type == MessageType.ChatPhotoData.code) return
        dao.setSent(message.squadId, message.id, ChatState.Stored, now())
    }

    override fun followUp(message: OutboxMessage, storedId: String): FollowUp? {
        if (message.type != MessageType.ChatPhotoData.code) return null
        val row = dao.photoInOutbox(message.squadId, message.id) ?: return null
        dao.setStoredId(row.roomId, row.id, storedId)
        return contentOf(row)?.let { FollowUp(it, row.time, row.id) }
    }

    override fun refused(message: OutboxMessage) = dao.setSent(message.squadId, message.id, ChatState.Refused, null)

    override fun notSent(type: MessageType) = Unit // A message that is not in the outbox any more shows it by itself.

    override fun allowance(roomId: String, lane: Lane, isUsedUp: Boolean) =
        usedUp.update { if (isUsedUp) it + (roomId to lane) else it - (roomId to lane) }

    override fun serverSeen(knowsChat: Boolean, knowsPhotos: Boolean) {
        this.knowsPhotos = knowsPhotos
        mutableIsServerOld.value = !knowsChat
    }

    override fun keyReceived(roomId: String) {
        scope.launch { sendWithoutKey(roomId) }
    }

    override fun membersSaved(roomId: String, before: List<MemberEntity>, after: List<MemberEntity>) {
        dao.addRoom(ChatRoom(roomId))
        // Whoever was in the squad before this phone has not joined just now.
        val isFirst = dao.room(roomId)?.knowsMembers != true
        if (isFirst) dao.setKnowsMembers(roomId)
        val known = before.map { it.userId }.toSet()
        val present = after.map { it.userId }.toSet()
        for (member in after) {
            if (member.userId in known) continue
            val joinedAt = if (isFirst) 0 else now()
            dao.save(ChatPersonRow(roomId, member.senderId, member.name, joinedAt))
            if (!isFirst) addEvent(roomId, ChatKind.Joined, member)
        }
        for (member in before) {
            if (member.userId in present) continue
            dao.setName(roomId, member.senderId, member.name)
            addEvent(roomId, ChatKind.Left, member)
        }
    }

    private fun addEvent(roomId: String, kind: ChatKind, member: MemberEntity) {
        val id = MessageId(member.senderId, randomInt(), randomInt())
        dao.add(ChatRow(roomId, id, kind, now(), now() + KEEP_CHAT_SECONDS, text = member.name))
    }

    override fun missed(roomId: String, last: Long, keepSeconds: Long) = database.inTransaction {
        // The same absence always has the same line, also if the connection breaks off and this is called again.
        val id = MessageId(0, last.toInt(), 0)
        dao.delete(roomId, id)
        val time = now() - keepSeconds
        dao.add(ChatRow(roomId, id, ChatKind.Gap, time, now() + KEEP_CHAT_SECONDS))
        Unit
    }

    // What happens by itself

    private fun deleteOld() = database.inTransaction {
        val time = now()
        if (time < EARLIEST_TIME) return@inTransaction
        val latest = time + 60
        // A second apart, so that they stay in order.
        dao.after(latest).forEachIndexed { i, row ->
            dao.setTime(row.roomId, row.id, time - i, time - i + KEEP_CHAT_SECONDS)
        }
        dao.bringBackReactions(latest, time)
        dao.bringBackDeletions(latest, time)
        dao.deleteOld(time)
        database.sosLineDao().bringBack(latest, time)
        database.sosLineDao().deleteOld(time - KEEP_CHAT_SECONDS)
        dao.emptyLeftRooms().forEach(dao::deleteRoom)
        dao.deleteOldReactions(time - KEEP_CHAT_SECONDS)
        dao.deleteOldDeletions(time - KEEP_CHAT_SECONDS)
        database.messageDao().dropOldChat(time - KEEP_CHAT_SECONDS)
    }

    /** Once, after the update from a version that showed missed talks in the details of a squad. */
    private fun takeOverMissedTalks(rooms: List<String>) {
        if (store.talksAreInChat) return
        database.inTransaction {
            for (talk in database.voiceDao().missed()) {
                if (talk.roomId !in rooms || dao.hasTalk(talk.roomId, talk.senderId, talk.talkId)) continue
                val sound = database.voiceDao().sound(talk.roomId, talk.senderId, talk.talkId) ?: continue
                // It was never kept which message it came in, so nothing sent later can refer to it.
                val id = MessageId(talk.senderId, (talk.talkId ushr Int.SIZE_BITS).toInt(), talk.talkId.toInt())
                val isPlayed = talk.state == RecordingState.Played
                learnName(talk.roomId, talk.senderId, talk.name.orEmpty())
                dao.add(
                    ChatRow(
                        talk.roomId, id, ChatKind.LiveTalk, talk.time, talk.time + KEEP_CHAT_SECONDS,
                        lengthMillis = talk.lengthMillis, talkId = talk.talkId,
                        heard = if (isPlayed) Heard.Heard else Heard.New, isRead = isPlayed,
                    ),
                )
                dao.add(ChatSound(talk.roomId, id, sound))
            }
        }
        store.talksAreInChat = true
    }

    private suspend fun addBars(loudness: Loudness) {
        while (true) {
            val row = withContext(io) { dao.withoutBars() } ?: return
            val packets = withContext(io) { dao.sound(row.roomId, row.id) }?.let(::opusPacketsFrom).orEmpty()
            val bars = try {
                if (packets.isEmpty()) emptyList() else loudness.bars(packets)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList() // Damaged sound. The message is shown without its wave.
            }
            val bytes = ByteArray(bars.size) { (bars[it].coerceIn(0f, 1f) * 255).toInt().toByte() }
            withContext(io) { dao.setBars(row.roomId, row.id, bytes) }
        }
    }

    /** Tells a squad that a trek with it has started or ended, also if the app was closed in between. */
    private suspend fun tellAboutTreks() {
        val squads = squads() ?: return
        combine(isRecording, squads.trekCompany, squads.rooms, ::Triple).collect { (isRecording, company, rooms) ->
            val told = withContext(io) { dao.roomsOnTrek() }
            for (roomId in told) {
                if (company != TrekCompany.OneSquad(roomId)) {
                    squads.queue(roomId, Content.ChatTrek(false, ownName()), now())
                }
            }
            val roomId = (company as? TrekCompany.OneSquad)?.roomId?.takeIf { it in rooms && it !in told }
            if (isRecording && roomId != null) {
                squads.queue(roomId, Content.ChatTrek(true, ownName()), now())
            }
        }
    }
}

/** What the search finds. Null if there are none. */
private val Content.words: String?
    get() = when (this) {
        is Content.ChatText -> text
        is Content.ChatPhoto -> text.ifEmpty { null }
        is Content.ChatPlace -> text.ifEmpty { null }
        else -> null
    }

/** Who sent a message, and what it replies to. */
private val Content.nameAndReply: Pair<String?, MessageId?>
    get() = when (this) {
        is Content.ChatText -> name to replyTo
        is Content.ChatVoice -> name to replyTo
        is Content.ChatPhoto -> name to replyTo
        is Content.ChatPlace -> name to replyTo
        else -> null to null
    }
