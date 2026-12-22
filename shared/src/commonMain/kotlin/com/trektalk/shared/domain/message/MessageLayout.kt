package com.trektalk.shared.domain.message

/** Sizes, in bytes, of the fixed parts of every TrekTalk message. */
object MessageLayout {
    const val VERSION_BYTES = 1
    const val TYPE_BYTES = 1
    const val SENDER_ID_BYTES = 8
    const val SESSION_BYTES = 4
    const val SEQ_BYTES = 4
    const val TIME_BYTES = 4
    const val IV_BYTES = 12
    const val TAG_BYTES = 16

    /** Readable but protected fields at the start of the message. */
    const val HEADER_BYTES =
        VERSION_BYTES + TYPE_BYTES + SENDER_ID_BYTES + SESSION_BYTES + SEQ_BYTES + TIME_BYTES

    /** Everything except the encrypted content. */
    const val OVERHEAD_BYTES = HEADER_BYTES + IV_BYTES + TAG_BYTES
}
