package com.trektalk.trek.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PageField
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.SquadTile
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.presentation.trek.Company
import com.trektalk.trek.R

private val RowShape = RoundedCornerShape(24.dp)

/** Why the question is asked. */
internal enum class CompanyQuestion { Start, Continue, Change, Lost }

/** What stands in the sheet that asks who comes along. The [sosButton] is in it, because the sheet covers the other. */
@Composable
internal fun CompanyContent(
    company: Company, now: Long, question: CompanyQuestion, sosButton: @Composable (Modifier) -> Unit,
    onCancel: () -> Unit, onChoose: (TrekCompany) -> Unit,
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
    val isChange = question == CompanyQuestion.Change && isOther
    SheetHead(
        if (isChange) {
            stringResource(R.string.company_change_question, company.nameOf(chosen))
        } else {
            stringResource(R.string.company_question)
        },
        sosButton,
    )
    SheetText(
        when {
            question == CompanyQuestion.Lost -> stringResource(R.string.company_lost)
            isChange -> changeText(company, chosen)
            chosen == TrekCompany.OnlyMe -> stringResource(R.string.company_alone)
            else -> stringResource(R.string.company_shares)
        },
    )
    Column(Modifier.padding(top = 14.dp).selectableGroup(), Arrangement.spacedBy(10.dp)) {
        for (squad in company.squads) {
            val each = TrekCompany.OneSquad(squad.roomId)
            val detail = if (question == CompanyQuestion.Change && each == company.chosen && isOther) {
                stringResource(R.string.company_until_now)
            } else {
                people(squad, now)
            }
            Choice(squad.name(), detail, each == chosen, { picked = squad.roomId }) {
                // The ticked row may have the same colour as the tile.
                val edge = if (each == chosen) LocalPageColors.current.card else Color.Transparent
                SquadTile(
                    squad.name(), squad.look.color, squad.look.picture?.bytes,
                    Modifier.border(3.dp, edge, RoundedCornerShape(16.dp)),
                )
            }
        }
        Choice(
            stringResource(R.string.company_only_me), stringResource(R.string.company_only_me_text),
            chosen == TrekCompany.OnlyMe, { picked = "" },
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
            CompanyQuestion.Start -> R.string.start_trek
            CompanyQuestion.Continue -> R.string.continue_trek
            CompanyQuestion.Change -> R.string.company_change
            CompanyQuestion.Lost -> R.string.company_choose
        }
        PillButton(stringResource(confirm), { onChoose(chosen) }, Modifier.weight(1.4f), enabled = isOther)
    }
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
    isStart: Boolean, sosButton: @Composable (Modifier) -> Unit, onSave: (String) -> Unit, onSkip: () -> Unit,
) {
    var number by rememberSaveable { mutableStateOf("") }
    val canSave = number.any { it.isDigit() }
    SheetHead(stringResource(R.string.company_contact_question), sosButton)
    SheetText(stringResource(R.string.company_contact_text))
    Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(Space.m)) {
        PageField(
            number, { typed -> number = typed.filter { it.isDigit() || it in "+ -()" }.take(30) },
            stringResource(R.string.company_contact_number), hint = stringResource(R.string.company_contact_hint),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
            actions = KeyboardActions(onDone = { if (canSave) onSave(number.trim()) }),
        )
        PillButton(
            stringResource(if (isStart) R.string.company_contact_save_start else R.string.company_contact_save),
            { onSave(number.trim()) }, Modifier.fillMaxWidth(), enabled = canSave,
        )
        PillButton(
            stringResource(if (isStart) R.string.company_contact_skip_start else R.string.company_contact_skip),
            onSkip, Modifier.fillMaxWidth(), isQuiet = true,
        )
    }
}

/** The SOS button goes below the title if large text leaves no room beside it. */
@Composable
private fun SheetHead(title: String, sosButton: @Composable (Modifier) -> Unit) = FlowRow(
    Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(Space.s),
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    Text(
        title,
        Modifier.padding(horizontal = Space.xs).widthIn(max = 210.dp * LocalDensity.current.fontScale)
            .semantics { heading() },
        LocalPageColors.current.content, style = MaterialTheme.typography.titleLarge,
    )
    sosButton(Modifier)
}

@Composable
private fun SheetText(text: String) = Text(
    text, Modifier.padding(start = Space.xs, end = Space.xs, top = 10.dp), LocalPageColors.current.quiet,
    style = MaterialTheme.typography.bodyMedium,
)

@Composable
private fun Choice(
    name: String, detail: String, isChosen: Boolean, onChoose: () -> Unit, tile: @Composable () -> Unit,
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Row(
        Modifier.fillMaxWidth()
            .selectable(isChosen, null, indication = null, role = Role.RadioButton, onClick = onChoose)
            .background(if (isChosen) page.tile else page.card, RowShape).heightIn(min = 76.dp).padding(10.dp),
        Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
    ) {
        tile()
        Column(Modifier.weight(1f)) {
            Text(name, color = page.content, maxLines = 2, overflow = TextOverflow.Ellipsis, style = type.titleSmall)
            Text(detail, color = if (isChosen) page.content else page.quiet, style = type.bodySmall)
        }
        val shape = RoundedCornerShape(9.dp)
        Box(
            Modifier.padding(end = Space.xs).size(28.dp).background(if (isChosen) page.key else page.card, shape)
                .border(2.dp, if (isChosen) page.key else page.content, shape),
            Alignment.Center,
        ) {
            if (isChosen) Icon(painterResource(DesignR.drawable.ic_check), null, Modifier.size(18.dp), page.onKey)
        }
    }
}
