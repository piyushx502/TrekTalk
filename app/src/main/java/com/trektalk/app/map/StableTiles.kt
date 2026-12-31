package com.trektalk.app.map

import com.trektalk.shared.domain.maps.Tile
import java.io.IOException
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/** Keeps the changed answers apart from the unchanged ones that earlier versions of the app left on the phone. */
private const val STABLE = "?stable"

/** OpenFreeMap needs no key, and its terms allow offline downloads of up to 3,000 tiles and 50 MB each. */
const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty$STABLE"
private const val PLANET = "https://tiles.openfreemap.org/planet"
private const val PLANET_REFRESH_MILLIS = 60 * 60 * 1000L

/**
 * OpenFreeMap puts the date of its newest map data into the address of every tile. The phone finds a downloaded tile
 * by its address, so after an update of the map data all downloaded areas would be empty. This gives the map
 * addresses without the date, and adds the newest date again when a tile is really fetched.
 */
class StableTiles(private val clock: () -> Long = System::currentTimeMillis) : Interceptor {
    private class Newest(val template: String, val time: Long)

    @Volatile
    private var newest: Newest? = null

    override fun intercept(chain: Interceptor.Chain): Response {
        val url = chain.request().url.toString()
        if (url == STYLE_URL) {
            return proceed(chain, url).change {
                it.replace("\"$PLANET\"", "\"$PLANET$STABLE\"")
            }
        }
        if (url == PLANET + STABLE) {
            return proceed(chain, url).change {
                remember(it)
                it.replace(DATED, "$PLANET/{z}/{x}/{y}.pbf")
            }
        }
        val (z, x, y) = TILE.matchEntire(url)?.destructured ?: return chain.proceed(chain.request())
        val dated = template(chain).replace("{z}", z).replace("{x}", x).replace("{y}", y)
        val response = chain.proceed(chain.request().newBuilder().url(dated.toHttpUrl()).build())
        // The server says ten years, because its own addresses change instead.
        return response.newBuilder().removeHeader("Expires").header("Cache-Control", "public, max-age=2592000").build()
    }

    private fun proceed(chain: Interceptor.Chain, url: String) =
        chain.proceed(
            chain.request().newBuilder()
                .url(url.removeSuffix(STABLE).toHttpUrl())
                .removeHeader("Accept-Encoding")
                .build(),
        )

    private fun Response.change(change: (String) -> String): Response {
        if (code != 200) return this
        val type = body.contentType()
        return newBuilder()
            .removeHeader("Content-Length")
            .removeHeader("Content-Encoding")
            .body(change(body.string()).toResponseBody(type))
            .build()
    }

    private fun remember(planet: String) {
        val template = DATED.find(planet)?.value ?: return
        if ("/../" in template || "/./" in template) return
        newest = Newest(template, clock())
    }

    @Synchronized
    private fun template(chain: Interceptor.Chain): String {
        val known = newest
        if (known != null && clock() - known.time in 0 until PLANET_REFRESH_MILLIS) return known.template
        try {
            val request = chain.request().newBuilder().url(PLANET.toHttpUrl())
                .removeHeader("If-None-Match").removeHeader("If-Modified-Since")
                .removeHeader("Accept-Encoding") // OkHttp then unpacks the answer itself.
                .build()
            chain.proceed(request).use { if (it.code == 200) remember(it.body.string()) }
        } catch (e: IOException) {
            if (known == null) throw e
        }
        return (newest ?: throw IOException("The map's address is not known")).template
    }

    private companion object {
        val TILE = Regex(Regex.escape(PLANET) + "/(\\d+)/(\\d+)/(\\d+)\\.pbf")
        val DATED = Regex(Regex.escape(PLANET) + "/[^/\"{}]+/\\{z\\}/\\{x\\}/\\{y\\}\\.pbf")
    }
}

/** The address of one tile, as the map knows it. */
fun tileUrl(tile: Tile) = "$PLANET/${tile.z}/${tile.x}/${tile.y}.pbf"
