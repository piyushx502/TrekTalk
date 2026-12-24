package com.trektalk.shared.domain.voice

import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.OpusPacket

const val OPUS_PACKET_MILLIS = 20
const val PACKETS_PER_PIECE = 25 // Half a second
const val MAX_TALK_PACKETS = 15_000 / OPUS_PACKET_MILLIS

/** Shorter talks are taken for an accidental touch. */
const val MIN_TALK_PACKETS = 500 / OPUS_PACKET_MILLIS
const val MAX_TALK_WAIT_SECONDS = 30 * 60L

/** As long as everything else in the chat. */
const val KEEP_TALKS_SECONDS = KEEP_CHAT_SECONDS

/** Collected before playing starts, so that uneven 4G does not cause gaps. */
private const val START_PIECES = 2
private const val START_MILLIS = 700L

/** A missing piece is skipped after this, if later ones have arrived. */
private const val SKIP_MILLIS = 500L

/** A talk without an end is over after this much silence. */
private const val SILENCE_MILLIS = 3_000L
private const val MAX_PIECES = MAX_TALK_PACKETS / PACKETS_PER_PIECE + 2
private const val MAX_WAITING_TALKS = 12

data class TalkId(val senderId: Long, val talkId: Long)

/** What the loudspeaker should do next. */
sealed interface NextSound {
    /** Nothing to play now. */
    data object Nothing : NextSound

    /** Part of [talk] is on its way. Ask again shortly. */
    data class Wait(val talk: TalkId) : NextSound
    data class Play(val talk: TalkId, val packets: List<OpusPacket>) : NextSound

    /** The talk is over. If not [complete], the listener missed part of it. */
    data class End(val talk: TalkId, val complete: Boolean) : NextSound
}

/**
 * Puts arriving pieces in order and decides when to play them, one talk after the other.
 * Times are in milliseconds from any clock that only goes forward. Safe to use from several threads.
 */
class LiveTalks {
    private class Talk(val id: TalkId, val startedAt: Long) {
        val pieces = mutableMapOf<Int, List<OpusPacket>>()
        var lastIndex: Int? = null
        var newestAt = startedAt
        var nextIndex = 0
        var playing = false
        var stuckSince: Long? = null
        var skipped = false

        /** Every piece from the first to the last has arrived. */
        val isComplete get() = lastIndex?.let { last -> (0..last).all { it in pieces } } ?: false
        fun isArriving(now: Long) = lastIndex == null && now - newestAt < SILENCE_MILLIS
    }

    private val talks = ArrayDeque<Talk>()

    /** Talks that are over, so a late piece does not start them again. */
    private val over = LinkedHashSet<TalkId>()

    /** Returns true if the piece was kept in an active talk. */
    @Synchronized
    fun add(senderId: Long, piece: Content.VoiceChunk, now: Long): Boolean {
        val id = TalkId(senderId, piece.talkId)
        val invalidPiece = piece.index !in 0 until MAX_PIECES ||
            piece.opusPackets.size > 2 * PACKETS_PER_PIECE ||
            (!piece.isLast && piece.opusPackets.isEmpty())
        if (id in over || invalidPiece) return false
        var talk = talks.find { it.id == id }
        if (talk == null) {
            if (talks.size >= MAX_WAITING_TALKS) return false
            talk = Talk(id, now).also(talks::addLast)
        }
        talk.pieces.getOrPut(piece.index) { piece.opusPackets }
        talk.newestAt = now
        if (piece.isLast) talk.lastIndex = piece.index
        return true
    }

    /** Somebody is talking, or a talk still has to be played. */
    @Synchronized
    fun isBusy(now: Long): Boolean = talks.any {
        it.playing || it.isArriving(now) || it.pieces.size > it.nextIndex
    }

    /** The talk is in memory, so its full recording does not have to be listed as missed yet. */
    @Synchronized
    fun isLive(id: TalkId): Boolean = talks.any { it.id == id }

    @Synchronized
    fun next(now: Long): NextSound {
        val talk = talks.firstOrNull() ?: return NextSound.Nothing
        if (!talk.playing) {
            val hasEnough = talk.pieces.size >= START_PIECES || talk.lastIndex != null
            if (!hasEnough && now - talk.startedAt < START_MILLIS) return NextSound.Wait(talk.id)
            talk.playing = true
            talk.nextIndex = talk.pieces.keys.min() // Above 0 if the phone connected in the middle.
            talk.skipped = talk.nextIndex > 0
        }
        val packets = talk.pieces[talk.nextIndex]
        if (packets != null) {
            talk.nextIndex++
            talk.stuckSince = null
            return NextSound.Play(talk.id, packets)
        }
        val last = talk.lastIndex
        if (last != null && talk.nextIndex > last) return end(talk)
        val stuckSince = talk.stuckSince ?: now.also { talk.stuckSince = it }
        val later = talk.pieces.keys.filter { it > talk.nextIndex }.minOrNull()
        if (later != null && now - stuckSince >= SKIP_MILLIS) {
            talk.nextIndex = later
            talk.skipped = true
            return next(now)
        }
        if (now - talk.newestAt >= SILENCE_MILLIS) return end(talk)
        return NextSound.Wait(talk.id)
    }

    /** Stops the current talk, for example because a phone call came in. */
    @Synchronized
    fun drop(id: TalkId): NextSound.End? = talks.find { it.id == id }?.let {
        it.skipped = true
        end(it)
    }

    private fun end(talk: Talk): NextSound.End {
        talks.remove(talk)
        over += talk.id
        if (over.size > 200) over.remove(over.first())
        return NextSound.End(talk.id, complete = talk.isComplete && !talk.skipped)
    }
}

/** Turns the microphone's packets into pieces and the full recording. */
class TalkCutter(val talkId: Long) {
    private val packets = mutableListOf<OpusPacket>()
    private var sent = 0
    private var nextIndex = 0

    val size: Int get() = packets.size
    val isFull: Boolean get() = packets.size >= MAX_TALK_PACKETS
    val isLongEnough: Boolean get() = packets.size >= MIN_TALK_PACKETS
    val recording: Content.VoiceClip get() = Content.VoiceClip(talkId, packets.toList())

    /** Returns a piece when one is ready to be sent. */
    fun add(packet: OpusPacket): Content.VoiceChunk? {
        if (isFull) return null
        packets += packet
        // One packet stays back, so the last piece is never empty.
        return if (packets.size - sent > PACKETS_PER_PIECE) piece(PACKETS_PER_PIECE, isLast = false) else null
    }

    fun finish(): Content.VoiceChunk = piece(packets.size - sent, isLast = true)

    private fun piece(count: Int, isLast: Boolean): Content.VoiceChunk {
        val piece = Content.VoiceChunk(talkId, nextIndex++, isLast, packets.subList(sent, sent + count).toList())
        sent += count
        return piece
    }
}
