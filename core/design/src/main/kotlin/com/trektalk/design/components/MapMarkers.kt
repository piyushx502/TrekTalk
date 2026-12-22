package com.trektalk.design.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconRotate
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val MEMBERS = "members"
private const val DOTS = "member-dots"
private const val NAMES = "member-names"

/**
 * The markers on the map. The names are drawn by Android itself, so they work in every language and offline
 * the map's own letters would first have to be downloaded.
 */
internal class MapMarkers(private val style: Style, private val density: Float) {
    private val images = mutableSetOf<String>()

    init {
        style.addSource(GeoJsonSource(MEMBERS))
        style.addLayer(
            SymbolLayer(DOTS, MEMBERS).withProperties(
                iconImage(get("dot")), iconRotate(get("bearing")), iconOpacity(get("opacity")),
                iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                iconAllowOverlap(true), iconIgnorePlacement(true),
            ),
        )
        style.addLayer(
            SymbolLayer(NAMES, MEMBERS).withProperties(
                iconImage(get("name")), iconOpacity(get("opacity")), iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                iconAllowOverlap(true), iconIgnorePlacement(true),
            ),
        )
    }

    fun show(markers: List<MapMarker>) {
        val features = markers.map { marker ->
            val color = when (marker.look) {
                MapMarkerLook.Sos -> Color.rgb(0xB3, 0x26, 0x1E)
                MapMarkerLook.Grey -> Color.rgb(0x6B, 0x6B, 0x6B)
                MapMarkerLook.Fresh, MapMarkerLook.Fading -> Color.rgb(0x1F, 0x4E, 0x9E)
            }
            val hasBearing = marker.bearing != null
            Feature.fromGeometry(Point.fromLngLat(marker.longitude, marker.latitude)).apply {
                addStringProperty("id", marker.id.toString())
                addStringProperty("dot", image("dot $color $hasBearing") { dot(color, hasBearing) })
                addStringProperty(
                    "name",
                    image("name $color ${marker.name}") {
                        name(color, marker.name)
                    },
                )
                addNumberProperty("bearing", marker.bearing ?: 0f)
                addNumberProperty("opacity", if (marker.look == MapMarkerLook.Fading) 0.55 else 1.0)
            }
        }
        style.getSourceAs<GeoJsonSource>(MEMBERS)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    /** The marker at this place on the screen, or null. */
    fun find(map: MapLibreMap, place: LatLng): Long? {
        val point = map.projection.toScreenLocation(place)
        val reach = 16 * density
        val area = RectF(point.x - reach, point.y - reach, point.x + reach, point.y + reach)
        return map.queryRenderedFeatures(area, DOTS, NAMES).firstOrNull()?.getStringProperty("id")?.toLongOrNull()
    }

    private fun image(key: String, draw: () -> Bitmap): String {
        if (images.add(key)) style.addImage(key, draw())
        return key
    }

    /** A dot, with a point at the top if the direction is known. */
    private fun dot(color: Int, hasBearing: Boolean): Bitmap {
        val size = 32 * density
        val bitmap = Bitmap.createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val middle = size / 2
        val shape = Path().apply {
            addCircle(middle, middle, 8 * density, Path.Direction.CW)
            if (hasBearing) {
                moveTo(middle, 1.5f * density)
                lineTo(middle + 6.5f * density, 11 * density)
                lineTo(middle - 6.5f * density, 11 * density)
                close()
            }
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3 * density
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = Color.WHITE
        canvas.drawPath(shape, paint)
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawPath(shape, paint)
        return bitmap
    }

    private fun name(color: Int, name: String): Bitmap {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        paint.textSize = 13 * density
        paint.isFakeBoldText = true
        val text = TextUtils.ellipsize(name, paint, 120 * density, TextUtils.TruncateAt.END).toString()
        val padding = 6 * density
        val height = paint.fontMetrics.run { descent - ascent } + padding
        val width = paint.measureText(text) + 2 * padding
        val gap = 17 * density // Room for the dot below.
        val bitmap = Bitmap.createBitmap(width.toInt() + 1, (height + gap).toInt() + 1, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        paint.color = color
        canvas.drawRoundRect(0f, 0f, width, height, padding, padding, paint)
        paint.color = Color.WHITE
        canvas.drawText(text, padding, padding / 2 - paint.fontMetrics.ascent, paint)
        return bitmap
    }
}
