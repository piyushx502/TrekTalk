package com.trektalk.trek.view.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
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
    step: CompanyStep, onStep: (CompanyStep) -> Unit, state: TrekState, isContinuing: Boolean, hasContact: Boolean,
    sosButton: @Composable (Modifier) -> Unit, onStart: (TrekCompany) -> Unit, onChange: (TrekCompany) -> Unit,
    onContact: (String) -> Unit, textsItself: Boolean,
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
    val old = company.chosen ?: TrekCompany.OnlyMe.takeIf { company.squads.isEmpty() }
    if (step == CompanyStep.Start && isContinuing && old != null) {
        LaunchedEffect(Unit) {
            close()
            onStart(old)
        }
        return
    }
    // A trek must not start by itself because the last squad is gone while the question is open.
    val hadSquads = rememberSaveable { company.squads.isNotEmpty() }
    val choose: (TrekCompany) -> Unit = {
        if (it == TrekCompany.OnlyMe && !hasContact) {
            onStep(if (isStart) CompanyStep.StartContact else CompanyStep.ChangeContact)
        } else {
            close()
            answer(it)
        }
    }
    // Outside of the sheet, so that it survives a turn of the phone.
    var typed by rememberSaveable { mutableStateOf("") }
    when (step) {
        CompanyStep.StartContact, CompanyStep.ChangeContact -> PageSheet(null, close, sosButton) { sink ->
            ContactContent(
                isStart, typed, { typed = it }, textsItself,
                onSave = { number ->
                    // After the sheet is gone, because saving may lead to a question of Android.
                    sink {
                        onContact(number)
                        answer(TrekCompany.OnlyMe)
                    }
                },
                onSkip = { sink { answer(TrekCompany.OnlyMe) } },
            )
        }

        else -> if (isStart && company.squads.isEmpty()) {
            LaunchedEffect(Unit) { if (hadSquads) close() else choose(TrekCompany.OnlyMe) }
        } else {
            val question = when {
                isStart -> if (isContinuing) CompanyQuestion.Continue else CompanyQuestion.Start
                company.isLost -> CompanyQuestion.Lost
                else -> CompanyQuestion.Change
            }
            PageSheet(null, close, sosButton) { sink ->
                CompanyContent(
                    company, state.whereabouts.now, question, onCancel = { sink {} },
                    onChoose = { sink { choose(it) } },
                )
            }
        }
    }
}

/** From this text size on, the name is more important than the picture beside it. */
private const val LARGE_TEXT = 1.3f

/** On the map while recording: who gets the position and an SOS. */
@Composable
internal fun CompanyKey(company: Company, canChange: Boolean, onChange: () -> Unit, modifier: Modifier = Modifier) {
    val squad = company.chosenSquad
    // Somebody without a squad treks alone, also if an SOS started the recording.
    val name = company.nameOf(if (company.squads.isEmpty()) TrekCompany.OnlyMe else company.chosen)
    val spoken = stringResource(if (canChange) R.string.company_key_change else R.string.company_key, name)
    Key(
        onChange, modifier, height = TouchSize.button, enabled = canChange, description = spoken,
        padding = PaddingValues(horizontal = Space.s),
    ) {
        // With large text, the name needs all the room there is.
        if (LocalDensity.current.fontScale < LARGE_TEXT) {
            if (squad != null) {
                SquadTile(name, squad.look.color, squad.look.picture?.bytes, size = 38.dp)
            } else {
                Icon(painterResource(R.drawable.ic_trek_person), null, Modifier.size(28.dp))
            }
        }
        Text(
            name, Modifier.weight(1f, fill = false).clearAndSetSemantics { }, maxLines = 1,
            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall,
        )
        if (canChange) Icon(painterResource(DesignR.drawable.ic_chevron), null, Modifier.size(22.dp).rotate(90f))
    }
}
