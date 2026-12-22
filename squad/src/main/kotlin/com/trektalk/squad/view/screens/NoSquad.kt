package com.trektalk.squad.view.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R
import com.trektalk.squad.view.components.JoinDialog
import com.trektalk.squad.view.components.NameField

@Composable
internal fun NoSquad(
    state: SquadState,
    actions: SquadActions,
    emergencyContact: @Composable (Modifier) -> Unit,
) {
    var joining by rememberSaveable { mutableStateOf(false) }
    val ready = state.name.isNotBlank() && !state.isBusy
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(DesignR.string.squad), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.squad_intro))
        NameField(state, actions.onName)
        Button(onClick = actions.onCreate, enabled = ready, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.create_squad))
        }
        OutlinedButton(onClick = { joining = true }, enabled = ready, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.join_squad))
        }
        emergencyContact(Modifier)
    }
    if (joining) {
        JoinDialog(
            onInviteText = actions.onInviteText,
            onCameraRefused = actions.onCameraRefused,
            onClose = { joining = false },
        )
    }
}

@Composable
internal fun Waiting(number: String, isBusy: Boolean, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.waiting), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.your_number))
        Text(number, style = MaterialTheme.typography.displayLarge)
        Text(stringResource(R.string.waiting_text))
        OutlinedButton(onClick = onCancel, enabled = !isBusy) {
            Text(stringResource(DesignR.string.cancel))
        }
    }
}
