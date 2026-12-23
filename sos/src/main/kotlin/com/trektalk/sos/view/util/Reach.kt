package com.trektalk.sos.view.util

import com.trektalk.shared.domain.sos.OwnSos
import com.trektalk.shared.domain.sos.SosSquad

/** How far this phone's own SOS got. */
internal enum class Reach {
    /** On a trek with "Only me". The user sends a text, and the app cannot see whether they did. */
    OnlyContact,
    NoSquad,
    NotSent,

    /** Some squads have it, and others do not. */
    Partly,

    /** Every squad has it. Only then may the app say "Sent" without a number. */
    Sent,
}

/** An answer also proves that the squad has it. */
internal val SosSquad.hasIt: Boolean get() = sentAt != null || answers.isNotEmpty()

internal val OwnSos.reach: Reach
    get() = when {
        onlyContact -> Reach.OnlyContact
        squads.isEmpty() -> Reach.NoSquad
        squads.none { it.hasIt } -> Reach.NotSent
        squads.all { it.hasIt } -> Reach.Sent
        else -> Reach.Partly
    }
