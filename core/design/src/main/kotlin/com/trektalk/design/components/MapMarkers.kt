package com.trektalk.design.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import com.trektalk.design.theme.MapColors
import com.trektalk.design.theme.SosRed
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconRotate
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.symbolSortKey
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val MEMBERS = "members"
private const val DOTS = "member-dots"
private const val NAMES = "member-names"
private const val FACES = "member-faces"
private const val ALARMS = "member-alarms"

/**
 * The markers on the map. The names are drawn by Android itself, so they work in every language and offline
 * the map's own letters would first have to be downloaded.
 */
internal class MapMarkers(private val style: Style, density: Float, textScale: Float) {
    private val density = density.coerceAtLeast(0.1f)
    private val textScale = textScale.coerceIn(1f, 1.5f)
    private val images = mutableSetOf<String>()

    init {
        style.addSource(GeoJsonSource(MEMBERS))
        style.addLayer(
            SymbolLayer(DOTS, MEMBERS).withProperties(
                iconImage(get("dot")), iconRotate(get("bearing")),
                iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                iconAllowOverlap(true), iconIgnorePlacement(true), symbolSortKey(get("order")),
            ),
        )
        style.addLayer(
            SymbolLayer(FACES, MEMBERS).withProperties(
                iconImage(get("face")), iconAllowOverlap(true), iconIgnorePlacement(true), symbolSortKey(get("order")),
            ),
        )
        // Above the pictures, so that nobody's face covers an SOS.
        style.addLayer(
            SymbolLayer(ALARMS, MEMBERS).withProperties(
                iconImage(get("alarm")), iconRotate(get("bearing")),
                iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                iconAllowOverlap(true), iconIgnorePlacement(true),
            ),
        )
        style.addLayer(
            SymbolLayer(NAMES, MEMBERS).withProperties(
                iconImage(get("name")), iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                iconAllowOverlap(true), iconIgnorePlacement(true), symbolSortKey(get("order")),
            ),
        )
    }

    fun show(markers: List<MapMarker>) {
        val used = mutableSetOf<String>()
        val features = markers.mapNotNull { marker ->
            if (!marker.latitude.isFinite() || !marker.longitude.isFinite()) return@mapNotNull null
            val look = marker.look
            val hasBearing = marker.bearing?.isFinite() == true
            // One that cannot be read leaves the usual square.
            val picture = marker.picture?.takeIf { look != MapMarkerLook.Sos }
            val face = picture?.let { bytes ->
                val key = "face $look ${bytes.contentHashCode()}"
                if (key in images) {
                    key
                } else {
                    readPicture(bytes)?.let { read ->
                        image(key) {
                            faceImage(
                                read, density, look.color, isPale = look == MapMarkerLook.Fading,
                                isGrey = look == MapMarkerLook.Grey,
                            )
                        }
                    }
                }
            }
            val dotKey = when {
                face == null -> "dot $look $hasBearing"
                hasBearing -> "pointer $look"
                else -> null
            }
            val gap = if (face == null) DOT_GAP else FACE_GAP
            val nameKey = "name $look $gap ${marker.name}"
            used += listOfNotNull(face, dotKey)
            used += nameKey
            Feature.fromGeometry(Point.fromLngLat(marker.longitude, marker.latitude)).apply {
                addStringProperty("id", marker.id.toString())
                if (face != null) addStringProperty("face", face)
                if (dotKey != null) {
                    addStringProperty(
                        if (look == MapMarkerLook.Sos) "alarm" else "dot",
                        image(dotKey) {
                            if (face == null) dot(look, hasBearing) else pointerImage(density, look.color)
                        },
                    )
                }
                addStringProperty("name", image(nameKey) { name(look, marker.name, gap) })
                addNumberProperty("bearing", marker.bearing?.takeIf { it.isFinite() } ?: 0f)
                // Nobody else's marker may cover an SOS.
                addNumberProperty("order", if (look == MapMarkerLook.Sos) 1 else 0)
            }
        }
        style.getSourceAs<GeoJsonSource>(MEMBERS)?.setGeoJson(FeatureCollection.fromFeatures(features))
        val stale = images - used
        for (old in stale) {
            style.removeImage(old)
            images.remove(old)
        }
    }

    /** The marker at this place on the screen, or null. */
    fun find(map: MapLibreMap, place: LatLng): Long? {
        val point = map.projection.toScreenLocation(place)
        val reach = 16 * density
        val area = RectF(point.x - reach, point.y - reach, point.x + reach, point.y + reach)
        val found = map.queryRenderedFeatures(area, DOTS, FACES, ALARMS, NAMES).firstOrNull()
        return found?.getStringProperty("id")?.toLongOrNull()
    }

    private fun image(key: String, draw: () -> Bitmap): String {
        if (images.add(key)) style.addImage(key, draw())
        return key
    }

    /**
     * A square, with a point at the top if the direction is known. It is full while the position is fresh, and a frame
     * when it is older, so that the colour is not the only sign. Only an SOS is round. It is larger, too, and has an
     * exclamation mark.
     */
    private fun dot(look: MapMarkerLook, hasBearing: Boolean): Bitmap {
        val size = 36 * density
        val bitmap = createBitmap(size.toInt().coerceAtLeast(1), size.toInt().coerceAtLeast(1))
        val canvas = Canvas(bitmap)
        val middle = size / 2
        val radius = (if (look == MapMarkerLook.Sos) 11 else 8) * density
        val shape = Path().apply {
            if (look == MapMarkerLook.Sos) {
                addCircle(middle, middle, radius, Path.Direction.CW)
            } else {
                addRect(middle - radius, middle - radius, middle + radius, middle + radius, Path.Direction.CW)
            }
        }
        if (hasBearing) {
            val point = Path().apply {
                moveTo(middle, 1.5f * density)
                lineTo(middle + 6.5f * density, middle - radius + 3 * density)
                lineTo(middle - 6.5f * density, middle - radius + 3 * density)
                close()
            }
            shape.op(point, Path.Op.UNION)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.strokeJoin = Paint.Join.ROUND
        canvas.drawPath(shape, paint.line(EDGE, 3 * density))
        canvas.drawPath(shape, paint.fill(look.color))
        when (look) {
            MapMarkerLook.Fresh -> Unit
            MapMarkerLook.Fading, MapMarkerLook.Grey -> {
                val inner = radius - 3 * density
                paint.fill(EDGE)
                canvas.drawRect(middle - inner, middle - inner, middle + inner, middle + inner, paint)
            }
            MapMarkerLook.Sos -> {
                paint.fill(EDGE)
                canvas.drawRect(middle - density, middle - 6 * density, middle + density, middle + 2 * density, paint)
                canvas.drawCircle(middle, middle + 5 * density, 1.4f * density, paint)
            }
        }
        return bitmap
    }

    /** White on colour while the position is fresh or an SOS is on, colour on white when it is older. */
    private fun name(look: MapMarkerLook, name: String, room: Int): Bitmap {
        val isFull = look == MapMarkerLook.Fresh || look == MapMarkerLook.Sos
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        paint.textSize = 14 * density * textScale
        paint.isFakeBoldText = true
        val text = TextUtils.ellipsize(name, paint, 120 * density * textScale, TextUtils.TruncateAt.END).toString()
        val padding = 6 * density
        val line = 2 * density
        val height = paint.fontMetrics.run { descent - ascent } + padding
        val width = paint.measureText(text) + 2 * padding
        val gap = room * density // Room for what stands below.
        val bitmap = createBitmap(
            ((width + 2 * line).toInt() + 1).coerceAtLeast(1),
            ((height + gap + 2 * line).toInt() + 1).coerceAtLeast(1),
        )
        val canvas = Canvas(bitmap)
        val corner = 4 * density
        val label = RectF(line, line, line + width, line + height)
        canvas.drawRoundRect(label, corner, corner, paint.line(if (isFull) EDGE else look.color, 2 * line))
        canvas.drawRoundRect(label, corner, corner, paint.fill(if (isFull) look.color else EDGE))
        val baseline = line + padding / 2 - paint.fontMetrics.ascent
        canvas.drawText(text, line + padding, baseline, paint.fill(if (isFull) EDGE else look.color))
        return bitmap
    }
}

private const val DOT_GAP = 19

private val EDGE = MapColors.Edge.toArgb()

private val MapMarkerLook.color: Int
    get() = when (this) {
        MapMarkerLook.Sos -> SosRed
        MapMarkerLook.Grey -> MapColors.PersonLongAgo
        MapMarkerLook.Fresh, MapMarkerLook.Fading -> MapColors.Person
    }.toArgb()

private fun <T : Paint> T.fill(fillColor: Int): T = apply {
    style = Paint.Style.FILL
    color = fillColor
}

private fun <T : Paint> T.line(lineColor: Int, width: Float): T = apply {
    style = Paint.Style.STROKE
    strokeWidth = width
    color = lineColor
}
