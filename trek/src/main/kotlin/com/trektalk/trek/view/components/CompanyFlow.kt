package com.trektalk.trek.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.shared.domain.squad.*
import com.trektalk.shared.presentation.trek.Company
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.R
import kotlinx.coroutines.launch

/** Which question about the company is open. No trek starts before the answers. */
internal enum class CompanyStep(val isStart: Boolean = false, val isContact: Boolean = false) {
    None,
    Start(isStart = true),
    Change,

    /** "Only me" was chosen, but no number is saved, so nobody would get an SOS. */
    StartContact(isStart = true, isContact = true),
    ChangeContact(isContact = true),
}

@Composable
internal fun CompanyQuestions(
    state: TrekState, user: TrekUser, open: TrekOpen, actions: TrekActions, sosButton: @Composable (Modifier) -> Unit,
) {
    // Without squads the question closes, and would take a held SOS button with it.
    val company = keptDuringSos(state.company)
    val hasSquads = company.squads.isNotEmpty()
    val mustAsk = company.isLost && state.isRecording && !state.isSosActive && hasSquads
    LaunchedEffect(mustAsk) {
        if (!mustAsk) return@LaunchedEffect
        SosTouch.awaitEnd()
        if (open.step == CompanyStep.None) open.step = CompanyStep.Change
    }
    // An SOS has its own page, and changes nothing about who gets it.
    LaunchedEffect(state.isSosActive) { if (state.isSosActive) open.step = CompanyStep.None }

    // It may need a moment until the squads are read. Nobody may trek alone only because of that.
    val step = open.step
    if (step == CompanyStep.None || !company.isKnown) return
    val mode = open.mode(user)
    // A trek must not start by itself because the last squad is gone while the question is open.
    val hadSquads = rememberSaveable { hasSquads }
    val old = company.chosen ?: TrekCompany.OnlyMe.takeIf { !hasSquads && !hadSquads }
    if (step == CompanyStep.Start && state.current != null && old != null) {
        LaunchedEffect(Unit) {
            open.step = CompanyStep.None
            actions.onStart(mode, old, null)
        }
        return
    }
    // Without squads there is nothing to ask but the number of a contact.
    if (step == CompanyStep.Start && !hasSquads) {
        LaunchedEffect(Unit) {
            when {
                hadSquads -> open.step = CompanyStep.None

                !user.hasContact -> open.step = CompanyStep.StartContact

                else -> {
                    open.step = CompanyStep.None
                    actions.onStart(mode, TrekCompany.OnlyMe, null)
                }
            }
        }
        return
    }
    CompanySheet(
        company, state, user, open, sosButton, actions,
        onAnswer = { chosen, asked ->
            if (step.isStart) actions.onStart(mode, chosen, asked) else actions.onCompany(chosen, asked)
        },
    )
}

/** One sheet for both questions, so that the one about the contact takes the place of the first. */
@Composable
private fun CompanySheet(
    company: Company, state: TrekState, user: TrekUser, open: TrekOpen, sosButton: @Composable (Modifier) -> Unit,
    actions: TrekActions, onAnswer: (TrekCompany, asked: Set<Long>?) -> Unit,
) {
    val step = open.step
    // Outside of the sheet, so that it survives a turn of the phone.
    var number by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    val question = when {
        step.isStart -> if (state.current != null) CompanyQuestion.Continue else CompanyQuestion.Start
        company.isLost -> CompanyQuestion.Lost
        else -> CompanyQuestion.Change
    }
    val contactStep = if (step.isStart) CompanyStep.StartContact else CompanyStep.ChangeContact
    val scope = rememberCoroutineScope()
    PageSheet(null, { open.step = CompanyStep.None }, sosButton) { close ->
        GuardedSwap(step.isContact, Flow.glideFor(Flow.OPEN)) { asksNumber ->
            Column {
                if (asksNumber) {
                    ContactContent(
                        step.isStart, number, { number = it }, user.textsItself,
                        onSave = { saved ->
                            // After the sheet is gone, because saving may lead to a question of Android.
                            close {
                                actions.onContact(saved)
                                if (name.isNotBlank()) actions.onContactName(name.trim())
                                onAnswer(TrekCompany.OnlyMe, null)
                            }
                        },
                        onSkip = { close { onAnswer(TrekCompany.OnlyMe, null) } },
                        name = name, onName = { name = it },
                    )
                } else {
                    CompanyContent(
                        company, state.whereabouts.now, question, onCancel = { close {} },
                        onChoose = { chosen, asked ->
                            if (chosen == TrekCompany.OnlyMe && !user.hasContact) {
                                // The sheet stays. Nothing in it changes while SOS is held.
                                scope.launch {
                                    SosTouch.awaitEnd()
                                    open.step = contactStep
                                }
                            } else {
                                close { onAnswer(chosen, asked) }
                            }
                        },
                    )
                }
            }
        }
    }
}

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
internal fun TrekKey(squad: SquadSummary, trek: SquadTrek, onOpen: () -> Unit) {
    val count = trek.onTrek.size
    val detail = pluralStringResource(DesignR.plurals.count_on_trek, count, count)
    MapKey(
        squad.name(), detail, stringResource(R.string.trek_of_spoken, squad.name(), detail), squad, canOpen = true,
        onOpen, Modifier,
    )
}

@Composable
private fun MapKey(
    name: String, detail: String?, spoken: String, squad: SquadSummary?, canOpen: Boolean, onOpen: () -> Unit,
    modifier: Modifier,
) {
    val page = LocalPageColors.current
    // With large text, the name needs all the room there is.
    val isLarge = isTextLarge()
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
                    Modifier.size(KeyTile).background(page.tile, CircleShape), Alignment.Center,
                ) { Icon(painterResource(R.drawable.ic_trek_person), null, Modifier.size(24.dp), page.content) }
            }
        }
        Column(Modifier.weight(1f, fill = false).clearAndSetSemantics { }) {
            MainText(name, maxLines = if (isLarge) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) {
                QuietText(detail, maxLines = if (isLarge) 2 else 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (canOpen) {
            // The arrow is mirrored by itself, and must point down either way.
            val turn = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -90f else 90f
            Icon(painterResource(DesignR.drawable.ic_chevron), null, Modifier.size(22.dp).rotate(turn), page.content)
        }
    }
}
