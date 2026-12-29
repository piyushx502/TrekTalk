package com.trektalk.trek.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Face
import com.trektalk.design.components.Faces
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.SosTouch
import com.trektalk.design.components.TrekBar
import com.trektalk.design.components.Walker
import com.trektalk.design.components.WalkerList
import com.trektalk.design.components.WalkerStatus
import com.trektalk.design.components.agoText
import com.trektalk.design.components.keptDuringSos
import com.trektalk.design.components.momentText
import com.trektalk.design.components.onTrekText
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.MarkerLook
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.SquadTrek
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.metersBetween
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.R

/** What can be done about the trek of a squad that this phone is not on. The texts are roomIds. */
class JoinWays(
    /** Only opens the question. */
    val onAsk: (String) -> Unit = {},
    val onJoin: (String, TrackingMode) -> Unit = { _, _ -> },
    val onNotComing: (String) -> Unit = {},
    /** The question is over, whatever the answer was. */
    val onAnswered: () -> Unit = {},
)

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
    state: TrekState, usualMode: TrackingMode?, sosButton: @Composable (Modifier) -> Unit, ways: JoinWays,
    mayStart: () -> Boolean, onContinue: () -> Unit, onFinishUnfinished: () -> Unit,
) {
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
    val case = keptDuringSos(
        when {
            state.current != null && !state.isRecording -> JoinCase.Unfinished
            squad.trek == null -> JoinCase.Over
            state.isRecording -> JoinCase.GoesOn
            else -> JoinCase.Join
        },
    )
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
                        shown == JoinCase.Unfinished && !isItsSquad && mayStart() -> {
                            isTapped = true
                            onContinue()
                        }

                        else -> close {
                            when (shown) {
                                JoinCase.Unfinished -> if (isItsSquad && mayStart()) onContinue()
                                JoinCase.Over -> Unit
                                JoinCase.GoesOn -> ways.onJoin(roomId, mode)
                                JoinCase.Join -> if (mayStart()) ways.onJoin(roomId, mode)
                            }
                        }
                    }
                },
                onNo = {
                    when {
                        isTapped || SosTouch.isHeld -> Unit

                        shown == JoinCase.Unfinished -> {
                            isTapped = true
                            onFinishUnfinished()
                        }

                        else -> close { ways.onNotComing(roomId) }
                    }
                },
            )
        }
    }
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
    )
    if (case == JoinCase.Join && mode != null) ModeChoice(mode, onMode, Modifier.padding(top = Space.l))
    FlowRow(
        Modifier.fillMaxWidth().padding(top = Space.l), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp),
    ) {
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
    if (LocalDensity.current.fontScale < WORDS_FIRST) Faces(faces, size = 44.dp, edge = page.card)
    Column(Modifier.weight(1f)) {
        Text(
            onTrekText(faces.map { it.name }), color = page.content, style = MaterialTheme.typography.titleSmall,
        )
        val starter = squad.members.find { it.senderId == trek.starterId }
        val time = momentText(trek.startedAt)
        Text(
            if (starter == null) {
                stringResource(DesignR.string.trek_started_at, time)
            } else {
                stringResource(R.string.join_started, starter.name, time)
            },
            color = page.quiet, style = MaterialTheme.typography.bodySmall,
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
    val starter = squad.members.find { it.senderId == trek.starterId }?.name
    val time = momentText(trek.startedAt)
    SheetText(
        when {
            starter != null -> stringResource(DesignR.string.trek_started_by, starter, time)
            trek.starterId != null -> stringResource(DesignR.string.trek_started_by_you, time)
            else -> stringResource(DesignR.string.trek_started_at, time)
        },
    )
    WalkerList(walkers(squad, trek, state), Modifier.padding(top = 14.dp))
    FlowRow(
        Modifier.fillMaxWidth().padding(top = Space.l), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp),
    ) {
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
        val meters = if (person.isMe) {
            state.current?.stats?.distanceMeters?.takeIf { state.isRecording }
        } else {
            markers[person.senderId]?.takeIf { own != null && it.isRecent }?.let {
                metersBetween(own!!.latitude, own.longitude, it.latitude, it.longitude)
            }
        }
        Walker(
            face, person.isMe, WalkerStatus.valueOf(person.status.name), person.since, person.silentSince, meters,
        )
    }
}

/** Where somebody was long ago says nothing about how far away they are. */
private val Marker.isRecent: Boolean get() = look != MarkerLook.Grey
