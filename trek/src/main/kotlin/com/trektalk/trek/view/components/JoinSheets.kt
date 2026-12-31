package com.trektalk.trek.view.components

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.shared.domain.squad.*
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.metersBetween
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.R

/** What has to be asked before somebody joins. */
internal enum class JoinCase { Join, GoesOn, Unfinished, Over }

/** The others who are on the trek of this squad. */
internal fun SquadSummary.othersOnTrek(): List<Face> = trek?.onTrek.orEmpty().mapNotNull { person ->
    member(person)?.let { Face(it.name, it.senderId.toInt(), it.picture?.bytes) }
}

/** Above Start trek, while a squad is on a trek without this phone. */
@Composable
internal fun JoinCard(squad: SquadSummary, now: () -> Long, onWho: () -> Unit, onJoin: () -> Unit) {
    val trek = squad.trek ?: return
    val silent = trek.silentSince
    val seen = trek.onTrek.mapNotNull { squad.member(it)?.lastSeen }.maxOrNull()
    val detail = when {
        silent != null -> stringResource(DesignR.string.trek_no_news, momentText(silent))
        seen != null -> stringResource(R.string.seen_ago, agoText((now() - seen).coerceAtLeast(0)))
        else -> stringResource(DesignR.string.trek_since, momentText(trek.startedAt))
    }
    TrekBar(
        squad.othersOnTrek(), stringResource(R.string.trek_of, squad.name()), detail, onWho, onJoin,
        isSilent = silent != null, ground = LocalPageColors.current.card,
    )
}

/**
 * Asks once more before this phone goes on the trek of a squad, because its position is shared from then on. Nothing is
 * recorded before the answer. Taking the sheet away is no answer.
 */
@Composable
internal fun JoinSheet(
    state: TrekState, usualMode: TrackingMode?, actions: TrekActions, sosButton: @Composable (Modifier) -> Unit,
    onContinue: () -> Unit,
) {
    val ways = actions.join
    val roomId = state.joiningRoomId ?: return
    val company = keptDuringSos(state.company)
    // It may need a moment until the squads are read.
    if (!company.isKnown) return
    val squad = company.squads.find { it.roomId == roomId }
    val isItsSquad = company.chosenSquad?.roomId == roomId
    val isOnIt = state.isRecording && isItsSquad
    if (state.isSosActive || squad == null || isOnIt) {
        LaunchedEffect(Unit) { ways.onAnswered() }
        return
    }
    val case = keptDuringSos(joinCase(state, squad))
    var mode by rememberSaveable { mutableStateOf(usualMode ?: TrackingMode.Endurance) }
    PageSheet(null, ways.onAnswered, sosButton) { close ->
        GuardedSwap(case, Flow.glideFor(Flow.OPEN)) { shown ->
            // A second tap must not do it twice.
            var isTapped by remember { mutableStateOf(false) }
            JoinContent(
                shown, squad, company.chosenSquad?.name(), mode.takeIf { usualMode == null }, { mode = it },
                onYes = {
                    when {
                        isTapped || SosTouch.isHeld -> Unit

                        // The question about joining comes next, in the same sheet.
                        shown == JoinCase.Unfinished && !isItsSquad && actions.mayStart() -> {
                            isTapped = true
                            onContinue()
                        }

                        else -> close {
                            when (shown) {
                                JoinCase.Unfinished -> if (isItsSquad && actions.mayStart()) onContinue()
                                JoinCase.Over -> Unit
                                JoinCase.GoesOn -> ways.onJoin(roomId, mode)
                                JoinCase.Join -> if (actions.mayStart()) ways.onJoin(roomId, mode)
                            }
                        }
                    }
                },
                onNo = {
                    when {
                        isTapped || SosTouch.isHeld -> Unit

                        shown == JoinCase.Unfinished -> {
                            isTapped = true
                            actions.onFinishInterrupted()
                        }

                        else -> close { ways.onNotComing(roomId) }
                    }
                },
            )
        }
    }
}

private fun joinCase(state: TrekState, squad: SquadSummary): JoinCase = when {
    state.current != null && !state.isRecording -> JoinCase.Unfinished
    squad.trek == null -> JoinCase.Over
    state.isRecording -> JoinCase.GoesOn
    else -> JoinCase.Join
}

/** The [mode] is null if it is not asked here. */
@Composable
internal fun JoinContent(
    case: JoinCase, squad: SquadSummary, old: String?, mode: TrackingMode?, onMode: (TrackingMode) -> Unit,
    onYes: () -> Unit, onNo: () -> Unit,
) = Column(Modifier.fillMaxWidth()) {
    val name = squad.name()
    SheetHead(
        when (case) {
            JoinCase.Join, JoinCase.GoesOn -> stringResource(R.string.join_question, name)
            JoinCase.Unfinished -> stringResource(R.string.join_unfinished)
            JoinCase.Over -> stringResource(R.string.join_over)
        },
    )
    val trek = squad.trek
    if (trek != null && (case == JoinCase.Join || case == JoinCase.GoesOn)) WhoWalks(squad, trek)
    SheetText(
        when (case) {
            JoinCase.Join -> stringResource(R.string.join_text, name)
            JoinCase.GoesOn if old != null -> stringResource(R.string.join_goes_on_both, name, old)
            JoinCase.GoesOn -> stringResource(R.string.join_goes_on, name)
            JoinCase.Unfinished -> stringResource(R.string.join_unfinished_text)
            JoinCase.Over -> stringResource(R.string.join_over_text)
        },
        Modifier.padding(top = 10.dp),
    )
    if (case == JoinCase.Join && mode != null) ModeChoice(mode, onMode, Modifier.padding(top = Space.l))
    SheetKeys {
        val (no, yes) = when (case) {
            JoinCase.Join, JoinCase.GoesOn -> DesignR.string.trek_not_now to DesignR.string.trek_join_it
            JoinCase.Unfinished -> R.string.finish_trek to R.string.continue_trek
            JoinCase.Over -> null to DesignR.string.ok
        }
        if (no != null) PillButton(stringResource(no), onNo, Modifier.weight(1f), isQuiet = true)
        PillButton(stringResource(yes), onYes, Modifier.weight(1.4f))
    }
}

@Composable
private fun WhoWalks(squad: SquadSummary, trek: SquadTrek) = Row(
    Modifier.fillMaxWidth().padding(start = Space.xs, end = Space.xs, top = Space.m),
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    val faces = squad.othersOnTrek()
    if (!isTextLarge()) Faces(faces, size = 44.dp, edge = page.card)
    Column(Modifier.weight(1f)) {
        MainText(onTrekText(faces.map { it.name }))
        val starter = squad.starter(trek)
        val time = momentText(trek.startedAt)
        QuietText(
            if (starter == null) {
                stringResource(DesignR.string.trek_started_at, time)
            } else {
                stringResource(R.string.join_started, starter.name, time)
            },
        )
    }
}

/** Everybody in the squad with the id [roomId], and how it stands with them and its trek. */
@Composable
internal fun WhoSheet(
    roomId: String?, state: TrekState, sosButton: @Composable (Modifier) -> Unit, onClose: () -> Unit,
    onChange: () -> Unit, onJoin: (String) -> Unit,
) {
    if (roomId == null) return
    val company = keptDuringSos(state.company)
    val squad = company.squads.find { it.roomId == roomId }
    val trek = squad?.trek
    if (state.isSosActive || trek == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    PageSheet(null, onClose, sosButton) { close ->
        WhoContent(
            squad, trek, state, onDone = { close { } },
            onChange = { close { if (state.isRecording) onChange() else onJoin(roomId) } },
        )
    }
}

@Composable
internal fun WhoContent(
    squad: SquadSummary, trek: SquadTrek, state: TrekState, onDone: () -> Unit, onChange: () -> Unit,
) = Column(Modifier.fillMaxWidth()) {
    SheetHead(stringResource(DesignR.string.trek_with, squad.name()))
    val starter = squad.starter(trek)?.name
    val time = momentText(trek.startedAt)
    SheetText(
        when {
            starter != null -> stringResource(DesignR.string.trek_started_by, starter, time)
            trek.starterId != null -> stringResource(DesignR.string.trek_started_by_you, time)
            else -> stringResource(DesignR.string.trek_started_at, time)
        },
        Modifier.padding(top = 10.dp),
    )
    WalkerList(walkers(squad, trek, state), Modifier.padding(top = 14.dp))
    SheetKeys {
        val other = if (trek.isMine) R.string.company_change else DesignR.string.trek_join_it
        PillButton(stringResource(other), onChange, Modifier.weight(1f), isQuiet = true)
        PillButton(stringResource(DesignR.string.trek_done), onDone, Modifier.weight(1f))
    }
}

private fun walkers(squad: SquadSummary, trek: SquadTrek, state: TrekState): List<Walker> {
    val own = state.whereabouts.position
    val markers = state.whereabouts.markers.associateBy { it.senderId }
    return trek.people.mapNotNull { person ->
        val member = squad.member(person)
        if (member == null && !person.isMe) return@mapNotNull null
        val face = Face(
            member?.name.orEmpty(), person.senderId.toInt(),
            if (person.isMe) state.ownPicture else member?.picture?.bytes,
        )
        val marker = markers[person.senderId]?.takeIf { it.isRecent }
        val meters = when {
            person.isMe -> state.current?.stats?.distanceMeters?.takeIf { state.isRecording }
            own == null || marker == null -> null
            else -> metersBetween(own.latitude, own.longitude, marker.latitude, marker.longitude)
        }
        Walker(
            face, person.isMe, WalkerStatus.valueOf(person.status.name), person.since, person.silentSince, meters,
        )
    }
}

/** Where somebody was long ago says nothing about how far away they are. */
private val Marker.isRecent: Boolean get() = look != MarkerLook.Grey
