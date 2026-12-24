package com.trektalk.shared.data.voice

import com.trektalk.shared.domain.message.OpusPacket
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** Gives packets of speech until [record]'s condition says stop. Throws if the microphone is not available. */
interface Microphone {
    fun record(keepGoing: () -> Boolean): Flow<OpusPacket>

    /** How loud it is now, from 0 to 1. Only useful while recording. */
    fun level(): Float = 0f
}

interface Loudspeaker {
    /** Suspends while playing. Returns false if nothing may be played now, such as during a phone call. */
    suspend fun play(packets: List<OpusPacket>): Boolean

    /** Plays what is left, then lets music continue. Always call it or [cutOff] after a talk. */
    suspend fun finish()

    /** Like [finish], but silent at once. */
    suspend fun cutOff() = finish()
}

/** Measures sound for the wave of a voice message. */
interface Loudness {
    /** [count] bars from 0 to 1, from the start to the end. All are 0 if the sound is damaged. */
    suspend fun bars(packets: List<OpusPacket>, count: Int = 40): List<Float>
}

/** Returns false if it could not be played, also because the sound is damaged. */
internal suspend fun Loudspeaker.tryToPlay(packets: List<OpusPacket>): Boolean = try {
    play(packets)
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    false
}

/** Frees the loudspeaker in any case, also when the caller was cancelled. */
internal suspend fun Loudspeaker.free(cutOff: Boolean = false) = withContext(NonCancellable) {
    try {
        if (cutOff) cutOff() else finish()
    } catch (_: Exception) {
        // The sound is over in any case.
    }
}
