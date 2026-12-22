package com.trektalk.trek.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.trek.R

@Composable
fun PermissionExplanation(
    sosButton: @Composable (Modifier) -> Unit, denied: Boolean, onAllow: () -> Unit, onSettings: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.permission_location))
        Text(stringResource(R.string.permission_notification))
        if (denied) Text(stringResource(R.string.permission_denied), color = MaterialTheme.colorScheme.error)
        Button(onClick = onAllow, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(DesignR.string.allow))
        }
        if (denied) {
            OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(DesignR.string.open_settings))
            }
        }
        sosButton(Modifier)
    }
}
