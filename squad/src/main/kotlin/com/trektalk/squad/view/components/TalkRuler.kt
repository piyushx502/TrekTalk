package com.trektalk.squad.view.components

import com.trektalk.shared.domain.voice.MAX_TALK_PACKETS
import com.trektalk.shared.domain.voice.OPUS_PACKET_MILLIS

/** How long a talk can be. */
const val MAX_TALK_SECONDS = MAX_TALK_PACKETS * OPUS_PACKET_MILLIS / 1000

/** On a ruler of a talk, every fifth second has a longer mark. */
internal const val LONG_MARK = 5
