package com.trektalk.design.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.trektalk.design.R

/** One file holds every width and weight. [width] is in percent of the normal one. */
@OptIn(ExperimentalTextApi::class)
private fun anek(weight: Int, width: Float) = FontFamily(
    Font(
        R.font.anek_latin, FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
    ),
)

/** Every digit gets the same width, so that a running number does not jump. */
const val EQUAL_DIGITS = "tnum"

/** Narrow, so that a distance fits beside a time. The larger a number is, the narrower. */
private fun figures(size: Int, line: Int, width: Float) = TextStyle(
    fontFamily = anek(FIGURE_WEIGHT, width), fontWeight = FontWeight(FIGURE_WEIGHT), fontSize = size.sp,
    lineHeight = line.sp, fontFeatureSettings = EQUAL_DIGITS,
)

private fun words(size: Int, line: Int, weight: Int = 450) = TextStyle(
    fontFamily = anek(weight, width = 100f), fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp,
)

private const val FIGURE_WEIGHT = 620
private const val TITLE_WEIGHT = 680

/**
 * Display and headline are for numbers and the names of screens, title and label for names and keys, body for texts.
 * Nothing is smaller than 14, because the app is read in the sun and while walking.
 */
internal val TrekTalkTypography = Typography(
    displayLarge = figures(76, 76, width = 78f),
    displayMedium = figures(52, 54, width = 80f),
    displaySmall = figures(38, 42, width = 84f),
    headlineLarge = figures(34, 38, width = 86f),
    headlineMedium = words(30, 36, TITLE_WEIGHT),
    headlineSmall = figures(26, 30, width = 88f),
    titleLarge = words(22, 28, TITLE_WEIGHT),
    titleMedium = words(19, 25, TITLE_WEIGHT),
    titleSmall = words(17, 23, TITLE_WEIGHT),
    bodyLarge = words(17, 24),
    bodyMedium = words(16, 22),
    bodySmall = words(15, 20),
    labelLarge = words(18, 22, TITLE_WEIGHT),
    labelMedium = words(15, 20, TITLE_WEIGHT),
    labelSmall = words(14, 18, TITLE_WEIGHT),
)
