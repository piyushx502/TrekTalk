package com.trektalk.app.tracking

import java.util.Locale

fun formatDistance(meters: Double): String = String.format(Locale.getDefault(), "%.2f km", meters / 1000)

fun formatElevation(meters: Double): String = String.format(Locale.getDefault(), "%.0f m", meters)

fun formatDuration(millis: Long): String {
    val seconds = (millis / 1000).coerceAtLeast(0)
    return String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
}

/** Average minutes per kilometre. Too little distance gives a meaningless number, so it shows a dash. */
fun formatPace(meters: Double, millis: Long): String {
    if (meters < 50) return "–"
    val secondsPerKm = (millis / meters).toLong()
    return String.format(Locale.getDefault(), "%d:%02d /km", secondsPerKm / 60, secondsPerKm % 60)
}

/** How far away someone is. Metres are only useful when they are near. */
fun formatAway(meters: Double): String =
    if (meters < 1000) String.format(Locale.getDefault(), "%.0f m", meters)
    else String.format(Locale.getDefault(), "%.1f km", meters / 1000)
