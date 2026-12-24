package com.trektalk.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize

/** The raised corner of the deck, in which the SOS button lies. Nothing can ever be behind it. */
val SosCorner = DpSize(TouchSize.sos + 40.dp, TouchSize.sosHeight + 16.dp)

/** The figures above the map never push it out of sight. */
private val MapLeast = SosCorner.height + 56.dp

/**
 * A map with the deck below it, or beside it in a wide window. The [readout] above the map is only to be read. The
 * [panel] and its [actions] stand on the deck. What is too long scrolls, but the actions always stay in sight. The
 * [corner] is raised above the deck, over the map, and is drawn last.
 *
 * There is only one place for each part in here, so turning or folding the phone never makes a second map or a second
 * SOS button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapAndPanel(
    map: @Composable () -> Unit,
    panel: @Composable ColumnScope.() -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    readout: (@Composable ColumnScope.() -> Unit)? = null,
    corner: (@Composable () -> Unit)? = null,
) {
    // Measured before the keyboard takes its part, or opening it would move the panel to the other side.
    BoxWithConstraints(modifier.fillMaxSize()) {
        val isBeside = isPanelBeside(maxWidth, maxHeight)
        val tabs = LocalTabRoom.current
        val keyboard = WindowInsets.imeAnimationTarget
        Layout(
            contents = listOf(
                map,
                { if (readout != null) Readout(readout) },
                { DeckPanel(panel, actions) },
                { if (corner != null) RaisedCorner(isRaised = !isBeside, corner) },
            ),
            // At once and not step by step with the keyboard, because the map would be resized in every frame.
            modifier = Modifier.fillMaxSize().windowInsetsPadding(keyboard)
                // Beside the deck, the SOS button stands at the bottom of the map. The tabs must not cover it.
                .then(if (isBeside) Modifier.aboveTabs() else Modifier),
        ) { (maps, readouts, decks, corners), limits ->
            val width = limits.maxWidth
            val height = limits.maxHeight
            val placedCorner = corners.firstOrNull()?.measure(
                Constraints.fixed(
                    SosCorner.width.roundToPx().coerceAtMost(width),
                    SosCorner.height.roundToPx().coerceAtMost(height),
                ),
            )
            if (isBeside) {
                val side = panelWidth(width.toDp()).roundToPx().coerceAtMost(width)
                val (text, deck) = measureSide(readouts, decks, side, height)
                val placedMap = maps.first().measure(Constraints.fixed((width - side).coerceAtLeast(0), height))
                layout(width, height) {
                    placedMap.placeRelative(0, 0)
                    text?.placeRelative(width - side, 0)
                    deck.placeRelative(width - side, height - deck.height)
                    placedCorner?.placeRelative(width - side - placedCorner.width, height - placedCorner.height)
                }
            } else {
                // The deck goes on behind the tabs. That part of it cannot be used, so it does not count.
                val behindTabs = (tabs.getBottom(this) - keyboard.getBottom(this)).coerceIn(0, height)
                val most = panelMaxHeight((height - behindTabs).toDp()).roundToPx() + behindTabs
                val deck = decks.first().measure(Constraints(width, width, 0, most))
                val free = (height - deck.height - MapLeast.roundToPx()).coerceAtLeast(0)
                val text = readouts.firstOrNull()?.measure(Constraints(width, width, 0, free))
                val top = text?.height ?: 0
                val deckTop = height - deck.height
                val placedMap = maps.first().measure(Constraints.fixed(width, (deckTop - top).coerceAtLeast(0)))
                layout(width, height) {
                    placedMap.placeRelative(0, top)
                    text?.placeRelative(0, 0)
                    deck.placeRelative(0, deckTop)
                    // It lies over the line at the top of the deck, so that both are one piece. A line can end within
                    // a pixel, so it covers one more. Otherwise a thin seam would stay.
                    placedCorner?.let {
                        it.placeRelative(width - it.width, deckTop - it.height + Line.strong.roundToPx() + 1)
                    }
                }
            }
        }
    }
}

/** With figures above it, the deck is as high as it needs to be. Otherwise it fills the whole side. */
private fun measureSide(
    readouts: List<Measurable>, decks: List<Measurable>, width: Int, height: Int,
): Pair<Placeable?, Placeable> {
    val readout = readouts.firstOrNull() ?: return null to decks.first().measure(Constraints.fixed(width, height))
    val deck = decks.first().measure(Constraints(width, width, 0, height * 3 / 5))
    return readout.measure(Constraints.fixed(width, height - deck.height)) to deck
}

@Composable
private fun Readout(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
        .scrollsVisibly(MaterialTheme.colorScheme.outline)
        .padding(horizontal = Space.l, vertical = Space.m),
    Arrangement.spacedBy(Space.m), content = content,
)

@Composable
private fun DeckPanel(panel: @Composable ColumnScope.() -> Unit, actions: @Composable ColumnScope.() -> Unit) = Deck {
    Column(
        Modifier.weight(1f, fill = false).scrollsVisibly(LocalDeckColors.current.quietContent)
            .noSpaceIfEmpty(Space.m).padding(start = Space.l, end = Space.l, top = Space.m),
        Arrangement.spacedBy(Space.m), content = panel,
    )
    Column(
        Modifier.fillMaxWidth().padding(start = Space.l, end = Space.l, top = Space.m, bottom = Space.l),
        Arrangement.spacedBy(Space.m), content = actions,
    )
}

/** Otherwise a panel with nothing in it would leave its [space] above the actions. */
private fun Modifier.noSpaceIfEmpty(space: Dp) = layout { measurable, limits ->
    val placed = measurable.measure(limits)
    val height = if (placed.height <= space.roundToPx()) 0 else placed.height
    layout(placed.width, height) { if (height > 0) placed.placeRelative(0, 0) }
}

/**
 * The ground of everything that is touched. A line shows where it begins. It goes on behind the floating tabs, and its
 * content stays above them, unless it is not at the bottom of the screen.
 */
@Composable
fun Deck(modifier: Modifier = Modifier, isAtBottom: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val deck = LocalDeckColors.current
    CompositionLocalProvider(LocalContentColor provides deck.content) {
        Column(
            modifier.fillMaxWidth().background(deck.ground).drawBehind {
                drawRect(deck.line, size = Size(size.width, Line.strong.toPx()))
            }.padding(top = Line.strong).then(if (isAtBottom) Modifier.aboveTabs() else Modifier),
            content = content,
        )
    }
}

/** With [isRaised], a part of the deck that stands up into the map, with a slope at its start. */
@Composable
private fun RaisedCorner(isRaised: Boolean, content: @Composable () -> Unit) {
    val deck = LocalDeckColors.current
    Box(
        Modifier.drawBehind {
            if (!isRaised) return@drawBehind
            val line = Line.strong.toPx()
            val slope = ((size.width - TouchSize.sos.toPx()) * 0.6f).coerceAtLeast(0f)
            fun x(value: Float) = if (layoutDirection == LayoutDirection.Rtl) size.width - value else value
            val edge = Path().apply {
                moveTo(x(0f), size.height - line / 2)
                lineTo(x(slope), line / 2)
                lineTo(x(size.width), line / 2)
            }
            val ground = Path().apply {
                addPath(edge)
                lineTo(x(size.width), size.height)
                lineTo(x(0f), size.height)
                close()
            }
            drawPath(ground, deck.ground)
            drawPath(edge, deck.line, style = Stroke(line))
        }.padding(end = Space.m),
        Alignment.CenterEnd,
    ) { SosBelowSheets(content) }
}
