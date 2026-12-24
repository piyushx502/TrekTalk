package com.trektalk.app.voice

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaFormat
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.voice.OPUS_PACKET_MILLIS
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder

const val RECORD_RATE = 16_000
const val PLAY_RATE = 48_000
private const val BIT_RATE = 16_000
private const val WAIT_MICROS = 10_000L

/** One packet of recorded sound: 16-bit, one channel. */
const val RECORD_PACKET_BYTES = RECORD_RATE * OPUS_PACKET_MILLIS / 1000 * 2

/** Both throw IllegalStateException or MediaCodec.CodecException if Android's codec fails. */
class OpusEncoder : Closeable {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
    private val info = MediaCodec.BufferInfo()
    private var packets = 0L

    init {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, RECORD_RATE, 1).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, RECORD_PACKET_BYTES)
        }
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
        } catch (e: Throwable) {
            codec.release()
            throw e
        }
    }

    /** [sound] is exactly one packet long, because Android joins packets if it gets more at once. */
    fun encode(sound: ByteArray): List<OpusPacket> {
        codec.feed(sound, packets++ * OPUS_PACKET_MILLIS * 1000)
        return drain(untilEnd = false)
    }

    fun finish(): List<OpusPacket> {
        codec.feedEnd()
        return drain(untilEnd = true)
    }

    private fun drain(untilEnd: Boolean) = buildList {
        codec.drain(info, untilEnd) { bytes -> if (bytes.isNotEmpty()) add(OpusPacket(bytes)) }
    }

    override fun close() = codec.release()
}

class OpusDecoder : Closeable {
    private val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
    private val info = MediaCodec.BufferInfo()
    private var packets = 0L

    init {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, PLAY_RATE, 1).apply {
            // What the start of an Opus file would say: version 1, one channel, nothing to skip, 16 kHz input.
            val head = ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN).put("OpusHead".toByteArray())
                .put(1).put(1).putShort(0).putInt(RECORD_RATE).putShort(0).put(0)
            setByteBuffer("csd-0", head.flip() as ByteBuffer)
            for (name in listOf("csd-1", "csd-2")) {
                val nothing = ByteBuffer.allocate(8).order(ByteOrder.nativeOrder()).putLong(0)
                setByteBuffer(name, nothing.flip() as ByteBuffer)
            }
        }
        try {
            codec.configure(format, null, null, 0)
            codec.start()
        } catch (e: Throwable) {
            codec.release()
            throw e
        }
    }

    /** Returns sound at [PLAY_RATE]: 16-bit, one channel. */
    fun decode(packet: OpusPacket): List<ByteArray> {
        codec.feed(packet.bytes, packets++ * OPUS_PACKET_MILLIS * 1000)
        return drain(untilEnd = false)
    }

    fun finish(): List<ByteArray> {
        codec.feedEnd()
        return drain(untilEnd = true)
    }

    private fun drain(untilEnd: Boolean) = buildList { codec.drain(info, untilEnd, ::add) }

    override fun close() = codec.release()
}

private fun MediaCodec.feed(bytes: ByteArray, timeMicros: Long) {
    val index = inputBuffer()
    checkNotNull(getInputBuffer(index)).apply {
        clear()
        put(bytes)
    }
    queueInputBuffer(index, 0, bytes.size, timeMicros, 0)
}

private fun MediaCodec.feedEnd() =
    queueInputBuffer(inputBuffer(), 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)

private fun MediaCodec.inputBuffer(): Int {
    repeat(100) { dequeueInputBuffer(WAIT_MICROS).let { if (it >= 0) return it } }
    error("The codec does not take sound")
}

private fun MediaCodec.drain(info: MediaCodec.BufferInfo, untilEnd: Boolean, use: (ByteArray) -> Unit) {
    var waits = 0
    while (true) {
        val index = dequeueOutputBuffer(info, if (untilEnd) WAIT_MICROS else 0)
        when {
            index >= 0 -> {
                val isSound = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                val buffer = checkNotNull(getOutputBuffer(index))
                if (isSound && info.size > 0) {
                    buffer.position(info.offset)
                    use(ByteArray(info.size).also { buffer.get(it) })
                }
                releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
            index == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!untilEnd || ++waits > 100) return
        }
    }
}
