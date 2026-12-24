package com.trektalk.app.voice

import android.util.Log
import com.trektalk.shared.data.voice.Loudness
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.voice.OPUS_PACKET_MILLIS
import com.trektalk.shared.domain.voice.Wave
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val SAMPLES_PER_PACKET = PLAY_RATE * OPUS_PACKET_MILLIS / 1000

/** Decodes the sound without playing it. One at a time, because a phone has only a few decoders. */
class PhoneLoudness : Loudness {
    private val lock = Mutex()

    override suspend fun bars(packets: List<OpusPacket>, count: Int): List<Float> = lock.withLock {
        withContext(Dispatchers.IO) {
            val wave = Wave(packets.size.toLong() * SAMPLES_PER_PACKET, count)
            try {
                OpusDecoder().use { decoder ->
                    for (packet in packets) {
                        currentCoroutineContext().ensureActive()
                        decoder.decode(packet).forEach { sound -> sound.forEachSample(wave::add) }
                    }
                    decoder.finish().forEach { sound -> sound.forEachSample(wave::add) }
                }
                wave.bars()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PhoneLoudness", "A sound could not be measured", e)
                List(count) { 0f }
            }
        }
    }
}

/** Calls [use] for each sample of 16-bit sound, as Android's codec and microphone give it. */
internal inline fun ByteArray.forEachSample(use: (Short) -> Unit) {
    for (i in 0 until size - 1 step 2) use(((this[i + 1].toInt() shl 8) or (this[i].toInt() and 0xFF)).toShort())
}
