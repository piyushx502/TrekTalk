package com.trektalk.trek.view.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.shared.domain.squad.*
import com.trektalk.shared.presentation.trek.Company
import com.trektalk.trek.R

private val RowRadius = 24.dp

/** Why the question is asked. */
internal enum class CompanyQuestion { Start, Continue, Change, Lost }

/** The [question] with what is [chosen] in it right now. */
private class Ticked(val company: Company, val question: CompanyQuestion, val chosen: TrekCompany) {
    val squad = company.squads.find { TrekCompany.OneSquad(it.roomId) == chosen }

    /** Whether the button would do anything. */
    val isOther = question != CompanyQuestion.Change || chosen != company.chosen
    val isChange = question == CompanyQuestion.Change && isOther

    /** Whether others are asked to come. Who joins a trek that is running asks nobody. */
    val asks = isOther && squad != null && squad.trek == null && squad.members.isNotEmpty()
}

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
    val ticked = Ticked(company, question, chosen)
    // Everybody has a tick until it is taken away, also somebody who comes into the squad in this moment.
    var unasked by rememberSaveable { mutableStateOf(LongArray(0)) }
    SheetHead(
        if (ticked.isChange) {
            stringResource(R.string.company_change_question, company.nameOf(chosen))
        } else {
            stringResource(R.string.company_question)
        },
    )
    SheetText(explanation(ticked), Modifier.padding(top = 10.dp))
    val grounds = rememberChoiceGrounds()
    val marked = (chosen as? TrekCompany.OneSquad)?.roomId ?: ""
    Column(
        Modifier.padding(top = 14.dp).selectableGroup().choiceGrounds(grounds, marked, RowRadius),
        Arrangement.spacedBy(10.dp),
    ) {
        for (squad in company.squads) {
            SquadChoice(squad, ticked, now, grounds.place(squad.roomId), { picked = squad.roomId }) {
                Ticks(squad.members, unasked) { id ->
                    unasked = if (id in unasked) (unasked.toList() - id).toLongArray() else unasked + id
                }
            }
        }
        OnlyMe(chosen == TrekCompany.OnlyMe, grounds.place("")) { picked = "" }
    }
    SheetKeys {
        if (question == CompanyQuestion.Change || question == CompanyQuestion.Lost) {
            PillButton(stringResource(DesignR.string.cancel), onCancel, Modifier.weight(1f), isQuiet = true)
        }
        val confirm = when (question) {
            CompanyQuestion.Start if ticked.squad?.trek != null -> DesignR.string.trek_join_it
            CompanyQuestion.Start -> R.string.start_trek
            CompanyQuestion.Continue -> R.string.continue_trek
            CompanyQuestion.Change -> R.string.company_change
            CompanyQuestion.Lost -> R.string.company_choose
        }
        val members = if (ticked.asks) ticked.squad?.members.orEmpty() else emptyList()
        val asked = members.map { it.senderId }.toSet() - unasked.toSet()
        PillButton(
            stringResource(confirm), { onChoose(chosen, asked) }, Modifier.weight(1.4f), enabled = ticked.isOther,
        )
    }
}

/** The buttons at the end of a sheet. They stand below each other where they have no room. */
@Composable
internal fun SheetKeys(keys: @Composable RowScope.() -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(top = Space.l), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp),
    content = keys,
)

/** What the choice means, below the question. */
@Composable
private fun explanation(ticked: Ticked): String {
    val ticks = if (ticked.asks) " " + stringResource(R.string.company_ticks) else ""
    val squad = ticked.squad
    return when {
        ticked.question == CompanyQuestion.Lost -> stringResource(R.string.company_lost) + ticks
        ticked.isChange -> changeText(ticked.company, ticked.chosen) + ticks
        ticked.chosen == TrekCompany.OnlyMe -> stringResource(R.string.company_alone)
        squad?.trek != null -> stringResource(R.string.company_running, squad.name())
        ticked.asks -> stringResource(R.string.company_all) + ticks
        else -> stringResource(R.string.company_shares)
    }
}

/** One squad. Once it is chosen, [ticks] for its people open below it, or who is on its trek already. */
@Composable
private fun SquadChoice(
    squad: SquadSummary, ticked: Ticked, now: Long, place: Modifier, onChoose: () -> Unit,
    ticks: @Composable () -> Unit,
) {
    val isChosen = squad == ticked.squad
    val trek = squad.trek
    val detail = when {
        ticked.isChange && squad == ticked.company.chosenSquad -> stringResource(R.string.company_until_now)
        trek != null && ticked.isOther -> squad.runningText(trek)
        else -> people(squad, now)
    }
    Choice(
        squad.name(), detail, isChosen, onChoose, place,
        below = {
            FlowRoom(isChosen && ticked.asks) { ticks() }
            FlowRoom(isChosen && ticked.isOther && trek != null) { WhoIsThere(squad) }
        },
    ) {
        // The ticked row may have the same colour as the tile.
        val edge = if (isChosen) LocalPageColors.current.card else Color.Transparent
        SquadTile(
            squad.name(), squad.look.color, squad.look.picture?.bytes,
            Modifier.border(3.dp, edge, RoundedCornerShape(16.dp)),
        )
    }
}

@Composable
private fun OnlyMe(isChosen: Boolean, modifier: Modifier, onChoose: () -> Unit) = Choice(
    stringResource(R.string.company_only_me), stringResource(R.string.company_only_me_text), isChosen, onChoose,
    modifier,
) {
    val page = LocalPageColors.current
    Box(
        Modifier.size(56.dp).background(if (isChosen) page.card else page.tile, CircleShape),
        Alignment.Center,
    ) { Icon(painterResource(R.drawable.ic_trek_person), null, Modifier.size(28.dp), page.content) }
}

/** Everybody else in the squad, two beside each other, or one below the other with large text. */
@Composable
private fun Ticks(members: List<Member>, unasked: LongArray, onTick: (Long) -> Unit) {
    val columns = if (isTextLarge()) 1 else 2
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
        FaceTile(member.name, member.senderId.toInt(), member.picture?.bytes, size = 34.dp)
        MainText(member.name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        TickBox(isAsked, 26.dp)
    }
}

@Composable
private fun WhoIsThere(squad: SquadSummary) = Row(
    Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    val faces = squad.othersOnTrek()
    if (!isTextLarge()) Faces(faces, edge = LocalPageColors.current.card)
    MainText(onTrekText(faces.map { it.name }), style = MaterialTheme.typography.bodyMedium)
}

/** Who started this [trek], unless it was this phone or somebody who has left. */
internal fun SquadSummary.starter(trek: SquadTrek): Member? = members.find { it.senderId == trek.starterId }

@Composable
internal fun SquadSummary.runningText(trek: SquadTrek): String {
    val starter = starter(trek)?.name ?: return stringResource(DesignR.string.trek_running)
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
    SheetText(stringResource(R.string.company_contact_text), Modifier.padding(top = 10.dp))
    ContactQuestion(
        number, onNumber, textsItself, mayBeEmpty = false,
        stringResource(if (isStart) R.string.company_contact_save_start else DesignR.string.contact_save), onSave,
        stringResource(if (isStart) R.string.company_contact_skip_start else R.string.company_contact_skip), onSkip,
        name, onName,
    )
}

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
        TickBox(isChosen, 28.dp, Modifier.padding(end = Space.xs))
    }
    below()
}
