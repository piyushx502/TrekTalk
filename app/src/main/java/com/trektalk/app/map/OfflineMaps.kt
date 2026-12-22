package com.trektalk.app.map

import android.content.Context
import android.net.ConnectivityManager
import android.os.StatFs
import android.util.Log
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.http.HttpIdentifier
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition

enum class AreaState { Downloading, WaitingForSignal, Paused, Complete, TooLarge }

data class Area(val id: Long, val name: String, val state: AreaState, val percent: Int, val bytes: Long)

/** The areas of the map that work without signal. Use from the main thread. */
class OfflineMaps(private val context: Context) {
    private val http: OkHttpClient
    private val manager: OfflineManager
    private val regions = mutableMapOf<Long, OfflineRegion>()
    private val mutableAreas = MutableStateFlow<List<Area>?>(null)

    /** Null until they are loaded. */
    val areas: StateFlow<List<Area>?> = mutableAreas.asStateFlow()

    init {
        MapLibre.getInstance(context)
        // The same number of requests at once as MapLibre's own default.
        http = OkHttpClient.Builder().dispatcher(Dispatcher().apply { maxRequestsPerHost = 20 })
            .addInterceptor(StableTiles()).build()
        HttpRequestUtil.setOkHttpClient(http)
        manager = OfflineManager.getInstance(context)
        manager.listOfflineRegions(
            object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    mutableAreas.value = emptyList()
                    offlineRegions?.forEach(::add)
                }

                override fun onError(error: String) {
                    Log.w(TAG, "Could not read the offline areas: $error")
                    mutableAreas.value = emptyList()
                }
            },
        )
    }

    /** Fetches a few tiles to find out how large the area is. Throws [IOException] without signal. */
    suspend fun expectedBytes(bounds: Bounds): Long = coroutineScope {
        val atOnce = Semaphore(4) // The most that OpenFreeMap allows for an app's own requests.
        val sizes = bounds.sample().map { tile -> async(Dispatchers.IO) { atOnce.withPermit { tile to fetchSize(tile) } } }
        bounds.expectedBytes(sizes.awaitAll().toMap())
    }

    private fun fetchSize(tile: Tile): Int {
        // Asking for gzip by hand gives the size as it is sent and saved.
        val request = Request.Builder().url(tileUrl(tile)).header("Accept-Encoding", "gzip")
            .header("User-Agent", HttpIdentifier.getIdentifier()).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("The map server answered ${response.code}")
            return response.body.bytes().size
        }
    }

    fun isOnMobileData(): Boolean = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    suspend fun freeBytes(): Long = withContext(Dispatchers.IO) { StatFs(context.filesDir.path).availableBytes }

    fun download(name: String, bounds: Bounds, onError: () -> Unit) {
        val definition = OfflineTilePyramidRegionDefinition(
            STYLE_URL, LatLngBounds.from(bounds.north, bounds.east, bounds.south, bounds.west), 0.0,
            MAX_TILE_ZOOM.toDouble(), context.resources.displayMetrics.density, false,
        )
        manager.createOfflineRegion(
            definition, name.toByteArray(),
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) {
                    regions[offlineRegion.id] = offlineRegion
                    put(Area(offlineRegion.id, name, AreaState.Downloading, 0, 0))
                    resume(offlineRegion.id)
                }

                override fun onError(error: String) {
                    Log.w(TAG, "Could not create an offline area: $error")
                    onError()
                }
            },
        )
    }

    private fun add(region: OfflineRegion) {
        regions[region.id] = region
        region.getStatus(
            object : OfflineRegion.OfflineRegionStatusCallback {
                override fun onStatus(status: OfflineRegionStatus?) {
                    val name = region.metadata.toString(Charsets.UTF_8)
                    if (status == null) return put(Area(region.id, name, AreaState.Paused, 0, 0))
                    put(status.toArea(region.id, name, AreaState.Paused))
                }

                override fun onError(error: String?) {
                    Log.w(TAG, "Could not read an offline area: $error")
                    put(Area(region.id, region.metadata.toString(Charsets.UTF_8), AreaState.Paused, 0, 0))
                }
            },
        )
    }

    fun resume(id: Long) {
        val region = regions[id] ?: return
        val name = region.metadata.toString(Charsets.UTF_8)
        change(id) { it.copy(state = AreaState.Downloading) }
        region.setObserver(
            object : OfflineRegion.OfflineRegionObserver {
                override fun onStatusChanged(status: OfflineRegionStatus) {
                    if (id !in regions) return
                    val area = status.toArea(id, name, AreaState.Downloading)
                    if (area.state == AreaState.Complete) region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                    if (area.state != AreaState.Complete && status.completedResourceSize > MAX_AREA_BYTES) return tooLarge()
                    put(area)
                }

                override fun onError(error: OfflineRegionError) {
                    // MapLibre tries again by itself.
                    if (error.reason == OfflineRegionError.REASON_CONNECTION) {
                        change(id) { it.copy(state = AreaState.WaitingForSignal) }
                    } else {
                        Log.w(TAG, "Offline area: ${error.reason} ${error.message}")
                    }
                }

                override fun mapboxTileCountLimitExceeded(limit: Long) = tooLarge()

                private fun tooLarge() {
                    region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                    region.setObserver(null)
                    change(id) { it.copy(state = AreaState.TooLarge) }
                }
            },
        )
        region.setDownloadState(OfflineRegion.STATE_ACTIVE)
    }

    /** Also cancels a download. */
    fun delete(id: Long) {
        val region = regions.remove(id) ?: return
        region.setObserver(null)
        region.setDownloadState(OfflineRegion.STATE_INACTIVE)
        mutableAreas.update { areas -> areas?.filter { it.id != id } }
        region.delete(
            object : OfflineRegion.OfflineRegionDeleteCallback {
                override fun onDelete() = Unit
                override fun onError(error: String) {
                    Log.w(TAG, "Could not delete an offline area: $error")
                    add(region)
                }
            },
        )
    }

    private fun OfflineRegionStatus.toArea(id: Long, name: String, unfinished: AreaState): Area {
        val percent = if (requiredResourceCount > 0) (completedResourceCount * 100 / requiredResourceCount).toInt() else 0
        return Area(
            id, name, if (isComplete) AreaState.Complete else unfinished,
            // It only learns step by step how much there is, so 100 would be too early.
            if (isComplete) 100 else percent.coerceIn(0, 99), completedResourceSize,
        )
    }

    private fun put(area: Area) = mutableAreas.update { areas ->
        (areas.orEmpty().filter { it.id != area.id } + area).sortedBy { it.id }
    }

    private fun change(id: Long, change: (Area) -> Area) = mutableAreas.update { areas ->
        areas?.map { if (it.id == id) change(it) else it }
    }

    private companion object {
        const val TAG = "OfflineMaps"
    }
}
