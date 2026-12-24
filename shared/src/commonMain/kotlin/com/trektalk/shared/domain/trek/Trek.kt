package com.trektalk.shared.domain.trek

enum class TrackingMode(val intervalMillis: Long) {
    Endurance(12_000),
    Performance(3_000),
}

/** A trek is being recorded, or was interrupted, while [endedAt] is null. Times are Unix milliseconds. */
data class Trek(val id: Long = 0, val startedAt: Long, val endedAt: Long? = null, val mode: TrackingMode) {
    val durationMillis: Long get() = ((endedAt ?: startedAt) - startedAt).coerceAtLeast(0)
}

data class TrackPoint(
    val id: Long = 0,
    val trekId: Long,
    val time: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float?,
    val altitude: Double?,
    val speed: Float?,
    val bearing: Float?,
)

/** A trek with the points worth showing. */
data class TrekView(val trek: Trek, val points: List<TrackPoint>, val stats: TrackStats)
