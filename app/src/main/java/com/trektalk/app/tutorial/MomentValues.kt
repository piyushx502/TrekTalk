package com.trektalk.app.tutorial

import android.graphics.*
import androidx.collection.*
import androidx.compose.ui.util.lerp
import kotlin.math.*

internal class MomentValues(private val secondsLeft: (Int) -> String) : SceneValues {
    private val numbers = MutableObjectFloatMap<String>(96)
    private val colors = MutableObjectIntMap<String>(40)
    private val matrices = HashMap<String, Matrix>(48)
    private val paths = HashMap<String, Path>(4)
    private var secs = ""
    private var lastSecs = -1

    fun update(moment: Moment) {
        val t = moment.place
        val d = moment.shown
        val stop = min(3, t.toInt())
        val frac = t - stop
        val page = moment.page
        val youX = YOU_STOPS[stop] + (YOU_STOPS[stop + 1] - YOU_STOPS[stop]) * frac
        fillColors(stop, frac, moment.isDark)
        fillLand(t, d, page, moment.isDark, youX)
        fillPeople(t, frac, d, page, youX)
        fillPhones(t, d, page)
    }

    override fun number(name: String) = numbers[name]
    override fun color(name: String) = colors[name]
    override fun matrix(name: String) = matrices.getValue(name)
    override fun path(name: String) = paths.getValue(name)
    override fun text(name: String) = secs

    private fun mat(name: String) = matrices.getOrPut(name) { Matrix() }

    private fun pth(name: String) = paths.getOrPut(name) { Path() }

    private fun shownOn(targetPage: Int, page: Int, shown: Float) = if (page == targetPage) shown else 0f

    private fun scaleTranslate(name: String, sx: Float, tx: Float, ty: Float, sy: Float = sx) {
        val target = mat(name)
        target.setScale(sx, sy)
        target.postTranslate(tx, ty)
    }

    private fun fillColors(stop: Int, p: Float, dark: Boolean) {
        val pal = if (dark) DARK_PAL else LIGHT_PAL
        val mid = (if (dark) DARK_MID else LIGHT_MID)[stop]
        for (j in 0..6) {
            val halfway = mid?.get(j) ?: mix(pal[stop][j], pal[stop + 1][j], 0.5f)
            colors[SKY_AND_LAND_COLORS[j]] =
                if (p < 0.5f) mix(pal[stop][j], halfway, p * 2f) else mix(halfway, pal[stop + 1][j], p * 2f - 1f)
        }
        colors["m"] = mix(pal[stop][7], pal[stop + 1][7], p)
        colors["f"] = mix(pal[stop][8], pal[stop + 1][8], p)
        colors["s"] = mix(pal[stop][9], pal[stop + 1][9], p)
        colors["q0"] = mix(colors["r0"], colors["r1"], 0.5f)
        colors["q1"] = mix(colors["r1"], colors["r2"], 0.5f)
        colors["q2"] = mix(colors["r2"], colors["m"], 0.5f)
        colors["sn"] = mix(colors["s"], colors["r0"], if (dark) 0.42f else 0.12f)
        colors["sd"] = mix(colors["s"], colors["r0"], if (dark) 0.66f else 0.48f)
        colors["k"] = mix(colors["r2"], colors["b3"], if (dark) 0.1f else 0.22f)
        colors["kd"] = mix(colors["r2"], colors["m"], 0.7f)
        colors["ml"] = mix(colors["m"], colors["r2"], 0.38f)
        colors["md"] = mix(colors["m"], colors["f"], 0.4f)
        PAPER_COLORS.forEachIndexed { j, name -> colors[name] = (if (dark) PAPER_DARK else PAPER_LIGHT)[j] }
        UI_COLORS.forEachIndexed { j, name -> colors[name] = (if (dark) UI_DARK else UI_LIGHT)[j] }
    }

    private fun fillLand(t: Float, d: Float, page: Int, dark: Boolean, youX: Float) {
        for (k in 0..2) numbers[SUN_KEYS[k]] = keyframe(SUN_K, t, column = k + 1, columns = 4)
        numbers["halo"] = if (dark) 0.16f else 0.36f
        mat("moon").setTranslate(92f, keyframe(MOON_K, max(2.4f, t)))
        numbers["mo"] = clamp01((t - 2.45f) / 0.2f) * clamp01((3.7f - t) / 0.3f)
        numbers["stars"] = clamp01(1.25f - abs(t - 3f) * 1.8f)
        numbers["cl"] = if (dark) 0.1f else 0.6f
        numbers["day"] = 1f - soft(1.6f - 1.6f * abs(t - 3f))
        val e3 = shownOn(3, page, d)
        for (j in 0..2) {
            val q = clamp01((e3 - 0.5f - j * 0.07f) / 0.3f)
            numbers[RIPPLE_SIZE_KEYS[j]] = 30f + 230f * q
            numbers[RIPPLE_ALPHA_KEYS[j]] = clamp01((0.62f - abs(t - 3f)) / 0.3f) *
                if (q > 0f) 0.5f * (1f - q) else 0f
        }
        numbers["beam"] = soft(clamp01(1.25f - 1.5f * abs(t - 3f)))
        val doneFrac = if (page == 0) max(soft((d - 0.24f) / 0.42f), clamp01(t * 2.5f)) else 1f
        numbers["done"] = 500f + youX + (10f - youX) * (1f - doneFrac)
        for (i in PARALLAX_KEYS.indices) {
            mat(PARALLAX_KEYS[i]).setTranslate(-390f * t * PARALLAX_X[i], t * PARALLAX_Y[i])
        }
        val map = soft(clamp01(1.25f - 1.5f * abs(t - 4f)))
        numbers["po"] = if (map > 0f) 1f else 0f
        mat("paper").setScale(round3(0.3f + 0.7f * map), round3(0.55f + 0.45f * map), 1755f, 900f)
        val e4 = shownOn(4, page, d)
        numbers["route"] = 900f - 470f * soft((e4 - 0.74f) / 0.2f)
        numbers["top"] = clamp01((0.25f - abs(t - 4f)) / 0.18f)
        scaleTranslate("flag", 1f, 1700f, 494f, clamp01((0.22f - abs(t - 4f)) / 0.18f))
        mat("cloth").setTranslate(0f, 56f * (1f - soft((e4 - 0.92f) / 0.08f)))
        fillRope(pth("rope"), -40f, youX)
        fillRope(pth("deck"), 3f, youX)
        val ties = pth("ties")
        ties.reset()
        for (i in 1..13) {
            val x = 440f + i * 19.6f
            ties.moveTo(x, groundHeight(x, youX))
            ties.lineTo(x, groundHeight(x, youX) - 40f)
        }
    }

    private fun fillPeople(t: Float, p: Float, d: Float, page: Int, youX: Float) {
        val sw = sqrt(sin(PI * p.toDouble()).coerceAtLeast(0.0)).toFloat()
        val youStep = walkInto(youX / 10f, sw, "la", "lb", "ka", "kb")
        mat("you").setTranslate(youX, groundHeight(youX, youX) + 1.28f * youStep)
        val slope = (groundHeight(youX - 12f, youX) - groundHeight(youX + 12f, youX)) / 24f * 14f
        mat("lean").setRotate(sw * (4f + slope.coerceIn(-5f, 9f)), 0f, -26f)
        mat("arm").setRotate(keyframe(ARM_FRAMES, t) - 14f * sin(youX / 10f) * sw, 3f, -47f)
        numbers["phone"] = if (t < 0.2f || t > 1.7f) 1f else 0f
        mat("pole").setRotate(8f * sin(youX / 20f) * sw, 12f, -38f)
        val e2 = shownOn(2, page, d)
        val e3 = shownOn(3, page, d)
        val co = clamp01((0.32f - abs(t - 3f)) / 0.18f) * clamp01((e3 - 0.66f) / 0.12f)
        numbers["co"] = co
        mat("come").setTranslate(-70f * (1f - co), 0f)
        val met = if (page == 1) soft((d - 0.72f) / 0.24f) else 0f
        val go = if (page == 3) co else met
        val goOn = sqrt(sin(PI * go.toDouble()).coerceAtLeast(0.0)).toFloat()
        val aX = 292f + 170f * met
        val bX = 652f - 101f * met
        val stepA = walkInto(go * (if (page == 3) 70f else 170f) / 9.4f, goOn, "lA1", "lA2", "nA1", "nA2")
        val stepB = walkInto(go * (if (page == 3) 70f else 101f) / 9.4f + 1f, goOn, "lB1", "lB2", "nB1", "nB2")
        scaleTranslate("onA", 1.18f, aX, groundHeight(aX, youX) + 1.18f * stepA)
        scaleTranslate("onB", -1.18f, bX, groundHeight(bX, youX) + 1.18f * stepB, 1.18f)
        numbers["oa"] = clamp01((t - 0.62f) / 0.16f)
        val hopY = 434f - 9f * abs(sin(PI * 2.0 * clamp01((e2 - 0.72f) / 0.2f))).toFloat()
        scaleTranslate("hop", 1.1f, 832f, hopY)
        val hear = clamp01((e2 - 0.2f) / 0.3f) * clamp01((0.75f - e2) / 0.06f)
        val back = clamp01((e2 - 0.74f) / 0.2f)
        val calm = clamp01((0.62f - abs(t - 2f)) / 0.3f)
        for (j in 0..3) numbers[SEND_ARC_KEYS[j]] = calm * clamp01(hear * 4f - j)
        for (j in 0..2) numbers[REPLY_ARC_KEYS[j]] = calm * clamp01(back * 3f - j)
        val joy = clamp01((shownOn(4, page, d) - 0.88f) / 0.12f)
        mat("cheer").setTranslate(0f, -9f * abs(sin(PI * 2.0 * joy.toDouble())).toFloat())
        scaleTranslate("party", 0.15f + 1.05f * sqrt(joy), 1672f, 392f + 46f * joy * joy)
        numbers["paperO"] = clamp01((0.25f - abs(t - 4f)) / 0.18f) * clamp01(joy * 12f) * clamp01((1f - joy) / 0.35f)
    }

    private fun fillPhones(t: Float, d: Float, page: Int) {
        for (j in 0..4) {
            val e = shownOn(j, page, d)
            val keys = PHONE_KEYS[j]
            val k1 = soft((e - 0.33f) / 0.07f)
            val k2 = soft((e - 0.68f) / 0.07f)
            val fx = keyframe(FINGER_FRAMES[j], e, column = 1, columns = 3)
            val fy = keyframe(FINGER_FRAMES[j], e, column = 2, columns = 3)
            var on = 0f
            for (m in PRESS_IV[j].indices step 2) {
                on = max(on, clamp01((e - PRESS_IV[j][m]) / 0.03f) * clamp01((PRESS_IV[j][m + 1] - e) / 0.03f))
            }
            val fo = clamp01(e * 40f) * clamp01((352f - fy) / 28f) * clamp01((180f - fx) / 16f)
            scaleTranslate(keys.finger, 1.08f - 0.16f * on, fx, fy)
            numbers[keys.press] = on
            numbers[keys.fingerAlpha] = fo
            numbers[keys.haloSize] = 38f - 30f * on
            numbers[keys.haloAlpha] = 0.22f * fo
            numbers[keys.haloX] = fx + 6f + 12f * (1f - on)
            numbers[keys.haloY] = fy + 12f + 14f * (1f - on)
            numbers[keys.glint] = -70f + 170f * (t - j) + 60f * e
            numbers[keys.replay] = clamp01((e - 0.96f) / 0.04f)
            val slides = j == 1 || j == 4
            mat(keys.screen1).setTranslate(if (slides) 172f * (1f - k1) else 0f, 0f)
            mat(keys.screen2).setTranslate(if (slides) 172f * (1f - k2) else 0f, if (j == 3) 352f * (1f - k2) else 0f)
            numbers[keys.screen1Alpha] = if (slides) (if (k1 > 0f) 1f else 0f) else k1
            numbers[keys.screen2Alpha] = if (slides || j == 3) (if (k2 > 0f) 1f else 0f) else k2
            mat(keys.shift).setTranslate(0f, 34f * (1f - soft(1.3f - 2.6f * abs(t - j))))
        }
        val talkFrac = clamp01((shownOn(2, page, d) - 0.33f) / 0.35f)
        numbers["left"] = 144f * (1f - 0.55f * talkFrac)
        val seconds = (15f - 8f * talkFrac).roundToInt()
        if (seconds != lastSecs || secs.isEmpty()) {
            lastSecs = seconds
            secs = secondsLeft(seconds)
        }
        val sosFrac = clamp01((shownOn(3, page, d) - 0.16f) / 0.5f)
        numbers["fill"] = 72f * sosFrac
        numbers["fill2"] = 116f * sosFrac
        val e4 = shownOn(4, page, d)
        numbers["load"] = 136f * clamp01((e4 - 0.8f) / 0.15f)
        numbers["ready"] = if (e4 > 0.95f) 1f else 0f
        numbers["loading"] = if (e4 > 0.8f && e4 <= 0.95f) 1f else 0f
        numbers["dl"] = if (e4 > 0.8f) 0f else 1f
    }

    private fun walkInto(phase: Float, on: Float, l1: String, l2: String, k1: String, k2: String): Float {
        val h = 12f * (1f - on) + 28f * sin(phase) * on
        val c = cos(phase)
        mat(l1).setRotate(-h, 0f, -26f)
        mat(l2).setRotate(h, 0f, -26f)
        mat(k1).setRotate(on * (8f + 46f * max(0f, c)), 2f, -14f)
        mat(k2).setRotate(on * (8f + 46f * max(0f, -c)), 2f, -14f)
        return 26f * (COS_12 - cos(Math.toRadians(h.toDouble())).toFloat())
    }

    private fun fillRope(path: Path, offsetY: Float, youX: Float) {
        path.reset()
        for (i in 0..25) {
            val x = 440f + i * 11f
            val y = groundHeight(x.coerceIn(440.1f, 714.9f), youX) + offsetY
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
    }
}

/** The names of the open values of one phone. */
internal class PhoneKeys(index: Int) {
    val screen1Alpha = "o${index}1"
    val screen2Alpha = "o${index}2"
    val fingerAlpha = "fo$index"
    val press = "u$index"
    val replay = "rp$index"
    val glint = "gl$index"
    val haloSize = "hz$index"
    val haloAlpha = "hs$index"
    val haloX = "hx$index"
    val haloY = "hy$index"
    val screen1 = "s${index}1"
    val screen2 = "s${index}2"
    val finger = "f$index"
    val shift = "w$index"
}

private fun round3(value: Float) = (value * 1000f).roundToInt() / 1000f

internal fun hex(codes: String) = codes.split(' ').map { Color.parseColor("#$it") }.toIntArray()

private fun mix(a: Int, b: Int, part: Float): Int {
    fun channel(shift: Int) = lerp(a shr shift and 0xFF, b shr shift and 0xFF, part)
    return Color.rgb(channel(16), channel(8), channel(0))
}

/** Moves gently between frames. Each frame has [columns] numbers, and the first is its time. */
private fun keyframe(frames: FloatArray, t: Float, column: Int = 1, columns: Int = 2): Float {
    var frame = 0
    while (frame < frames.size - 2 * columns && frames[frame + columns] <= t) frame += columns
    val part = soft((t - frames[frame]) / (frames[frame + columns] - frames[frame]))
    val from = frames[frame + column]
    return from + (frames[frame + columns + column] - from) * part
}

internal fun groundHeight(x: Float, youX: Float): Float {
    if (x > 440f && x < 715f) {
        val u = (x - 440f) / 275f
        val w = (youX - 440f) / 275f
        val sag = if (w > 0f && w < 1f) {
            (
                26.0 * sin(PI * w.toDouble()).coerceAtLeast(0.0).pow(0.6) *
                    sin(PI * 0.5 * (if (u < w) u / w else (1f - u) / (1f - w)))
                ).toFloat()
        } else {
            0f
        }
        return 590f - 30f * u + 88f * u * (1f - u) + sag
    }
    var index = 0
    while (index < GROUND_X.size - 2 && GROUND_X[index + 1] < x) {
        index++
    }
    val dx = GROUND_X[index + 1] - GROUND_X[index]
    val u = (x - GROUND_X[index]) / dx
    if (x >= 1460f) return GROUND_Y[index] + (GROUND_Y[index + 1] - GROUND_Y[index]) * u
    val oneMinus = 1f - u
    return GROUND_Y[index] * (1f + 2f * u) * oneMinus * oneMinus + slopeAt(index) * dx * u * oneMinus * oneMinus +
        GROUND_Y[index + 1] * u * u * (3f - 2f * u) - slopeAt(index + 1) * dx * u * u * oneMinus
}

private fun slopeAt(index: Int): Float {
    val prev = (index - 1).coerceAtLeast(0)
    val next = (index + 1).coerceAtMost(GROUND_X.lastIndex)
    return if ((GROUND_Y[index] - GROUND_Y[prev]) * (GROUND_Y[next] - GROUND_Y[index]) <= 0f) {
        0f
    } else {
        (GROUND_Y[next] - GROUND_Y[prev]) / (GROUND_X[next] - GROUND_X[prev])
    }
}

private val COS_12 = cos(Math.toRadians(12.0)).toFloat()
private val YOU_STOPS = floatArrayOf(134f, 508f, 922f, 1288f, 1670f)
private val SKY_AND_LAND_COLORS = listOf("b0", "b1", "b2", "b3", "r0", "r1", "r2")
private val PAPER_COLORS = listOf("pa", "pb", "pc", "pt", "pg", "pw", "pe")
private val UI_COLORS = listOf("zg", "zc", "zi", "zq", "zt", "zk", "zo", "zl")
private val SUN_KEYS = listOf("sx", "sy", "sr")
private val RIPPLE_SIZE_KEYS = listOf("h0", "h1", "h2")
private val RIPPLE_ALPHA_KEYS = listOf("ho0", "ho1", "ho2")
private val SEND_ARC_KEYS = listOf("a0", "a1", "a2", "a3")
private val REPLY_ARC_KEYS = listOf("c0", "c1", "c2")
private val PARALLAX_KEYS = listOf("cam", "p0", "p1", "p2", "near", "wipe")
private val PARALLAX_X = floatArrayOf(1f, 0.12f, 0.24f, 0.42f, 1.3f, 1.75f)
private val PARALLAX_Y = floatArrayOf(0f, 6f, 14f, 24f, 0f, 0f)
private val PHONE_KEYS = Array(5) { PhoneKeys(it) }
private val LIGHT_PAL = arrayOf(
    hex("CFE6E6 DEECDF EFECD2 FBE2B8 A3C3BE 76A797 4F8B71 2F6B4E 14352A FFF7DF"),
    hex("9DD3D8 B3DDDA CAE7DC E3F1DC 8CC0BC 5FA193 3B8070 28604A 11322A FFFBEA"),
    hex("F6C36C F8CF86 FADCA2 FCE9C0 E2AC66 B98E58 7C7E50 3E5B3F 1A3325 FFF6D8"),
    hex("13223A 192C47 213955 2C4963 2B465C 21394D 192D40 12283A 091521 F4ECCB"),
    hex("E6D2E8 F0D8DF F9E0D0 FEECCB CBB6D8 A5A5CE 7A94B8 48708A 173A3C FFFBEC"),
)
private val DARK_PAL = arrayOf(
    hex("12343A 1B454A 2B5955 6B7A5C 2C5C5C 1F4B49 183F39 143A2E 0A211B F3E3B8"),
    hex("0F3A4C 164A5B 205C69 357476 22616A 184F56 124046 103A33 08221F E9EED6"),
    hex("2C1F38 4A2E46 76464D AE6E50 7A4A52 563848 3B2C3C 26382A 101F17 F6CF86"),
    LIGHT_PAL[3],
    hex("2C234A 45315F 6C4870 A2707E 5B4577 43406F 333C62 24405A 0D2527 F9DDC0"),
)
private val LIGHT_MID = arrayOf(
    null,
    null,
    hex("7D5F92 AA7795 D4938C F0BE92 8E6A8C 66587C 474C63"),
    hex("57548C 8873A6 BC93B2 E8BDB4 7E74A6 5D6696 47587E"),
)
private val DARK_MID = arrayOf(
    null,
    null,
    hex("2E2440 45304F 684459 8C5C58 4B3750 382F49 2A2C3C"),
    hex("1F2345 2F2F55 4C4268 73597A 3B3A66 2E3458 25304A"),
)
private val PAPER_LIGHT = hex("FFF8E4 EADDBA B79F63 18382A BBD9A6 7DB6CF FFFFFF")
private val PAPER_DARK = hex("5B6B8C 46557A 9DB0D0 F7EED3 4F7A74 7FB3CC 8FA0C2")
private val UI_LIGHT = hex("F5EFDD FFFEFA 18382A 4C6055 CFEAD6 18382A FBF6E7 7F5FC0")
private val UI_DARK = hex("16271F 21382D F1EBD9 B9C9BC 2D4F3F 8CC4A0 14271D D9C6F7")
private val SUN_K = floatArrayOf(
    0f, 292f, 420f, 36f, 1f, 300f, 372f, 30f, 2f, 84f, 408f, 54f,
    2.55f, 60f, 640f, 58f, 3.3f, 195f, 660f, 76f, 4f, 195f, 430f, 78f,
)
private val MOON_K = floatArrayOf(2.4f, 600f, 3f, 366f, 3.5f, 330f, 4f, 330f)
private val ARM_FRAMES = floatArrayOf(
    0f, 0f, .2f, 205f, .42f, 66f, 1.6f, 66f, 1.85f, -6f,
    2.4f, 0f, 2.9f, -34f, 3.3f, -34f, 3.9f, -8f, 4f, -8f,
)
private val GROUND_X = floatArrayOf(
    -400f, -150f, 104f, 260f, 390f, 440f, 715f, 790f, 882f, 1000f, 1110f, 1170f,
    1250f, 1310f, 1345f, 1372f, 1398f, 1425f, 1460f, 1527f, 1583f, 1670f, 1715f, 1761f, 1820f, 1880f, 2400f,
)
private val GROUND_Y = floatArrayOf(
    660f, 654f, 636f, 612f, 596f, 590f, 560f, 572f, 592f, 602f, 594f, 588f,
    580f, 568f, 545f, 474f, 452f, 478f, 560f, 548f, 506f, 452f, 512f, 528f, 590f, 660f, 800f,
)
private val FINGER_FRAMES = arrayOf(
    floatArrayOf(
        0f, 130f, 330f, .1f, 142f, 246f, .3f, 142f, 246f, .42f, 150f, 380f,
        .66f, 150f, 380f, .76f, 142f, 270f, 1f, 142f, 270f,
    ),
    floatArrayOf(
        0f, 90f, 380f, .12f, 57f, 322f, .3f, 57f, 322f, .42f, 146f, 232f,
        .62f, 146f, 232f, .74f, 130f, 390f, 1f, 130f, 390f,
    ),
    floatArrayOf(0f, 110f, 390f, .12f, 86f, 322f, .7f, 86f, 322f, .8f, 112f, 390f, 1f, 112f, 390f),
    floatArrayOf(0f, 100f, 120f, .12f, 149f, 46f, .66f, 149f, 46f, .78f, 190f, 120f, 1f, 200f, 130f),
    floatArrayOf(
        0f, 100f, 390f, .1f, 146f, 256f, .26f, 146f, 256f, .42f, 144f, 272f,
        .6f, 144f, 272f, .7f, 144f, 280f, .8f, 144f, 280f, .9f, 130f, 390f, 1f, 130f, 390f,
    ),
)
private val PRESS_IV = arrayOf(
    floatArrayOf(.2f, .3f, .84f, .94f),
    floatArrayOf(.2f, .3f, .54f, .62f),
    floatArrayOf(.16f, .7f),
    floatArrayOf(.16f, .68f),
    floatArrayOf(.17f, .26f, .5f, .6f, .74f, .8f),
)
