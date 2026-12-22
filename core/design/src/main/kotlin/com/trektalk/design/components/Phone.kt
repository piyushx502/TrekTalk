package com.trektalk.design.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings

/** The module that uses this needs the permission VIBRATE, which every phone gives without asking. */
@Suppress("MissingPermission")
fun Context.vibrate(millis: Long) = getSystemService(Vibrator::class.java)
    .vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE))

fun Context.hasPermission(name: String): Boolean = checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED

fun Context.hasPreciseLocation(): Boolean = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)

/** Android's settings for this app, where permissions can be changed. */
fun Context.openAppSettings() = startActivity(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
)
