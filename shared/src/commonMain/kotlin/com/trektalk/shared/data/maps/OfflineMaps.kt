package com.trektalk.shared.data.maps

import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.maps.expectedBytes
import kotlinx.coroutines.flow.StateFlow

/** The areas of the map that work without signal. Use from the main thread. */
interface OfflineMaps {
    /** Null until they are loaded. */
    val areas: StateFlow<List<Area>?>

    /** Fetches a few tiles to find out how large the area is. Throws an [AppError] without signal. */
    suspend fun expectedBytes(bounds: Bounds): Long
    fun isOnMobileData(): Boolean
    suspend fun freeBytes(): Long
    fun download(name: String, bounds: Bounds, onError: () -> Unit)
    fun resume(id: Long)

    /** Also cancels a download. */
    fun delete(id: Long)
}
