package com.trektalk.app.phone

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.domain.chat.FoundPlace
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** A place may be this old when it is sent. */
private const val FRESH_SECONDS = 60L

/** A place this new and this exact is taken at once. */
private const val NEW_SECONDS = 20L
private const val EXACT_METERS = 30f

/** After this long the best one so far is good enough. */
private const val ENOUGH_MILLIS = 10_000L
private const val LONGEST_MILLIS = 30_000L

/**
 * Asks Android itself, because a phone may have no Google services. During a trek, the last position of the recording
 * is the newest one that Android knows, so it is found here too.
 */
class PhonePlaceFinder(private val context: Context, private val background: CoroutineContext) : PlaceFinder {
    private val manager = context.getSystemService(LocationManager::class.java)

    override suspend fun find(): PlaceFinder.Result = withContext(background) {
        when {
            !isAllowed() -> PlaceFinder.Result.NotAllowed
            !manager.isLocationEnabled -> PlaceFinder.Result.SwitchedOff
            else -> search()?.let { PlaceFinder.Result.Found(it) } ?: when {
                // Any of these can change while the app is looking.
                !isAllowed() -> PlaceFinder.Result.NotAllowed
                !manager.isLocationEnabled -> PlaceFinder.Result.SwitchedOff
                else -> PlaceFinder.Result.NotFound
            }
        }
    }

    /** The approximate location is enough: the user sees how inexact it is. */
    private fun isAllowed() =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private suspend fun search(): FoundPlace? = coroutineScope {
        val best = MutableStateFlow(lastKnown())
        val listening = launch { listen { found -> best.update { betterOf(it, found) } } }
        val place = withTimeoutOrNull(ENOUGH_MILLIS) { best.first { it != null && it.isGood() } }
            ?: withTimeoutOrNull(LONGEST_MILLIS - ENOUGH_MILLIS) { best.first { it != null && it.isFresh() } }
        listening.cancelAndJoin()
        place?.toPlace()
    }

    @SuppressLint("MissingPermission") // Checked before. Without it Android throws, and then there is none.
    private fun lastKnown(): Location? = manager.allProviders
        .mapNotNull { name -> attempt { manager.getLastKnownLocation(name) } }.filter { it.isFresh() }
        .reduceOrNull(::betterOf)

    /** Until it is cancelled. */
    @SuppressLint("MissingPermission")
    private suspend fun listen(onFound: (Location) -> Unit) {
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) = onFound(location)

            // Android 10 crashes if these three are missing.
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit

            @Deprecated("Never called on Android 10 and newer")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        try {
            for (name in providers()) {
                attempt { manager.requestLocationUpdates(name, 0L, 0f, listener, Looper.getMainLooper()) }
            }
            awaitCancellation()
        } finally {
            manager.removeUpdates(listener)
        }
    }

    /** Whatever this phone has. The one that joins the others came with Android 12. */
    @SuppressLint("InlinedApi") // Only a name, and not used on older versions.
    private fun providers(): List<String> {
        val fused = LocationManager.FUSED_PROVIDER.takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }
        return listOfNotNull(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, fused)
            .filter { it in manager.allProviders }
    }

    private fun <T> attempt(action: () -> T): T? = try {
        action()
    } catch (e: RuntimeException) {
        // For example the GPS while only the approximate location is allowed.
        Log.w("PlaceFinder", "A source of positions failed: ${e::class.simpleName}")
        null
    }

    /** A new one replaces an old one, and otherwise the more exact one counts. */
    private fun betterOf(old: Location?, new: Location): Location = when {
        old == null || !old.isFresh() -> new
        !new.isFresh() -> old
        new.meters() <= old.meters() -> new
        else -> old
    }

    private fun Location.meters() = if (hasAccuracy()) accuracy else Float.MAX_VALUE

    /** From a clock that nobody can change. */
    private fun Location.ageSeconds() =
        ((SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000_000).coerceAtLeast(0)

    private fun Location.isFresh() = ageSeconds() <= FRESH_SECONDS
    private fun Location.isGood() = ageSeconds() <= NEW_SECONDS && meters() <= EXACT_METERS

    private fun Location.toPlace() = FoundPlace(
        latitude, longitude, if (hasAccuracy()) accuracy else null, System.currentTimeMillis() / 1000 - ageSeconds(),
    )
}
