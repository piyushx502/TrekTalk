package com.trektalk.app.tutorial

import android.graphics.*
import android.util.Xml
import android.view.animation.PathInterpolator
import androidx.core.graphics.PathParser
import java.io.InputStream
import kotlin.math.*
import org.xmlpull.v1.XmlPullParser

private val Hole = Regex("""\{\{(\w+)\}\}""")
private val TransformStep = Regex("""(\w+)\(([^)]*)\)""")
private val RectSizes = listOf("x", "y", "width", "height")
private val RoundSizes = listOf("cx", "cy", "r", "ry")
private val EaseInOut = PathInterpolator(0.42f, 0f, 0.58f, 1f)

/** Reads all drawings of the file: every group right below `<svg>` is one, by its id. */
fun readDrawings(input: InputStream, typeface: (weight: Int) -> Typeface): Map<String, Drawing> {
    val parser = Xml.newPullParser()
    parser.setInput(input, Charsets.UTF_8.name())
    val drawings = HashMap<String, Drawing>()
    val open = ArrayDeque<Node>()
    var clips = HashMap<String, Node>()
    while (parser.next() != XmlPullParser.END_DOCUMENT) {
        when (parser.eventType) {
            XmlPullParser.START_TAG -> if (parser.name != "svg") {
                val own = (0 until parser.attributeCount).associate {
                    parser.getAttributeName(it) to parser.getAttributeValue(it)
                }
                val node = Node(parser.name, own, open.lastOrNull()?.look.orEmpty(), typeface)
                when {
                    open.isEmpty() -> clips = HashMap()
                    node.tag == "clipPath" -> clips[own.getValue("id")] = node
                    else -> open.last().kids += node
                }
                open += node
            }
            XmlPullParser.TEXT -> open.lastOrNull()?.let { it.text += parser.text }
            XmlPullParser.END_TAG -> if (parser.name != "svg") {
                val node = open.removeLast()
                if (open.isEmpty()) drawings[node.look.getValue("id")] = Drawing(node, clips)
            }
        }
    }
    return drawings
}

/** One layer of the picture. What it leaves open comes from [SceneValues] each time it is drawn. */
class Drawing internal constructor(private val root: Node, private val clips: Map<String, Node>) {
    private val motion = Motion()

    /** Without [seconds] everything stands still. */
    fun draw(canvas: Canvas, values: SceneValues, seconds: Float?) = draw(canvas, root, values, seconds, 1f)

    private fun draw(canvas: Canvas, node: Node, values: SceneValues, seconds: Float?, parentAlpha: Float) {
        if (node.area?.let(canvas::isOutside) == true) return
        motion.follow(node, seconds)
        val alpha = parentAlpha * node.opacity(values) * motion.opacity
        if (alpha <= 0.001f) return
        canvas.save()
        node.place(values)?.let(canvas::concat)
        if (node.motion != null) canvas.concat(motion.matrix)
        node.clip?.let { canvas.clipPath(clips.getValue(it).kids.first().path(values)) }
        if (node.motion == "fall") node.stroke.pathEffect = DashPathEffect(node.dash, motion.dashOffset)
        val fill = node.fill.takeIf { it.show(node.fillColor, values, alpha * node.fillOpacity(values)) }
        when (node.tag) {
            "g" -> node.kids.forEach { draw(canvas, it, values, seconds, alpha) }
            "text" -> fill?.let { canvas.drawText(node.words(values), node.textX, node.textY, it) }
            else -> {
                val path = node.path(values)
                fill?.let { canvas.drawPath(path, it) }
                if (node.stroke.show(node.strokeColor, values, alpha * node.strokeOpacity)) {
                    canvas.drawPath(path, node.stroke)
                }
            }
        }
        canvas.restore()
    }
}

/** One element of the file. [look] is what its children take over unless they say otherwise. */
internal class Node(
    val tag: String,
    private val own: Map<String, String>,
    inherited: Map<String, String>,
    typeface: (weight: Int) -> Typeface,
) {
    val look = inherited + own
    val kids = ArrayList<Node>()
    var text = ""
    val opacity = number(own["opacity"] ?: "1")
    val clip = own["clip-path"]?.removeSurrounding("url(#", ")")
    val motion = own["class"]
    val delay = own["style"]?.substringAfter(':')?.trim()?.removeSuffix("s")?.toFloat() ?: 0f

    val fillColor = color(look["fill"] ?: "#000")
    val fillOpacity = number(look["fill-opacity"] ?: "1")
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val strokeColor = color(look["stroke"] ?: "none")
    val strokeOpacity = look["stroke-opacity"]?.toFloat() ?: 1f
    val dash = look["stroke-dasharray"]?.split(' ')?.map { it.toFloat() }?.toFloatArray()
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = look["stroke-width"]?.toFloat() ?: 1f
        if (look["stroke-linecap"] == "round") strokeCap = Paint.Cap.ROUND
        if (look["stroke-linejoin"] == "round") strokeJoin = Paint.Join.ROUND
        if (dash != null) pathEffect = DashPathEffect(dash, 0f)
    }

    val textX = if (tag == "text") own.getValue("x").toFloat() else 0f
    val textY = if (tag == "text") own.getValue("y").toFloat() else 0f
    private val textHole by lazy { holeIn(text) }

    private val placeHole = own["transform"]?.let(::holeIn)
    private val fixedPlace = if (placeHole == null) own["transform"]?.let(::matrixOf) else null

    private val pathHole = own["d"]?.let(::holeIn)
    private val sizes = (if (tag == "rect") RectSizes else RoundSizes).map { number(own[it] ?: "0") }
    private val livePath = Path()
    private val fixedPath = when {
        tag == "g" || tag == "text" || tag == "clipPath" || pathHole != null -> null
        tag == "path" -> PathParser.createPathFromPathData(own.getValue("d")).apply {
            if (own["fill-rule"] == "evenodd") fillType = Path.FillType.EVEN_ODD
        }
        (RectSizes + RoundSizes).any { holeIn(own[it].orEmpty()) != null } -> null
        // Nothing is open here, so it does not matter which values it gets.
        else -> build(Path(), ColorSwap())
    }

    /** What the element covers without its own transform. Some movements turn around it. */
    val box: RectF? by lazy {
        fixedPath?.bounds() ?: kids.mapNotNull { kid ->
            kid.box?.let { RectF(it).apply { kid.fixedPlace?.mapRect(this) } }
        }.ifEmpty { null }?.let(::around)
    }

    /** Where the element always lies, or null if it can move or change. */
    val area: RectF? by lazy {
        val inside = if (tag == "g") {
            val parts = kids.map { it.area }
            if (null in parts) null else around(parts.filterNotNull())
        } else {
            val edge = if (strokeColor == null) 1f else 1f + 2f * stroke.strokeWidth
            fixedPath?.bounds()?.apply { inset(-edge, -edge) }
        }
        inside?.takeIf { motion == null && placeHole == null }?.apply { fixedPlace?.mapRect(this) }
    }

    init {
        if (tag == "text") {
            fill.textSize = look["font-size"]?.toFloat() ?: 16f
            fill.typeface = typeface(look["font-weight"]?.toInt() ?: 500)
            fill.textAlign = when (look["text-anchor"]) {
                "middle" -> Paint.Align.CENTER
                "end" -> Paint.Align.RIGHT
                else -> Paint.Align.LEFT
            }
        }
    }

    fun place(values: SceneValues): Matrix? = placeHole?.let(values::matrix) ?: fixedPlace

    fun words(values: SceneValues): String = textHole?.let(values::text) ?: text

    fun path(values: SceneValues): Path = fixedPath ?: pathHole?.let(values::path) ?: build(livePath, values)

    private fun build(path: Path, values: SceneValues): Path {
        val (x, y, width, height) = sizes.map { it(values) }
        val corner = own["rx"]?.toFloat() ?: 0f
        path.reset()
        when (tag) {
            "rect" -> path.addRoundRect(x, y, x + width, y + height, corner, corner, Path.Direction.CW)
            "circle" -> path.addCircle(x, y, width, Path.Direction.CW)
            else -> path.addOval(x - corner, y - height, x + corner, y + height, Path.Direction.CW)
        }
        return path
    }
}

/** The small movements that never stop: clouds, flags, eyes, fire. */
private class Motion {
    val matrix = Matrix()
    var opacity = 1f
    var dashOffset = 0f

    fun follow(node: Node, seconds: Float?) {
        matrix.reset()
        opacity = 1f
        dashOffset = 0f
        if (node.motion == null || seconds == null) return
        val time = seconds - node.delay
        val box = node.box ?: RectF()
        when (node.motion) {
            "drift" -> matrix.setTranslate(between(-14f, 20f, swing(time, 24f)), 0f)
            "drift slow" -> matrix.setTranslate(between(20f, -14f, swing(time, 37f)), 0f)
            "birds" -> matrix.setTranslate(-120f + 520f * round(time, 46f), 14f - 48f * round(time, 46f))
            "twinkle" -> opacity = between(1f, 0.25f, swing(time, 2.5f))
            "fall" -> dashOffset = -40f * round(time, 2.6f)
            "breath" -> matrix.setScale(1f, between(1f, 1.018f, swing(time, 3.4f)))
            "hello" -> matrix.setRotate(between(-7f, 11f, swing(time, 2.4f)), 3f, -47f)
            "wave" -> {
                val angle = Math.toRadians(between(-5f, 7f, swing(time, 3.6f)).toDouble())
                matrix.setScale(between(1f, 0.93f, swing(time, 3.6f)), 1f, box.left, box.centerY())
                matrix.postSkew(0f, tan(angle).toFloat(), box.left, box.centerY())
            }
            "look" -> {
                val turned = EaseInOut.getInterpolation(peak(round(time, 9f), 0.62f, 0.70f, 0.86f, 1f))
                matrix.setScale(1f - 2f * turned, 1f, box.centerX(), box.bottom)
            }
            "blink" -> {
                val closed = peak(round(time, 4.6f), 0.94f, 0.97f, 0.97f, 1f)
                matrix.setScale(1f, 1f - 0.9f * closed, box.centerX(), box.centerY())
            }
            "flame" -> {
                val high = swing(time, 0.62f)
                matrix.setScale(between(1.05f, 0.94f, high), between(0.9f, 1.12f, high), box.centerX(), box.bottom)
            }
            "smoke" -> {
                val risen = round(time, 4.2f)
                matrix.setTranslate(14f * risen, -62f * risen)
                opacity = peak(risen, 0f, 0.25f, 0.25f, 1f)
            }
            "shoot" -> {
                val flown = round(time, 9f)
                val way = (flown / 0.08f).coerceAtMost(1f)
                matrix.setTranslate(330f - 240f * way, 330f + 88f * way)
                opacity = peak(flown, 0f, 0.02f, 0.02f, 0.08f)
            }
        }
    }
}

/** From 0 to 1 in [length] seconds, again and again. */
private fun round(time: Float, length: Float): Float = (time / length).let { it - floor(it) }

/** Gently from 0 to 1 in [length] seconds, then back. */
private fun swing(time: Float, length: Float): Float =
    EaseInOut.getInterpolation(1f - abs(1f - 2f * round(time, 2f * length)))

/** Rises from 0 to 1 between [from] and [top], and falls again between [end] and [to]. */
private fun peak(x: Float, from: Float, top: Float, end: Float, to: Float): Float =
    min((x - from) / (top - from), (to - x) / (to - end)).coerceIn(0f, 1f)

private fun between(from: Float, to: Float, part: Float): Float = from + (to - from) * part

private fun holeIn(raw: String): String? = Hole.matchEntire(raw)?.groupValues?.get(1)

private fun number(raw: String): (SceneValues) -> Float {
    val hole = holeIn(raw) ?: return raw.toFloat().let { fixed -> { fixed } }
    return { it.number(hole) }
}

private fun color(raw: String): ((SceneValues) -> Int)? {
    if (raw == "none") return null
    val hole = holeIn(raw)
    if (hole != null) return { it.color(hole) }
    val long = if (raw.length == 4) raw.drop(1).map { "$it$it" }.joinToString("", "#") else raw
    val fixed = Color.parseColor(long)
    return { fixed }
}

private fun matrixOf(raw: String): Matrix {
    val matrix = Matrix()
    for (step in TransformStep.findAll(raw)) {
        val (name, list) = step.destructured
        val numbers = list.split(' ', ',').filter { it.isNotEmpty() }.map { it.toFloat() }
        when (name) {
            "translate" -> matrix.preTranslate(numbers[0], numbers[1])
            "scale" -> matrix.preScale(numbers[0], numbers.last())
            "rotate" -> matrix.preRotate(numbers[0], numbers.getOrElse(1) { 0f }, numbers.getOrElse(2) { 0f })
        }
    }
    return matrix
}

private fun around(parts: List<RectF>): RectF = RectF().apply { parts.forEach(::union) }

private fun Path.bounds(): RectF = RectF().also { computeBounds(it, true) }

/** Sets the color for this moment. False if nothing of it would be seen. */
private fun Paint.show(color: ((SceneValues) -> Int)?, values: SceneValues, opacity: Float): Boolean {
    this.color = color?.invoke(values) ?: return false
    alpha = (255f * opacity.coerceIn(0f, 1f)).roundToInt()
    return alpha > 0
}

@Suppress("DEPRECATION")
private fun Canvas.isOutside(area: RectF): Boolean = quickReject(area, Canvas.EdgeType.AA)
