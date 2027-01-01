package com.trektalk.app.tutorial

import android.graphics.*

/** A moment of the tutorial. The same moment always looks the same. */
data class Moment(
    val place: Float,
    val shown: Float,
    val page: Int,
    val isDark: Boolean,
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
)

/** What a drawing leaves open, by the name that stands in `{{ }}` in its file. */
interface SceneValues {
    fun number(name: String): Float
    fun color(name: String): Int
    fun matrix(name: String): Matrix
    fun path(name: String): Path
    fun text(name: String): String
}

internal fun clamp01(x: Float): Float = x.coerceIn(0f, 1f)

internal fun soft(x: Float): Float {
    val clamped = clamp01(x)
    return clamped * clamped * (3f - 2f * clamped)
}
