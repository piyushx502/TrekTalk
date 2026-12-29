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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Faces
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.SosTouch
import com.trektalk.design.components.SquadTile
import com.trektalk.design.components.keptDuringSos
import com.trektalk.design.components.pressedGently
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.SquadTrek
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
    sosButton: @Composable (Modifier) -> Unit, onStart: (TrekCompany, Set<Long>?) -> Unit,
    onChange: (TrekCompany, Set<Long>?) -> Unit, onContact: (String) -> Unit, textsItself: Boolean,
    onContactName: (String) -> Unit = {},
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
            onStart(old, null)
        }
        return
    }
    val choose: (TrekCompany, Set<Long>?) -> Unit = { chosen, asked ->
        if (chosen == TrekCompany.OnlyMe && !hasContact) {
            onStep(if (isStart) CompanyStep.StartContact else CompanyStep.ChangeContact)
        } else {
            close()
            answer(chosen, asked)
        }
    }
    // Outside of the sheet, so that it survives a turn of the phone.
    var typed by rememberSaveable { mutableStateOf("") }
    var typedName by rememberSaveable { mutableStateOf("") }
    val isContact = step == CompanyStep.StartContact || step == CompanyStep.ChangeContact
    if (!isContact && isStart && company.squads.isEmpty()) {
        LaunchedEffect(Unit) { if (hadSquads) close() else choose(TrekCompany.OnlyMe, null) }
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
                                answer(TrekCompany.OnlyMe, null)
                            }
                        },
                        onSkip = { sink { answer(TrekCompany.OnlyMe, null) } },
                        name = typedName, onName = { typedName = it },
                    )
                } else {
                    CompanyContent(
                        company, state.whereabouts.now, question, onCancel = { sink {} },
                        onChoose = { chosen, asked ->
                            if (chosen == TrekCompany.OnlyMe && !hasContact) {
                                // The sheet stays. Nothing in it changes while SOS is held.
                                scope.launch {
                                    SosTouch.awaitEnd()
                                    choose(chosen, asked)
                                }
                            } else {
                                sink { choose(chosen, asked) }
                            }
                        },
                    )
                }
            }
        }
    }
}

/** From this text size on, the name is more important than the picture beside it. */
internal const val WORDS_FIRST = 1.3f

private val KeyHeight = 52.dp
private val KeyTile = 36.dp
private val KeyFace = 32.dp

/** The map needs its room. */
private const val MOST_ON_MAP = 2

/**
 * On the map while recording: who gets the position and an SOS, and how many are on the trek. Its largest width comes
 * from where it lies.
 */
@Composable
internal fun CompanyKey(company: Company, canChange: Boolean, onChange: () -> Unit, modifier: Modifier = Modifier) {
    val squad = company.chosenSquad
    // Somebody without a squad treks alone, also if an SOS started the recording.
    val name = company.nameOf(if (company.squads.isEmpty()) TrekCompany.OnlyMe else company.chosen)
    val count = squad?.trek?.takeIf { it.isMine }?.onTrek?.size
    val detail = count?.let { pluralStringResource(DesignR.plurals.count_on_trek, it, it) }
    val spoken = when {
        !canChange -> listOfNotNull(stringResource(R.string.company_key, name), detail).joinToString(". ")
        detail != null -> stringResource(R.string.company_key_trek, name, detail)
        else -> stringResource(R.string.company_key_change, name)
    }
    MapKey(name, detail, spoken, squad, canChange, onChange, modifier)
}

/** Before a trek: a squad that is on one, because its people are on the map. */
@Composable
internal fun TrekKey(squad: SquadSummary, trek: SquadTrek, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val count = trek.onTrek.size
    val detail = pluralStringResource(DesignR.plurals.count_on_trek, count, count)
    MapKey(
        squad.name(), detail, stringResource(R.string.trek_of_spoken, squad.name(), detail), squad, canOpen = true,
        onOpen, modifier,
    )
}

@Composable
private fun MapKey(
    name: String, detail: String?, spoken: String, squad: SquadSummary?, canOpen: Boolean, onOpen: () -> Unit,
    modifier: Modifier,
) {
    val page = LocalPageColors.current
    // With large text, the name needs all the room there is.
    val isLarge = LocalDensity.current.fontScale >= WORDS_FIRST
    Row(
        modifier.semantics { contentDescription = spoken }
            .pressedGently(page.card, RoundedCornerShape(20.dp), canOpen, onClick = onOpen)
            .heightIn(min = KeyHeight).padding(vertical = if (isLarge) Space.s else 0.dp)
            .padding(start = if (isLarge) Space.l else Space.s, end = if (canOpen) 10.dp else Space.l),
        Arrangement.spacedBy(Space.s), Alignment.CenterVertically,
    ) {
        if (!isLarge) {
            val faces = if (detail == null) emptyList() else squad?.othersOnTrek().orEmpty()
            if (faces.isNotEmpty()) {
                Faces(faces.take(MOST_ON_MAP), size = KeyFace, edge = page.card)
            } else if (squad != null) {
                SquadTile(name, squad.look.color, squad.look.picture?.bytes, size = KeyTile)
            } else {
                Box(
                    Modifier.size(KeyTile).background(page.tile, RoundedCornerShape(10.dp)), Alignment.Center,
                ) { Icon(painterResource(R.drawable.ic_trek_person), null, Modifier.size(24.dp), page.content) }
            }
        }
        Column(Modifier.weight(1f, fill = false).clearAndSetSemantics { }) {
            Text(
                name, color = page.content, maxLines = if (isLarge) 2 else 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
            )
            if (detail != null) {
                Text(
                    detail, color = page.quiet, maxLines = if (isLarge) 2 else 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (canOpen) {
            // The arrow is mirrored by itself, and must point down either way.
            val turn = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -90f else 90f
            Icon(painterResource(DesignR.drawable.ic_chevron), null, Modifier.size(22.dp).rotate(turn), page.content)
        }
    }
}
