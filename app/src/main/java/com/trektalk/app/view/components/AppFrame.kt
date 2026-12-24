package com.trektalk.app.view.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.trektalk.app.view.navigation.BottomNavOptions
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.LocalTabRoom
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.needsRail
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalBarColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.squad.view.components.TalkKey
import com.trektalk.squad.view.components.TalkLook

/** What the phone itself keeps at the edges: its bars, and the hole of the camera. */
@Composable
internal fun barInsets(): WindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)

/**
 * An SOS on top, the tabs floating over the bottom or standing beside, and the screen in the rest. [tabs] is told if
 * they stand beside. The [content] goes on behind the floating tabs and gets to know how much that is. Both ways have
 * the same place for it, so turning the phone or changing the window does not begin it anew.
 * Messages come at the top. [messageEdges] keeps them away from what they must not cover.
 */
@Composable
fun AppFrame(
    messages: SnackbarHostState,
    sosBars: @Composable () -> Unit,
    tabs: @Composable (areBeside: Boolean) -> Unit,
    messageEdges: @Composable () -> PaddingValues = { PaddingValues() },
    ground: Color = MaterialTheme.colorScheme.background,
    content: @Composable () -> Unit,
) {
    val window = LocalWindowInfo.current.containerDpSize
    val areBeside = needsRail(window.width, window.height)
    val edges = barInsets()
    Scaffold(
        topBar = sosBars,
        bottomBar = { if (!areBeside) tabs(false) },
        containerColor = ground,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = edges,
    ) { inner ->
        val direction = LocalLayoutDirection.current
        val top = PaddingValues(top = inner.calculateTopPadding())
        val rest = PaddingValues(
            start = if (areBeside) 0.dp else inner.calculateStartPadding(direction),
            end = inner.calculateEndPadding(direction),
            bottom = if (areBeside) inner.calculateBottomPadding() else 0.dp,
        )
        val behindTabs = WindowInsets(bottom = if (areBeside) 0.dp else inner.calculateBottomPadding())
        Row(Modifier.fillMaxSize().padding(top).consumeWindowInsets(top)) {
            if (areBeside) tabs(true)
            Box(
                Modifier.weight(1f).consumeWindowInsets(edges.only(WindowInsetsSides.Start))
                    .padding(rest).consumeWindowInsets(rest),
            ) {
                CompositionLocalProvider(LocalTabRoom provides behindTabs) { content() }
                // At the top, where they never cover the buttons at the bottom.
                SnackbarHost(messages, Modifier.align(Alignment.TopCenter)) {
                    Message(it.visuals.message, Modifier.padding(messageEdges()))
                }
            }
        }
    }
}

private const val TABS_MILLIS = 400

/**
 * Inside a chat the tabs are out of the way. Their room stays the same, so that the list below the chat does not jump
 * when they come back.
 */
@Composable
internal fun HiddenTabs(isHidden: Boolean, tabs: @Composable () -> Unit) {
    val shown = animateFloatAsState(if (isHidden) 0f else 1f, tween(TABS_MILLIS), label = "tabs")
    val isGone by remember { derivedStateOf { shown.value <= 0f } }
    var height by remember { mutableIntStateOf(0) }
    if (isHidden && isGone && height > 0) {
        // Not even what cannot be seen may take a touch away from the chat.
        Spacer(Modifier.height(with(LocalDensity.current) { height.toDp() }))
    } else {
        Box(Modifier.onSizeChanged { height = it.height }.graphicsLayer { alpha = shown.value }) { tabs() }
    }
}

/**
 * Material's own message has a shadow, and takes every touch. This one lets them through, because on a small screen it
 * can lie over the SOS button.
 */
@Composable
private fun Message(text: String, modifier: Modifier) {
    val bar = LocalBarColors.current
    Row(
        modifier.padding(Space.l).widthIn(max = MaxWidth.action).fillMaxWidth()
            // Like the tabs, but not see-through, because there is more to read.
            .background(bar.ground.copy(alpha = 1f), MessageShape).border(Line.border, bar.edge, MessageShape)
            .padding(Space.m),
        Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(DesignR.drawable.ic_info), null,
            Modifier.background(bar.mark, CircleShape).padding(Space.s).size(20.dp), tint = bar.onMark,
        )
        Text(text, Modifier.weight(1f), color = bar.content, style = MaterialTheme.typography.bodyLarge)
    }
}

private val MessageShape = RoundedCornerShape(28.dp)

@ScreenPreviews
@Composable
private fun FramePreview() = TrekTalkTheme {
    AppFrame(
        remember { SnackbarHostState() },
        sosBars = {},
        tabs = { areBeside ->
            val talk = TalkKey(TalkLook.Ready, "Hold to talk", null, onStart = {}, onStop = {}, onTap = {})
            TalkTabs(BottomNavOptions.Trek, isSomeoneWaiting = true, talk, onOpen = {}, areBeside)
        },
    ) { }
}
