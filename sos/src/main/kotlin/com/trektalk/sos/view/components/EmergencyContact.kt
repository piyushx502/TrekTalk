package com.trektalk.sos.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.R

@Composable
fun EmergencyContact(viewModel: SosViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val number = state.emergencyNumber
    var editing by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { editing = true }, modifier = modifier) {
        Text(if (number.isEmpty()) stringResource(R.string.add_contact) else stringResource(R.string.contact, number))
    }
    if (editing) {
        ContactDialog(number, onSave = viewModel::setEmergencyNumber, onClose = { editing = false })
    }
}

@Composable
private fun ContactDialog(number: String, onSave: (String) -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(number) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.contact_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.contact_text))
                OutlinedTextField(
                    value = text,
                    onValueChange = { typed ->
                        text = typed.filter { it.isDigit() || it in "+ -()" }.take(30)
                    },
                    label = { Text(stringResource(R.string.phone_number)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onClose()
                    onSave(text.trim())
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(DesignR.string.cancel)) } },
    )
}
