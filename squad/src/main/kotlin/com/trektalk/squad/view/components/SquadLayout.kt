package com.trektalk.squad.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.LocalTabRoom
import com.trektalk.design.components.aboveTabs
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.panelWidth
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalDeckColors

/** From here on, things that stand side by side go below each other. */
@Composable
internal fun isTextLarge(): Boolean = LocalDensity.current.fontScale >= 1.3f

/** Room for the SOS button, which is never made smaller. */
private val HeaderLeast = 92.dp

/** In a low window the deck may take more than half, because its keys are never made smaller. */
private val DeckLeast = 280.dp

/**
 * The header on top, the [deck] with the keys at the bottom and [body] between them. In a wide window, header and deck
 * stand beside the body instead. Each of them has only one place in here: if the SOS button moved to another place
 * while it is held, the SOS would stop.
 */
@Composable
internal fun SquadLayout(
    header: @Composable () -> Unit,
    body: @Composable () -> Unit,
    deck: @Composable () -> Unit,
) {
    // Measured before the keyboard takes its part, or opening it would move everything to the side.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val isBeside = isPanelBeside(maxWidth, maxHeight)
        val tabs = LocalTabRoom.current
        val keyboard = WindowInsets.ime
        Layout(
            contents = listOf(
                { Part(-1f, header) },
                { Part(0f, body) },
                { Part(1f, deck) },
                { Box(Modifier.background(LocalDeckColors.current.line)) },
            ),
            modifier = Modifier.fillMaxSize().imePadding().then(if (isBeside) Modifier.aboveTabs() else Modifier),
        ) { (headers, bodies, decks, lines), limits ->
            val width = limits.maxWidth
            val height = limits.maxHeight
            val headerLeast = HeaderLeast.roundToPx()
            val side = if (isBeside) panelWidth(width.toDp()).roundToPx().coerceAtMost(width) else width
            val free = (height - headerLeast).coerceAtLeast(0)
            val deckMost = if (isBeside) {
                free
            } else {
                // The deck goes on behind the tabs. That part of it cannot be used, so it does not count.
                val behindTabs = (tabs.getBottom(this) - keyboard.getBottom(this)).coerceIn(0, height)
                (maxOf((height - behindTabs) / 2, DeckLeast.roundToPx()) + behindTabs).coerceAtMost(free)
            }
            val deckPart = decks.first().measure(Constraints(side, side, 0, deckMost))
            val rest = height - deckPart.height
            if (isBeside) {
                val line = Line.strong.roundToPx()
                val headerPart = headers.first().measure(Constraints(side, side, 0, rest))
                val bodyPart = bodies.first().measure(Constraints.fixed((width - side - line).coerceAtLeast(0), height))
                val divider = lines.first().measure(Constraints.fixed(line, height))
                layout(width, height) {
                    bodyPart.placeRelative(0, 0)
                    divider.placeRelative(width - side - line, 0)
                    deckPart.placeRelative(width - side, rest)
                    headerPart.placeRelative(width - side, 0)
                }
            } else {
                val headerMost = maxOf(headerLeast, rest / 2).coerceAtMost(height)
                val headerPart = headers.first().measure(Constraints(width, width, 0, headerMost))
                val bodyHeight = (rest - headerPart.height).coerceAtLeast(0)
                val bodyPart = bodies.first().measure(Constraints.fixed(width, bodyHeight))
                layout(width, height) {
                    bodyPart.placeRelative(0, headerPart.height)
                    deckPart.placeRelative(0, rest)
                    // Last, so that nothing can ever be drawn over the SOS button.
                    headerPart.placeRelative(0, 0, zIndex = 1f)
                }
            }
        }
    }
}

/** Screen readers finish one part before they go to the next, also when the parts stand side by side. */
@Composable
private fun Part(order: Float, content: @Composable () -> Unit) = Box(
    Modifier.semantics {
        isTraversalGroup = true
        traversalIndex = order
    },
    propagateMinConstraints = true,
) { content() }
