package com.trektalk.shared.domain.trek

import kotlin.math.abs

enum class Steepness { Flat, Sloping, Steep }

/** A part of the way that is equally steep, in metres from the start. */
data class Slope(val from: Double, val to: Double, val steepness: Steepness)

/**
 * One kilometre of a trek, or what is left at its end. [from] and [to] are metres from the start. [climbMeters] is how
 * much higher it ended than it began, or null if the phone knew no heights.
 */
data class Kilometer(
    val number: Int, val from: Double, val to: Double, val millis: Long, val climbMeters: Double?,
    val isFastest: Boolean = false,
) {
    val meters: Double get() = to - from
    val isWhole: Boolean get() = meters >= KILOMETER
    val millisPerKilometer: Double get() = millis * KILOMETER / meters
}

/**
 * Everything that the page of a trek shows of its way. [walked] says for each point of the trek how many metres it is
 * from the start. Without enough heights, [climb] and [slopes] are empty.
 */
class TrekWay(
    val walked: List<Double>, val climb: List<ClimbPoint>, val slopes: List<Slope>, val kilometers: List<Kilometer>,
) {
    val meters: Double get() = walked.lastOrNull() ?: 0.0

    /** Not a single measured height but the top of the climb as it is drawn, so one wrong height does not count. */
    val highest: ClimbPoint? = climb.maxByOrNull { it.altitude }
}

fun TrekView.way(): TrekWay {
    val walked = walkedAt(points).toList()
    val climb = climb(points)
    return TrekWay(walked, climb, slopes(climb), kilometers(trek, points, walked, climb))
}

private const val KILOMETER = 1_000.0

/** A shorter piece at the end of a trek has no line of its own. */
private const val LEAST_PIECE_METERS = 100.0

private fun kilometers(
    trek: Trek, points: List<TrackPoint>, walked: List<Double>, climb: List<ClimbPoint>,
): List<Kilometer> {
    val total = walked.lastOrNull() ?: return emptyList()
    val whole = (total / KILOMETER).toInt()
    val last = total.takeIf { it - whole * KILOMETER >= LEAST_PIECE_METERS }
    val ends = List(whole) { (it + 1) * KILOMETER } + listOfNotNull(last)
    val all = mutableListOf<Kilometer>()
    var begin = trek.startedAt
    for (to in ends) {
        val from = all.lastOrNull()?.to ?: 0.0
        // Rests count, as they do in the average pace. So the times start and end with the trek.
        val end = if (to == total) trek.endedAt ?: points.last().time else timeAt(to, points, walked)
        val rise = if (climb.isEmpty()) null else heightAt(to, climb) - heightAt(from, climb)
        // The phone's clock may have been set back on the way.
        all += Kilometer(all.size + 1, from, to, (end - begin).coerceAtLeast(0), rise)
        begin = end
    }
    val fastest = all.filter { it.isWhole }.takeIf { it.size > 1 }?.minBy { it.millis }
    return all.map { if (it == fastest) it.copy(isFastest = true) else it }
}

/** When somebody had walked so many [meters]. */
private fun timeAt(meters: Double, points: List<TrackPoint>, walked: List<Double>): Long {
    val next = walked.indexOfFirst { it >= meters }
    if (next < 1) return points.first().time
    val part = (meters - walked[next - 1]) / (walked[next] - walked[next - 1])
    return points[next - 1].time + ((points[next].time - points[next - 1].time) * part).toLong()
}

private fun heightAt(meters: Double, climb: List<ClimbPoint>): Double {
    val next = climb.indexOfFirst { it.meters >= meters }
    if (next < 0) return climb.last().altitude
    if (next == 0) return climb.first().altitude
    val before = climb[next - 1]
    val after = climb[next]
    return before.altitude +
        (after.altitude - before.altitude) * (meters - before.meters) / (after.meters - before.meters)
}

/** Up or down in one metre of the way. */
private const val SLOPING = 0.09
private const val STEEP = 0.22

/** GPS height is not exact enough to say how steep a shorter piece is. It reaches so far to both sides. */
private const val REACH_METERS = 100.0

/** A piece that is a smaller part of the way than this could not be seen. */
private const val LEAST_PART = 0.05

/** The whole way in pieces, without a gap. */
internal fun slopes(climb: List<ClimbPoint>): List<Slope> {
    if (climb.size < 2) return emptyList()
    val end = climb.last().meters
    var low = 0
    var high = 0
    val pieces = mutableListOf<Slope>()
    for (i in 1..climb.lastIndex) {
        val middle = (climb[i - 1].meters + climb[i].meters) / 2
        while (low < i - 1 && climb[low + 1].meters <= middle - REACH_METERS) low++
        while (high < climb.lastIndex && (high < i || climb[high].meters < middle + REACH_METERS)) high++
        val way = climb[high].meters - climb[low].meters
        val rise = if (way > 0) abs(climb[high].altitude - climb[low].altitude) / way else 0.0
        val steepness = when {
            rise < SLOPING -> Steepness.Flat
            rise < STEEP -> Steepness.Sloping
            else -> Steepness.Steep
        }
        val from = pieces.lastOrNull()?.to ?: 0.0
        pieces += Slope(from, climb[i].meters, steepness)
    }
    return joined(pieces, end * LEAST_PART)
}

/** Neighbours that are equally steep become one, and whatever is shorter than [least] joins its longer neighbour. */
private fun joined(pieces: List<Slope>, least: Double): List<Slope> {
    val kept = mutableListOf<Slope>()
    fun add(piece: Slope) {
        val last = kept.lastOrNull()
        if (last?.steepness == piece.steepness) kept[kept.lastIndex] = last.copy(to = piece.to) else kept += piece
    }
    pieces.forEach(::add)
    while (kept.size > 1) {
        val short = kept.indices.minBy { kept[it].to - kept[it].from }
        if (kept[short].to - kept[short].from >= least) break
        val neighbours = listOfNotNull(kept.getOrNull(short - 1), kept.getOrNull(short + 1))
        val changed = kept.toMutableList()
        changed[short] = kept[short].copy(steepness = neighbours.maxBy { it.to - it.from }.steepness)
        kept.clear()
        changed.forEach(::add)
    }
    return kept
}
