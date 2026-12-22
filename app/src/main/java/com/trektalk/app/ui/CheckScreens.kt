package com.trektalk.app.ui

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.os.BatteryManager
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.trektalk.app.R

private const val ENOUGH_BATTERY = 50

/** One thing that must be right before a trek. [settings] opens the place where it can be changed. */
private class Check(
    @param:StringRes val title: Int, val isReady: Boolean, @param:StringRes val advice: Int, val settings: Intent?,
)

private fun Context.checks(): List<Check> {
    val power = getSystemService(PowerManager::class.java)
    val restricted = getSystemService(ActivityManager::class.java).isBackgroundRestricted
    val battery = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    val app = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    return listOf(
        Check(
            R.string.check_battery_setting, power.isIgnoringBatteryOptimizations(packageName) && !restricted,
            R.string.check_battery_setting_advice, app,
        ),
        Check(R.string.check_location, hasPreciseLocation(), R.string.check_location_advice, app),
        Check(
            R.string.check_location_on, getSystemService(LocationManager::class.java).isLocationEnabled,
            R.string.check_location_on_advice, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        ),
        Check(
            R.string.check_notifications, getSystemService(NotificationManager::class.java).areNotificationsEnabled(),
            R.string.check_notifications_advice,
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
        ),
        Check(R.string.check_battery_level, battery !in 0 until ENOUGH_BATTERY, R.string.check_battery_level_advice, null),
    )
}

/** Looks again each time the app comes back from Android's settings. */
@Composable
private fun rememberChecks(): List<Check> {
    val context = LocalContext.current
    var checks by remember { mutableStateOf(context.checks()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { checks = context.checks() }
    return checks
}

/** Shown before a trek, with the number of things to fix. */
@Composable
fun TrekCheckButton(onClick: () -> Unit) {
    val open = rememberChecks().count { !it.isReady }
    TextButton(onClick = onClick) {
        if (open == 0) {
            Text(stringResource(R.string.trek_check_ready))
        } else {
            Text(stringResource(R.string.trek_check_open, open), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
fun TrekCheckScreen(onPrivacy: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
        Text(
            stringResource(R.string.trek_check), style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(16.dp),
        )
        for (check in rememberChecks()) {
            ListItem(
                overlineContent = {
                    Text(
                        stringResource(if (check.isReady) R.string.check_ready else R.string.check_open),
                        color = if (check.isReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                },
                headlineContent = { Text(stringResource(check.title)) },
                supportingContent = if (check.isReady) null else { { Text(stringResource(check.advice)) } },
                trailingContent = if (check.isReady || check.settings == null) {
                    null
                } else {
                    { TextButton(onClick = { context.openSettings(check.settings) }) { Text(stringResource(R.string.open_settings)) } }
                },
            )
            HorizontalDivider()
        }
        Text(stringResource(R.string.check_more), modifier = Modifier.padding(16.dp))
        TextButton(onClick = onPrivacy, modifier = Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.privacy)) }
    }
}

private fun Context.openSettings(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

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
