package com.trektalk.app.map

import com.trektalk.shared.domain.maps.Tile
import java.io.IOException
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.GzipSink
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StableTilesTest {
    private var date = "20261220_080001_pt"
    private var online = true
    private var time = 0L
    private val requested = mutableListOf<String>()

    private val server = Interceptor { chain ->
        if (!online) throw IOException("no signal")
        val url = chain.request().url.toString()
        requested += url
        val body = if (url.endsWith("/planet")) {
            """{"tiles":["https://tiles.openfreemap.org/planet/$date/{z}/{x}/{y}.pbf"],"maxzoom":14}"""
        } else if (url.endsWith("/liberty")) {
            """{"sources":{"map":{"url":"https://tiles.openfreemap.org/planet"},"relief":{"tiles":["x"]}}}"""
        } else {
            url
        }
        // Like the real server and OkHttp: whoever asks for gzip by hand has to unpack it too.
        val sent = if (chain.request().header("Accept-Encoding") == "gzip") body.compressed() else body.encodeUtf8()
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .header("Expires", "Fri, 19 Dec 2036 05:55:44 GMT").body(sent.toResponseBody()).build()
    }

    private fun String.compressed(): ByteString {
        val result = Buffer()
        GzipSink(result).buffer().use { it.writeUtf8(this) }
        return result.readByteString()
    }

    private fun client() = OkHttpClient.Builder().addInterceptor(
        StableTiles {
            time
        },
    ).addInterceptor(server).build()
    private fun OkHttpClient.get(url: String) = newCall(Request.Builder().url(url).build()).execute()

    @Test
    fun `tile addresses stay the same when the map data is updated`() {
        val client = client()
        val planet = "https://tiles.openfreemap.org/planet"
        val style = client.get(STYLE_URL).body.string()
        assertEquals("""{"sources":{"map":{"url":"$planet?stable"},"relief":{"tiles":["x"]}}}""", style)
        val before = client.get("$planet?stable").body.string()
        assertEquals("""{"tiles":["$planet/{z}/{x}/{y}.pbf"],"maxzoom":14}""", before)
        val tile = client.get("$planet/14/11705/6641.pbf")
        assertEquals("$planet/20261220_080001_pt/14/11705/6641.pbf", tile.body.string())
        assertEquals("public, max-age=2592000", tile.header("Cache-Control"))
        assertEquals(null, tile.header("Expires"))
        assertEquals(3, requested.size)
        assertTrue("the server sees its own addresses", requested.none { "?" in it })

        date = "20261227_080001_pt"
        time += 2 * 60 * 60 * 1000
        assertEquals("$planet/20261227_080001_pt/3/1/2.pbf", client.get("$planet/3/1/2.pbf").body.string())
        assertEquals(before, client.get("$planet?stable").body.string())
    }

    @Test
    fun `asking for a compressed tile works from the first request`() {
        val request = Request.Builder().url(tileUrl(Tile(3, 1, 2))).header("Accept-Encoding", "gzip").build()
        client().newCall(request).execute().use { assertTrue(it.isSuccessful) }
    }

    @Test
    fun `other addresses are left alone, and no signal is an ordinary failure`() {
        val client = client()
        val font = "https://tiles.openfreemap.org/fonts/Noto%20Sans%20Bold/0-255.pbf"
        assertEquals(font, client.get(font).body.string())
        online = false
        assertThrows(IOException::class.java) {
            client.get("https://tiles.openfreemap.org/planet/3/1/2.pbf")
        }
        online = true
        client.get("https://tiles.openfreemap.org/planet/3/1/2.pbf").close()
    }
}
