package com.trektalk.profile.view.components

import androidx.annotation.StringRes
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
import com.trektalk.design.components.PageField
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.PillButton
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.profile.R
import com.trektalk.shared.data.settings.Appearance
import com.trektalk.shared.domain.message.MAX_NAME_BYTES
import com.trektalk.shared.domain.trek.TrackingMode

private const val MAX_NUMBER_LENGTH = 30

internal enum class NameProblem(@StringRes val text: Int) {
    Empty(R.string.profile_name_first),
    TooLong(R.string.profile_name_too_long),
}

/** Why this name cannot be saved, or null. Spaces around it do not count, because they are not saved. */
internal fun nameProblem(typed: String): NameProblem? {
    val name = typed.trim()
    return when {
        name.isEmpty() -> NameProblem.Empty
        name.encodeToByteArray().size > MAX_NAME_BYTES -> NameProblem.TooLong
        else -> null
    }
}

/** The same characters as on the SOS side of the app. */
internal fun numberFrom(typed: String): String =
    typed.filter { it in '0'..'9' || it in "+ -()" }.take(MAX_NUMBER_LENGTH)

private fun hasAsciiDigit(text: String): Boolean = text.any { it in '0'..'9' }

/** What is typed is kept outside of the sheet, so that it survives a turn of the phone. */
@Composable
internal fun NameSheet(name: String, onSave: (String) -> Unit, onClose: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf(name) }
    // Nobody has done anything wrong yet when the sheet opens without a name.
    var wasTouched by rememberSaveable { mutableStateOf(false) }
    val problem = nameProblem(typed)
    PageSheet(stringResource(R.string.profile_your_name), onClose) { close ->
        NameForm(
            typed,
            onText = {
                wasTouched = wasTouched || typed.isNotEmpty()
                typed = it
            },
            problem.takeIf { it != NameProblem.Empty || wasTouched },
            onSave = {
                wasTouched = true
                if (problem == null) {
                    val saved = typed.trim()
                    close { onSave(saved) }
                }
            },
        )
    }
}

@Composable
internal fun NameForm(text: String, onText: (String) -> Unit, problem: NameProblem?, onSave: () -> Unit) {
    PageField(
        text, onText, stringResource(R.string.profile_name_label), Modifier.padding(top = Space.l, bottom = Space.l),
        hint = stringResource(R.string.profile_name_hint), problem = problem?.let { stringResource(it.text) },
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        actions = KeyboardActions(onDone = { onSave() }),
    )
    PillButton(stringResource(R.string.profile_save_name), onSave, Modifier.fillMaxWidth())
}

/** An empty number is saved too. That is how it is removed. */
@Composable
internal fun ContactSheet(number: String, onSave: (String) -> Unit, onClose: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf(number) }
    PageSheet(stringResource(R.string.profile_contact_title), onClose) { close ->
        ContactForm(
            typed, onText = { typed = numberFrom(it) },
            onSave = {
                val saved = typed.trim()
                if (saved.isEmpty() || hasAsciiDigit(saved)) close { onSave(saved) }
            },
        )
    }
}

@Composable
internal fun ContactForm(text: String, onText: (String) -> Unit, onSave: () -> Unit) {
    PageField(
        text, onText, stringResource(R.string.profile_phone_number), Modifier.padding(top = Space.l, bottom = Space.l),
        hint = stringResource(R.string.profile_contact_hint),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
        actions = KeyboardActions(onDone = { onSave() }),
    )
    PillButton(stringResource(R.string.profile_save_number), onSave, Modifier.fillMaxWidth())
}

@Composable
internal fun ModeSheet(chosen: TrackingMode, onChoose: (TrackingMode) -> Unit, onClose: () -> Unit) =
    PageSheet(stringResource(R.string.profile_usual_mode), onClose) { close ->
        ModeForm(chosen, onChoose) { close { } }
    }

@Composable
internal fun ModeForm(chosen: TrackingMode, onChoose: (TrackingMode) -> Unit, onDone: () -> Unit) {
    ModeChoices(chosen, onChoose)
    Text(
        stringResource(R.string.profile_usual_mode_text),
        Modifier.padding(start = Space.xs, end = Space.xs, bottom = Space.l), LocalPageColors.current.quiet,
        style = MaterialTheme.typography.bodySmall,
    )
    PillButton(stringResource(R.string.profile_done), onDone, Modifier.fillMaxWidth())
}

@Composable
internal fun AppearanceSheet(chosen: Appearance, onChoose: (Appearance) -> Unit, onClose: () -> Unit) =
    PageSheet(stringResource(R.string.profile_light_or_dark), onClose) { close ->
        AppearanceForm(chosen, onChoose) { close { } }
    }

@Composable
internal fun AppearanceForm(chosen: Appearance, onChoose: (Appearance) -> Unit, onDone: () -> Unit) {
    AppearanceChoices(chosen, onChoose)
    PillButton(stringResource(R.string.profile_done), onDone, Modifier.fillMaxWidth())
}
