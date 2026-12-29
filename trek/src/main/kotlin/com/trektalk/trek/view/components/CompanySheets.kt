package com.trektalk.trek.view.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.ContactQuestion
import com.trektalk.design.components.Faces
import com.trektalk.design.components.FlowRoom
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.SquadTile
import com.trektalk.design.components.momentText
import com.trektalk.design.components.onTrekText
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.glide
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.SquadTrek
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.presentation.trek.Company
import com.trektalk.trek.R

private val RowRadius = 24.dp

/** Why the question is asked. */
internal enum class CompanyQuestion { Start, Continue, Change, Lost }

/** What stands in the sheet that asks who comes along. */
@Composable
internal fun CompanyContent(
    company: Company, now: Long, question: CompanyQuestion, onCancel: () -> Unit,
    /** With the sender IDs of those who are asked to come. */
    onChoose: (TrekCompany, Set<Long>) -> Unit,
) {
    // Empty stands for "Only me".
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val chosen = when (val room = picked) {
        null -> company.suggested
        "" -> TrekCompany.OnlyMe
        // It may be gone while the sheet is open.
        else -> company.squads.find { it.roomId == room }?.let { TrekCompany.OneSquad(room) } ?: company.suggested
    }
    val isOther = question != CompanyQuestion.Change || chosen != company.chosen
    val squad = (chosen as? TrekCompany.OneSquad)?.let { one -> company.squads.find { it.roomId == one.roomId } }
    // Who joins a trek that is running asks nobody.
    val asks = isOther && squad != null && squad.trek == null && squad.members.isNotEmpty()
    // Everybody has a tick until it is taken away, also somebody who comes into the squad in this moment.
    var unasked by rememberSaveable { mutableStateOf(LongArray(0)) }
    val isChange = question == CompanyQuestion.Change && isOther
    SheetHead(
        if (isChange) {
            stringResource(R.string.company_change_question, company.nameOf(chosen))
        } else {
            stringResource(R.string.company_question)
        },
    )
    val ticks = if (asks) " " + stringResource(R.string.company_ticks) else ""
    SheetText(
        when {
            question == CompanyQuestion.Lost -> stringResource(R.string.company_lost) + ticks
            isChange -> changeText(company, chosen) + ticks
            chosen == TrekCompany.OnlyMe -> stringResource(R.string.company_alone)
            squad?.trek != null -> stringResource(R.string.company_running, squad.name())
            asks -> stringResource(R.string.company_all) + ticks
            else -> stringResource(R.string.company_shares)
        },
    )
    val grounds = rememberChoiceGrounds()
    val marked = (chosen as? TrekCompany.OneSquad)?.roomId ?: ""
    Column(
        Modifier.padding(top = 14.dp).selectableGroup().choiceGrounds(grounds, marked, RowRadius),
        Arrangement.spacedBy(10.dp),
    ) {
        for (each in company.squads) {
            val isChosen = each == squad
            val trek = each.trek
            val detail = when {
                question == CompanyQuestion.Change && each == company.chosenSquad && isOther ->
                    stringResource(R.string.company_until_now)

                trek != null && !(question == CompanyQuestion.Change && !isOther) -> each.runningText(trek)

                else -> people(each, now)
            }
            Choice(
                each.name(), detail, isChosen, { picked = each.roomId }, grounds.place(each.roomId),
                below = {
                    FlowRoom(isChosen && asks) {
                        Ticks(each.members, unasked) { id ->
                            unasked = if (id in unasked) (unasked.toList() - id).toLongArray() else unasked + id
                        }
                    }
                    FlowRoom(isChosen && isOther && trek != null) { WhoIsThere(each) }
                },
            ) {
                // The ticked row may have the same colour as the tile.
                val edge = if (isChosen) LocalPageColors.current.card else Color.Transparent
                SquadTile(
                    each.name(), each.look.color, each.look.picture?.bytes,
                    Modifier.border(3.dp, edge, RoundedCornerShape(16.dp)),
                )
            }
        }
        Choice(
            stringResource(R.string.company_only_me), stringResource(R.string.company_only_me_text),
            chosen == TrekCompany.OnlyMe, { picked = "" }, grounds.place(""),
        ) {
            val page = LocalPageColors.current
            Box(
                Modifier.size(56.dp).background(
                    if (chosen == TrekCompany.OnlyMe) page.card else page.tile, RoundedCornerShape(16.dp),
                ),
                Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_trek_person), null, Modifier.size(28.dp), page.content) }
        }
    }
    FlowRow(
        Modifier.fillMaxWidth().padding(top = Space.l), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp),
    ) {
        if (question == CompanyQuestion.Change || question == CompanyQuestion.Lost) {
            PillButton(stringResource(DesignR.string.cancel), onCancel, Modifier.weight(1f), isQuiet = true)
        }
        val confirm = when (question) {
            CompanyQuestion.Start -> if (squad?.trek == null) R.string.start_trek else DesignR.string.trek_join_it
            CompanyQuestion.Continue -> R.string.continue_trek
            CompanyQuestion.Change -> R.string.company_change
            CompanyQuestion.Lost -> R.string.company_choose
        }
        val asked = if (asks) squad?.members.orEmpty().map { it.senderId }.toSet() - unasked.toSet() else emptySet()
        PillButton(stringResource(confirm), { onChoose(chosen, asked) }, Modifier.weight(1.4f), enabled = isOther)
    }
}

/** Everybody else in the squad, two beside each other, or one below the other with large text. */
@Composable
private fun Ticks(members: List<Member>, unasked: LongArray, onTick: (Long) -> Unit) {
    val columns = if (LocalDensity.current.fontScale >= WORDS_FIRST) 1 else 2
    Column(
        Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
        Arrangement.spacedBy(Space.s),
    ) {
        for (row in members.chunked(columns)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                for (member in row) {
                    Tick(member, member.senderId !in unasked, Modifier.weight(1f)) { onTick(member.senderId) }
                }
                if (row.size < columns) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Tick(member: Member, isAsked: Boolean, modifier: Modifier, onTick: () -> Unit) {
    val page = LocalPageColors.current
    val shape = RoundedCornerShape(18.dp)
    val ground by animateColorAsState(if (isAsked) page.card else page.card.copy(alpha = 0f), glide(), label = "tick")
    Row(
        modifier.toggleable(isAsked, null, indication = null, role = Role.Checkbox, onValueChange = { onTick() })
            .background(ground, shape).border(1.5.dp, if (isAsked) Color.Transparent else page.quiet, shape)
            .heightIn(min = 52.dp).padding(horizontal = Space.s, vertical = 6.dp),
        Arrangement.spacedBy(Space.s), Alignment.CenterVertically,
    ) {
        SquadTile(member.name, member.senderId.toInt(), member.picture?.bytes, size = 34.dp)
        Text(
            member.name, Modifier.weight(1f), page.content, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall,
        )
        TickSign(isAsked, 26.dp)
    }
}

@Composable
private fun WhoIsThere(squad: SquadSummary) = Row(
    Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    val faces = squad.othersOnTrek()
    if (LocalDensity.current.fontScale < WORDS_FIRST) Faces(faces, edge = LocalPageColors.current.card)
    Text(
        onTrekText(faces.map { it.name }), color = LocalPageColors.current.content,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
internal fun SquadSummary.runningText(trek: SquadTrek): String {
    val starter = members.find { it.senderId == trek.starterId }?.name
        ?: return stringResource(DesignR.string.trek_running)
    return stringResource(DesignR.string.trek_running_by, starter, momentText(trek.startedAt))
}

@Composable
private fun changeText(company: Company, chosen: TrekCompany): String {
    val old = company.chosenSquad?.name()
    return when {
        chosen == TrekCompany.OnlyMe -> stringResource(R.string.company_change_alone)
        old == null -> stringResource(R.string.company_change_text, company.nameOf(chosen))
        else -> stringResource(R.string.company_change_both, company.nameOf(chosen), old)
    }
}

@Composable
private fun people(squad: SquadSummary, now: Long): String = stringResource(
    R.string.company_people,
    pluralStringResource(R.plurals.company_count, squad.people, squad.people), squad.online(now),
)

/** A squad without a name and without anybody else still needs something to call it. */
@Composable
internal fun SquadSummary.name(): String = title ?: stringResource(R.string.company_no_name)

@Composable
internal fun Company.nameOf(company: TrekCompany?): String = when (company) {
    null -> stringResource(R.string.company_none)
    TrekCompany.OnlyMe -> stringResource(R.string.company_only_me)
    is TrekCompany.OneSquad ->
        squads.find { it.roomId == company.roomId }?.name() ?: stringResource(R.string.company_no_name)
}

/** What stands in the sheet after "Only me" if no number is saved. */
@Composable
internal fun ContactContent(
    isStart: Boolean, number: String, onNumber: (String) -> Unit, textsItself: Boolean, onSave: (String) -> Unit,
    onSkip: () -> Unit, name: String = "", onName: (String) -> Unit = {},
) {
    SheetHead(stringResource(R.string.company_contact_question))
    SheetText(stringResource(R.string.company_contact_text))
    ContactQuestion(
        number, onNumber, textsItself, mayBeEmpty = false,
        stringResource(if (isStart) R.string.company_contact_save_start else DesignR.string.contact_save), onSave,
        stringResource(if (isStart) R.string.company_contact_skip_start else R.string.company_contact_skip), onSkip,
        name, onName,
    )
}

@Composable
internal fun SheetHead(title: String) = Text(
    title, Modifier.padding(horizontal = Space.xs).semantics { heading() }, LocalPageColors.current.content,
    style = MaterialTheme.typography.titleLarge,
)

@Composable
internal fun SheetText(text: String) = Text(
    text, Modifier.padding(start = Space.xs, end = Space.xs, top = 10.dp), LocalPageColors.current.quiet,
    style = MaterialTheme.typography.bodyMedium,
)

@Composable
private fun Choice(
    name: String, detail: String, isChosen: Boolean, onChoose: () -> Unit, place: Modifier,
    /** More about it, on the same ground. */
    below: @Composable () -> Unit = {},
    tile: @Composable () -> Unit,
) = Column(place.fillMaxWidth()) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Row(
        Modifier.fillMaxWidth()
            .selectable(isChosen, null, indication = null, role = Role.RadioButton, onClick = onChoose)
            .heightIn(min = 76.dp).padding(10.dp),
        Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
    ) {
        tile()
        Column(Modifier.weight(1f)) {
            Text(name, color = page.content, maxLines = 2, overflow = TextOverflow.Ellipsis, style = type.titleSmall)
            Text(detail, color = if (isChosen) page.content else page.quiet, style = type.bodySmall)
        }
        TickSign(isChosen, 28.dp, Modifier.padding(end = Space.xs))
    }
    below()
}

@Composable
private fun TickSign(isTicked: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val page = LocalPageColors.current
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier.size(size).background(if (isTicked) page.key else page.card, shape)
            .border(2.dp, if (isTicked) page.key else page.content, shape),
        Alignment.Center,
    ) {
        if (isTicked) Icon(painterResource(DesignR.drawable.ic_check), null, Modifier.size(18.dp), page.onKey)
    }
}
