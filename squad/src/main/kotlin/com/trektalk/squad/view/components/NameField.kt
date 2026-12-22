package com.trektalk.squad.view.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.trektalk.shared.domain.message.MAX_NAME_BYTES
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R

/**
 * The saved name comes back a moment after each letter, together with everything else about the squad. So the field
 * keeps its own text while somebody types, or a late answer could undo the newest letters. It takes the saved name
 * again when the question about an invite opens or closes, because the name can be changed there too.
 */
@Composable
internal fun NameField(state: SquadState, onName: (String) -> Unit) {
    var text by remember(state.offered) { mutableStateOf(state.name) }
    OutlinedTextField(
        value = text,
        onValueChange = { typed ->
            // A longer name would not be saved.
            if (typed.encodeToByteArray().size <= MAX_NAME_BYTES) {
                text = typed
                onName(typed)
            }
        },
        label = { Text(stringResource(R.string.your_name)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}
