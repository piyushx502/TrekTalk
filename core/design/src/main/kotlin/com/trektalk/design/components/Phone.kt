package com.trektalk.design.components

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings

/** As ordinary touch feedback, Android could leave these out in Battery Saver, which is normal on a trek. */
private val mustBeFelt = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()

/**
 * For signals that must be felt through gloves: holding SOS, and the start and end of a talk. The module that uses this
 * needs the permission VIBRATE, which every phone gives without asking.
 */
@Suppress("MissingPermission", "DEPRECATION") // AudioAttributes overload was deprecated in API 33.
fun Context.vibrate(millis: Long) {
    if (millis <= 0) return
    val vibrator = getSystemService(Vibrator::class.java) ?: return
    if (!vibrator.hasVibrator()) return
    vibrator.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE), mustBeFelt)
}

fun Context.hasPermission(name: String): Boolean = checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED

fun Context.hasPreciseLocation(): Boolean = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)

/** Opens [intent], falling back to the main settings screen if the phone lacks that page. */
fun Context.openSettings(intent: Intent) {
    val prepared = if (this is Activity) intent else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        startActivity(prepared)
    } catch (_: ActivityNotFoundException) {
        val fallback = Intent(Settings.ACTION_SETTINGS).apply {
            if (this@openSettings !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(fallback)
        } catch (_: ActivityNotFoundException) {
            // The device has no settings app to open.
        }
    }
}

/** Android's settings for this app, where permissions can be changed. */
fun Context.openAppSettings() = openSettings(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
)
