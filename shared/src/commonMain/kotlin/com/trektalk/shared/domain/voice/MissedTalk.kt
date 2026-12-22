package com.trektalk.shared.domain.voice

/** What became of somebody else's talk on this phone. The names are saved. */
enum class RecordingState {
    /** Its pieces are being played right now. It is listed only if some were missing. */
    Arriving,
    New,
    Played,

    /** Heard live. Kept without sound, so that a later copy is not listed. */
    Heard,
}

/** A talk in the list, without its sound. [time] is when it was spoken, in Unix seconds. */
data class MissedTalk(
    val roomId: String,
    val senderId: Long,
    val talkId: Long,
    val name: String?,
    val time: Long,
    val lengthMillis: Int,
    val state: RecordingState,
)

/** What became of this phone's own talk. [Sent] means stored on the server, not heard. */
enum class TalkStatus { Waiting, Sent, NotSent }

/** Someone whose talk is playing. The name is null if this phone does not know them. */
data class Speaker(val name: String?)
