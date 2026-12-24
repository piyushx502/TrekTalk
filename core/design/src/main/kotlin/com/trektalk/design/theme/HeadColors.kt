package com.trektalk.design.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

private val PageColors.isDark: Boolean get() = ground.luminance() < 0.5f

/** The card at the top of a page is dark green in light and in dark mode. */
val PageColors.head: Color get() = if (isDark) tile else key
val PageColors.onHead: Color get() = if (isDark) content else onKey

/** Less than this could not be read well enough. */
val PageColors.quietOnHead: Color get() = onHead.copy(alpha = 0.8f)
