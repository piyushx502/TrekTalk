package com.trektalk.shared.presentation.maps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.maps.OfflineMaps
import com.trektalk.shared.data.squad.WhereaboutsSource
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.maps.MAX_AREA_BYTES
import com.trektalk.shared.domain.maps.Place
import com.trektalk.shared.domain.maps.SizeCheck
import com.trektalk.shared.network.AppError
import com.trektalk.shared.presentation.asState
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch

/** Letters, symbols and the shaded relief, which every download also needs. Measured on 2026-12-23. */
private const val EXTRA_BYTES = 8_500_000L

data class OfflineMapsState(
    /** Null until they are loaded. */
    val areas: List<Area>? = null,
    /** Null if no area is being checked. */
    val check: SizeCheck? = null,
    /** Where this phone is, if it is known. */
    val position: Place? = null,
)

sealed interface OfflineMapsEffect {
    data object DownloadFailed : OfflineMapsEffect
}

class OfflineMapsViewModel(
    private val maps: OfflineMaps, private val whereabouts: WhereaboutsSource,
) : ViewModel() {
    private var checking: Job? = null
    private val check = MutableStateFlow<SizeCheck?>(null)

    /** Only where a map begins, so the first known place is enough. */
    private val position = whereabouts.position.filterNotNull().take(1).asState(this, null)
    private val mutableEffects = Channel<OfflineMapsEffect>(Channel.BUFFERED)
    val effects: Flow<OfflineMapsEffect> = mutableEffects.receiveAsFlow()

    /** The areas for somebody who only wants to see how they are. Steps too small to be seen are left out. */
    val overview: StateFlow<List<Area>?> = maps.areas.distinctUntilChangedBy(::seen).asState(this, maps.areas.value)

    private fun seen(areas: List<Area>?) =
        areas?.map { it.copy(bytes = 0) } to areas?.sumOf { it.bytes }?.let { (it / 1e6).roundToInt() }

    /** Looks once for where this phone is. The [state] looks until it is known. */
    suspend fun place(): Place? = whereabouts.position.first()?.let { Place(it.latitude, it.longitude) }

    val state: StateFlow<OfflineMapsState> = combine(maps.areas, check, position) {
            areas,
            check,
            position,
        ->
        OfflineMapsState(areas, check, position?.let { Place(it.latitude, it.longitude) })
    }.asState(this, OfflineMapsState(maps.areas.value))

    /** Finds out whether this area can be downloaded. */
    fun check(bounds: Bounds) {
        checking?.cancel()
        check.value = SizeCheck.Checking
        checking = viewModelScope.launch {
            check.value = try {
                val bytes = maps.expectedBytes(bounds) + EXTRA_BYTES
                when {
                    bytes > MAX_AREA_BYTES -> SizeCheck.TooLarge

                    // Twice the size, because the estimate can be wrong and the phone needs room for the trek too.
                    maps.freeBytes() < 2 * bytes -> SizeCheck.NoStorage

                    else -> SizeCheck.Ready(bounds, bytes, maps.isOnMobileData())
                }
            } catch (_: AppError) {
                SizeCheck.NoConnection
            }
        }
    }

    fun cancelCheck() {
        checking?.cancel()
        check.value = null
    }

    fun download(name: String, bounds: Bounds) {
        checking?.cancel()
        check.value = null
        maps.download(name, bounds) { mutableEffects.trySend(OfflineMapsEffect.DownloadFailed) }
    }

    fun resume(area: Area) = maps.resume(area.id)
    fun delete(area: Area) = maps.delete(area.id)
}
