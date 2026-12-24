package com.trektalk.shared.domain.voice

import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.OpusPacket
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TalksTest {
    private val talks = LiveTalks()
    private fun packet(n: Int) = OpusPacket(byteArrayOf(n.toByte(), (n shr 8).toByte()))

    private fun talk(id: Long, packets: Int): Pair<TalkCutter, List<Content.VoiceChunk>> {
        val cutter = TalkCutter(id)
        val pieces = (0 until packets).mapNotNull { cutter.add(packet(it)) } + cutter.finish()
        return cutter to pieces
    }

    /** Plays like the app does: asks, and while a piece plays, time passes. [arrivals] are times with pieces. */
    private fun play(arrivals: List<Triple<Long, Long, Content.VoiceChunk>>, until: Long = 60_000): Played {
        val result = Played()
        val waiting = arrivals.sortedBy { it.first }.toMutableList()
        var now = 0L
        fun deliver() {
            while (waiting.isNotEmpty() && waiting.first().first <= now) {
                waiting.removeAt(0).let {
                    talks.add(it.second, it.third, it.first)
                }
            }
        }
        while (now < until) {
            deliver()
            when (val next = talks.next(now)) {
                is NextSound.Play -> {
                    if (result.sound[next.talk] == null) result.starts[next.talk] = now
                    result.sound.getOrPut(next.talk) { mutableListOf() } += next.packets
                    now += next.packets.size * OPUS_PACKET_MILLIS
                }
                is NextSound.End -> result.ends += next to now
                else -> now += 20
            }
        }
        return result
    }

    private class Played {
        val starts = mutableMapOf<TalkId, Long>()
        val sound = mutableMapOf<TalkId, MutableList<OpusPacket>>()
        val ends = mutableListOf<Pair<NextSound.End, Long>>()
    }

    private fun arriving(sender: Long, pieces: List<Content.VoiceChunk>, delay: (Int) -> Long) =
        pieces.mapIndexed { i, piece -> Triple((i + 1) * 500L + delay(i), sender, piece) }

    @Test
    fun `cutting keeps every packet, whatever the length`() {
        for (length in 1..MAX_TALK_PACKETS + 30) {
            val (cutter, pieces) = talk(1, length)
            val kept = minOf(length, MAX_TALK_PACKETS)
            assertEquals(kept, cutter.recording.opusPackets.size)
            assertEquals(cutter.recording.opusPackets, pieces.flatMap { it.opusPackets })
            assertEquals(pieces.indices.toList(), pieces.map { it.index })
            assertEquals(listOf(pieces.last()), pieces.filter { it.isLast })
            assertTrue(pieces.all { it.opusPackets.size in 1..PACKETS_PER_PIECE })
        }
        assertFalse(talk(1, 24).first.isLongEnough)
        assertTrue(talk(1, 25).first.isLongEnough)
    }

    @Test
    fun `a talk on uneven 4G plays completely, in order and soon`() {
        val random = Random(1)
        repeat(100) {
            val id = it.toLong()
            val (cutter, pieces) = talk(id, 300)
            val played = onUneven4G(pieces) { random.nextLong(50, 450) }
            assertEquals(cutter.recording.opusPackets, played.sound.getValue(TalkId(7, id)))
            assertTrue(played.ends.single().first.complete)
            val start = played.starts.values.single()
            assertTrue(start <= 1_500, "started $start ms after speaking began")
        }
    }

    private fun onUneven4G(pieces: List<Content.VoiceChunk>, delay: (Int) -> Long) =
        play(arriving(7, pieces, delay), until = 20_000)

    @Test
    fun `mixed up and repeated pieces play once and in order`() {
        val (cutter, pieces) = talk(5, 200)
        val mixed = listOf(1, 0, 0, 3, 2, 2, 5, 4, 7, 6, 7).mapIndexed { i, piece ->
            Triple(400L + i * 60, 7L, pieces[piece])
        }
        val played = play(mixed, 20_000)
        assertEquals(cutter.recording.opusPackets, played.sound.values.single())
        assertTrue(played.ends.single().first.complete)
    }

    @Test
    fun `a lost piece is skipped and the talk counts as missed`() {
        val (_, pieces) = talk(5, 200)
        val played = play(arriving(7, pieces) { 100 }.filter { it.third.index != 3 }, 20_000)
        assertEquals(175, played.sound.values.single().size)
        assertFalse(played.ends.single().first.complete)
    }

    @Test
    fun `without an end the channel is free after 3 seconds`() {
        val (_, pieces) = talk(5, 200)
        val played = play(arriving(7, pieces) { 100 }.take(4), 20_000)
        val (end, time) = played.ends.single()
        assertFalse(end.complete)
        assertTrue(time in 5_100..5_200, "$time")
        assertFalse(talks.isBusy(time))
        // A late piece does not start it again.
        talks.add(7, pieces.last(), time)
        assertEquals(NextSound.Nothing, talks.next(time))
    }

    @Test
    fun `joining in the middle plays the rest, but counts as missed`() {
        val (_, pieces) = talk(5, 200)
        val played = play(arriving(7, pieces) { 100 }.drop(4), 20_000)
        assertEquals(100, played.sound.values.single().size)
        assertFalse(played.ends.single().first.complete)
    }

    @Test
    fun `two people at once are played one after the other`() {
        val (first, a) = talk(1, 200)
        val (second, b) = talk(1, 100)
        val played = play(arriving(7, a) { 100 } + arriving(8, b) { 250 }, 30_000)
        assertEquals(first.recording.opusPackets, played.sound.getValue(TalkId(7, 1)))
        assertEquals(second.recording.opusPackets, played.sound.getValue(TalkId(8, 1)))
        assertEquals(listOf(7L, 8L), played.ends.map { it.first.talk.senderId })
        assertTrue(played.ends.all { it.first.complete })
        assertTrue(played.starts.getValue(TalkId(8, 1)) >= played.ends[0].second)
    }

    @Test
    fun `busy while a talk arrives or waits, and live until it is over`() {
        val (_, pieces) = talk(5, 50)
        assertFalse(talks.isBusy(0))
        talks.add(7, pieces[0], 0)
        assertTrue(talks.isBusy(0) && talks.isLive(TalkId(7, 5)))
        talks.add(7, pieces[1], 100)
        assertTrue(talks.isBusy(100))
        assertEquals(false, talks.drop(TalkId(7, 5))?.complete)
        assertFalse(talks.isBusy(100) || talks.isLive(TalkId(7, 5)))
        assertNull(talks.drop(TalkId(7, 5)))
    }

    @Test
    fun `a member with a broken app cannot fill the memory`() {
        assertFalse(talks.add(7, Content.VoiceChunk(1, 60_000, false, listOf(packet(1))), 0))
        assertFalse(talks.add(7, Content.VoiceChunk(1, -1, false, listOf(packet(1))), 0))
        assertFalse(talks.add(7, Content.VoiceChunk(1, 0, false, emptyList()), 0))
        assertFalse(talks.add(7, Content.VoiceChunk(1, 0, false, List(1_000) { packet(1) }), 0))
        assertEquals(NextSound.Nothing, talks.next(0))
        for (id in 1L..1_000) {
            val kept = talks.add(7, Content.VoiceChunk(id, 0, false, listOf(packet(1))), 0)
            assertEquals(id <= 12L, kept)
        }
        assertEquals(12, (1L..1_000).count { talks.isLive(TalkId(7, it)) })
    }
}
