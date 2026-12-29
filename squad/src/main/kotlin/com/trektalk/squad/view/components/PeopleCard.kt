package com.trektalk.squad.view.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PillButton
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role as MemberRole
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.squad.R
import kotlinx.coroutines.cancel

/** So many people are in sight at once, this phone among them. */
private const val FIRST_PEOPLE = 3
private const val LOW_BATTERY = 20

/** This phone, as the others see it. The [battery] is null if it is not known. */
internal class Me(val name: String, val battery: Int? = null, val picture: ByteArray? = null)

/** Everybody in the squad. A tap on somebody goes to [onPerson], if this phone may change them. */
@Composable
internal fun PeopleCard(squad: SquadSummary, me: Me, now: () -> Long, onPerson: (Member) -> Unit) = SheetCard {
    CardTitle(stringResource(R.string.squad_people_title))
    // Who is accepted while the card is open gets room in the list.
    val known = remember { squad.members.map { it.userId }.toSet() }
    // Null is this phone.
    FirstFew(listOf(null) + squad.members, FIRST_PEOPLE) { member ->
        if (member == null) {
            val you = stringResource(R.string.squad_you)
            val shown = if (me.name.isBlank()) you else stringResource(R.string.squad_you_named, me.name)
            PersonRow(me.name.ifBlank { you }, shown, ownRoleText(squad.role), me.battery, me.picture, onOpen = null)
        } else {
            key(member.userId) {
                Arriving(member.userId !in known) {
                    val silent = member.lastSeen?.let { now() - it }
                    val canOpen = squad.link != LinkState.SquadGone && squad.mayChange(member)
                    PersonRow(
                        member.name, member.name, roleAndSeen(member.role, silent, squad.isOnline(member, now())),
                        member.batteryPercent, member.picture?.bytes,
                        onOpen = if (canOpen) ({ onPerson(member) }) else null,
                    )
                }
            }
        }
    }
    when {
        squad.members.isEmpty() -> Hint(stringResource(R.string.squad_nobody_yet))

        squad.role == MemberRole.Creator && squad.members.none { it.role == MemberRole.Admin } ->
            Hint(stringResource(R.string.squad_suggest_admin))
    }
}

@Composable
private fun Hint(text: String) = Text(
    text, Modifier.padding(horizontal = 14.dp, vertical = Space.s), LocalPageColors.current.quiet,
    style = MaterialTheme.typography.bodySmall,
)

/** One sentence for screen readers. [onOpen] is null if nothing can be changed. */
@Composable
private fun PersonRow(
    name: String, shown: String, detail: String, battery: Int?, picture: ByteArray?, onOpen: (() -> Unit)?,
) = Row(
    Modifier.fillMaxWidth().then(
        if (onOpen == null) {
            Modifier.semantics(mergeDescendants = true) { }
        } else {
            Modifier.clickable(
                null, indication = null, onClickLabel = stringResource(R.string.squad_change_person, name),
                role = Role.Button, onClick = onOpen,
            )
        },
    ).heightIn(min = TouchSize.button).padding(horizontal = 14.dp, vertical = 6.dp),
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    val isLarge = isTextLarge()
    LetterTile(name, picture = picture)
    Column(Modifier.weight(1f)) {
        Text(shown, color = page.content, style = MaterialTheme.typography.titleSmall)
        Text(detail, color = page.quiet, style = MaterialTheme.typography.bodySmall)
        if (isLarge && battery != null) Battery(battery)
    }
    if (!isLarge && battery != null) Battery(battery)
}

@Composable
private fun Battery(percent: Int) {
    val isLow = percent <= LOW_BATTERY
    Text(
        stringResource(if (isLow) R.string.squad_battery_low else DesignR.string.battery, percent),
        color = if (isLow) MaterialTheme.colorScheme.error else LocalPageColors.current.quiet,
        style = MaterialTheme.typography.labelMedium,
    )
}

/** What this phone may do with somebody else. Only the creator chooses admins. */
@Composable
internal fun PersonContent(
    member: Member, ownRole: MemberRole, isBusy: Boolean, onSetAdmin: (Boolean) -> Unit, onRemove: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (ownRole == MemberRole.Creator) {
        val isAdmin = member.role == MemberRole.Admin
        PillButton(
            stringResource(if (isAdmin) R.string.squad_remove_admin else R.string.squad_make_admin),
            { onSetAdmin(!isAdmin) }, Modifier.fillMaxWidth(), isQuiet = true, enabled = !isBusy,
        )
    }
    PillButton(
        stringResource(R.string.squad_remove_person), onRemove, Modifier.fillMaxWidth(), isQuiet = true,
        enabled = !isBusy,
    )
}

/** Asks before something that cannot be undone. */
@Composable
internal fun SureContent(texts: List<String>, confirm: String, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    for (text in texts) SheetText(text, Modifier.padding(bottom = Space.s))
    Answers(
        Answer(stringResource(DesignR.string.cancel), onClick = onCancel),
        Answer(confirm) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            onConfirm()
        },
        Modifier.padding(top = Space.s),
    )
}
