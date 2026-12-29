package com.trektalk.trek.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.SosTouch
import com.trektalk.design.components.SquadTile
import com.trektalk.design.components.keptDuringSos
import com.trektalk.design.components.pressedGently
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.presentation.trek.Company
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.R
import kotlinx.coroutines.launch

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
    onContact: (String) -> Unit, textsItself: Boolean, onContactName: (String) -> Unit = {},
) {
    // Without squads the question closes, and would take a held SOS button with it.
    val company = keptDuringSos(state.company)
    val mustAsk = company.isLost && state.isRecording && !state.isSosActive && company.squads.isNotEmpty()
    val now by rememberUpdatedState(step)
    LaunchedEffect(mustAsk) {
        if (!mustAsk) return@LaunchedEffect
        SosTouch.awaitEnd()
        if (now == CompanyStep.None) onStep(CompanyStep.Change)
    }
    // An SOS has its own page, and changes nothing about who gets it.
    LaunchedEffect(state.isSosActive) { if (state.isSosActive) onStep(CompanyStep.None) }

    // It may need a moment until the squads are read. Nobody may trek alone only because of that.
    if (step == CompanyStep.None || !company.isKnown) return
    val isStart = step == CompanyStep.Start || step == CompanyStep.StartContact
    val answer = if (isStart) onStart else onChange
    val close = { onStep(CompanyStep.None) }
    // A trek must not start by itself because the last squad is gone while the question is open.
    val hadSquads = rememberSaveable { company.squads.isNotEmpty() }
    val old = company.chosen ?: TrekCompany.OnlyMe.takeIf { company.squads.isEmpty() && !hadSquads }
    if (step == CompanyStep.Start && isContinuing && old != null) {
        LaunchedEffect(Unit) {
            close()
            onStart(old)
        }
        return
    }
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
    var typedName by rememberSaveable { mutableStateOf("") }
    val isContact = step == CompanyStep.StartContact || step == CompanyStep.ChangeContact
    if (!isContact && isStart && company.squads.isEmpty()) {
        LaunchedEffect(Unit) { if (hadSquads) close() else choose(TrekCompany.OnlyMe) }
        return
    }
    val question = when {
        isStart -> if (isContinuing) CompanyQuestion.Continue else CompanyQuestion.Start
        company.isLost -> CompanyQuestion.Lost
        else -> CompanyQuestion.Change
    }
    val scope = rememberCoroutineScope()
    // One sheet for both questions, so that the second one takes the place of the first.
    PageSheet(null, close, sosButton) { sink ->
        GuardedSwap(isContact, Flow.glideFor(Flow.OPEN)) { asksNumber ->
            Column {
                if (asksNumber) {
                    ContactContent(
                        isStart, typed, { typed = it }, textsItself,
                        onSave = { number ->
                            // After the sheet is gone, because saving may lead to a question of Android.
                            sink {
                                onContact(number)
                                if (typedName.isNotBlank()) onContactName(typedName.trim())
                                answer(TrekCompany.OnlyMe)
                            }
                        },
                        onSkip = { sink { answer(TrekCompany.OnlyMe) } },
                        name = typedName, onName = { typedName = it },
                    )
                } else {
                    CompanyContent(
                        company, state.whereabouts.now, question, onCancel = { sink {} },
                        onChoose = {
                            if (it == TrekCompany.OnlyMe && !hasContact) {
                                // The sheet stays. Nothing in it changes while SOS is held.
                                scope.launch {
                                    SosTouch.awaitEnd()
                                    choose(it)
                                }
                            } else {
                                sink { choose(it) }
                            }
                        },
                    )
                }
            }
        }
    }
}

/** From this text size on, the name is more important than the picture beside it. */
private const val LARGE_TEXT = 1.3f

private val KeyHeight = 52.dp
private val KeyTile = 36.dp

/** On the map while recording: who gets the position and an SOS. Its largest width comes from where it lies. */
@Composable
internal fun CompanyKey(company: Company, canChange: Boolean, onChange: () -> Unit, modifier: Modifier = Modifier) {
    val page = LocalPageColors.current
    val squad = company.chosenSquad
    // Somebody without a squad treks alone, also if an SOS started the recording.
    val name = company.nameOf(if (company.squads.isEmpty()) TrekCompany.OnlyMe else company.chosen)
    val spoken = stringResource(if (canChange) R.string.company_key_change else R.string.company_key, name)
    // With large text, the name needs all the room there is.
    val isLarge = LocalDensity.current.fontScale >= LARGE_TEXT
    Row(
        modifier.semantics { contentDescription = spoken }
            .pressedGently(page.card, RoundedCornerShape(20.dp), canChange, onClick = onChange)
            .heightIn(min = KeyHeight).padding(vertical = if (isLarge) Space.s else 0.dp)
            .padding(start = if (isLarge) Space.l else Space.s, end = if (canChange) 10.dp else Space.l),
        Arrangement.spacedBy(Space.s), Alignment.CenterVertically,
    ) {
        if (!isLarge) {
            if (squad != null) {
                SquadTile(name, squad.look.color, squad.look.picture?.bytes, size = KeyTile)
            } else {
                Box(
                    Modifier.size(KeyTile).background(page.tile, RoundedCornerShape(10.dp)), Alignment.Center,
                ) { Icon(painterResource(R.drawable.ic_trek_person), null, Modifier.size(24.dp), page.content) }
            }
        }
        Text(
            name, Modifier.weight(1f, fill = false).clearAndSetSemantics { }, page.content,
            maxLines = if (isLarge) 2 else 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall,
        )
        if (canChange) {
            // The arrow is mirrored by itself, and must point down either way.
            val turn = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -90f else 90f
            Icon(painterResource(DesignR.drawable.ic_chevron), null, Modifier.size(22.dp).rotate(turn), page.content)
        }
    }
}
