package com.trektalk.design.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import com.trektalk.design.theme.MapColors
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconOpacity
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Point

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
    private val style: Style,
    private val route: RouteOnMap,
    private val density: Float,
    textScale: Float,
) {
    private val safeScale = textScale.coerceIn(1f, 1.5f)
    private val safeDensity = density.coerceAtLeast(0.1f)
    private val hasTop = route.top != null

    init {
        ring(START, route.light.at(0f), outer = 12f, middle = 10f, inner = 5f)
        place(END, route.light.at(1f))
        style.addImage(END, flag())
        style.addLayer(SymbolLayer(END, END).withProperties(iconImage(END), *always))
        route.top?.let {
            place(TOP, route.light.at(it.at))
            circle("$TOP-line", TOP, MapColors.PastTrail, 5.5f)
            circle("$TOP-dot", TOP, MapColors.Edge, 3f)
            style.addImage(TOP, label(it.text))
            val layer = SymbolLayer(TOP, TOP)
            style.addLayer(layer.withProperties(iconImage(TOP), iconAnchor(Property.ICON_ANCHOR_BOTTOM), *always))
        }
        ring(MARK, null, outer = 15f, middle = 12f, inner = 5f)
    }

    fun remove() {
        for (part in RING) style.removeLayer("$MARK-$part")
        style.removeSource(MARK)
        if (hasTop) {
            style.removeLayer(TOP)
            style.removeLayer("$TOP-dot")
            style.removeLayer("$TOP-line")
            style.removeImage(TOP)
            style.removeSource(TOP)
        }
        style.removeLayer(END)
        style.removeImage(END)
        style.removeSource(END)
        for (part in RING) style.removeLayer("$START-$part")
        style.removeSource(START)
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
    }

    private fun ring(id: String, at: MapPoint?, outer: Float, middle: Float, inner: Float) {
        place(id, at)
        circle("$id-edge", id, MapColors.Edge, outer)
        circle("$id-ring", id, MapColors.PastTrail, middle)
        circle("$id-inner", id, MapColors.Edge, inner)
    }

    private fun circle(id: String, source: String, color: Color, radius: Float) = style.addLayer(
        CircleLayer(id, source).withProperties(circleColor(color.toArgb()), circleRadius(radius)),
    )

    private fun flag(): Bitmap = drawn(32f, 32f) { canvas, paint ->
        paint.color = MapColors.Edge.toArgb()
        canvas.drawRoundRect(0f, 0f, 32f, 32f, 12f, 12f, paint)
        paint.color = MapColors.PastTrail.toArgb()
        canvas.drawRoundRect(2f, 2f, 30f, 30f, 10f, 10f, paint)
        paint.color = MapColors.Edge.toArgb()
        val cloth = Path().apply {
            moveTo(12f, 9.5f)
            lineTo(21.5f, 9.5f)
            lineTo(19f, 12.8f)
            lineTo(21.5f, 16f)
            lineTo(12f, 16f)
            close()
        }
        canvas.drawPath(cloth, paint)
        canvas.drawRoundRect(11f, 8.5f, 13f, 24f, 1f, 1f, paint)
    }

    /** A pale pill with a small mountain, and room below it for the dot at the place itself. */
    private fun label(text: String): Bitmap {
        val writing = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 15 * safeScale
            isFakeBoldText = true
            color = MapColors.PastTrail.toArgb()
        }
        val shown = TextUtils.ellipsize(text, writing, 120f * safeScale, TextUtils.TruncateAt.END).toString()
        val high = 26 * safeScale
        val wide = 32 + writing.measureText(shown) + 10
        return drawn(wide, high + 10) { canvas, paint ->
            paint.color = MapColors.Edge.toArgb()
            canvas.drawRoundRect(0f, 0f, wide, high, high / 2, high / 2, paint)
            canvas.withTranslation(9f, high / 2 - 9) {
                paint.color = MapColors.PastTrail.toArgb()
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
            val letters = writing.fontMetrics
            canvas.drawText(shown, 32f, high / 2 - (letters.ascent + letters.descent) / 2, writing)
        }
    }

    /** All sizes are in dp. */
    private fun drawn(width: Float, height: Float, draw: (Canvas, Paint) -> Unit): Bitmap {
        val bitmap = createBitmap(
            ((width * safeDensity).toInt() + 1).coerceAtLeast(1),
            ((height * safeDensity).toInt() + 1).coerceAtLeast(1),
        )
        val canvas = Canvas(bitmap)
        canvas.scale(safeDensity, safeDensity)
        draw(canvas, Paint(Paint.ANTI_ALIAS_FLAG))
        return bitmap
    }
}

private val always = arrayOf(iconAllowOverlap(true), iconIgnorePlacement(true))

private fun MapPoint.point(): Point = Point.fromLngLat(longitude, latitude)
