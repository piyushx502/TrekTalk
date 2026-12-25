package com.trektalk.shared.data.squad

import com.trektalk.shared.storage.Lane
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest

/** An hour at most, because then the server may have deleted something old and have room again. */
private val PHOTO_PAUSES = listOf(60L, 5 * 60L, 15 * 60L, 60 * 60L)

/** Shorter than for photos: what was said live is given up after half an hour, and needs several tries before that. */
private val VOICE_PAUSES = listOf(60L, 5 * 60L)

/**
 * How long large messages wait after the server has refused more of them. Each try uploads a whole photo or recording
 * for nothing, so the pauses grow. They go on across connections, because a weak signal reconnects often.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class Patience(private val pauses: List<Long>, private val now: () -> Long) {
    private inner class Pause(val step: Int, val since: Long) {
        fun rest(now: Long) = pauses[step].let { (it - (now - since)).coerceIn(0, it) }
    }

    private val pause = MutableStateFlow<Pause?>(null)
    val isWaiting: Boolean get() = (pause.value?.rest(now()) ?: 0) > 0

    /** Something was refused, and nothing was stored since. */
    val hasRefused: Boolean get() = pause.value != null

    fun refused() {
        val step = pause.value?.let { it.step + 1 } ?: 0
        pause.value = Pause(step.coerceAtMost(pauses.lastIndex), now())
    }

    /** The server takes them again, or the user wants to know now. */
    fun startOver() {
        pause.value = null
    }

    /** Returns when the next try is due. */
    suspend fun untilDue() {
        // The clock of the phone was set back. Without this, each connection would wait for the whole pause again.
        pause.value?.let { if (now() < it.since) pause.value = Pause(it.step, now()) }
        pause.mapLatest { it?.let { delay(it.rest(now()) * 1000) } }.first()
    }
}

/** When each kind of message of one squad may leave this phone. */
internal class SendingTurns(now: () -> Long) {
    private val patience = mapOf(Lane.Voice to Patience(VOICE_PAUSES, now), Lane.Photo to Patience(PHOTO_PAUSES, now))

    /** A voice message is on its way or could be. Photos wait for it. */
    private val isVoiceWaiting = MutableStateFlow(false)

    /** What waits because the server has refused more of it is tried again at once. */
    fun tryNow() {
        // Before the photos wake up, or one of them would leave together with the voice message.
        if (patience.getValue(Lane.Voice).hasRefused) isVoiceWaiting.value = true
        patience.values.forEach { it.startOver() }
    }

    /** Photos may have an allowance of their own, and must not wait an hour for the one of the voice messages. */
    fun added(lane: Lane) {
        if (lane == Lane.Voice) isVoiceWaiting.value = !patience.getValue(lane).isWaiting
    }

    suspend fun untilDue(lane: Lane) {
        patience[lane]?.untilDue()
        if (lane == Lane.Photo) isVoiceWaiting.first { !it }
    }

    /** The next message was looked for in the outbox. */
    fun looked(lane: Lane, isFound: Boolean) {
        // The user may have deleted what was refused.
        if (!isFound) patience[lane]?.startOver()
        if (lane == Lane.Voice) isVoiceWaiting.value = isFound
    }

    /** The server takes no more of them for now. */
    suspend fun refused(lane: Lane) {
        patience[lane]?.refused() ?: delay(if (lane == Lane.Urgent) 10_000 else 60_000)
        added(lane)
    }

    fun stored(lane: Lane) {
        patience[lane]?.startOver()
    }
}
