package com.trektalk.app.tutorial

import android.graphics.Matrix
import android.opengl.Matrix as Space
import kotlin.math.*

private const val DISTANCE = 1000f
private const val CENTER_X = 195f
private const val CENTER_Y = 440f

// How far the camera pulls back and turns between two stops.
private val PullBack = floatArrayOf(-64f, -70f, -50f, -68f)
private val LookDown = floatArrayOf(2.4f, 2.6f, 1.2f, 3.4f)
private val LookAside = floatArrayOf(-9f, -11f, -6.8f, -9.5f)

/** Turns flat layers at any depth, and the phones in front of them, into places on the 390 x 844 picture. */
class TutorialCamera {
    private var moment = Moment(0f, 0f, 0, false)
    private val view = FloatArray(16)

    /** [sway] goes slowly from -1 to 1 and back while a page rests. */
    fun update(moment: Moment, sway: Float = 0f) {
        this.moment = moment
        val stop = moment.place.toInt().coerceAtMost(3)
        val away = farFromStop(moment.place - stop)
        Space.setIdentityM(view, 0)
        view[8] = -CENTER_X / DISTANCE
        view[9] = -CENTER_Y / DISTANCE
        view[11] = -1f / DISTANCE
        view[12] = CENTER_X
        view[13] = CENTER_Y
        turn(view, down = -3f * moment.tiltY)
        turn(view, aside = 5f * moment.tiltX)
        turn(view, aside = sway * if (sway >= 0f) 1.8f else 1.6f)
        turn(view, down = sway * if (sway >= 0f) -0.5f else -0.4f)
        Space.translateM(view, 0, 0f, 0f, PullBack[stop] * away)
        turn(view, down = LookDown[stop] * away)
        turn(view, aside = LookAside[stop] * away)
    }

    fun layer(depth: Float): Matrix = flat(layerSpace(depth), 0f)

    /** A level of phone [index]: 0 is its face, below 0 its body, above 0 what floats over it. */
    fun phone(index: Int, level: Float, isSmall: Boolean = false): Matrix {
        val breath = if (moment.page == index) sin(PI.toFloat() * moment.shown).pow(2) else 0f
        val space = layerSpace(50f)
        Space.translateM(space, 0, STAGE_WIDTH * (index - moment.place) + 283f, 487f, 14f * breath)
        if (isSmall) Space.translateM(space, 0, 28f, 32f, 0f)
        turn(space, aside = (11f + (moment.place - index) * 38f + 1.2f * breath).coerceIn(-48f, 58f))
        turn(space, down = 1f + 0.6f * breath)
        if (isSmall) Space.scaleM(space, 0, 0.7f, 0.7f, 0.7f)
        Space.translateM(space, 0, -93f, -183f, 0f)
        return flat(space, level)
    }

    private fun turn(space: FloatArray, down: Float = 0f, aside: Float = 0f) {
        Space.rotateM(space, 0, down, 1f, 0f, 0f)
        Space.rotateM(space, 0, aside, 0f, 1f, 0f)
    }

    /** Far layers are made larger, so that at a stop each one looks as it was drawn. */
    private fun layerSpace(depth: Float): FloatArray {
        val space = view.copyOf()
        val scale = (DISTANCE - depth) / DISTANCE
        Space.translateM(space, 0, 0f, 0f, depth)
        Space.scaleM(space, 0, scale, scale, 1f)
        Space.translateM(space, 0, -CENTER_X, -CENTER_Y, 0f)
        return space
    }

    /** The plane at [level] in this space, seen on the picture. */
    private fun flat(m: FloatArray, level: Float): Matrix {
        val x = m[8] * level + m[12]
        val y = m[9] * level + m[13]
        val depth = m[11] * level + m[15]
        val values = floatArrayOf(m[0], m[4], x, m[1], m[5], y, m[3], m[7], depth)
        return Matrix().apply { setValues(FloatArray(9) { values[it] / depth }) }
    }

    /** 0 at a stop and 1 halfway to the next one, with a soft start and end. */
    private fun farFromStop(part: Float): Float {
        val near = 1f - abs(2f * part - 1f)
        return when {
            near < 0.25f -> 8f / 3f * near * near
            near > 0.75f -> 1f - 8f / 3f * (1f - near) * (1f - near)
            else -> 4f / 3f * near - 1f / 6f
        }
    }
}
