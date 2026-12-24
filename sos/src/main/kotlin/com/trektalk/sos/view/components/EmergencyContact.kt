package com.trektalk.sos.view.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Chevron
import com.trektalk.design.components.ContactSheet
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.R

@Composable
fun EmergencyContact(
    viewModel: SosViewModel, sosButton: @Composable (Modifier) -> Unit, modifier: Modifier = Modifier,
) {
    val state = viewModel.state.collectAsStateWithLifecycle()
    val number by remember(state) { derivedStateOf { state.value.emergencyNumber } }
    val textsItself by remember(state) { derivedStateOf { state.value.textsItself } }
    EmergencyContactRow(number, viewModel::setEmergencyNumber, modifier, textsItself, sosButton)
}

@Composable
internal fun EmergencyContactRow(
    number: String, onSave: (String) -> Unit, modifier: Modifier = Modifier, textsItself: Boolean = false,
    sosButton: (@Composable (Modifier) -> Unit)? = null,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val change = stringResource(if (number.isEmpty()) R.string.add_number else R.string.change_number)
    val type = MaterialTheme.typography
    val page = LocalPageColors.current
    Row(
        modifier.fillMaxWidth().clickable(onClickLabel = change, role = Role.Button, onClick = { editing = true })
            .heightIn(min = TouchSize.mainButton).padding(horizontal = Space.l, vertical = Space.m),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(DesignR.drawable.ic_contact), null, Modifier.size(26.dp), tint = page.content)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.contact_title), color = page.content, style = type.titleMedium)
            if (number.isEmpty()) {
                Text(change, color = page.quiet, style = type.bodyMedium)
            } else {
                Text(leftToRight(number), color = page.content, style = type.headlineSmall)
            }
        }
        Chevron()
    }
    if (editing) {
        KeepInList()
        ContactSheet(number, textsItself, onSave, onClose = { editing = false }, sosButton)
    }
}

/** The plus of a number stays in front also where people read from right to left. */
internal fun leftToRight(number: String): String = "\u2066$number\u2069"

/** A list drops the rows that are pushed out of sight, and an open sheet would close together with its row. */
@Composable
private fun KeepInList() {
    val list = LocalPinnableContainer.current
    DisposableEffect(list) {
        val pin = list?.pin()
        onDispose { pin?.release() }
    }
}
