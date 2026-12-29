package com.trektalk.design.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** The time of day in a drawing of ridges. */
enum class RidgeSky {
    Day,
    Evening,
    Night,
    ;

    companion object {
        /** What the sky looks like at this [hour], from 0 to 23. */
        fun at(hour: Int): RidgeSky = when (hour) {
            in 5..16 -> Day
            in 17..19 -> Evening
            else -> Night
        }
    }
}

/**
 * The colours of a drawing of ridges. The [ridges] go from the farthest to the nearest. The [line] of a climb is seen
 * on
 * its mountain, and a [figure] on the sky and on every ridge that is far away.
 */
@Immutable
data class RidgeColors(val sky: Color, val sun: Color, val ridges: List<Color>, val line: Color, val figure: Color)

private val LightNear = listOf(
    Color(0xFFCFEAD6), Color(0xFFA9D9B6), Color(0xFF3F8A5F), Color(0xFF357552), Color(0xFF2F6049), Color(0xFF18382A),
)

private val DarkNear = listOf(
    Color(0xFF2D4F3F), Color(0xFF2F5C49), Color(0xFF2A5241), Color(0xFF21402F), Color(0xFF193226), Color(0xFF0D1E16),
)

internal val LightDaySky = RidgeColors(
    Color(0xFFCFE0E8), Color(0xFFFBF6E7), listOf(Color(0xFFE0D8EA), Color(0xFFDCDFD0)) + LightNear, Color(0xFFFBF6E7),
    Color(0xFF18382A),
)

internal val LightEveningSky = RidgeColors(
    Color(0xFFF2D5C8), Color(0xFFFBF6E7), listOf(Color(0xFFE0D8EA), Color(0xFFCFE0E8)) + LightNear, Color(0xFFFBF6E7),
    Color(0xFF18382A),
)

internal val NightSky = RidgeColors(
    Color(0xFF463D54), Color(0xFFDDD4B8), listOf(Color(0xFF544A66), Color(0xFF2B4854)) + DarkNear, Color(0xFFA9DDB8),
    Color(0xFFA9DDB8),
)

internal val DarkDaySky = RidgeColors(
    Color(0xFF2B4854), Color(0xFFDDD4B8), listOf(Color(0xFF3A5A66), Color(0xFF32514F)) + DarkNear, Color(0xFFA9DDB8),
    Color(0xFFA9DDB8),
)

internal val DarkEveningSky = RidgeColors(
    Color(0xFF5E4036), Color(0xFFDDD4B8), listOf(Color(0xFF5A4450), Color(0xFF3E4650)) + DarkNear, Color(0xFFA9DDB8),
    Color(0xFFA9DDB8),
)

/** Without a [sky], the drawing belongs to no moment: it is evening on a light page and night on a dark one. */
fun PageColors.ridges(
    sky: RidgeSky = if (isDark) RidgeSky.Night else RidgeSky.Evening,
): RidgeColors = when (sky) {
    RidgeSky.Day -> if (isDark) DarkDaySky else LightDaySky
    RidgeSky.Evening -> if (isDark) DarkEveningSky else LightEveningSky
    RidgeSky.Night -> NightSky
}
