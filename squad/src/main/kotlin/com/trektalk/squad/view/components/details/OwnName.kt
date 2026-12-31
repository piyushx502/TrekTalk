package com.trektalk.squad.view.components.details

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.trektalk.design.components.PageField
import com.trektalk.shared.domain.message.MAX_NAME_BYTES
import com.trektalk.squad.R

/** This phone's own name. With [isAsked] it was missing, so the user has to type it. */
@Stable
internal class OwnName(val isAsked: Boolean, text: MutableState<String>, wasTried: MutableState<Boolean>) {
    var typed: String by text
    private var wasTried: Boolean by wasTried
    private val isMissing: Boolean get() = typed.isBlank()
    val isTooLong: Boolean get() = typed.trim().encodeToByteArray().size > MAX_NAME_BYTES

    /** Nobody has done anything wrong yet when the field appears. */
    val isMissed: Boolean get() = isMissing && wasTried

    /** The name to save, or null if it was not asked for. */
    val new: String? get() = typed.trim().takeIf { isAsked }

    /** Call it when the user wants to go on. If the name cannot be used, the field then says why. */
    fun isReady(): Boolean {
        wasTried = true
        return !isAsked || (!isMissing && !isTooLong)
    }
}

/** What [isNeeded] was at first counts. Or the field would vanish when the name is saved and the rest goes on. */
@Composable
internal fun rememberOwnName(isNeeded: Boolean): OwnName {
    val isAsked = rememberSaveable { isNeeded }
    val text = rememberSaveable { mutableStateOf("") }
    val wasTried = rememberSaveable { mutableStateOf(false) }
    return remember(isAsked, text, wasTried) { OwnName(isAsked, text, wasTried) }
}

/** Shows nothing if the name is not asked for. */
@Composable
internal fun OwnNameField(name: OwnName, modifier: Modifier = Modifier) {
    if (!name.isAsked) return
    PageField(
        name.typed, { name.typed = it }, stringResource(R.string.squad_your_name), modifier,
        problem = when {
            name.isTooLong -> stringResource(R.string.squad_your_name_long)
            name.isMissed -> stringResource(R.string.squad_your_name_first)
            else -> null
        },
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
    )
}
