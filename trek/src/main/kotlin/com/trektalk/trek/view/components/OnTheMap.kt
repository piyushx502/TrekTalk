package com.trektalk.trek.view.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.SosCorner
import com.trektalk.design.theme.Space

/** The name and the credits of the map are at its bottom start. */
private val Credits = 28.dp

/**
 * What lies on the map: two [keys] at the top end, and a [card] at the top start. Neither ever gets under the corner
 * with the SOS button. On a map that is too low for keys above the corner they stand in a row beside it, and an open
 * card takes their place.
 */
@Composable
internal fun OnTheMap(
    keys: @Composable () -> Unit, card: @Composable () -> Unit, modifier: Modifier = Modifier,
    name: @Composable () -> Unit = {},
) = Layout(listOf(keys, card, name), modifier) { (keyParts, cards, names), limits ->
    val width = limits.maxWidth
    val height = limits.maxHeight
    val edge = Space.m.roundToPx()
    val gap = Space.s.roundToPx()
    val corner = SosCorner.width.roundToPx()
    val aboveCorner = height - SosCorner.height.roundToPx() - edge

    val placedKeys = keyParts.map { it.measure(limits.copy(minWidth = 0, minHeight = 0)) }
    val gaps = if (placedKeys.size > 1) gap * (placedKeys.size - 1) else 0
    val keyWidth = placedKeys.maxOfOrNull { it.width } ?: 0
    val isColumn = edge + placedKeys.sumOf { it.height } + gaps <= aboveCorner
    val rowEnd = if (edge + (placedKeys.maxOfOrNull { it.height } ?: 0) <= aboveCorner) edge else corner

    val placedCard = cards.firstOrNull()?.let { card ->
        val most = (width - 2 * edge - if (isColumn) keyWidth + edge else 0).coerceAtLeast(0)
        val freeAbove = (aboveCorner - edge).coerceAtLeast(0)
        if (card.minIntrinsicHeight(most) <= freeAbove) {
            card.measure(Constraints(maxWidth = most, maxHeight = freeAbove))
        } else {
            val beside = minOf(most, width - edge - corner).coerceAtLeast(0)
            val high = (height - edge - Credits.roundToPx()).coerceAtLeast(0)
            card.measure(Constraints(maxWidth = beside, maxHeight = high))
        }
    }
    // The card takes the place of the name while it is open.
    val placedName = names.firstOrNull()?.takeIf { placedCard == null }?.let { part ->
        val besideKeys = if (isColumn) edge + keyWidth else rowEnd + placedKeys.sumOf { it.width } + gaps
        part.measure(Constraints(maxWidth = (width - 2 * edge - besideKeys).coerceAtLeast(0), maxHeight = height))
    }
    layout(width, height) {
        placedName?.placeRelative(edge, edge)
        if (isColumn) {
            var y = edge
            for (key in placedKeys) {
                key.placeRelative(width - edge - key.width, y)
                y += key.height + gap
            }
        } else if (placedCard == null) {
            var x = (width - rowEnd - placedKeys.sumOf { it.width } - gaps).coerceAtLeast(edge)
            for (key in placedKeys) {
                key.placeRelative(x, edge)
                x += key.width + gap
            }
        }
        placedCard?.placeRelative(edge, edge)
    }
}
