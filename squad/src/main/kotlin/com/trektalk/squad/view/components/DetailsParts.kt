package com.trektalk.squad.view.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.components.FlowRoom
import com.trektalk.design.components.PillSign
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.components.SquadTile
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R

/** From this width on, the name stands between the picture and the button. */
private val WideHead = 560.dp

/** The picture, the name and the way to let more people in. [onLook] is null if this phone may not change them. */
@Composable
internal fun DetailsHead(
    squad: SquadSummary, now: () -> Long, onLook: (() -> Unit)?, onInvite: () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val isWide = maxWidth >= WideHead && !isTextLarge()
    val name = squad.name()
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Row(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SquadTile(
                name, squad.look.color, squad.look.picture?.bytes,
                // The name does the same and says so to screen readers.
                if (onLook == null) Modifier else Modifier.pointerInput(onLook) { detectTapGestures { onLook() } },
                size = 72.dp, radius = 16.dp,
            )
            Box(Modifier.weight(1f)) {
                if (isWide) DetailsName(squad, name, now, onLook, Modifier.padding(start = 6.dp))
            }
            if (squad.link != LinkState.SquadGone) {
                PillSign(R.drawable.ic_squad_code, stringResource(R.string.squad_invite), onInvite)
            }
        }
        if (!isWide) DetailsName(squad, name, now, onLook, Modifier.padding(horizontal = Space.xs))
    }
}

@Composable
private fun DetailsName(
    squad: SquadSummary, name: String, now: () -> Long, onLook: (() -> Unit)?, modifier: Modifier,
) = Row(
    modifier.then(
        if (onLook == null) {
            Modifier.semantics(mergeDescendants = true) { heading() }
        } else {
            Modifier.semantics { heading() }.clickable(
                null, indication = null, onClickLabel = stringResource(R.string.squad_look_change),
                role = Role.Button, onClick = onLook,
            )
        },
    ).heightIn(min = TouchSize.least),
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    Column(Modifier.weight(1f, fill = false)) {
        Text(
            name, color = page.content, maxLines = 3, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, lineHeight = 30.sp),
        )
        val people = peopleText(squad.people)
        Text(
            if (squad.link == LinkState.Connected) {
                stringResource(R.string.squad_people_online, people, squad.online(now()))
            } else {
                people
            },
            color = page.quiet, style = MaterialTheme.typography.bodySmall,
        )
    }
    if (onLook != null) Icon(painterResource(R.drawable.ic_squad_pen), null, Modifier.size(24.dp), tint = page.quiet)
}

/** What can be done in the details of a squad. */
internal class DetailsWays(
    val onAccept: (JoinRequest) -> Unit = {}, val onDecline: (JoinRequest) -> Unit = {},
    val onPerson: (Member) -> Unit = {},
    val onMuted: (Boolean) -> Unit = {},
    val onPinned: (Boolean) -> Unit = {},
    val onLeave: () -> Unit = {},
)

/**
 * Everything about one squad. What waits for an answer comes first, and what is rarely needed last. [position] says who
 * sees where this phone is.
 */
@Composable
internal fun DetailsContent(
    squad: SquadSummary, me: Me, position: String?, isBusy: Boolean, now: () -> Long, ways: DetailsWays,
) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    FlowRoom(squad.link == LinkState.SquadGone) {
        ProblemLine(stringResource(R.string.squad_gone_text), Modifier.padding(Space.xs))
    }
    FlowRoom(squad.link == LinkState.NoConnection) {
        ProblemLine(stringResource(R.string.squad_no_connection), Modifier.padding(Space.xs))
    }
    // An answered request is kept until its card has closed. It cannot be answered again.
    val waiting = squad.shownRequests
    val seen = remember { mutableMapOf<Any, JoinRequest>() }
    for (request in waiting) seen[request.id] = request
    for (request in seen.values.toList()) {
        key(request.id) {
            val isThere = waiting.any { it.id == request.id }
            FlowRoom(isThere) {
                Staying(!isThere) {
                    RequestCard(
                        request, isBusy, { if (isThere) ways.onAccept(request) },
                        { if (isThere) ways.onDecline(request) },
                    )
                }
            }
        }
    }
    PeopleCard(squad, me, now, ways.onPerson)
    if (position != null) SheetText(position)
    SettingsCard(squad, isBusy, ways)
}

/** Who sees where this phone is. Null if nobody was chosen yet, because then the Trek tab asks. */
@Composable
internal fun positionText(state: SquadState, roomId: String): String? {
    val trekSquad = state.trekSquad
    return when {
        !state.isRecording && roomId in state.sosRoomIds -> stringResource(R.string.squad_position_sos)
        !state.isRecording -> stringResource(R.string.squad_position_off)
        trekSquad?.roomId == roomId -> stringResource(R.string.squad_position_shared, trekSquad.name())
        trekSquad != null -> stringResource(R.string.squad_position_other)
        state.company == TrekCompany.OnlyMe -> stringResource(R.string.squad_position_only_me)
        else -> null
    }
}

/** Asks whoever is in charge to compare the number and to answer. */
@Composable
private fun RequestCard(request: JoinRequest, isBusy: Boolean, onAccept: () -> Unit, onDecline: () -> Unit) =
    SheetCard {
        val page = LocalPageColors.current
        val haptics = LocalHapticFeedback.current
        val spoken = stringResource(R.string.squad_check_number, spokenDigits(request.checkNumber))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
                .semantics(mergeDescendants = true) { },
            Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
        ) {
            LetterTile(request.name, page.squads[1])
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.squad_wants_to_join, request.name), Modifier.semantics { heading() },
                    page.content, style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(R.string.squad_check_number, request.checkNumber),
                    Modifier.semantics { contentDescription = spoken }, page.quiet,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        val decline = stringResource(R.string.squad_decline_person, request.name)
        val accept = stringResource(R.string.squad_accept_person, request.name)
        Answers(
            Answer(stringResource(R.string.squad_decline), decline) {
                haptics.performHapticFeedback(HapticFeedbackType.Reject)
                onDecline()
            },
            Answer(stringResource(R.string.squad_accept), accept) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onAccept()
            },
            Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = Space.s), enabled = !isBusy,
        )
    }

/** What is only for this phone, and the way out. */
@Composable
private fun SettingsCard(squad: SquadSummary, isBusy: Boolean, ways: DetailsWays) = SheetCard {
    if (squad.link != LinkState.SquadGone) {
        MuteRow(squad, ways.onMuted)
        PinRow(squad, ways.onPinned)
    }
    SettingRow(
        R.drawable.ic_squad_leave, stringResource(R.string.squad_leave), null,
        Modifier.clickable(null, indication = null, enabled = !isBusy, role = Role.Button, onClick = ways.onLeave),
    )
}

@Composable
internal fun MuteRow(squad: SquadSummary, onMuted: (Boolean) -> Unit) = SwitchRow(
    R.drawable.ic_squad_mute, stringResource(R.string.squad_mute),
    stringResource(if (squad.isMuted) R.string.squad_mute_on else R.string.squad_mute_off), squad.isMuted, onMuted,
)

@Composable
internal fun PinRow(squad: SquadSummary, onPinned: (Boolean) -> Unit) = SwitchRow(
    R.drawable.ic_squad_pin, stringResource(R.string.squad_pin),
    stringResource(if (squad.isPinned) R.string.squad_on else R.string.squad_off), squad.isPinned, onPinned,
)

@Composable
private fun SwitchRow(
    @DrawableRes icon: Int, title: String, state: String, isOn: Boolean, onChange: (Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    SettingRow(
        icon, title, state,
        Modifier.toggleable(isOn, null, indication = null, role = Role.Switch) {
            haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onChange(it)
        },
    )
}

/** The state stands at the end, or below the title if there is no room. */
@Composable
internal fun SettingRow(@DrawableRes icon: Int, title: String, state: String?, modifier: Modifier) = Row(
    modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = Space.l, vertical = Space.s),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    Icon(painterResource(icon), null, Modifier.size(24.dp), tint = page.content)
    FlowRow(Modifier.weight(1f), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.padding(end = Space.m), page.content, style = MaterialTheme.typography.titleSmall)
        if (state != null) Text(state, color = page.quiet, style = MaterialTheme.typography.bodySmall)
    }
}
