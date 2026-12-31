package com.trektalk.design.components

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf

data class MapPoint(val latitude: Double, val longitude: Double)

/** Pixels that stay free on every side when the map shows a whole route. */
const val ROUTE_EDGE = 80

enum class MapMarkerLook { Fresh, Fading, Grey, Sos }

/** Somebody on the map. Without a [bearing] the direction is not known. */
data class MapMarker(
    val id: Long,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val bearing: Float?,
    val look: MapMarkerLook,
    /** A small square image file. It takes the place of the first letter, except during an SOS. */
    val picture: ByteArray? = null,
)

/** The address of the map style. Whoever provides it must first set up the map library. */
val LocalMapStyle: ProvidableCompositionLocal<String> = staticCompositionLocalOf {
    error("No map style is provided")
}
