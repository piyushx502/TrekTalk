package com.trektalk.shared.storage

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek

@Entity(tableName = "treks")
data class TrekEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    val mode: TrackingMode,
) {
    fun toTrek() = Trek(id, startedAt, endedAt, mode)
}

@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(
            entity = TrekEntity::class,
            parentColumns = ["id"],
            childColumns = ["trekId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("trekId")],
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trekId: Long,
    val time: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float?,
    val altitude: Double?,
    val speed: Float?,
    val bearing: Float?,
) {
    fun toPoint() = TrackPoint(id, trekId, time, latitude, longitude, accuracy, altitude, speed, bearing)
}

fun TrackPoint.toEntity() = TrackPointEntity(id, trekId, time, latitude, longitude, accuracy, altitude, speed, bearing)
