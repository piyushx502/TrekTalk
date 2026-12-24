package com.trektalk.design.theme

import androidx.compose.ui.unit.dp

/** Distances between things. The edge of a screen is [l]. */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

/** Heights of what is touched, large enough for gloves. */
object TouchSize {
    /** Nothing that can be touched is smaller. */
    val least = 48.dp
    val button = 56.dp
    val mainButton = 72.dp

    /** How wide the SOS button is. Everything that must not cover it needs this too. */
    val sos = 104.dp
    val sosHeight = 56.dp
}

/** Wider than this, lines are hard to read and buttons hard to reach. */
object MaxWidth {
    val action = 560.dp
    val text = 600.dp
    val list = 720.dp
}

/** Thickness of lines. */
object Line {
    val rule = 1.dp
    val border = 1.dp
    val key = 1.5.dp
    val strong = 2.dp
}
