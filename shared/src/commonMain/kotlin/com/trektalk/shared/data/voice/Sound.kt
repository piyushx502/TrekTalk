package com.trektalk.shared.data.voice

import com.trektalk.shared.domain.message.OpusPacket
import kotlinx.coroutines.flow.Flow

/** Gives packets of speech until [record]'s condition says stop. Throws if the microphone is not available. */
interface Microphone {
    fun record(keepGoing: () -> Boolean): Flow<OpusPacket>
}

interface Loudspeaker {
    /** Suspends while playing. Returns false if nothing may be played now, such as during a phone call. */
    suspend fun play(packets: List<OpusPacket>): Boolean

    /** Plays what is left, then lets music continue. Always call it after a talk. */
    suspend fun finish()
}

/** Works out how loud a recording is at each moment, from 0 to 1, to draw it. */
interface Loudness {
    suspend fun bars(packets: List<OpusPacket>, count: Int = 40): List<Float>
}
