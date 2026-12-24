package com.trektalk.shared.data.voice

import com.trektalk.shared.data.squad.SquadListener
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.squad.SquadStore
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.message.ReceivedMessage
import com.trektalk.shared.domain.message.opusPacketsFrom
import com.trektalk.shared.domain.message.toBytes
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.steadyMillis
import com.trektalk.shared.domain.voice.KEEP_TALKS_SECONDS
import com.trektalk.shared.domain.voice.LiveTalks
import com.trektalk.shared.domain.voice.MAX_TALK_PACKETS
import com.trektalk.shared.domain.voice.MAX_TALK_WAIT_SECONDS
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.domain.voice.NextSound
import com.trektalk.shared.domain.voice.OPUS_PACKET_MILLIS
import com.trektalk.shared.domain.voice.PACKETS_PER_PIECE
import com.trektalk.shared.domain.voice.RecordingState
import com.trektalk.shared.domain.voice.Speaker
import com.trektalk.shared.domain.voice.TalkCutter
import com.trektalk.shared.domain.voice.TalkId
import com.trektalk.shared.domain.voice.TalkStatus
import com.trektalk.shared.storage.OutboxMessage
import com.trektalk.shared.storage.TrekDatabase
import com.trektalk.shared.storage.VoiceMessage
import com.trektalk.shared.storage.inTransaction
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/** Records, sends and plays talks. */
class Voice(
    private val microphone: Microphone,
    private val loudspeaker: Loudspeaker,
    private val database: TrekDatabase,
    private val store: SquadStore,
    private val squads: () -> SquadRepository?,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
    private val now: () -> Long = ::secondsNow,
    private val millis: () -> Long = ::steadyMillis,
) : SquadListener {
    private val live = LiveTalks()
    private val rooms = MutableStateFlow(emptyMap<TalkId, String>())
    private val arrived = Channel<Unit>(Channel.CONFLATED)

    /** Held for as long as one talk plays. */
    private val speakerLock = Mutex()
    private var talkJob: Job? = null
    private var missedJob: Job? = null

    @Volatile
    private var isHeld = false

    private val mutableSecondsLeft = MutableStateFlow<Int?>(null)
    private val mutableStatus = MutableStateFlow(if (store.lastTalkFailed) TalkStatus.NotSent else null)
    private val mutableSpeaker = MutableStateFlow<Speaker?>(null)
    private val mutableBusy = MutableStateFlow(false)
    private val mutablePlaying = MutableStateFlow<TalkId?>(null)
    private val mutableMicrophoneFailed = MutableStateFlow(false)

    /** Null while this phone is not recording. */
    val secondsLeft: StateFlow<Int?> = mutableSecondsLeft.asStateFlow()

    /** What became of this phone's last talk. */
    val status: StateFlow<TalkStatus?> = mutableStatus.asStateFlow()
    val speaker: StateFlow<Speaker?> = mutableSpeaker.asStateFlow()

    /** Somebody else is talking, so this phone should not. */
    val busy: StateFlow<Boolean> = mutableBusy.asStateFlow()

    /** The missed talk that is being played. */
    val playing: StateFlow<TalkId?> = mutablePlaying.asStateFlow()
    val microphoneFailed: StateFlow<Boolean> = mutableMicrophoneFailed.asStateFlow()

    init {
        scope.launch {
            withContext(io) {
                database.voiceDao().listInterrupted()
                if (database.messageDao().countInOutbox(TYPE) > 0) setStatus(TalkStatus.Waiting)
            }
            while (true) {
                withContext(io) { forgetOld() }
                delay(60_000)
            }
        }
        scope.launch { for (signal in arrived) playLive() }
    }

    private fun forgetOld() {
        database.voiceDao().deleteBefore(now() - KEEP_TALKS_SECONDS)
        val dropped = database.messageDao().dropFromOutbox(TYPE, now() - MAX_TALK_WAIT_SECONDS)
        if (dropped > 0 && squads()?.roomIds.orEmpty().all {
                database.messageDao().countInOutbox(TYPE, it) == 0
            }
        ) {
            notSent(MessageType.VoiceClip)
        }
    }

    // Talking

    private fun setStatus(status: TalkStatus?) {
        mutableStatus.value = status
        store.lastTalkFailed = status == TalkStatus.NotSent
    }

    /** Call when the button is pressed. Needs the microphone permission. */
    fun startTalking() {
        if (talkJob?.isActive == true || busy.value || playing.value != null) return
        isHeld = true
        talkJob = scope.launch {
            try {
                talk()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableMicrophoneFailed.value = true
            } finally {
                mutableSecondsLeft.value = null
            }
        }
    }

    /** Call when the button is released, or when the app leaves the screen. */
    fun stopTalking() {
        isHeld = false
    }

    fun microphoneFailureSeen() {
        mutableMicrophoneFailed.value = false
    }

    private suspend fun talk() {
        val squads = squads() ?: return
        // Fixed for the whole talk, so that the rest of it never reaches another squad.
        val roomId = squads.talkRoomId ?: return
        val startedAt = now()
        val cutter = TalkCutter(Random.nextLong())
        try {
            microphone.record { isHeld && !cutter.isFull }.collect { packet ->
                // Without signal this fails, and the others get the recording later.
                cutter.add(packet)?.let { squads.sendLive(roomId, it) }
                // Set by the first packet, so the button changes and vibrates when it really records.
                mutableSecondsLeft.value = ((MAX_TALK_PACKETS - cutter.size) * OPUS_PACKET_MILLIS + 999) / 1000
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Keep what was said before the microphone failed.
            if (!cutter.isLongEnough) throw e
            mutableMicrophoneFailed.value = true
        }
        if (!cutter.isLongEnough) return
        setStatus(null)
        mutableSecondsLeft.value = null
        squads.sendLive(roomId, cutter.finish())
        setStatus(TalkStatus.Waiting)
        if (squads.queue(roomId, cutter.recording, startedAt) == null) setStatus(TalkStatus.NotSent)
    }

    // Listening

    override fun received(roomId: String, message: ReceivedMessage, live: Boolean) {
        val senderId = message.id.senderId
        when (val content = message.content) {
            // What is not played aloud is listed as missed as soon as the whole talk arrives.
            is Content.VoiceChunk -> if (live && squads()?.playsAloud(roomId) != false &&
                this.live.add(senderId, content, millis())
            ) {
                rooms.update { it + (TalkId(senderId, content.talkId) to roomId) }
                arrived.trySend(Unit)
            }

            is Content.VoiceClip -> {
                val length = content.opusPackets.size
                if (length !in 1..MAX_TALK_PACKETS || now() - message.time > KEEP_TALKS_SECONDS) return
                val isLive = this.live.isLive(TalkId(senderId, content.talkId))
                database.voiceDao().add(
                    VoiceMessage(
                        roomId,
                        senderId,
                        content.talkId,
                        nameOf(roomId, senderId),
                        message.time,
                        length * OPUS_PACKET_MILLIS,
                        content.opusPackets.toBytes(),
                        if (isLive) RecordingState.Arriving else RecordingState.New,
                    ),
                )
            }

            else -> Unit
        }
    }

    private fun nameOf(roomId: String, senderId: Long) =
        database.memberDao().all(roomId).find { it.senderId == senderId }?.name

    private suspend fun playLive() {
        var isPlaying = false
        try {
            while (true) {
                mutableBusy.value = true
                when (val next = live.next(millis())) {
                    NextSound.Nothing -> return

                    is NextSound.Wait -> {
                        showSpeaker(next.talk)
                        delay(OPUS_PACKET_MILLIS.toLong())
                    }

                    is NextSound.Play -> {
                        showSpeaker(next.talk)
                        if (!isPlaying) speakerLock.lock()
                        isPlaying = true
                        if (!play(next.packets)) live.drop(next.talk)?.let { finished(it) }
                    }

                    is NextSound.End -> {
                        finished(next)
                        if (isPlaying) stopLoudspeaker()
                        isPlaying = false
                    }
                }
            }
        } finally {
            if (isPlaying) stopLoudspeaker()
            mutableSpeaker.value = null
            mutableBusy.value = false
        }
    }

    private suspend fun stopLoudspeaker() = withContext(NonCancellable) {
        try {
            loudspeaker.finish()
        } catch (_: Exception) {
            // The sound is over in any case.
        }
        speakerLock.unlock()
    }

    private suspend fun play(packets: List<OpusPacket>): Boolean = try {
        loudspeaker.play(packets)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false // Damaged sound, or the loudspeaker is not available. The talk is listed as missed.
    }

    private suspend fun showSpeaker(talk: TalkId) {
        if (shown == talk && mutableSpeaker.value != null) return
        shown = talk
        val roomId = rooms.value[talk] ?: return
        mutableSpeaker.value = Speaker(withContext(io) { nameOf(roomId, talk.senderId) })
    }

    private var shown: TalkId? = null

    private suspend fun finished(end: NextSound.End) {
        val roomId = rooms.getAndUpdate { it - end.talk }[end.talk] ?: return
        val (senderId, talkId) = end.talk
        // In a transaction, so that it cannot mix with a recording that arrives at this moment.
        withContext(io) {
            database.inTransaction {
                if (end.complete) {
                    database.voiceDao().replace(
                        VoiceMessage(roomId, senderId, talkId, null, now(), 0, ByteArray(0), RecordingState.Heard),
                    )
                } else {
                    database.voiceDao().change(roomId, senderId, talkId, RecordingState.Arriving, RecordingState.New)
                }
            }
        }
    }

    // Missed talks

    /** Plays a missed talk, or stops it if it is playing. */
    fun playOrStop(talk: MissedTalk) {
        val id = TalkId(talk.senderId, talk.talkId)
        val wasPlaying = mutablePlaying.value == id
        val earlier = missedJob
        missedJob = scope.launch {
            earlier?.cancel()
            earlier?.join()
            if (wasPlaying || talkJob?.isActive == true) return@launch
            val packets = withContext(io) {
                database.voiceDao().sound(talk.roomId, talk.senderId, talk.talkId)
            }
                ?.let(::opusPacketsFrom) ?: return@launch
            speakerLock.lock()
            mutablePlaying.value = id
            try {
                for ((i, part) in packets.chunked(PACKETS_PER_PIECE).withIndex()) {
                    if (!play(part)) break
                    if (i == 0) {
                        withContext(io) {
                            database.voiceDao()
                                .change(
                                    talk.roomId,
                                    talk.senderId,
                                    talk.talkId,
                                    RecordingState.New,
                                    RecordingState.Played,
                                )
                        }
                    }
                }
            } finally {
                stopLoudspeaker()
                mutablePlaying.value = null
            }
        }
    }

    override fun sent(message: OutboxMessage) {
        if (message.type == TYPE && database.messageDao().countInOutbox(TYPE) == 0) {
            setStatus(TalkStatus.Sent)
        }
    }

    override fun notSent(type: MessageType) {
        if (type == MessageType.VoiceClip) setStatus(TalkStatus.NotSent)
    }

    private companion object {
        val TYPE = MessageType.VoiceClip.code
    }
}
