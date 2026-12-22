package com.trektalk.app.tracking

import android.location.Location
import com.trektalk.shared.domain.trek.TrackPoint

fun Location.toPoint(trekId: Long) = TrackPoint(
    trekId = trekId,
    time = time,
    latitude = latitude,
    longitude = longitude,
    accuracy = if (hasAccuracy()) accuracy else null,
    altitude = if (hasAltitude()) altitude else null,
    speed = if (hasSpeed()) speed else null,
    bearing = if (hasBearing()) bearing else null,
)
