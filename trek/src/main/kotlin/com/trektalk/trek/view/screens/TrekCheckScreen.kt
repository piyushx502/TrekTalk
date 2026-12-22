package com.trektalk.trek.view.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.trek.R
import com.trektalk.trek.view.components.Check
import com.trektalk.trek.view.components.rememberChecks

@Composable
fun TrekCheckRoute(onPrivacy: () -> Unit) {
    val context = LocalContext.current
    TrekCheckScreen(rememberChecks(), onSettings = context::openSettings, onPrivacy)
}

@Composable
fun TrekCheckScreen(checks: List<Check>, onSettings: (Intent) -> Unit, onPrivacy: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
        Text(
            stringResource(R.string.trek_check), style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(16.dp),
        )
        for (check in checks) {
            CheckRow(check, onSettings)
            HorizontalDivider()
        }
        Text(stringResource(R.string.check_more), modifier = Modifier.padding(16.dp))
        TextButton(onClick = onPrivacy, modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(stringResource(R.string.privacy))
        }
    }
}

@Composable
private fun CheckRow(check: Check, onSettings: (Intent) -> Unit) {
    ListItem(
        overlineContent = {
            Text(
                stringResource(if (check.isReady) R.string.check_ready else R.string.check_open),
                color = if (check.isReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        },
        headlineContent = { Text(stringResource(check.title)) },
        supportingContent = check.advice.takeIf {
            !check.isReady
        }?.let { advice -> { Text(stringResource(advice)) } },
        trailingContent = check.settings?.takeIf { !check.isReady }?.let { settings ->
            {
                TextButton(onClick = { onSettings(settings) }) { Text(stringResource(DesignR.string.open_settings)) }
            }
        },
    )
}

private fun Context.openSettings(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
