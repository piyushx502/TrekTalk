package com.trektalk.trek.view.components

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString

/** The number of the [figure] gets the [style] of figures. For screen readers, the [text] stays one sentence. */
internal fun largeFigure(text: String, figure: String, style: TextStyle) = buildAnnotatedString {
    append(text)
    val start = text.indexOf(figure)
    if (start >= 0) addStyle(style.toSpanStyle(), start, start + figure.substringBefore(' ').length)
}
