package com.trektalk.design.components

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeMeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.Space

/** Talk rises above the other tabs, so the lowest button of a page stays this far away from it. */
private val AboveTabs = 9.dp

/**
 * What the phone and the tabs keep at each edge. [bottom] also has the keyboard, and always some room. [bar] is what a
 * red SOS bar takes from the height of the page.
 */
data class PageEdges(val top: Int, val start: Int, val end: Int, val tabs: Int, val bottom: Int, val bar: Int)

/** Measured and not only read, because the frame of the app may have used a part of them already. */
@OptIn(ExperimentalLayoutApi::class)
fun SubcomposeMeasureScope.pageEdges(slot: Any): PageEdges {
    val (sides, below) = subcompose(slot) {
        val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        val behindTabs = LocalTabRoom.current
        Edge(bars.only(WindowInsetsSides.Top))
        Edge(bars.only(WindowInsetsSides.Start))
        Edge(bars.only(WindowInsetsSides.Horizontal))
        Edge(behindTabs)
        // The keyboard at once and not step by step, because everything would be measured in every frame.
        val aboveTabs = behindTabs.add(WindowInsets(bottom = AboveTabs))
        Edge(aboveTabs.union(WindowInsets.imeAnimationTarget).union(WindowInsets(bottom = Space.l)))
        // Not an edge: the page begins below the bar already, so nothing of it would be left to measure.
        Spacer(Modifier.height(LocalBarHeight.current))
    }.map { it.measure(Constraints()) }.chunked(3)
    val (top, start, both) = sides
    val (tabs, bottom, bar) = below
    // The end cannot be asked for alone. The app gives back the room of the tabs at the start, which would count too.
    val end = both.width - start.width
    return PageEdges(top.height, start.width, end, tabs.height, bottom.height, bar.height)
}

@Composable
private fun Edge(insets: WindowInsets) = Spacer(Modifier.windowInsetsPadding(insets))

/**
 * The SOS [button] of a page, and where it goes. In a wide window something [side] pixels wide stands beside the map,
 * with what the phone keeps at that edge. Otherwise [side] is 0. The button is at the top of the map, which ends at
 * [mapEnd].
 */
class SosPlace(val button: Placeable, val start: Int, val top: Int, val side: Int, val mapEnd: Int) {
    val isBeside: Boolean get() = side > 0
    val bottom: Int get() = top + button.height
}

/**
 * Every page with the SOS button at the top of a map asks here, so it is always at the same place. It depends only on
 * the window, on the [edges], and on the size of the button itself. A red bar moves it only down.
 */
fun SubcomposeMeasureScope.placeSos(
    slot: Any, limits: Constraints, edges: PageEdges, sosButton: @Composable (Modifier) -> Unit,
): SosPlace {
    val width = limits.maxWidth
    val height = limits.maxHeight
    val side = if (isPanelBeside(width.toDp(), (height - edges.top + edges.bar).toDp())) {
        (panelWidth((width - edges.end).toDp()).roundToPx() + edges.end).coerceAtMost(width)
    } else {
        0
    }
    val mapEnd = width - if (side > 0) side else edges.end
    val button = subcompose(slot) { SosOnPage { sosButton(Modifier) } }.first()
        .measure(Constraints(maxWidth = mapEnd.coerceAtLeast(0), maxHeight = height))
    val edge = Space.l.roundToPx()
    return SosPlace(
        button, start = (mapEnd - edge - button.width).coerceAtLeast(0),
        top = (edges.top + edge).coerceAtMost(height - button.height), side, mapEnd,
    )
}
