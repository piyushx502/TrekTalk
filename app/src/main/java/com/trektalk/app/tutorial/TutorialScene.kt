package com.trektalk.app.tutorial

import android.content.res.Resources
import android.graphics.*
import android.graphics.fonts.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.PathParser
import com.trektalk.app.R
import com.trektalk.design.R as DesignR
import kotlin.math.*

internal const val STAGE_WIDTH = 390f
internal const val STAGE_HEIGHT = 844f
internal const val GLASS_WIDTH = 172f
internal const val GLASS_HEIGHT = 352f
internal const val GLASS_RADIUS = 22f

/** Color and height of each band, left and right of the picture. */
private val SkyBands = listOf(Triple("b1", 340f, 322f), Triple("b2", 396f, 384f), Triple("b3", 446f, 436f))
private val GlassArea = RectF(-2f, -2f, GLASS_WIDTH + 2f, GLASS_HEIGHT + 2f)
private val BehindArea = RectF(-20f, -60f, 216f, 396f)
private val BodyColors = hex("0A1410 0D1713 101B16 131F1A 16241E 4A6156 1E2E27 22332B 263830 2A3D34")
private val EdgeColor = Color.parseColor("#0A1410")
private val FaceColor = Color.parseColor("#0E1C16")
private val ShadowColor = Color.parseColor("#0B1A14")

/** Which part of the 390 x 844 picture has to be seen. */
enum class SceneView(val left: Float, val top: Float, val width: Float, val height: Float) {
    Tall(0f, 0f, STAGE_WIDTH, STAGE_HEIGHT),
    Small(0f, 92f, STAGE_WIDTH, 693f),
    Sideways(36f, 290f, 513f, 400f),
}

/** The climb with its phones. Moment and clock are only read while drawing, so that nothing is composed anew. */
@Composable
fun TutorialScene(moment: () -> Moment, moves: Boolean, view: SceneView, modifier: Modifier = Modifier) {
    val resources = LocalContext.current.applicationContext.resources
    val painter = remember(resources) { ScenePainter(tutorialDrawings(resources), resources) }
    val seconds = remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(moves) {
        seconds.value = null
        if (!moves) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) withFrameNanos { seconds.value = (it - start) / 1e9f }
    }
    Canvas(modifier.clipToBounds()) {
        drawIntoCanvas { painter.draw(it.nativeCanvas, size.width, size.height, moment(), seconds.value, view) }
    }
}

/** A landscape: how deep it lies, its place among the values, its colors, and where it has anything to show. */
private class Land(
    val drawing: Drawing,
    val depth: Float,
    val place: String,
    val colors: ColorSwap,
    val top: Float,
    val bottom: Float,
) {
    val layer = FlatLayer()
}

private class Phone(val index: Int, drawings: Map<String, Drawing>) {
    val behind = drawings.getValue("phone${index + 1}_behind")
    val screens = drawings.getValue("phone${index + 1}_screens")
    val hand = drawings.getValue("phone${index + 1}_hand")
    val front = drawings.getValue("phone${index + 1}_front")
    val behindLayer = FlatLayer()
    val glassLayer = FlatLayer()
    val keys = PhoneKeys(index)
}

private class ScenePainter(private val drawings: Map<String, Drawing>, resources: Resources) {
    private val values = MomentValues { resources.getString(R.string.tutorial_seconds_left, it) }
    private val camera = TutorialCamera()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.parseColor("#8CF7EED3")
    }
    private val lands = listOf(
        Land(drawings.getValue("far"), -620f, "p0", ColorSwap("r0", "q0", "sn", "sd"), 360f, 720f),
        Land(drawings.getValue("middle"), -380f, "p1", ColorSwap("r1", "q1"), 440f, 780f),
        Land(drawings.getValue("wood"), -200f, "p2", ColorSwap("r2", "q2"), 490f, 1000f),
    )
    private val front = Land(drawings.getValue("front"), 150f, "near", ColorSwap("f"), 600f, 1000f)
    private val trail = FlatLayer()
    private val phones = List(5) { Phone(it, drawings) }
    private val body = rounded(RectF(0f, 0f, 186f, 366f), 29f)
    private val rim = rounded(RectF(1f, 1f, 185f, 365f), 28f)
    private val buttons = rounded(RectF(-2f, 90f, 2f, 124f), 2f).apply {
        addPath(rounded(RectF(-2f, 134f, 2f, 158f), 2f))
    }
    private val glass = rounded(RectF(0f, 0f, GLASS_WIDTH, GLASS_HEIGHT), GLASS_RADIUS)
    private val gleam = PathParser.createPathFromPathData("M115 0H171L57 352H1Z")
    private val tilted = Path()

    fun draw(canvas: Canvas, width: Float, height: Float, moment: Moment, seconds: Float?, view: SceneView) {
        values.update(moment)
        if (view == SceneView.Small) values.matrix("moon").postTranslate(-40f, 62f)
        camera.update(moment, sway = if (seconds == null) 0f else -cos(PI.toFloat() * seconds / 15f))
        canvas.drawColor(values.color("b0"))
        val stage = stageOf(view, width, height)
        val scale = stage.mapRadius(1f)
        val seen = RectF(0f, 0f, width, height)
        stage.inverse().mapRect(seen)
        canvas.save()
        canvas.concat(stage)
        // The bands of the sky go on beside the picture.
        for ((color, left, right) in SkyBands) {
            fill.color = values.color(color)
            canvas.drawRect(-1200f, left, 0f, STAGE_HEIGHT, fill)
            canvas.drawRect(640f, right, 1840f, STAGE_HEIGHT, fill)
        }
        drawings.getValue("sky").draw(canvas, values, seconds)
        lands.forEach { drawLand(canvas, it, seen, scale) }
        val ground = camera.layer(0f)
        val groundSeen = ground.seenPart(seen, 320f, Float.MAX_VALUE)
        trail.draw(canvas, ground, groundSeen, scale, slack = 24f) {
            drawings.getValue("trail").draw(it, values, seconds)
        }
        phones.filter { abs(moment.place - it.index) < 1.05f }.forEach { phone ->
            drawPhone(canvas, phone, seconds, scale) { camera.phone(phone.index, it, view == SceneView.Small) }
        }
        val you = floatArrayOf(0f, 0f)
        values.matrix("you").mapPoints(you)
        canvas.through(camera.layer(85f).flatNear(you[0] - STAGE_WIDTH * moment.place, you[1])) {
            drawings.getValue("hiker").draw(it, values, seconds)
        }
        drawLand(canvas, front, seen, scale)
        canvas.through(camera.layer(300f).flatNear(STAGE_WIDTH / 2f, STAGE_HEIGHT / 2f)) {
            drawings.getValue("trees").draw(it, values, seconds)
        }
        canvas.restore()
    }

    private fun drawLand(canvas: Canvas, land: Land, seen: RectF, scale: Float) {
        val place = camera.layer(land.depth)
        place.preConcat(values.matrix(land.place))
        val need = place.seenPart(seen, land.top, land.bottom)
        land.layer.draw(canvas, place, need, scale, 110f, isStale = false, land.colors.filter(values)) {
            land.drawing.draw(it, land.colors, null)
        }
    }

    private fun drawPhone(canvas: Canvas, phone: Phone, seconds: Float?, scale: Float, at: (level: Float) -> Matrix) {
        phone.behindLayer.draw(canvas, at(-10f), BehindArea, scale) { phone.behind.draw(it, values, seconds) }
        BodyColors.forEachIndexed { slice, color -> drawTilted(canvas, body, at(-20f + 2f * slice), color) }
        drawTilted(canvas, buttons, at(-10f), EdgeColor)
        drawTilted(canvas, body, at(0f), FaceColor)
        rim.transform(at(0f), tilted)
        canvas.drawPath(tilted, rimPaint)
        phone.glassLayer.draw(canvas, at(0f).onGlass(), GlassArea, scale) {
            it.clipPath(glass)
            phone.screens.draw(it, values, seconds)
            it.translate(values.number(phone.keys.glint), 0f)
            fill.color = Color.argb(0x12, 0xFF, 0xFF, 0xFF)
            it.drawPath(gleam, fill)
        }
        val x = values.number(phone.keys.haloX)
        val y = values.number(phone.keys.haloY)
        canvas.through(at(1f).flatNear(x, y).onGlass()) {
            fill.color = ShadowColor
            fill.alpha = (255f * values.number(phone.keys.haloAlpha)).roundToInt()
            it.drawOval(x - 17f, y - 13f, x + 17f, y + 13f, fill)
        }
        canvas.through(at(values.number(phone.keys.haloSize)).flatNear(x, y).onGlass()) {
            phone.hand.draw(it, values, seconds)
        }
        canvas.through(at(14f).flatNear(93f, 366f)) { phone.front.draw(it, values, seconds) }
    }

    private fun drawTilted(canvas: Canvas, path: Path, matrix: Matrix, color: Int) {
        path.transform(matrix, tilted)
        fill.color = color
        canvas.drawPath(tilted, fill)
    }
}

/** The corners (4 points, clockwise from top left) of the last phone's glass on a screen of this size. */
internal fun lastGlassCorners(view: SceneView, width: Float, height: Float, moment: Moment): FloatArray {
    val corners = floatArrayOf(7f, 7f, 179f, 7f, 179f, 359f, 7f, 359f)
    val camera = TutorialCamera()
    camera.update(moment)
    camera.phone(TUTORIAL_LAST_PAGE, 0f, view == SceneView.Small).mapPoints(corners)
    stageOf(view, width, height).mapPoints(corners)
    return corners
}

/** Fits the picture into the screen: it fills the width and stands on the lower edge. */
private fun stageOf(view: SceneView, width: Float, height: Float): Matrix {
    val isBesideWords = view == SceneView.Sideways && width > height * 1.55f
    val room = if (isBesideWords) min(height * 500f / 390f, width * 500f / 844f) else width
    val scale = max(room / view.width, height / view.height)
    return Matrix().apply {
        setScale(scale, scale)
        postTranslate((room - view.width * scale) / 2f - view.left * scale, height - (view.top + view.height) * scale)
    }
}

/** What can be seen of a layer with this matrix, between the heights where it has anything. */
internal fun Matrix.seenPart(seen: RectF, top: Float, bottom: Float): RectF {
    val part = RectF()
    inverse().mapRect(part, seen)
    part.top = part.top.coerceAtLeast(top)
    part.bottom = part.bottom.coerceAtMost(bottom).coerceAtLeast(part.top)
    return part
}

private fun Matrix.inverse(): Matrix = Matrix().also { invert(it) }

private fun Matrix.onGlass(): Matrix = apply { preTranslate(7f, 7f) }

private fun rounded(rect: RectF, radius: Float): Path =
    Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }

private var loaded: Map<String, Drawing>? = null

/** Reads the drawings once. Called early in the background, so that the first page need not wait. */
@Synchronized
internal fun tutorialDrawings(resources: Resources): Map<String, Drawing> {
    loaded?.let { return it }
    val fonts = HashMap<Int, Typeface>()
    val drawings = resources.openRawResource(R.raw.tutorial).use { file ->
        readDrawings(file) { weight -> fonts.getOrPut(weight) { appFont(resources, weight) } }
    }
    loaded = drawings
    return drawings
}

private fun appFont(resources: Resources, weight: Int): Typeface {
    val font = Font.Builder(resources, DesignR.font.anek_latin)
        .setWeight(weight)
        .setFontVariationSettings("'wght' $weight, 'wdth' 100")
        .build()
    return Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build()).build()
}
