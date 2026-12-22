package com.trektalk.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TrackingMode(val intervalMillis: Long) {
    Endurance(12_000),
    Performance(3_000),
}

/** A trek is being recorded, or was interrupted, while [endedAt] is null. Times are Unix milliseconds. */
@Entity(tableName = "treks")
data class Trek(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    val mode: TrackingMode,
)

@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(
            entity = Trek::class,
            parentColumns = ["id"],
            childColumns = ["trekId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("trekId")],
)
data class TrackPoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trekId: Long,
    val time: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float?,
    val altitude: Double?,
    val speed: Float?,
    val bearing: Float?,
)
