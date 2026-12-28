package com.trektalk.profile.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.ContactQuestion
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.PillButton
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
    val edit = { index: Int ->
        number = contacts.getOrNull(index)?.number.orEmpty()
        name = contacts.getOrNull(index)?.name.orEmpty()
        editing = index
    }
    PageSheet(stringResource(R.string.profile_contacts_title), onClose) { close ->
        val gone = contacts.getOrNull(removing)
        when {
            editing != LIST -> {
                val index = editing.takeIf { it >= 0 }
                val isTwice = number.isNotBlank() && contacts.hasNumber(number, index)
                val others = contacts.size - if (index == null) 0 else 1
                ContactQuestion(
                    number, { number = it }, textsItself, mayBeEmpty = false,
                    stringResource(DesignR.string.contact_save),
                    onSave = {
                        val list = contacts.saved(SosContact(number.trim(), name.trim()), index)
                        if (contacts.isEmpty()) {
                            close { onSave(list) }
                        } else {
                            onSave(list)
                            editing = LIST
                        }
                    },
                    stringResource(DesignR.string.cancel),
                    onLeave = { if (contacts.isEmpty()) close { } else editing = LIST },
                    name, { name = it },
                    problem = if (isTwice) stringResource(R.string.profile_contact_twice) else null,
                    note = if (others > 0) stringResource(R.string.profile_contact_costs) else null,
                )
            }

            gone != null -> RemoveQuestion(
                gone, isLast = contacts.size == 1,
                onRemove = {
                    onSave(contacts.filterIndexed { at, _ -> at != removing })
                    removing = LIST
                },
                onKeep = { removing = LIST },
            )

            else -> ContactList(contacts, onSave, onChange = edit, onRemove = { removing = it })
        }
    }
}

@Composable
internal fun ContactList(
    contacts: List<SosContact>, onSave: (List<SosContact>) -> Unit, onChange: (Int) -> Unit, onRemove: (Int) -> Unit,
) = Column(Modifier.padding(top = Space.m), Arrangement.spacedBy(Space.l)) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    contacts.forEachIndexed { index, contact ->
        val who = contact.name.ifEmpty { phoneNumberText(contact.number) }
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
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
                    stringResource(R.string.profile_contact_change), { onChange(index) }, isQuiet = true,
                    description = stringResource(R.string.profile_contact_change_who, who),
                )
                PillButton(
                    stringResource(R.string.profile_contact_remove), { onRemove(index) }, isQuiet = true,
                    description = stringResource(R.string.profile_contact_remove_who, who),
                )
                if (contacts.size > 1) {
                    PillButton(
                        stringResource(R.string.profile_contact_up), { onSave(contacts.moved(index, -1)) },
                        isQuiet = true, enabled = index > 0,
                        description = stringResource(R.string.profile_contact_up_who, who),
                    )
                    PillButton(
                        stringResource(R.string.profile_contact_down), { onSave(contacts.moved(index, 1)) },
                        isQuiet = true, enabled = index < contacts.lastIndex,
                        description = stringResource(R.string.profile_contact_down_who, who),
                    )
                }
            }
        }
    }
    if (contacts.size > 1) {
        Text(stringResource(R.string.profile_contact_costs), color = page.quiet, style = type.bodySmall)
    }
    if (contacts.size < MAX_CONTACTS) {
        PillButton(stringResource(R.string.profile_contact_add), { onChange(NEW) }, Modifier.fillMaxWidth())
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
