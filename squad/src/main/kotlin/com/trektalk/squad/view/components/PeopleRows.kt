package com.trektalk.squad.view.components

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role as ButtonRole
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.BatteryLevel
import com.trektalk.design.components.Chevron
import com.trektalk.design.components.SecondButton
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.data.squad.ONLINE_SECONDS
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.squad.R

/** Every row keeps this free if one of them can be opened, so that all rulers stand below each other. */
private val ChevronRoom = 24.dp

/** So wide that a minute can still be seen, and "Last seen 14 min ago" fits beside it. */
private val ShortRuler = 128.dp

/** This phone: its name, what the others see of it, and the way to let more people in. */
@Composable
internal fun OwnRow(name: String, role: Role, isRecording: Boolean, canInvite: Boolean, onInvite: () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(horizontal = Space.l), Arrangement.spacedBy(Space.s),
) {
    // A long name leaves no room for the key, which then goes below it.
    FlowRow(
        Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(Space.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.padding(end = Space.m).semantics(mergeDescendants = true) { }) {
            Text(stringResource(R.string.you, name), style = MaterialTheme.typography.titleLarge)
            roleText(role)?.let { Quiet(it) }
        }
        SecondButton(
            stringResource(R.string.invite), onInvite, icon = DesignR.drawable.ic_person_add, enabled = canInvite,
            isWide = false,
        )
    }
    val colors = MaterialTheme.colorScheme
    // As high as the line of text beside it.
    val signSize = with(LocalDensity.current) { 22.sp.toDp() }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Icon(
            painterResource(if (isRecording) DesignR.drawable.ic_location else DesignR.drawable.ic_location_off), null,
            Modifier.size(signSize), tint = if (isRecording) colors.tertiary else colors.onSurfaceVariant,
        )
        Text(
            stringResource(if (isRecording) R.string.position_shared else R.string.position_not_shared),
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/**
 * Somebody else. Whoever is online has a full square and no ruler, so the eye finds those who are not. With [isShort],
 * the ruler stands beside the words and not below the name, for a squad of many.
 *
 * Only this reads [now], so the clock does not draw the whole list again. [onOpen] is null if it is not allowed, and
 * [hasChevrons] is true if it is allowed for anybody.
 */
@Composable
internal fun MemberRow(
    member: Member,
    isShort: Boolean,
    hasChevrons: Boolean,
    now: () -> Long,
    arrival: () -> Float,
    onOpen: (() -> Unit)?,
) {
    val silent = member.lastSeen?.let { now() - it }
    val isOnline = silent != null && silent <= ONLINE_SECONDS
    val words = listOfNotNull(roleText(member.role), seenText(silent, isOnline))
    val text = if (words.size == 2) stringResource(R.string.with_dot, words[0], words[1]) else words.single()
    val label = stringResource(R.string.change_member, member.name)
    val isTextLarge = isTextLarge()
    val type = MaterialTheme.typography
    Row(
        Modifier.fillMaxWidth().then(
            if (onOpen != null) {
                Modifier.clickable(onClickLabel = label, role = ButtonRole.Button, onClick = onOpen)
            } else {
                Modifier.semantics(mergeDescendants = true) { }
            },
        ).heightIn(min = TouchSize.least)
            .padding(start = Space.l, end = if (hasChevrons) Space.s else Space.l)
            .padding(vertical = if (isShort) Space.xs else Space.s),
        Arrangement.spacedBy(Space.s), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                Text(
                    member.name, Modifier.weight(1f).alignByBaseline(),
                    style = if (isShort) type.titleMedium else type.titleLarge,
                )
                if (!isTextLarge) member.batteryPercent?.let { BatteryLevel(it, Modifier.alignByBaseline()) }
            }
            val ruler = silent?.takeIf { !isOnline }
            if (isShort && !isTextLarge) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    SeenWords(text, isOnline, isNever = silent == null, Modifier.weight(1f))
                    ruler?.let { SeenRuler(it, arrival, Modifier.width(ShortRuler)) }
                }
            } else {
                ruler?.let { SeenRuler(it, arrival, Modifier.fillMaxWidth().padding(top = Space.xs)) }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    SeenWords(text, isOnline, isNever = silent == null, Modifier.weight(1f))
                    if (ruler != null) RulerEnd()
                }
            }
            if (isTextLarge) member.batteryPercent?.let { BatteryLevel(it, Modifier.padding(top = Space.xs)) }
        }
        if (hasChevrons) Box(Modifier.size(ChevronRoom)) { if (onOpen != null) Chevron() }
    }
}

@Composable
private fun seenText(silent: Long?, isOnline: Boolean): String = when {
    silent == null -> stringResource(R.string.never_seen)
    isOnline -> stringResource(R.string.online)
    silent < 3600 -> stringResource(R.string.seen_minutes, silent / 60)
    silent < 48 * 3600 -> stringResource(R.string.seen_hours, silent / 3600)
    else -> stringResource(R.string.seen_days, silent / 86_400)
}

/** A full square is online, an empty one was never seen. Everybody else has a ruler instead. */
@Composable
private fun SeenWords(text: String, isOnline: Boolean, isNever: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val color = if (isOnline) colors.tertiary else colors.onSurfaceVariant
    Row(modifier, Arrangement.spacedBy(Space.s), Alignment.CenterVertically) {
        if (isOnline || isNever) {
            Canvas(Modifier.size(12.dp)) {
                val width = Line.strong.toPx()
                val inner = Size(size.width - width, size.height - width)
                if (isOnline) {
                    drawRect(color)
                } else {
                    drawRect(color, Offset(width / 2, width / 2), inner, style = Stroke(width))
                }
            }
        }
        Text(text, color = color, style = MaterialTheme.typography.run { if (isOnline) titleSmall else bodyMedium })
    }
}

/** What the end of the ruler means. */
@Composable
private fun RulerEnd() = Text(
    stringResource(R.string.minutes, SEEN_MINUTES), Modifier.padding(end = ArrowRoom).clearAndSetSemantics { },
    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
)

/** Says once what all the short rulers below it mean. */
@Composable
internal fun RulerLegend(hasChevrons: Boolean, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().padding(end = if (hasChevrons) Space.s + ChevronRoom + Space.s else Space.l)
        .clearAndSetSemantics { },
    Arrangement.End,
) {
    Row(Modifier.width(ShortRuler).padding(end = ArrowRoom), Arrangement.SpaceBetween) {
        Quiet("0")
        Quiet(stringResource(R.string.minutes, SEEN_MINUTES))
    }
}

@Composable
private fun Quiet(text: String) = Text(
    text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
)

@Composable
private fun roleText(role: Role): String? = when (role) {
    Role.Creator -> stringResource(R.string.role_creator)
    Role.Admin -> stringResource(R.string.role_admin)
    Role.Member -> null
}

@Composable
internal fun Hint(@StringRes text: Int) = Text(
    stringResource(text), Modifier.padding(horizontal = Space.l, vertical = Space.m),
    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
)
