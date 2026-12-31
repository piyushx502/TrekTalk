package com.trektalk.squad.view.components.details

import androidx.annotation.DrawableRes
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.shared.domain.squad.*
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R
import com.trektalk.squad.view.components.*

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
            Modifier.semantics { heading() }.tappable(stringResource(R.string.squad_look_change), onTap = onLook)
        },
    ).heightIn(min = TouchSize.least),
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f, fill = false)) {
        MainText(
            name, style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, lineHeight = 30.sp), maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        val people = peopleText(squad.people)
        QuietText(
            if (squad.link == LinkState.Connected) {
                stringResource(R.string.squad_people_online, people, squad.online(now()))
            } else {
                people
            },
        )
    }
    if (onLook != null) {
        Icon(painterResource(R.drawable.ic_squad_pen), null, Modifier.size(24.dp), LocalPageColors.current.quiet)
    }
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
    Requests(squad.shownRequests, isBusy, ways)
    PeopleCard(squad, me, now, ways.onPerson)
    if (position != null) SheetText(position)
    SettingsCard(squad, isBusy, ways)
}

/** An answered request is kept until its card has closed. It cannot be answered again. */
@Composable
private fun Requests(waiting: List<JoinRequest>, isBusy: Boolean, ways: DetailsWays) {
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
        val haptics = LocalHapticFeedback.current
        val spoken = stringResource(R.string.squad_check_number, spokenDigits(request.checkNumber))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
                .semantics(mergeDescendants = true) { },
            Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
        ) {
            LetterTile(request.name, LocalPageColors.current.squads[1])
            Column(Modifier.weight(1f)) {
                MainText(stringResource(R.string.squad_wants_to_join, request.name), Modifier.semantics { heading() })
                QuietText(
                    stringResource(R.string.squad_check_number, request.checkNumber),
                    Modifier.semantics { contentDescription = spoken },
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
        Modifier.tappable(enabled = !isBusy, onTap = ways.onLeave),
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
internal fun SettingRow(
    @DrawableRes icon: Int, title: String, state: String?, modifier: Modifier, leadsOn: Boolean = false,
) = Row(
    modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = Space.l, vertical = Space.s),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    Icon(painterResource(icon), null, Modifier.size(24.dp), tint = page.content)
    FlowRow(Modifier.weight(1f), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        MainText(title, Modifier.padding(end = Space.m))
        if (state != null) QuietText(state)
    }
    if (leadsOn) Chevron(20.dp, page.quiet)
}
