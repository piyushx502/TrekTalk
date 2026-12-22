package com.trektalk.shared.domain.maps

import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.tan
import kotlin.random.Random

/** The limits of OpenFreeMap for one download. */
const val MAX_AREA_TILES = 3_000
const val MAX_AREA_BYTES = 50_000_000L

/** OpenFreeMap has no more detail than this. The app enlarges these tiles when the map is zoomed in further. */
const val MAX_TILE_ZOOM = 14
private const val MAX_RELIEF_ZOOM = 6

/** Where a square map of the world ends. */
private const val MAX_LATITUDE = 85.0511

data class Bounds(val south: Double, val west: Double, val north: Double, val east: Double)

data class Tile(val z: Int, val x: Int, val y: Int)

private class Block(val z: Int, val xs: IntRange, val ys: IntRange) {
    val count: Long get() = xs.count().toLong() * ys.count()
}

private fun Bounds.block(z: Int): Block {
    val size = 1 shl z
    fun x(longitude: Double) = floor((longitude + 180) / 360 * size).toInt().coerceIn(0, size - 1)
    fun y(latitude: Double): Int {
        val radians = latitude.coerceIn(-MAX_LATITUDE, MAX_LATITUDE) * PI / 180
        return floor((1 - asinh(tan(radians)) / PI) / 2 * size).toInt().coerceIn(0, size - 1)
    }
    return Block(z, x(west)..x(east), y(north)..y(south))
}

/** How many tiles a download of this area has, with every zoom level. */
fun Bounds.tileCount(): Long =
    (0..MAX_TILE_ZOOM).sumOf { block(it).count } + (0..MAX_RELIEF_ZOOM).sumOf { block(it).count }

/** Some tiles from each of the detailed levels, spread over the area by chance. */
fun Bounds.sample(random: Random = Random): List<Tile> =
    listOf(14 to 16, 13 to 8, 12 to 4, 11 to 4).flatMap { (z, wanted) ->
        val block = block(z)
        if (block.count <= wanted) {
            block.xs.flatMap { x -> block.ys.map { y -> Tile(z, x, y) } }
        } else {
            generateSequence { Tile(z, block.xs.random(random), block.ys.random(random)) }
                .distinct().take(wanted).toList()
        }
    }

/** The expected size of the area's tiles, from the sizes of the sampled ones. */
fun Bounds.expectedBytes(sampled: Map<Tile, Int>): Long {
    val averages = sampled.entries.groupBy({ it.key.z }, { it.value }).mapValues { it.value.average() }
    return (0..MAX_TILE_ZOOM).sumOf { z ->
        (block(z).count * (averages[z] ?: OVERVIEW_TILE_BYTES)).toLong()
    }
}

/** Measured. There are only a few of these in any area. */
private const val OVERVIEW_TILE_BYTES = 40_000.0
