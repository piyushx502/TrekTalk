package com.trektalk.app.view.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.trektalk.app.view.navigation.BottomNavOptions
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.LocalBarHeight
import com.trektalk.design.components.LocalTabRoom
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.growsFrom
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.needsRail
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalBarColors
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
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
 * Messages come at the top. [messageEdges] keeps them away from what they must not cover, and is told where in the
 * window the page is, in pixels.
 *
 * The page begins below the clock of the phone, or below the SOS, and at the tabs beside it. Only a page with a map
 * goes on [behind them][behindClock]. [isMapOnTop] says that the open page is one and shows its map.
 */
@Composable
fun AppFrame(
    messages: SnackbarHostState,
    sosBars: @Composable () -> Unit,
    tabs: @Composable (areBeside: Boolean) -> Unit,
    messageEdges: @Composable (page: IntRect) -> PaddingValues = { PaddingValues() },
    isMapOnTop: Boolean = false,
    content: @Composable () -> Unit,
) {
    val window = LocalWindowInfo.current.containerDpSize
    val areBeside = needsRail(window.width, window.height)
    val edges = barInsets()
    Surface(
        Modifier.fillMaxSize(), color = LocalPageColors.current.ground,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        // Material's Scaffold tells the page about a new bar one frame late. For that long, the bar would cover SOS.
        SubcomposeLayout { limits ->
            val loose = limits.copy(minWidth = 0, minHeight = 0)
            val clock = edges.getTop(this)
            val below = subcompose(Part.Below) { if (!areBeside) tabs(false) }.map { it.measure(loose) }
            val bottom = below.maxOfOrNull { it.height } ?: edges.getBottom(this)
            // In a low window the red bars scroll sooner, or they would push SOS under the tabs.
            val barRoom = (limits.maxHeight - bottom - RoomForSos.roundToPx())
                .coerceAtLeast(clock + TouchSize.button.roundToPx()).coerceAtMost(limits.maxHeight)
            val bars = subcompose(Part.Bars, sosBars).map { it.measure(loose.copy(maxHeight = barRoom)) }
            val barHeight = bars.maxOfOrNull { it.height } ?: 0
            val top = if (barHeight > 0) barHeight else clock
            val topRoom = PaddingValues(top = top.toDp())
            val beside = subcompose(Part.Beside) {
                if (areBeside) Box(Modifier.padding(topRoom).consumeWindowInsets(topRoom)) { tabs(true) }
            }.map { it.measure(loose) }
            val room = PageRoom(
                top.toDp(), clock.toDp(),
                beside = if (areBeside) (beside.maxOfOrNull { it.width } ?: 0).toDp() else null,
                bottom.toDp(), hasRedBar = barHeight > 0,
            )
            val page = subcompose(Part.Page) { PageArea(room, isMapOnTop, messages, messageEdges, content) }
                .map { it.measure(loose) }
            layout(limits.maxWidth, limits.maxHeight) {
                bars.forEach { it.place(0, 0, zIndex = 1f) }
                page.forEach { it.place(0, 0) }
                beside.forEach { it.placeRelative(0, 0, zIndex = 2f) }
                below.forEach { it.place(0, limits.maxHeight - bottom, zIndex = 2f) }
            }
        }
    }
}

private enum class Part { Below, Bars, Beside, Page }

/** What the SOS button of a page needs at its top: the free edge, and the button as high as large text makes it. */
private val RoomForSos = Space.l + 64.dp

/**
 * What lies around the page: the [clock] or a red bar above it, the tabs or the phone's own bar below it. [beside] is
 * how wide the tabs beside it are, with what the phone keeps there, or null if they are below.
 */
private data class PageRoom(val top: Dp, val clock: Dp, val beside: Dp?, val bottom: Dp, val hasRedBar: Boolean)

@Composable
private fun PageArea(
    room: PageRoom, isMapOnTop: Boolean, messages: SnackbarHostState,
    messageEdges: @Composable (page: IntRect) -> PaddingValues, content: @Composable () -> Unit,
) {
    val edges = barInsets()
    val direction = LocalLayoutDirection.current
    val sides = edges.asPaddingValues()
    val start = sides.calculateStartPadding(direction)
    val padding = PaddingValues(
        start = room.beside ?: start, top = room.top,
        end = sides.calculateEndPadding(direction),
        bottom = if (room.beside == null) 0.dp else room.bottom,
    )
    val window = LocalWindowInfo.current.containerDpSize
    val width = window.width - sides.calculateEndPadding(direction)
    // Without the red bar, or the page would change its layout with it.
    val height = window.height - room.clock - padding.calculateBottomPadding()
    val beside = room.beside?.takeIf { fitsBehindTabs(width, height, tabs = it) } ?: 0.dp
    val around = RoomAround(
        above = if (room.hasRedBar) 0.dp else room.top, beside, tabs = (beside - start).coerceAtLeast(0.dp),
    )
    val isMapBehindClock = isMapOnTop && !room.hasRedBar
    // Over the light map alone, the clock is dark. In dark mode something dark can lie beside the map up to the top.
    val isBesideDark = room.beside != null && (beside == 0.dp || isPanelBeside(width, height))
    ClockOverMap(isMapBehindClock && !isBesideDark, room.hasRedBar)
    var page by remember { mutableStateOf(IntRect.Zero) }
    Box(
        Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
            .onGloballyPositioned { page = IntRect(it.positionInWindow().round(), it.size) },
    ) {
        CompositionLocalProvider(
            LocalTabRoom provides RoomBelow(if (room.beside == null) room.bottom else 0.dp, around.tabs),
            LocalBarHeight provides (room.top - room.clock).coerceAtLeast(0.dp),
            LocalRoomAround provides around,
        ) { content() }
        // At the top, where they never cover the buttons at the bottom.
        SnackbarHost(messages, Modifier.align(Alignment.TopCenter)) {
            val grown = grownMessage(isLeaving = it !== messages.currentSnackbarData)
            Message(it.visuals.message, Modifier.padding(messageEdges(page)), grown)
        }
    }
    if (isMapBehindClock && isBesideDark && isDarkPage()) ClockShade(around.above)
}

/** How much of the dark ground lies over the light map, so that the white clock can be read on it. */
internal const val CLOCK_SHADE = 0.7f

/** The clock is white where a part of the page is dark up to the top. Its signs may still lie over the light map. */
@Composable
private fun ClockShade(height: Dp) = Box(
    Modifier.fillMaxWidth().height(height).background(LocalPageColors.current.ground.copy(alpha = CLOCK_SHADE)),
)

private const val TABS_GATHER = 0.15f
private val TABS_SINK = 12.dp

/**
 * Inside a chat the tabs are out of the way. Their room stays the same, so that the list below the chat does not jump
 * when they come back.
 */
@Composable
internal fun HiddenTabs(isHidden: Boolean, tabs: @Composable () -> Unit) {
    val shown = animateFloatAsState(if (isHidden) 0f else 1f, Flow.gather(), label = "tabs")
    val isGone by remember { derivedStateOf { shown.value <= 0f } }
    var height by remember { mutableIntStateOf(0) }
    if (isHidden && isGone && height > 0) {
        // Not even what cannot be seen may take a touch away from the chat.
        Spacer(Modifier.height(with(LocalDensity.current) { height.toDp() }))
    } else {
        Box(
            Modifier.onSizeChanged { height = it.height }
                .graphicsLayer {
                    // They gather and sink a little while they go.
                    val gone = 1 - shown.value
                    alpha = shown.value
                    scaleX = 1 - gone * TABS_GATHER
                    scaleY = 1 - gone * TABS_GATHER
                    translationY = gone * TABS_SINK.toPx()
                },
        ) { tabs() }
    }
}

/**
 * Material's own message has a shadow, and takes every touch. This one lets them through, because on a small screen it
 * can lie over the SOS button.
 */
@Composable
private fun Message(text: String, modifier: Modifier, grown: () -> Float) {
    val bar = LocalBarColors.current
    Row(
        modifier.padding(Space.l).widthIn(max = MaxWidth.action).fillMaxWidth()
            .growsFrom(Alignment.TopCenter, DpSize(Drop, Drop), MessageRound, grown)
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

private val MessageRound = 28.dp
private val MessageShape = RoundedCornerShape(MessageRound)
private val Drop = 44.dp

/**
 * A message grows out of a small drop and gathers into it again. With new words, the old one gathers first. It is read
 * only while drawing.
 */
@Composable
private fun grownMessage(isLeaving: Boolean): () -> Float {
    val part = remember { Animatable(0f) }
    LaunchedEffect(isLeaving) {
        val time = if (isLeaving) {
            tween<Float>(Flow.GATHER, easing = LinearEasing)
        } else {
            tween(Flow.OPEN, delayMillis = Flow.CHANGE, easing = LinearEasing)
        }
        part.animateTo(if (isLeaving) 0f else 1f, time)
    }
    return { part.value }
}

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
