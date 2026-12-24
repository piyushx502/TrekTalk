package com.trektalk.trek.view.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Key
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.SquadTile
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.presentation.trek.Company
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.R

/** Which question about the company is open. No trek starts before the answers. */
internal enum class CompanyStep {
    None,
    Start,
    Change,

    /** "Only me" was chosen, but no number is saved, so nobody would get an SOS. */
    StartContact,
    ChangeContact,
}

@Composable
internal fun CompanyQuestions(
    step: CompanyStep, onStep: (CompanyStep) -> Unit, state: TrekState, hasContact: Boolean,
    sosButton: @Composable (Modifier) -> Unit, onStart: (TrekCompany) -> Unit, onChange: (TrekCompany) -> Unit,
    onContact: (String) -> Unit,
) {
    val company = state.company
    val mustAsk = company.isLost && state.isRecording && !state.isSosActive && company.squads.isNotEmpty()
    LaunchedEffect(mustAsk) { if (mustAsk && step == CompanyStep.None) onStep(CompanyStep.Change) }
    // An SOS has its own page, and changes nothing about who gets it.
    LaunchedEffect(state.isSosActive) { if (state.isSosActive) onStep(CompanyStep.None) }

    // It may need a moment until the squads are read. Nobody may trek alone only because of that.
    if (step == CompanyStep.None || !company.isKnown) return
    val isStart = step == CompanyStep.Start || step == CompanyStep.StartContact
    val answer = if (isStart) onStart else onChange
    val close = { onStep(CompanyStep.None) }
    val choose: (TrekCompany) -> Unit = {
        if (it == TrekCompany.OnlyMe && !hasContact) {
            onStep(if (isStart) CompanyStep.StartContact else CompanyStep.ChangeContact)
        } else {
            close()
            answer(it)
        }
    }
    when (step) {
        CompanyStep.StartContact, CompanyStep.ChangeContact -> PageSheet(null, close) { sink ->
            ContactContent(
                isStart, sosButton,
                onSave = { number ->
                    onContact(number)
                    sink { answer(TrekCompany.OnlyMe) }
                },
                onSkip = { sink { answer(TrekCompany.OnlyMe) } },
            )
        }

        else -> if (isStart && company.squads.isEmpty()) {
            LaunchedEffect(Unit) { choose(TrekCompany.OnlyMe) }
        } else {
            val question = when {
                isStart -> CompanyQuestion.Start
                company.isLost -> CompanyQuestion.Lost
                else -> CompanyQuestion.Change
            }
            PageSheet(null, close) { sink ->
                CompanyContent(
                    company, state.whereabouts.now, question, sosButton, onCancel = { sink {} },
                    onChoose = { sink { choose(it) } },
                )
            }
        }
    }
}

/** On the map while recording: who gets the position and an SOS. */
@Composable
internal fun CompanyKey(company: Company, canChange: Boolean, onChange: () -> Unit, modifier: Modifier = Modifier) {
    val squad = company.chosenSquad
    // Somebody without a squad treks alone, also if an SOS started the recording.
    val name = if (company.squads.isEmpty()) stringResource(R.string.company_only_me) else company.nameOf(company.chosen)
    val spoken = stringResource(if (canChange) R.string.company_key_change else R.string.company_key, name)
    Key(
        onChange, modifier, height = TouchSize.button, enabled = canChange, description = spoken,
        padding = PaddingValues(horizontal = Space.s),
    ) {
        if (squad != null) {
            SquadTile(name, squad.look.color, squad.look.picture?.bytes, size = 38.dp)
        } else {
            Icon(painterResource(DesignR.drawable.ic_contact), null, Modifier.size(28.dp))
        }
        Text(
            name, Modifier.weight(1f, fill = false).clearAndSetSemantics { }, maxLines = 1,
            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall,
        )
        if (canChange) Icon(painterResource(DesignR.drawable.ic_down), null, Modifier.size(22.dp))
    }
}
