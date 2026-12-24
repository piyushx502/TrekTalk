package com.trektalk.sos

import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.sos.OwnSos
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.sos.SosAnswer
import com.trektalk.shared.domain.sos.SosSquad
import com.trektalk.shared.domain.sos.TextStatus
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.sos.view.screens.OwnActions

// The same people and places for the pictures and the tests.

internal const val NOW = 1_790_000_000L
internal const val LONG_NAME = "Lakshminarayanan Venkatasubramanian"

internal val here = TrackPoint(1, 1, (NOW - 130) * 1000, 30.13673, 79.194, 6f, 2100.0, 1f, 0f)

/** Started a moment ago, and not on the server yet. */
internal val justStarted = OwnSos(1, startedAt = NOW - 5)
internal val notSent = sosTo(squad("room", listOf("Meera")))
internal val stillNotSent = notSent.copy(own = notSent.own?.copy(startedAt = NOW - 95))
internal val sent = sosTo(squad("room", listOf("Meera"), sentAt = NOW - 3))
internal val answered = sosTo(squad("room", listOf("Meera"), sentAt = NOW - 3, answers("Meera")))
internal val noSquad = sosTo()

private val family = squad("family", listOf("Ravi", "Noor"), sentAt = NOW - 3, answers("Ravi"))
private val walkers = squad("walkers", listOf("Tenzin", "Dev", "Asha", LONG_NAME, "Li", "Jo"), sentAt = NOW - 4)
private val office = squad("office", listOf("Sam"))

/** Without a trek, to squads of which not all have it. */
internal val partlySent = sosTo(family, walkers, office)
internal val sentToAll = sosTo(family.copy(answers = emptyList()), walkers)
internal val sentToNone = sosTo(office, squad("empty", emptyList()))

/** On a trek with "Only me". */
internal val onlyContact = notSent.copy(
    own = justStarted.copy(onlyContact = true), squadCount = 3, emergencyNumber = "98765 43210",
)
internal val onlyContactNoNumber = onlyContact.copy(emergencyNumber = "")

/** The app texts by itself: how far it got, and what the page looks like then. */
internal val texts = listOf(
    TextStatus.Sending(), TextStatus.Sending(isSlow = true), TextStatus.Trying, TextStatus.Failed, TextStatus.Unknown,
    TextStatus.Sent(NOW - 60, hasPosition = false), TextStatus.Sent(NOW - 60, hasPosition = true),
)
internal fun SosState.texted(status: TextStatus) = copy(text = status, emergencyNumber = "+91 98765 43210")

internal val noActions = OwnActions({}, {}, {}, {}, {}, {})

private fun sosTo(vararg squads: SosSquad) = SosState(
    justStarted.copy(squads = squads.toList()), squadCount = squads.size, whereabouts = Whereabouts(NOW, here),
)

private fun squad(
    roomId: String, people: List<String>, sentAt: Long? = null, answers: List<SosAnswer> = emptyList(),
) = SosSquad(roomId, sentAt, people, answers)

/** Answers to an SOS that went to one squad. */
internal fun answeredBy(vararg names: String?) = sosTo(squad("room", listOf("Meera"), NOW - 3, answers(*names)))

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
