package com.trektalk.trek.view.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.trek.R

@Composable
fun PrivacyScreen() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.privacy), style = MaterialTheme.typography.headlineSmall)
        for ((title, text) in listOf(
            R.string.privacy_phone to R.string.privacy_phone_text,
            R.string.privacy_squad to R.string.privacy_squad_text,
            R.string.privacy_server to R.string.privacy_server_text,
            R.string.privacy_map to R.string.privacy_map_text,
            R.string.privacy_never to R.string.privacy_never_text,
            R.string.privacy_delete to R.string.privacy_delete_text,
        )) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(text))
        }
    }
}
