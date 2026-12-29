package com.trektalk.profile.view.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateBounds
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.ContactQuestion
import com.trektalk.design.components.FlowSwap
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.flowIn
import com.trektalk.design.components.flowOut
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.GLIDE_MILLIS
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.profile.R
import com.trektalk.shared.domain.sos.MAX_CONTACTS
import com.trektalk.shared.domain.sos.SosContact
import com.trektalk.shared.domain.sos.hasNumber
import com.trektalk.shared.domain.sos.moved
import com.trektalk.shared.domain.sos.saved

/** The sheet shows the list, or the form for one of its contacts, or for a new one. */
private const val LIST = -2
private const val NEW = -1
private const val QUESTION = -3

/** The list, the form of [form], or the question about [gone]. */
private data class Step(val form: Int, val gone: SosContact?) {
    val kind get() = when {
        form != LIST -> form
        gone != null -> QUESTION
        else -> LIST
    }
}

/** What is on its way out cannot be touched. */
private fun Modifier.deaf(isGone: Boolean): Modifier = if (!isGone) {
    this
} else {
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
}

/**
 * The emergency contacts in the order in which they are texted. Every change is saved at once. Without any contact the
 * sheet asks for the first one, and closes after it.
 */
@Composable
internal fun ContactsSheet(
    contacts: List<SosContact>, textsItself: Boolean, onSave: (List<SosContact>) -> Unit, onClose: () -> Unit,
) {
    var editing by rememberSaveable { mutableIntStateOf(if (contacts.isEmpty()) NEW else LIST) }
    var removing by rememberSaveable { mutableIntStateOf(LIST) }
    var number by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    // Once the sheet is closing, nothing is saved again. The form stays in sight while it sinks.
    var isLeaving by remember { mutableStateOf(false) }
    // What the list showed last, so that what was added or removed since then opens or closes.
    val seen = remember { mutableStateOf(contacts) }
    val edit = { index: Int ->
        number = contacts.getOrNull(index)?.number.orEmpty()
        name = contacts.getOrNull(index)?.name.orEmpty()
        editing = index
    }
    PageSheet(stringResource(R.string.profile_contacts_title), onClose) { close ->
        val asked = contacts.getOrNull(removing)
        val now = Step(editing, asked)
        // The one that makes way is deaf, and its buttons also check that their step is still the present one.
        FlowSwap(now, Modifier.fillMaxWidth(), key = { it.kind }) { (form, gone) ->
            Box(Modifier.deaf(Step(form, gone).kind != now.kind)) {
                when {
                    form != LIST -> {
                        val index = form.takeIf { it >= 0 }
                        val isTwice = number.isNotBlank() && contacts.hasNumber(number, index)
                        val others = contacts.size - if (index == null) 0 else 1

                        // The buttons of a form that makes way do nothing, also for a screen reader.
                        fun isPresent() = editing == form && !isLeaving
                        ContactQuestion(
                            number, { if (isPresent()) number = it }, textsItself, mayBeEmpty = false,
                            stringResource(DesignR.string.contact_save),
                            onSave = save@{
                                if (!isPresent()) return@save
                                val list = contacts.saved(SosContact(number.trim(), name.trim()), index)
                                if (contacts.isEmpty()) {
                                    isLeaving = true
                                    close { onSave(list) }
                                } else {
                                    onSave(list)
                                    editing = LIST
                                }
                            },
                            stringResource(DesignR.string.cancel),
                            onLeave = leave@{
                                if (!isPresent()) return@leave
                                if (contacts.isEmpty()) {
                                    isLeaving = true
                                    close { }
                                } else {
                                    editing = LIST
                                }
                            },
                            name, { if (isPresent()) name = it },
                            problem = if (isTwice) stringResource(R.string.profile_contact_twice) else null,
                            note = if (others > 0) stringResource(R.string.profile_contact_costs) else null,
                        )
                    }

                    gone != null -> {
                        fun isPresent() = editing == LIST && contacts.getOrNull(removing) == gone
                        RemoveQuestion(
                            gone, isLast = contacts.size == 1,
                            onRemove = {
                                if (isPresent()) {
                                    onSave(contacts.filterIndexed { at, _ -> at != removing })
                                    removing = LIST
                                }
                            },
                            onKeep = { if (isPresent()) removing = LIST },
                        )
                    }

                    else -> {
                        fun isPresent() = editing == LIST && removing == LIST
                        ContactList(
                            contacts, { if (isPresent()) onSave(it) }, onChange = { if (isPresent()) edit(it) },
                            onRemove = { if (isPresent()) removing = it }, seen,
                        )
                    }
                }
            }
        }
    }
}

/** What the list showed before, with what has come since. What has gone keeps its place while it closes. */
private fun List<SosContact>.merged(now: List<SosContact>): List<SosContact> {
    val result = now.toMutableList()
    forEachIndexed { index, old ->
        if (now.none { it.number == old.number }) result.add(minOf(index, result.size), old)
    }
    return result
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ContactList(
    contacts: List<SosContact>, onSave: (List<SosContact>) -> Unit, onChange: (Int) -> Unit, onRemove: (Int) -> Unit,
    seen: MutableState<List<SosContact>>? = null,
) = Column(Modifier.padding(top = Space.m)) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val drawn = remember { (seen?.value ?: contacts).toMutableList() }
    val before = remember { drawn.map { it.number }.toSet() }
    val rows = drawn.merged(contacts)
    drawn.clear()
    drawn.addAll(rows)
    SideEffect { seen?.value = contacts }
    // Rows that change places glide past each other.
    LookaheadScope {
        Column {
            for (row in rows) {
                key(row.number) {
                    val index = contacts.indexOfFirst { it.number == row.number }
                    val isThere = index >= 0
                    val state = remember { MutableTransitionState(row.number in before) }
                    state.targetState = isThere
                    AnimatedVisibility(
                        state,
                        Modifier.animateBounds(
                            this@LookaheadScope,
                            boundsTransform = { _, _ -> Flow.glideFor(GLIDE_MILLIS) },
                        ),
                        enter = flowIn(), exit = flowOut(),
                    ) {
                        // A row that is on its way out has no place any more, so its buttons do nothing.
                        ContactRow(
                            contacts.getOrNull(index) ?: row, index, contacts.size,
                            onUp = { if (isThere) onSave(contacts.moved(index, -1)) },
                            onDown = { if (isThere) onSave(contacts.moved(index, 1)) },
                            onChange = { if (isThere) onChange(index) },
                            onRemove = { if (isThere) onRemove(index) },
                        )
                    }
                }
            }
        }
    }
    if (contacts.size > 1) {
        Text(
            stringResource(R.string.profile_contact_costs), Modifier.padding(bottom = Space.l), page.quiet,
            style = type.bodySmall,
        )
    }
    if (contacts.size < MAX_CONTACTS) {
        PillButton(stringResource(R.string.profile_contact_add), { onChange(NEW) }, Modifier.fillMaxWidth())
    }
}

/** One contact with what can be done with it. [index] is its place among [count], or -1 if it has gone. */
@Composable
private fun ContactRow(
    contact: SosContact, index: Int, count: Int, onUp: () -> Unit, onDown: () -> Unit, onChange: () -> Unit,
    onRemove: () -> Unit,
) = Column(Modifier.fillMaxWidth().padding(bottom = Space.l), Arrangement.spacedBy(Space.s)) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val who = contact.name.ifEmpty { phoneNumberText(contact.number) }
    Column(Modifier.semantics(mergeDescendants = true) { }) {
        Text(who, color = page.content, style = type.titleMedium)
        if (contact.name.isNotEmpty()) {
            Text(phoneNumberText(contact.number), color = page.quiet, style = type.bodyLarge)
        }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        PillButton(
            stringResource(R.string.profile_contact_change), onChange, isQuiet = true,
            description = stringResource(R.string.profile_contact_change_who, who),
        )
        PillButton(
            stringResource(R.string.profile_contact_remove), onRemove, isQuiet = true,
            description = stringResource(R.string.profile_contact_remove_who, who),
        )
        if (count > 1) {
            PillButton(
                stringResource(R.string.profile_contact_up), onUp, isQuiet = true, enabled = index > 0,
                description = stringResource(R.string.profile_contact_up_who, who),
            )
            PillButton(
                stringResource(R.string.profile_contact_down), onDown, isQuiet = true,
                enabled = index in 0 until count - 1,
                description = stringResource(R.string.profile_contact_down_who, who),
            )
        }
    }
}

@Composable
private fun RemoveQuestion(contact: SosContact, isLast: Boolean, onRemove: () -> Unit, onKeep: () -> Unit) =
    Column(Modifier.padding(top = Space.m), Arrangement.spacedBy(Space.m)) {
        val page = LocalPageColors.current
        val who = contact.name.ifEmpty { phoneNumberText(contact.number) }
        Text(
            stringResource(R.string.profile_contact_remove_question, who), Modifier.semantics { heading() },
            page.content, style = MaterialTheme.typography.titleMedium,
        )
        if (isLast) {
            Text(
                stringResource(R.string.profile_contact_last), color = page.content,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        PillButton(stringResource(R.string.profile_contact_remove), onRemove, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.profile_contact_keep), onKeep, Modifier.fillMaxWidth(), isQuiet = true)
    }
