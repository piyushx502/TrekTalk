package com.trektalk.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.trektalk.app.voice.OpusDecoder
import com.trektalk.app.voice.OpusEncoder
import com.trektalk.app.voice.PLAY_RATE
import com.trektalk.app.voice.PhoneLoudspeaker
import com.trektalk.app.voice.RECORD_PACKET_BYTES
import com.trektalk.app.voice.RECORD_RATE
import com.trektalk.shared.domain.message.OpusPacket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Needs Android's own sound codec. Run it on a virtual phone only: afterwards the app and its treks are deleted. */
@RunWith(AndroidJUnit4::class)
class SoundTest {
    private fun tone(hertz: Int, packets: Int) = List(packets) { packet ->
        val samples = RECORD_PACKET_BYTES / 2
        ByteBuffer.allocate(RECORD_PACKET_BYTES).order(ByteOrder.LITTLE_ENDIAN).also { buffer ->
            repeat(samples) { i ->
                val time = (packet * samples + i).toDouble() / RECORD_RATE
                buffer.putShort((8_000 * sin(2 * PI * hertz * time)).toInt().toShort())
            }
        }.array()
    }

    private fun encode(sound: List<ByteArray>): List<OpusPacket> =
        OpusEncoder().use { encoder -> sound.flatMap(encoder::encode) + encoder.finish() }

    private fun decode(packets: List<OpusPacket>): ShortArray {
        val bytes = OpusDecoder().use { decoder ->
            packets.flatMap(decoder::decode) + decoder.finish()
        }
            .fold(ByteArray(0)) { all, next -> all + next }
        val samples = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return ShortArray(bytes.size / 2).also { samples.get(it) }
    }

    /** How much of the sound is at this pitch. */
    private fun ShortArray.strength(hertz: Int): Double {
        var a = 0.0
        var b = 0.0
        forEachIndexed { i, sample ->
            a += sample * cos(2 * PI * hertz * i / PLAY_RATE)
            b += sample * sin(2 * PI * hertz * i / PLAY_RATE)
        }
        return hypot(a, b) * 2 / size
    }

    @Test
    fun speechSurvivesAtTheRightSpeedAndSize() {
        val packets = encode(tone(440, 250))
        assertTrue("${packets.size} packets", packets.size in 249..252)
        val bytes = packets.sumOf { it.bytes.size }
        assertTrue("$bytes bytes for 5 seconds", bytes in 2_000..16_000)
        val heard = decode(packets)
        assertTrue("${heard.size} samples", abs(heard.size - 5 * PLAY_RATE) <= PLAY_RATE / 10)
        val middle = heard.copyOfRange(PLAY_RATE, 4 * PLAY_RATE)
        assertTrue("440 Hz: ${middle.strength(440)}", middle.strength(440) > 4_000)
        assertTrue("880 Hz: ${middle.strength(880)}", middle.strength(880) < 1_000)
    }

    @Test
    fun aTalkThatStartsInTheMiddleCanBeDecoded() {
        val heard = decode(encode(tone(440, 200)).drop(100))
        assertTrue("${heard.size}", heard.size > PLAY_RATE)
        assertTrue(heard.copyOfRange(PLAY_RATE / 2, PLAY_RATE).strength(440) > 3_000)
    }

    @Test
    fun theLoudspeakerTakesAsLongAsTheTalk() = runBlocking {
        val loudspeaker = PhoneLoudspeaker(InstrumentationRegistry.getInstrumentation().targetContext)
        val packets = encode(tone(440, 150)).take(150)
        repeat(2) {
            val begin = System.nanoTime()
            for (piece in packets.chunked(25)) assertEquals(true, loudspeaker.play(piece))
            loudspeaker.finish()
            val millis = (System.nanoTime() - begin) / 1_000_000
            assertTrue("$millis ms", millis in 2_800..4_500)
        }
    }

    @Test
    fun damagedSoundDoesNotCrash() = runBlocking {
        val loudspeaker = PhoneLoudspeaker(InstrumentationRegistry.getInstrumentation().targetContext)
        val junk = List(25) { OpusPacket(ByteArray(40) { i -> (i * 37 + it).toByte() }) }
        runCatching { loudspeaker.play(junk) }
        runCatching { loudspeaker.finish() }
        // The next talk still plays.
        assertEquals(true, loudspeaker.play(encode(tone(440, 50))))
        loudspeaker.finish()
    }
}
