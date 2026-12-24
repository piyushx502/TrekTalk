package com.trektalk.squad.view.components

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.trektalk.design.components.PageField
import com.trektalk.shared.domain.message.MAX_NAME_BYTES
import com.trektalk.squad.R

/** This phone's own name, which is asked for only if it is missing. */
@Stable
internal class OwnName(text: MutableState<String>, wasTried: MutableState<Boolean>) {
    var typed: String by text
    private var wasTried: Boolean by wasTried
    val isMissing: Boolean get() = typed.isBlank()
    val isTooLong: Boolean get() = typed.trim().encodeToByteArray().size > MAX_NAME_BYTES

    /** Nobody has done anything wrong yet when the field appears. */
    val isMissed: Boolean get() = isMissing && wasTried

    /** The name to save, or null if it cannot be used. The field then says why. */
    fun take(): String? {
        wasTried = true
        return typed.trim().takeIf { !isMissing && !isTooLong }
    }
}

@Composable
internal fun rememberOwnName(): OwnName {
    val text = rememberSaveable { mutableStateOf("") }
    val wasTried = rememberSaveable { mutableStateOf(false) }
    return remember(text, wasTried) { OwnName(text, wasTried) }
}

@Composable
internal fun OwnNameField(name: OwnName, modifier: Modifier = Modifier) = PageField(
    name.typed, { name.typed = it }, stringResource(R.string.squad_your_name), modifier,
    problem = when {
        name.isTooLong -> stringResource(R.string.squad_your_name_long)
        name.isMissed -> stringResource(R.string.squad_your_name_first)
        else -> null
    },
    keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
)
