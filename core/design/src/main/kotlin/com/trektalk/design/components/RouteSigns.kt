package com.trektalk.design.components

import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import com.trektalk.design.theme.MapColors
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconOpacity
import org.maplibre.android.style.sources.GeoJsonSource

private const val START = "route-start"
private const val END = "route-end"
private const val TOP = "route-top"
private const val MARK = "route-mark"

private val RING = listOf("edge", "ring", "inner")

/** The end is there a moment before the route has reached it, because the flag covers it. */
private const val NEARLY = 0.985f

/**
 * The signs of a finished route: a ring where it starts, a flag where it ends, a label at its highest place, and the
 * mark that a finger moves. Android draws the label itself, so it works in every language and without signal.
 */
internal class RouteSigns(
    private val style: Style, private val route: RouteOnMap, density: Float, textScale: Float,
) {
    private val safeScale = textScale.coerceIn(1f, 1.5f)
    private val safeDensity = density.coerceAtLeast(0.1f)

    /** What was put on the map, to take it away again. */
    private val layers = mutableListOf<String>()
    private val images = mutableListOf<String>()
    private val sources = mutableListOf<String>()

    init {
        ring(START, route.light.at(0f), outer = 12f, middle = 10f, inner = 5f)
        place(END, route.light.at(1f))
        icon(END, flag())
        route.top?.let {
            place(TOP, route.light.at(it.at))
            circle("$TOP-line", TOP, MapColors.Trail, 5.5f)
            circle("$TOP-dot", TOP, MapColors.Edge, 3f)
            icon(TOP, label(it.text), iconAnchor(Property.ICON_ANCHOR_BOTTOM))
        }
        ring(MARK, null, outer = 15f, middle = 12f, inner = 5f)
    }

    fun remove() {
        // A source can only go when no layer uses it any more.
        for (id in layers) style.removeLayer(id)
        for (id in images) style.removeImage(id)
        for (id in sources) style.removeSource(id)
    }

    private var shownMark: Float? = null
    private var shownStrength = -1f
    private var shownDrawn = -1f

    /** The mark says how high it is where it stands. So the highest place has no label then. */
    fun show(shade: RouteShade, drawn: Float) {
        val mark = shade.mark
        if (mark != null && mark != shownMark) {
            style.getSourceAs<GeoJsonSource>(MARK)?.setGeoJson(route.light.at(mark).point())
            shownMark = mark
        }
        if (shade.markStrength == shownStrength && drawn == shownDrawn) return
        shownStrength = shade.markStrength
        shownDrawn = drawn
        for (part in RING) style.getLayer("$MARK-$part")?.setProperties(circleOpacity(shownStrength))
        showIcon(END, if (drawn >= NEARLY) 1f else 0f)
        val top = if (drawn >= (route.top?.at ?: 0f)) 1 - shownStrength else 0f
        showIcon(TOP, top)
        for (part in listOf("line", "dot")) style.getLayer("$TOP-$part")?.setProperties(circleOpacity(top))
    }

    private fun showIcon(id: String, strength: Float) =
        style.getLayer(id)?.setProperties(iconOpacity(strength))

    private fun place(id: String, at: MapPoint?) {
        style.addSource(GeoJsonSource(id).apply { if (at != null) setGeoJson(at.point()) })
        sources += id
    }

    private fun icon(id: String, image: Bitmap, vararg look: PropertyValue<*>) {
        style.addImage(id, image)
        images += id
        style.addLayer(pictureLayer(id, id, iconImage(id), *look))
        layers += id
    }

    private fun ring(id: String, at: MapPoint?, outer: Float, middle: Float, inner: Float) {
        place(id, at)
        circle("$id-edge", id, MapColors.Edge, outer)
        circle("$id-ring", id, MapColors.Trail, middle)
        circle("$id-inner", id, MapColors.Edge, inner)
    }

    private fun circle(id: String, source: String, color: Color, radius: Float) {
        val layer = CircleLayer(id, source)
        style.addLayer(layer.withProperties(circleColor(color.toArgb()), circleRadius(radius)))
        layers += id
    }

    private fun flag(): Bitmap = drawn(32f, 32f) { paint ->
        paint.color = MapColors.Edge.toArgb()
        drawRoundRect(0f, 0f, 32f, 32f, 12f, 12f, paint)
        paint.color = MapColors.Trail.toArgb()
        drawRoundRect(2f, 2f, 30f, 30f, 10f, 10f, paint)
        paint.color = MapColors.Edge.toArgb()
        val cloth = Path().apply {
            moveTo(12f, 9.5f)
            lineTo(21.5f, 9.5f)
            lineTo(19f, 12.8f)
            lineTo(21.5f, 16f)
            lineTo(12f, 16f)
            close()
        }
        drawPath(cloth, paint)
        drawRoundRect(11f, 8.5f, 13f, 24f, 1f, 1f, paint)
    }

    /** A pale pill with a small mountain, and room below it for the dot at the place itself. */
    private fun label(text: String): Bitmap {
        val writing = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 15 * safeScale
            isFakeBoldText = true
            color = MapColors.Trail.toArgb()
        }
        val shown = TextUtils.ellipsize(text, writing, 120f * safeScale, TextUtils.TruncateAt.END).toString()
        val high = 26 * safeScale
        val wide = 32 + writing.measureText(shown) + 10
        return drawn(wide, high + 10) { paint ->
            paint.color = MapColors.Edge.toArgb()
            drawRoundRect(0f, 0f, wide, high, high / 2, high / 2, paint)
            withTranslation(9f, high / 2 - 9) { drawHills(paint) }
            val letters = writing.fontMetrics
            drawText(shown, 32f, high / 2 - (letters.ascent + letters.descent) / 2, writing)
        }
    }

    private fun Canvas.drawHills(paint: Paint) {
        paint.color = MapColors.Trail.toArgb()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.6f
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        val hills = Path().apply {
            moveTo(1.5f, 15f)
            lineTo(7f, 5f)
            lineTo(10f, 10f)
            lineTo(11.7f, 7.6f)
            lineTo(16.5f, 15f)
            close()
        }
        drawPath(hills, paint)
    }

    /** All sizes are in dp. */
    private fun drawn(width: Float, height: Float, draw: Canvas.(Paint) -> Unit): Bitmap {
        val bitmap = createBitmap((width * safeDensity).toInt() + 1, (height * safeDensity).toInt() + 1)
        return bitmap.applyCanvas {
            scale(safeDensity, safeDensity)
            draw(Paint(Paint.ANTI_ALIAS_FLAG))
        }
    }
}
