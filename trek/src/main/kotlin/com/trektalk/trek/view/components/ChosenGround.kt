package com.trektalk.trek.view.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import com.trektalk.design.components.FlowMark
import com.trektalk.design.components.flowMark
import com.trektalk.design.components.markPlace
import com.trektalk.design.components.rememberFlowMark
import com.trektalk.design.theme.LocalPageColors

/** The grounds of several choices, and the mark of the chosen one, which flows over them. */
internal class ChoiceGrounds(val mark: FlowMark) {
    val places = mutableStateMapOf<Any, Rect>()

    /** For each choice. */
    fun place(key: Any): Modifier = Modifier
        .onGloballyPositioned { places[key] = Rect(it.positionInParent(), it.size.toSize()) }
        .markPlace(mark, key)
}

@Composable
internal fun rememberChoiceGrounds(): ChoiceGrounds {
    val mark = rememberFlowMark()
    return remember(mark) { ChoiceGrounds(mark) }
}

/** For what holds the choices. */
@Composable
internal fun Modifier.choiceGrounds(grounds: ChoiceGrounds, chosen: Any, radius: Dp): Modifier {
    val page = LocalPageColors.current
    return drawBehind {
        for (place in grounds.places.values) {
            drawRoundRect(page.card, place.topLeft, place.size, CornerRadius(radius.toPx()))
        }
    }.flowMark(grounds.mark, chosen, page.tile, radius)
}
