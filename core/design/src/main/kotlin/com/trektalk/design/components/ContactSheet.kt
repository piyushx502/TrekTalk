package com.trektalk.design.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import com.trektalk.design.R
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space

private const val MAX_NUMBER_LENGTH = 30
private const val MAX_CONTACT_NAME = 40

/** Only what can stand in a phone number. */
fun numberFrom(typed: String): String =
    typed.filter { it in '0'..'9' || it in "+ -()" }.take(MAX_NUMBER_LENGTH)

fun hasDigit(number: String): Boolean = number.any { it in '0'..'9' }

/**
 * Changes the emergency contact. An empty number is saved too, that is how it is removed. What is typed is kept
 * outside of the sheet, so that it survives a turn of the phone.
 */
@Composable
fun ContactSheet(
    number: String, textsItself: Boolean, onSave: (String) -> Unit, onClose: () -> Unit,
    sosButton: (@Composable (Modifier) -> Unit)? = null,
) {
    var typed by rememberSaveable { mutableStateOf(number) }
    PageSheet(stringResource(R.string.contact_sheet_title), onClose, sosButton) { close ->
        ContactForm(typed, { typed = it }, textsItself, onSave = { close { onSave(it) } }, onCancel = { close { } })
    }
}

@Composable
fun ContactForm(
    text: String, onText: (String) -> Unit, textsItself: Boolean, onSave: (String) -> Unit, onCancel: () -> Unit,
) = ContactQuestion(
    text, onText, textsItself, mayBeEmpty = true, stringResource(R.string.contact_save), onSave,
    stringResource(R.string.cancel), onCancel,
)

/**
 * Asks for the number of the emergency contact, and says what this person gets. If [textsItself], Android asks for the
 * permission afterwards, so the app must have explained it here. With [onName] a name can be given too. The number, and
 * the name, can also be chosen from the phone's contacts, and are saved only with the button. [problem] says why the
 * number cannot be saved, and [note] what else to know.
 */
@Composable
fun ContactQuestion(
    text: String, onText: (String) -> Unit, textsItself: Boolean, mayBeEmpty: Boolean,
    save: String, onSave: (String) -> Unit, leave: String, onLeave: () -> Unit,
    name: String = "", onName: ((String) -> Unit)? = null, problem: String? = null, note: String? = null,
) = Column(Modifier.padding(top = Space.s), Arrangement.spacedBy(Space.m)) {
    val number = text.trim()
    val canSave = problem == null && (hasDigit(number) || (mayBeEmpty && number.isEmpty()))
    Text(
        stringResource(if (textsItself) R.string.contact_texts_itself else R.string.contact_texts_by_hand),
        Modifier.padding(start = Space.xs, end = Space.xs, bottom = Space.s), LocalPageColors.current.quiet,
        style = MaterialTheme.typography.bodyLarge,
    )
    PageField(
        text, { onText(numberFrom(it)) }, stringResource(R.string.contact_number),
        hint = stringResource(R.string.contact_stays), problem = problem,
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
        actions = KeyboardActions(onDone = { if (canSave) onSave(number) }),
        // Large, so that a wrong digit is noticed. The plus stays in front in every language.
        style = MaterialTheme.typography.headlineSmall.copy(textDirection = TextDirection.Ltr),
    )
    ChooseFromContacts {
        onText(numberFrom(it.number))
        onName?.invoke(it.name.take(MAX_CONTACT_NAME))
    }
    if (onName != null) {
        PageField(
            name, { onName(it.take(MAX_CONTACT_NAME)) }, stringResource(R.string.contact_name),
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        )
    }
    if (note != null) {
        Text(
            note, Modifier.padding(horizontal = Space.xs), LocalPageColors.current.quiet,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    PillButton(save, { onSave(number) }, Modifier.fillMaxWidth(), enabled = canSave)
    PillButton(leave, onLeave, Modifier.fillMaxWidth(), isQuiet = true)
}
