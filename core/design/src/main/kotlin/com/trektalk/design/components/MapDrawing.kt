package com.trektalk.design.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMap.OnCameraMoveStartedListener
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

// What several maps use to draw something.

internal fun MapPoint.point(): Point = Point.fromLngLat(longitude, latitude)

internal fun List<MapPoint>.line(): LineString = LineString.fromLngLats(map { it.point() })

/** A line with round ends and corners. */
internal fun trailLine(id: String, source: String, color: Color, width: Float) = LineLayer(id, source).withProperties(
    lineColor(color.toArgb()), lineWidth(width), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
)

/** Small pictures on the map. Each one is drawn, also where it lies over others or over the names of the map. */
internal fun pictureLayer(id: String, source: String, vararg look: PropertyValue<*>): SymbolLayer =
    SymbolLayer(id, source).withProperties(iconAllowOverlap(true), iconIgnorePlacement(true), *look)

/** Calls [onMove] when a finger begins to move the map. */
internal fun MapLibreMap.whenMovedByHand(onMove: () -> Unit) = addOnCameraMoveStartedListener { reason ->
    if (reason == OnCameraMoveStartedListener.REASON_API_GESTURE) onMove()
}
