package com.trektalk.profile.view.components

import androidx.annotation.StringRes
import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.profile.R
import com.trektalk.shared.domain.sos.*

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

    fun edit(index: Int) {
        val contact = contacts.getOrNull(index)
        number = contact?.number.orEmpty()
        name = contact?.name.orEmpty()
        editing = index
    }
    PageSheet(stringResource(R.string.profile_contacts_title), onClose) { close ->
        val now = Step(editing, contacts.getOrNull(removing))
        // The one that makes way is deaf, and its buttons also check that their step is still the present one.
        FlowSwap(now, Modifier.fillMaxWidth(), key = { it.kind }) { (form, gone) ->
            Box(Modifier.untouched(Step(form, gone).kind != now.kind)) {
                if (form != LIST) {
                    // The buttons of a form that makes way do nothing, also for a screen reader.
                    fun isPresent() = editing == form && !isLeaving

                    // Without any contact there is no list to go back to, so the whole sheet closes.
                    fun leave(save: () -> Unit) {
                        if (!isPresent()) return
                        if (contacts.isEmpty()) {
                            isLeaving = true
                            close(save)
                        } else {
                            save()
                            editing = LIST
                        }
                    }
                    val index = form.takeIf { it >= 0 }
                    EditContact(
                        contacts, index, SosContact(number, name), textsItself,
                        onNumber = { if (isPresent()) number = it }, onName = { if (isPresent()) name = it },
                        onSave = {
                            val changed = contacts.saved(SosContact(number.trim(), name.trim()), index)
                            leave { onSave(changed) }
                        },
                        onCancel = { leave { } },
                    )
                } else if (gone != null) {
                    fun isPresent() = editing == LIST && contacts.getOrNull(removing) == gone
                    RemoveQuestion(
                        gone, isLast = contacts.size == 1,
                        onRemove = {
                            if (isPresent()) {
                                onSave(contacts - gone)
                                removing = LIST
                            }
                        },
                        onKeep = { if (isPresent()) removing = LIST },
                    )
                } else {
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

/** The form for the contact at [index], or for a new one if that is null. [typed] is what its fields show. */
@Composable
private fun EditContact(
    contacts: List<SosContact>, index: Int?, typed: SosContact, textsItself: Boolean, onNumber: (String) -> Unit,
    onName: (String) -> Unit, onSave: () -> Unit, onCancel: () -> Unit,
) {
    val isTwice = typed.number.isNotBlank() && contacts.hasNumber(typed.number, index)
    val others = if (index == null) contacts.size else contacts.size - 1
    ContactQuestion(
        typed.number, onNumber, textsItself, mayBeEmpty = false,
        stringResource(DesignR.string.contact_save), { onSave() }, stringResource(DesignR.string.cancel), onCancel,
        typed.name, onName,
        problem = if (isTwice) stringResource(R.string.profile_contact_twice) else null,
        note = if (others > 0) stringResource(R.string.profile_contact_costs) else null,
    )
}

/** What the list showed before, with what has come since. What has gone keeps its place while it closes. */
private fun List<SosContact>.merged(now: List<SosContact>): List<SosContact> {
    val result = now.toMutableList()
    forEachIndexed { index, old ->
        if (now.none { it.number == old.number }) result.add(minOf(index, result.size), old)
    }
    return result
}

@Composable
internal fun ContactList(
    contacts: List<SosContact>, onSave: (List<SosContact>) -> Unit, onChange: (Int) -> Unit, onRemove: (Int) -> Unit,
    seen: MutableState<List<SosContact>> = remember { mutableStateOf(contacts) },
) = Column(Modifier.padding(top = Space.m)) {
    ContactRows(contacts, onSave, onChange, onRemove, seen)
    if (contacts.size > 1) {
        QuietText(stringResource(R.string.profile_contact_costs), Modifier.padding(bottom = Space.l))
    }
    if (contacts.size < MAX_CONTACTS) {
        PillButton(stringResource(R.string.profile_contact_add), { onChange(NEW) }, Modifier.fillMaxWidth())
    }
}

/** New rows open, those that have gone close, and those that change places glide past each other. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ContactRows(
    contacts: List<SosContact>, onSave: (List<SosContact>) -> Unit, onChange: (Int) -> Unit, onRemove: (Int) -> Unit,
    seen: MutableState<List<SosContact>>,
) {
    val drawn = remember { seen.value.toMutableList() }
    val before = remember { drawn.map { it.number }.toSet() }
    val rows = drawn.merged(contacts)
    drawn.clear()
    drawn.addAll(rows)
    SideEffect { seen.value = contacts }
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
                            onMove = { if (isThere) onSave(contacts.moved(index, it)) },
                            onChange = { if (isThere) onChange(index) },
                            onRemove = { if (isThere) onRemove(index) },
                        )
                    }
                }
            }
        }
    }
}

/** The name of a contact, or the number if there is none. */
internal val SosContact.shownName: String get() = name.ifEmpty { phoneNumberText(number) }

/**
 * One contact with what can be done with it. [index] is its place among [count], or -1 if it has gone. [onMove] gets
 * -1 for up and 1 for down.
 */
@Composable
private fun ContactRow(
    contact: SosContact, index: Int, count: Int, onMove: (Int) -> Unit, onChange: () -> Unit, onRemove: () -> Unit,
) = Column(Modifier.fillMaxWidth().padding(bottom = Space.l), Arrangement.spacedBy(Space.s)) {
    val type = MaterialTheme.typography
    val who = contact.shownName
    Column(Modifier.semantics(mergeDescendants = true) { }) {
        MainText(who, style = type.titleMedium)
        if (contact.name.isNotEmpty()) QuietText(phoneNumberText(contact.number), style = type.bodyLarge)
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        RowButton(R.string.profile_contact_change, R.string.profile_contact_change_who, who, onChange)
        RowButton(R.string.profile_contact_remove, R.string.profile_contact_remove_who, who, onRemove)
        if (count > 1) {
            RowButton(
                R.string.profile_contact_up, R.string.profile_contact_up_who, who, { onMove(-1) },
                enabled = index > 0,
            )
            RowButton(
                R.string.profile_contact_down, R.string.profile_contact_down_who, who, { onMove(1) },
                enabled = index in 0 until count - 1,
            )
        }
    }
}

/** The same buttons stand at every contact, so a screen reader also says [who] is meant. */
@Composable
private fun RowButton(
    @StringRes text: Int, @StringRes spoken: Int, who: String, onClick: () -> Unit, enabled: Boolean = true,
) = PillButton(
    stringResource(text), onClick, isQuiet = true, enabled = enabled, description = stringResource(spoken, who),
)

@Composable
private fun RemoveQuestion(contact: SosContact, isLast: Boolean, onRemove: () -> Unit, onKeep: () -> Unit) =
    Column(Modifier.padding(top = Space.m), Arrangement.spacedBy(Space.m)) {
        val type = MaterialTheme.typography
        MainText(
            stringResource(R.string.profile_contact_remove_question, contact.shownName),
            Modifier.semantics { heading() }, type.titleMedium,
        )
        if (isLast) MainText(stringResource(R.string.profile_contact_last), style = type.bodyLarge)
        PillButton(stringResource(R.string.profile_contact_remove), onRemove, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.profile_contact_keep), onKeep, Modifier.fillMaxWidth(), isQuiet = true)
    }
