package com.trektalk.profile.view.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.trektalk.design.components.*
import com.trektalk.design.theme.Space
import com.trektalk.profile.R
import com.trektalk.shared.data.settings.Appearance
import com.trektalk.shared.data.settings.PhotoLoading
import com.trektalk.shared.domain.message.MAX_NAME_BYTES
import com.trektalk.shared.domain.trek.TrackingMode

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
        text, onText, stringResource(R.string.profile_name_label), Modifier.padding(vertical = Space.l),
        hint = stringResource(R.string.profile_name_hint), problem = problem?.let { stringResource(it.text) },
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        actions = KeyboardActions(onDone = { onSave() }),
    )
    PillButton(stringResource(R.string.profile_save_name), onSave, Modifier.fillMaxWidth())
}

@Composable
internal fun ModeSheet(chosen: TrackingMode?, onChoose: (TrackingMode?) -> Unit, onClose: () -> Unit) =
    PageSheet(stringResource(R.string.profile_usual_mode), onClose) { close ->
        ModeForm(chosen, onChoose) { close { } }
    }

@Composable
internal fun ModeForm(chosen: TrackingMode?, onChoose: (TrackingMode?) -> Unit, onDone: () -> Unit) {
    Choices(TrackingMode.entries + null, chosen, { it.words }, onChoose)
    QuietText(
        stringResource(R.string.profile_usual_mode_text),
        Modifier.padding(start = Space.xs, end = Space.xs, bottom = Space.l),
    )
    PillButton(stringResource(R.string.profile_done), onDone, Modifier.fillMaxWidth())
}

@Composable
internal fun PhotoSheet(chosen: PhotoLoading, onChoose: (PhotoLoading) -> Unit, onClose: () -> Unit) =
    PageSheet(stringResource(R.string.profile_photos), onClose) { close ->
        PhotoForm(chosen, onChoose) { close { } }
    }

@Composable
internal fun PhotoForm(chosen: PhotoLoading, onChoose: (PhotoLoading) -> Unit, onDone: () -> Unit) {
    QuietText(
        stringResource(R.string.profile_photos_text),
        Modifier.padding(start = Space.xs, end = Space.xs, top = Space.xs), style = MaterialTheme.typography.bodyMedium,
    )
    Choices(PhotoLoading.entries, chosen, { it.words }, onChoose)
    PillButton(stringResource(R.string.profile_done), onDone, Modifier.fillMaxWidth())
}

@Composable
internal fun AppearanceSheet(chosen: Appearance, onChoose: (Appearance) -> Unit, onClose: () -> Unit) =
    PageSheet(stringResource(R.string.profile_light_or_dark), onClose) { close ->
        AppearanceForm(chosen, onChoose) { close { } }
    }

@Composable
internal fun AppearanceForm(chosen: Appearance, onChoose: (Appearance) -> Unit, onDone: () -> Unit) {
    Choices(Appearance.entries, chosen, { it.words }, onChoose)
    PillButton(stringResource(R.string.profile_done), onDone, Modifier.fillMaxWidth())
}
