package com.trektalk.shared.data.chat

import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.voice.Loudspeaker
import com.trektalk.shared.data.voice.Microphone
import com.trektalk.shared.data.voice.SoundTurns
import com.trektalk.shared.data.voice.free
import com.trektalk.shared.data.voice.tryToPlay
import com.trektalk.shared.domain.chat.MAX_VOICE_MESSAGE_SECONDS
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.voice.MIN_TALK_PACKETS
import com.trektalk.shared.domain.voice.OPUS_PACKET_MILLIS
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

const val MAX_VOICE_MESSAGE_PACKETS = MAX_VOICE_MESSAGE_SECONDS * 1000 / OPUS_PACKET_MILLIS

/**
 * The server takes 150,000 bytes. The rest is for the frame of the message and what it replies to. A minute normally
 * needs 126,000, but the encoder may use more for some sounds.
 */
const val MAX_VOICE_MESSAGE_BYTES = 148_000

/** Each packet is stored with its length. */
private const val LENGTH_BYTES = 2

/** A tenth of a second. That is how often the screen hears of the progress and the loudness. */
private const val PACKETS_PER_STEP = 5

/** Emits when this phone's own SOS starts, and when the alarm for somebody else's does. */
fun SosCenter.starts(): Flow<Unit> = merge(
    own.map { sos -> sos?.sosId.takeIf { sos?.endedAt == null } }.distinctUntilChanged().mapNotNull { it }.map {},
    alarm.filter { it }.map {},
)

/**
 * The recording is only in memory until it is sent. It stops, and is kept, when live talk needs the sound, an SOS
 * starts, a call comes in, or the app leaves the screen, which calls [stop].
 */
class RealChatVoice(
    private val microphone: Microphone,
    private val loudspeaker: Loudspeaker,
    private val turns: SoundTurns,
    private val chats: () -> Chats?,
    private val roomIds: () -> List<String>,
    sosStarts: Flow<Unit>,
    private val scope: CoroutineScope,
) : ChatVoice {
    private class Take(val roomId: String) {
        val packets = mutableListOf<OpusPacket>()
        private var bytes = 0
        var turn: SoundTurns.Turn? = null
        var isLocked = false
        var isEnded = false
        var isSent = false

        @Volatile
        var isFull = false
            private set

        /** Once full, nothing more is taken, so that no smaller packet follows after a gap. */
        fun add(packet: OpusPacket) {
            if (isFull) return
            val size = packet.bytes.size + LENGTH_BYTES
            if (bytes + size <= MAX_VOICE_MESSAGE_BYTES) {
                packets += packet
                bytes += size
                isFull = packets.size >= MAX_VOICE_MESSAGE_PACKETS
            } else {
                isFull = true
            }
        }
    }

    private class Listening(val roomId: String, val id: MessageId) {
        var turn: SoundTurns.Turn? = null
    }

    private var take: Take? = null
    private var listening: Listening? = null
    private val sending = Mutex()

    private val mutableRecording = MutableStateFlow<Recording?>(null)
    private val mutablePlaying = MutableStateFlow<Playing?>(null)
    private val mutableMicrophoneFailed = MutableStateFlow(false)
    private val mutablePlayingFailed = MutableStateFlow(false)
    override val recording: StateFlow<Recording?> = mutableRecording.asStateFlow()
    override val playing: StateFlow<Playing?> = mutablePlaying.asStateFlow()
    override val microphoneFailed: StateFlow<Boolean> = mutableMicrophoneFailed.asStateFlow()
    override val playingFailed: StateFlow<Boolean> = mutablePlayingFailed.asStateFlow()

    init {
        // It only listens, so an SOS never waits for this.
        scope.launch {
            sosStarts.collect {
                stop()
                listening?.turn?.stop()
            }
        }
    }

    override fun microphoneFailureSeen() {
        mutableMicrophoneFailed.value = false
    }

    override fun playingFailureSeen() {
        mutablePlayingFailed.value = false
    }

    // Recording

    /** Does nothing while live talk has the sound, or while another recording waits to be sent or thrown away. */
    override fun start(roomId: String) {
        take?.let {
            if (it.roomId in roomIds()) return
            discard() // Its squad is gone, so nobody could ever send it.
        }
        val new = Take(roomId)
        take = new
        new.turn = turns.start(scope, isRecording = true) { turn -> record(new, turn) }
        if (new.turn == null) take = null else show(new)
    }

    private suspend fun record(take: Take, turn: SoundTurns.Turn) {
        var hasFailed = false
        try {
            if (!turn.isStopped) {
                microphone.record { !turn.isStopped && !take.isFull }.collect { packet ->
                    take.add(packet)
                    if (take.packets.size % PACKETS_PER_STEP == 1) show(take)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            hasFailed = true
        }
        take.isEnded = true
        if (this.take !== take) return // Thrown away.
        val isLongEnough = take.packets.size >= MIN_TALK_PACKETS
        if (!isLongEnough) this.take = null
        // During a call the microphone gives nothing, without an error.
        if (hasFailed || (!isLongEnough && !turn.isStopped)) mutableMicrophoneFailed.value = true
        show(this.take)
    }

    private fun show(take: Take?) {
        if (this.take !== take) return
        mutableRecording.value = take?.run {
            val isStopped = isEnded || isFull || turn?.isStopped == true
            Recording(
                roomId,
                seconds = packets.size * OPUS_PACKET_MILLIS / 1000,
                level = if (isStopped) 0f else microphone.level(),
                isLocked = isLocked,
                isStopped = isStopped,
            )
        }
    }

    override fun lock() {
        val take = take ?: return
        if (take.isEnded || take.turn?.isStopped == true) return
        take.isLocked = true
        show(take)
    }

    override fun stop() {
        val take = take ?: return
        take.turn?.stop()
        show(take)
    }

    override fun discard() {
        val old = take ?: return
        take = null
        old.turn?.stop()
        show(null)
    }

    /** Also stops the recording. Goes on if the screen that asked is closed. */
    override suspend fun send(replyTo: MessageId?): Boolean {
        val take = take ?: return false
        stop()
        return scope.async {
            take.turn?.job?.join()
            // A second tap waits here and must not send it again.
            sending.withLock { take.isSent || sendNow(take, replyTo) }
        }.await()
    }

    private suspend fun sendNow(take: Take, replyTo: MessageId?): Boolean {
        if (this.take !== take) return false
        val chats = chats() ?: return false
        chats.sendVoice(take.roomId, take.packets.toList(), replyTo)
        take.isSent = true
        if (this.take === take) discard()
        return true
    }

    // Playing

    /** Does nothing while live talk has the sound, or while a message is recorded. */
    override fun playOrStop(roomId: String, id: MessageId) {
        val current = listening
        if (current?.roomId == roomId && current.id == id) {
            current.turn?.stop()
            listening = null
            return
        }
        val new = Listening(roomId, id)
        val turn = turns.start(scope, isRecording = false) { turn -> play(new, turn) } ?: return
        new.turn = turn
        listening = new
        turn.job.invokeOnCompletion { if (listening === new) listening = null }
    }

    private suspend fun play(message: Listening, turn: SoundTurns.Turn) {
        val chats = chats() ?: return
        val packets = chats.sound(message.roomId, message.id).orEmpty()
        if (packets.isEmpty()) return
        var isOver = false
        try {
            mutablePlaying.value = Playing(message.roomId, message.id, 0f)
            var played = 0
            for (part in packets.chunked(PACKETS_PER_STEP)) {
                if (!loudspeaker.tryToPlay(part)) {
                    if (!turn.isStopped) mutablePlayingFailed.value = true
                    break
                }
                if (played == 0) chats.played(message.roomId, message.id)
                played += part.size
                mutablePlaying.value = Playing(message.roomId, message.id, played.toFloat() / packets.size)
            }
            isOver = true
        } finally {
            loudspeaker.free(cutOff = !isOver)
            mutablePlaying.value = null
        }
    }
}
