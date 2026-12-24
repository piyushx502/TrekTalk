package com.trektalk.maps.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.LocalTabRoom
import com.trektalk.design.components.aboveTabs
import com.trektalk.design.components.panelWidth
import com.trektalk.design.components.scrollsVisibly
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space

private val PanelRadius = 32.dp

/**
 * So much of the map lies below the round corners of the panel. The frame on the map begins 22 dp above its lower
 * edge, and all of it must be seen, because what is inside it is downloaded.
 */
private val Overlap = 16.dp

/** The panel never pushes the map out of sight. */
private val MapLeast = 104.dp

/**
 * A map with a [sign] on it and a panel below it, or beside it in a wide window. The [title] and the [action] of the
 * panel always stay in sight, and the [body] between them scrolls. Each part has only one place in here, so turning
 * the phone never makes a second map.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MapWithPanel(
    isBeside: Boolean, map: @Composable () -> Unit, sign: @Composable () -> Unit, title: @Composable () -> Unit,
    body: @Composable ColumnScope.() -> Unit, action: @Composable () -> Unit, modifier: Modifier = Modifier,
) {
    val tabs = LocalTabRoom.current
    val keyboard = WindowInsets.imeAnimationTarget
    Layout(
        contents = listOf(
            map,
            // Drawn over the map, because Android draws a map apart from the app and it cannot get round corners.
            { Panel(isBeside, title, body, action) },
            { Box(Modifier.padding(Space.m)) { sign() } },
        ),
        // At once and not step by step with the keyboard, because the map would be resized in every frame.
        modifier = modifier.fillMaxSize().windowInsetsPadding(keyboard)
            .then(if (isBeside) Modifier.aboveTabs() else Modifier),
    ) { (maps, panels, signs), limits ->
        val width = limits.maxWidth
        val height = limits.maxHeight
        val placedSign = signs.first().measure(Constraints())
        if (isBeside) {
            val side = panelWidth(width.toDp()).roundToPx().coerceAtMost(width)
            val panel = panels.first().measure(Constraints.fixed(side, height))
            val placedMap = maps.first().measure(Constraints.fixed(width - side, height))
            layout(width, height) {
                placedMap.placeRelative(0, 0)
                panel.placeRelative(width - side, 0)
                placedSign.placeRelative(0, 0)
            }
        } else {
            // The panel goes on behind the tabs. That part of it cannot be used, so it does not count.
            val behindTabs = (tabs.getBottom(this) - keyboard.getBottom(this)).coerceIn(0, height)
            val free = height - behindTabs
            val most = minOf(free * 3 / 5, free - MapLeast.roundToPx()).coerceAtLeast(0) + behindTabs
            val panel = panels.first().measure(Constraints(width, width, 0, most))
            val top = height - panel.height
            val placedMap = maps.first().measure(Constraints.fixed(width, minOf(top + Overlap.roundToPx(), height)))
            layout(width, height) {
                placedMap.placeRelative(0, 0)
                panel.placeRelative(0, top)
                placedSign.placeRelative(0, 0)
            }
        }
    }
}

@Composable
private fun Panel(
    isBeside: Boolean, title: @Composable () -> Unit, body: @Composable ColumnScope.() -> Unit,
    action: @Composable () -> Unit,
) {
    val page = LocalPageColors.current
    val shape = if (isBeside) RectangleShape else RoundedCornerShape(topStart = PanelRadius, topEnd = PanelRadius)
    Column(
        // The map below the panel cannot be touched through it.
        Modifier.fillMaxWidth().pointerInput(Unit) { }.background(page.ground, shape)
            .then(if (isBeside) Modifier else Modifier.aboveTabs()).padding(top = Space.l),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        title()
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().scrollsVisibly(page.quiet)
                .padding(start = Space.l, end = Space.l, bottom = Space.m),
            Arrangement.spacedBy(Space.m), Alignment.CenterHorizontally, body,
        )
        action()
    }
}
