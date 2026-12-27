package com.trektalk.app.map

import android.content.Context
import android.net.ConnectivityManager
import android.os.StatFs
import android.util.Log
import com.trektalk.design.components.formatMegabytes
import com.trektalk.shared.data.maps.OfflineMaps
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.maps.MAX_AREA_BYTES
import com.trektalk.shared.domain.maps.MAX_TILE_ZOOM
import com.trektalk.shared.domain.maps.Tile
import com.trektalk.shared.domain.maps.expectedBytes
import com.trektalk.shared.domain.maps.sample
import com.trektalk.shared.network.AppError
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

/** Also sets up the map library, so it must exist before the first map is shown. Use from the main thread. */
class PhoneOfflineMaps(private val context: Context) : OfflineMaps {
    private val http: OkHttpClient
    private val manager: OfflineManager
    private val regions = mutableMapOf<Long, OfflineRegion>()
    private val mutableAreas = MutableStateFlow<List<Area>?>(null)

    /** The look of every map. Through this address, downloaded areas are found too. */
    val styleUrl: String = STYLE_URL

    override val areas: StateFlow<List<Area>?> = mutableAreas.asStateFlow()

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

    override suspend fun expectedBytes(bounds: Bounds): Long = try {
        bounds.expectedBytes(fetchSizes(bounds.sample()))
    } catch (e: IOException) {
        Log.w(TAG, "Could not fetch tiles to find out the size: ${e::class.simpleName}")
        throw AppError.Offline(e)
    }

    private suspend fun fetchSizes(tiles: List<Tile>): Map<Tile, Int> = coroutineScope {
        val atOnce = Semaphore(4) // The most that OpenFreeMap allows for an app's own requests.
        tiles.map { tile ->
            async(Dispatchers.IO) {
                atOnce.withPermit {
                    tile to fetchSize(tile)
                }
            }
        }.awaitAll().toMap()
    }

    private fun fetchSize(tile: Tile): Int {
        // Asking for gzip by hand gives the size as it is sent and saved.
        val request = Request.Builder()
            .url(tileUrl(tile))
            .header("Accept-Encoding", "gzip")
            .header("User-Agent", HttpIdentifier.getIdentifier()).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("The map server answered ${response.code}")
            val source = response.body.source()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = source.read(buffer)
                if (read == -1) break
                total += read
                if (total > MAX_SAMPLE_TILE_BYTES) throw IOException("Sample tile too large")
            }
            return total
        }
    }

    override fun isOnMobileData(): Boolean =
        context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    override suspend fun freeBytes(): Long =
        withContext(Dispatchers.IO) { StatFs(context.filesDir.path).availableBytes }

    override fun download(name: String, bounds: Bounds, onError: () -> Unit) {
        val definition = OfflineTilePyramidRegionDefinition(
            STYLE_URL, LatLngBounds.from(bounds.north, bounds.east, bounds.south, bounds.west), 0.0,
            MAX_TILE_ZOOM.toDouble(), context.resources.displayMetrics.density, false,
        )
        manager.createOfflineRegion(
            definition, name.toByteArray(),
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) {
                    regions[offlineRegion.id] = offlineRegion
                    put(Area(offlineRegion.id, name, AreaState.Downloading, 0, 0, bounds))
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
                    if (region.id !in regions) return
                    val current = mutableAreas.value?.find { it.id == region.id }
                    if (current != null && current.state != AreaState.Paused) return
                    val name = region.metadata.toString(Charsets.UTF_8)
                    if (status == null) return put(Area(region.id, name, AreaState.Paused, 0, 0, region.bounds()))
                    put(status.toArea(region, name, AreaState.Paused))
                }

                override fun onError(error: String?) {
                    Log.w(TAG, "Could not read an offline area: $error")
                    if (region.id !in regions) return
                    val current = mutableAreas.value?.find { it.id == region.id }
                    if (current != null && current.state != AreaState.Paused) return
                    val name = region.metadata.toString(Charsets.UTF_8)
                    put(Area(region.id, name, AreaState.Paused, 0, 0, region.bounds()))
                }
            },
        )
    }

    override fun resume(id: Long) {
        val region = regions[id] ?: return
        val name = region.metadata.toString(Charsets.UTF_8)
        change(id) { it.copy(state = AreaState.Downloading) }
        region.setObserver(
            object : OfflineRegion.OfflineRegionObserver {
                override fun onStatusChanged(status: OfflineRegionStatus) {
                    if (id !in regions) return
                    val area = status.toArea(region, name, AreaState.Downloading)
                    if (area.state == AreaState.Complete) {
                        region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                    } else if (status.completedResourceSize > MAX_AREA_BYTES) {
                        return tooLarge()
                    }
                    put(area)
                }

                override fun onError(error: OfflineRegionError) {
                    // MapLibre tries again by itself for connection errors.
                    if (error.reason == OfflineRegionError.REASON_CONNECTION) {
                        change(id) { it.copy(state = AreaState.WaitingForSignal) }
                    } else {
                        Log.w(TAG, "Offline area failed: ${error.reason}")
                        change(id) { it.copy(state = AreaState.Paused) }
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

    override fun delete(id: Long) {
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

    private fun OfflineRegion.bounds(): Bounds? =
        definition.bounds?.run { Bounds(latitudeSouth, longitudeWest, latitudeNorth, longitudeEast) }

    private fun OfflineRegionStatus.toArea(region: OfflineRegion, name: String, unfinished: AreaState): Area {
        val needed = requiredResourceCount
        val percent = if (needed > 0) (completedResourceCount * 100 / needed).toInt() else 0
        return Area(
            region.id, name, if (isComplete) AreaState.Complete else unfinished,
            // It only learns step by step how much there is, so 100 would be too early.
            if (isComplete) 100 else percent.coerceIn(0, 99), completedResourceSize, region.bounds(),
        )
    }

    private fun put(area: Area) = mutableAreas.update { it.orEmpty().with(area) }

    private fun change(id: Long, change: (Area) -> Area) = mutableAreas.update { areas ->
        areas?.map { if (it.id == id) change(it) else it }
    }

    private companion object {
        const val TAG = "OfflineMaps"
        const val MAX_SAMPLE_TILE_BYTES = 10 * 1024 * 1024
    }
}

/**
 * The list with this [area] in its place. A download reports each small step. As long as nobody could see it, this is
 * the same list, so that nothing is drawn again.
 */
internal fun List<Area>.with(area: Area): List<Area> {
    if (any { it.looksLike(area) }) return this
    return (filter { it.id != area.id } + area).sortedBy { it.id }
}

private fun Area.looksLike(other: Area) =
    copy(bytes = other.bytes) == other && formatMegabytes(bytes) == formatMegabytes(other.bytes)
