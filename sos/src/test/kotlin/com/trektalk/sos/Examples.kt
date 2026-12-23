package com.trektalk.sos

import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.sos.OwnSos
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.sos.SosAnswer
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.presentation.sos.SosState

// The same people and places for the pictures and the tests.

internal const val NOW = 1_790_000_000L
internal const val LONG_NAME = "Lakshminarayanan Venkatasubramanian"

internal val here = TrackPoint(1, 1, (NOW - 130) * 1000, 30.13673, 79.194, 6f, 2100.0, 1f, 0f)

/** Started a moment ago, and not on the server yet. */
internal val justStarted = OwnSos(1, startedAt = NOW - 5)
internal val notSent = SosState(justStarted, roomId = "room", whereabouts = Whereabouts(NOW, here))
internal val stillNotSent = notSent.copy(own = justStarted.copy(startedAt = NOW - 95))
internal val sent = notSent.copy(own = justStarted.copy(sentAt = NOW - 3, sentRoomId = "room"))
internal val answered = sent.copy(answers = answers("Meera"))
internal val noSquad = notSent.copy(roomId = null)

internal fun answers(vararg names: String?) = names.mapIndexed { id, name -> SosAnswer(1, id.toLong(), name) }

/** 2.1 km to the north-east of [here]. */
internal val alert = SosAlert(
    "room", 1, 1, "Meera", NOW - 40, NOW + 500, 30.14992, 79.20927, NOW - 50, 41,
)
internal val seen = alert.copy(seen = true)
internal val old = seen.copy(
    time = NOW - 5_000, alarmUntil = NOW - 4_000, positionTime = NOW - 5_400, batteryPercent = 9,
)
internal val ended = seen.copy(endedAt = NOW - 20)
internal val withoutPlace = alert.copy(latitude = null, longitude = null, positionTime = null)

internal val watching = SosState(whereabouts = Whereabouts(NOW, here))

/** The own position is 3 hours old. */
internal fun SosState.withOldPlace() =
    copy(whereabouts = whereabouts.copy(position = here.copy(time = (NOW - 11_000) * 1000)))
