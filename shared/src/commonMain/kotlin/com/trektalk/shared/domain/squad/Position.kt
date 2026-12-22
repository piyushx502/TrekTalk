package com.trektalk.shared.domain.squad

/** The last known place of another member. [time] is when they were there, in Unix seconds. */
data class Position(
    val senderId: Long,
    val time: Long,
    val latitude: Double,
    val longitude: Double,
    val bearing: Float?,
    val batteryPercent: Int?,
)
