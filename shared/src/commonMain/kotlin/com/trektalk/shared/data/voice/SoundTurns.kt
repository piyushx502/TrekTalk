package com.trektalk.shared.data.voice

import kotlin.concurrent.Volatile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The one owner of the microphone and the loudspeaker. Call it from one thread.
 *
 * Live talk comes first: it stops whatever else plays or records. Nothing else starts until it is over. Apart from live
 * talk there is one turn at a time. The newest replaces what plays, but never a recording.
 */
class SoundTurns {
    /** Something that is not live. */
    class Turn internal constructor(internal val isRecording: Boolean) {
        internal lateinit var job: Job

        /** A recording looks at this and ends by itself, so that nothing of it is lost. */
        @Volatile
        var isStopped = false
            private set

        fun stop() {
            isStopped = true
            if (!isRecording) job.cancel()
        }
    }

    private val turns = mutableListOf<Turn>()
    private var live = 0

    /** Hearing and talking may overlap: whoever began to talk may finish when somebody else starts. */
    suspend fun <T> live(action: suspend () -> T): T {
        live++
        try {
            val others = turns.toList()
            others.forEach { it.stop() }
            others.forEach { it.job.join() }
            return action()
        } finally {
            live--
        }
    }

    /** Runs [action] when the sound is free. Returns null, and does nothing, if live talk or a recording has it. */
    fun start(scope: CoroutineScope, isRecording: Boolean, action: suspend (Turn) -> Unit): Turn? {
        if (live > 0 || turns.any { it.isRecording && !it.isStopped }) return null
        val earlier = turns.toList()
        earlier.forEach { it.stop() }
        val turn = Turn(isRecording)
        turns += turn
        // Lazy, so that the job is known before anything can stop it.
        turn.job = scope.launch(start = CoroutineStart.LAZY) {
            earlier.forEach { it.job.join() }
            action(turn)
        }
        turn.job.invokeOnCompletion { turns -= turn }
        turn.job.start()
        return turn
    }
}
