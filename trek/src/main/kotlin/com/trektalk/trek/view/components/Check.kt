package com.trektalk.trek.view.components

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.os.BatteryManager
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.trektalk.design.components.hasPreciseLocation
import com.trektalk.shared.data.push.PushState
import com.trektalk.trek.R

private const val ENOUGH_BATTERY = 50

/**
 * One thing that must be right before a trek. [settings] opens the place where it can be changed. If it [isQuestion],
 * the app itself has to ask first.
 */
class Check(
    @param:StringRes val title: Int, val isReady: Boolean, @param:StringRes val advice: Int, val settings: Intent?,
    val isQuestion: Boolean = false,
)

private fun Context.checks(push: PushState): List<Check> {
    val power = getSystemService(PowerManager::class.java)
    val restricted = getSystemService(ActivityManager::class.java).isBackgroundRestricted
    val battery = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    val app = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    val notifications = notificationSettings()
    return listOfNotNull(
        pushCheck(push, notifications),
        Check(
            R.string.check_battery_setting, power.isIgnoringBatteryOptimizations(packageName) && !restricted,
            R.string.check_battery_setting_advice, app,
        ),
        Check(R.string.check_location, hasPreciseLocation(), R.string.check_location_advice, app),
        Check(
            R.string.check_location_on, getSystemService(LocationManager::class.java).isLocationEnabled,
            R.string.check_location_on_advice, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        ),
        // The line about SOS already says the same.
        Check(
            R.string.check_notifications, getSystemService(NotificationManager::class.java).areNotificationsEnabled(),
            R.string.check_notifications_advice, notifications,
        ).takeIf { push != PushState.Refused },
        Check(
            R.string.check_battery_level, battery !in 0 until ENOUGH_BATTERY, R.string.check_battery_level_advice, null,
        ),
    )
}

/** Looks again each time the app comes back from Android's settings. */
@Composable
fun rememberChecks(push: PushState): List<Check> {
    val context = LocalContext.current
    var checks by remember(push) { mutableStateOf(context.checks(push)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { checks = context.checks(push) }
    return checks
}
