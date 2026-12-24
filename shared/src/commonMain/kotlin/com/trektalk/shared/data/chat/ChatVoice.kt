package com.trektalk.shared.data.chat

import com.trektalk.shared.domain.message.MessageId
import kotlinx.coroutines.flow.StateFlow

/** [level] is the loudness now, from 0 to 1. */
data class Recording(
    val roomId: String,
    val seconds: Int,
    val level: Float,
    val isLocked: Boolean,
    val isStopped: Boolean,
)

data class Playing(val roomId: String, val id: MessageId, val progress: Float)

/**
 * Records and plays the voice messages of the chats. Live talk stays in Voice. Only one of all of them has the sound.
 */
interface ChatVoice {
    /** Null while nothing is recorded. A stopped recording waits here until it is sent or thrown away. */
    val recording: StateFlow<Recording?>
    val playing: StateFlow<Playing?>
    val microphoneFailed: StateFlow<Boolean>
    fun microphoneFailureSeen()

    /** A message could not be played, for example because its sound is damaged. */
    val playingFailed: StateFlow<Boolean>
    fun playingFailureSeen()

    /** Needs the microphone permission. */
    fun start(roomId: String)

    /** Goes on without the finger. */
    fun lock()
    fun stop()
    fun discard()

    /**
     * False if it was too short, and then nothing is sent. When the finger is lifted, call it only if the recording is
     * not [Recording.isStopped] yet: one that live talk, an SOS or a call has stopped waits for a tap.
     */
    suspend fun send(replyTo: MessageId? = null): Boolean
    fun playOrStop(roomId: String, id: MessageId)
}
