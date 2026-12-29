package com.trektalk.app.view.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.app.R
import com.trektalk.app.view.navigation.BottomNavOptions
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.Space
import com.trektalk.squad.view.components.MAX_TALK_SECONDS
import com.trektalk.squad.view.components.TalkKey
import com.trektalk.squad.view.components.TalkLook
import com.trektalk.squad.view.components.heldToTalk
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest

private val tabs = BottomNavOptions.entries

/** The free edge around the bar. On a narrow phone the sides get less, so that the names have room. */
private val Margin = 20.dp
private val SideMargin = 16.dp
private val LeastSideMargin = 8.dp
private const val ROOMY_LENGTH = 344f

/** Standing, the tabs may be a little shorter in units, because each unit is larger. */
private const val LEAST_UPRIGHT_TAB = 44f

/** In a low window the standing bar gets smaller, but nothing that is touched gets less than its least size. */
private val UprightUnits = listOf(BarSpace.Upright, 1.dp, 0.95.dp, 0.9.dp)

/** How near a name may come to the round end of the container before the names go. */
private const val LOW_NAME_END = 9f

/** A standing bar that fits into its window. */
private class UprightBar(val unit: Dp, val names: TabNames) {
    /** The same size for a finger, also where the unit is smaller. */
    val leastTab = LEAST_UPRIGHT_TAB * (BarSpace.Upright / unit)

    /** Without names the container still needs its room, or it would lie on the next tab. */
    val length = TabPlaces.lengthFor(
        names.mostRoom().coerceAtLeast(CONTAINER - TAB_ICON - 2 * names.end), names.end, leastTab,
    )
    val height = unit * length
}

/** As large as possible, and with names if they fit in any size. */
@Composable
private fun rememberUprightBar(room: Dp): UprightBar {
    val named = UprightUnits.map { it to rememberTabNames(it, isUpright = true, mostRoom = Float.MAX_VALUE) }
    return remember(room, named.map { it.second }) {
        val large = named.map { (unit, names) -> UprightBar(unit, names) }
        val tight = named.map { (unit, names) ->
            UprightBar(unit, TabNames(names.texts, names.rooms, minOf(names.end, LOW_NAME_END)))
        }
        val bare = named.map { (unit, names) -> UprightBar(unit, names.hidden()) }
        val withNames = (large + tight).filter { it.names.mostRoom() > 0 }.sortedByDescending { it.unit }
        (withNames + bare).firstOrNull { it.height <= room } ?: bare.last()
    }
}

/**
 * The tabs with Talk in the middle: a pill that floats above the bottom of the page, or stands beside it. The open tab
 * is in a container that glides to the next one. The squad's tab has a dot while [isSomeoneWaiting] to be accepted.
 * During a talk the whole bar shows how much time is left, and the tabs cannot be touched.
 */
@Composable
fun TalkTabs(
    selected: BottomNavOptions?,
    isSomeoneWaiting: Boolean,
    talk: TalkKey,
    onOpen: (BottomNavOptions) -> Unit,
    areBeside: Boolean,
    slide: TabSlide? = null,
) = if (areBeside) {
    BoxWithConstraints(
        Modifier.fillMaxHeight()
            .windowInsetsPadding(barInsets().only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
            .padding(start = Space.m, end = Space.xs, top = Space.s, bottom = Space.s),
        Alignment.CenterStart,
    ) {
        val bar = rememberUprightBar(maxHeight)
        // Always as wide as the largest bar, so that no page changes its size with the bar.
        Box(Modifier.width(BarSpace.Upright * (BAR_THICK + BUMP))) {
            // It scrolls only in a window that is too low for all tabs.
            Box(Modifier.verticalScroll(rememberScrollState(), enabled = talk.look !is TalkLook.Talking)) {
                Bar(bar.length, bar.unit, bar.names, selected, isSomeoneWaiting, talk, onOpen, bar.leastTab, slide)
            }
        }
    }
} else {
    val insets = barInsets()
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal))
            .windowInsetsPadding(
                insets.only(WindowInsetsSides.Bottom).add(WindowInsets(bottom = Space.xs))
                    .union(WindowInsets(bottom = Margin)),
            ),
        Alignment.Center,
    ) {
        val unit = BarSpace.Lying
        val side = ((maxWidth - unit * ROOMY_LENGTH) / 2).coerceIn(LeastSideMargin, SideMargin)
        val length = ((maxWidth - side * 2) / unit).coerceAtMost(BarSpace.MOST_LENGTH)
        val names = rememberTabNames(
            unit, isUpright = false, TabPlaces.mostNameRoom(length, LEAST_NAME_END),
        )
        Bar(length, unit, names, selected, isSomeoneWaiting, talk, onOpen, slide = slide)
    }
}

@Composable
private fun Bar(
    length: Float, unit: Dp, names: TabNames, selected: BottomNavOptions?,
    isSomeoneWaiting: Boolean, talk: TalkKey, onOpen: (BottomNavOptions) -> Unit, uprightTab: Float? = null,
    slide: TabSlide? = null,
) {
    val isUpright = uprightTab != null
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val space = remember(length, unit, isUpright, isRtl) { BarSpace(length, isUpright, isRtl, unit) }
    val leastTab = uprightTab ?: TabPlaces.LEAST_TAB
    val places = remember(length, names, leastTab) { TabPlaces(length, names.rooms, names.end, leastTab) }
    val movement = rememberMovement(places, selected?.ordinal, slide)
    // What is touched is at its new place at once and does not wait for the movement.
    val openTab = selected?.ordinal ?: movement.glide.tab
    val time = rememberTalkTime(talk.look)
    // The dot grows from a point, and goes back into one.
    val dot = animateFloatAsState(
        if (isSomeoneWaiting) 1f else 0f, if (isSomeoneWaiting) Flow.open() else Flow.gather(), label = "dot",
    )
    val dotPart = remember(dot) { { dot.value } }
    val look = rememberBarLook(space, names, isSomeoneWaiting, dotPart)

    Box(
        Modifier.size(space.width, space.height).drawBehind {
            look.run {
                drawBar()
                val talking = time.shown()
                if (talking < 1f) drawTabs(movement.frame(), alpha = 1 - talking)
                if (talking > 0f) drawTime(time.secondsLeft, time.filled(), alpha = talking)
            }
        },
        // Every part has its place from the left, also where people read from right to left.
        AbsoluteAlignment.TopLeft,
    ) {
        space.run {
            // What is behind the bar must not be touched through it.
            Box(Modifier.part(-length / 2, length, 0f, BAR_THICK).pointerInput(Unit) { })
            Box(Modifier.fillMaxSize().selectableGroup(), AbsoluteAlignment.TopLeft) {
                val tab = @Composable { i: Int ->
                    if (talk.look !is TalkLook.Talking) {
                        TouchedTab(
                            tabs[i], tabs[i] == selected, isSomeoneWaiting && tabs[i] == BottomNavOptions.Squad,
                            { onOpen(tabs[i]) },
                            Modifier.part(places.start(i, openTab), places.size(i, openTab), 0f, BAR_THICK),
                        )
                    }
                }
                // In the order in which a screen reader goes through them.
                tab(0)
                tab(1)
                TalkButton(talk, look, Modifier.part(-TALK_SIZE / 2, TALK_SIZE, TALK_TOP, TALK_SIZE), slide)
                tab(2)
                tab(3)
            }
        }
    }
}

/**
 * Only what is touched. The icon and the name are drawn with the bar, because they move with the container. A tap has
 * no mark of its own: the container that sets off is the answer.
 */
@Composable
private fun TouchedTab(
    option: BottomNavOptions, isSelected: Boolean, isSomeoneWaiting: Boolean, onOpen: () -> Unit, modifier: Modifier,
) {
    val label = stringResource(option.label)
    val waiting = stringResource(R.string.someone_waiting)
    Box(
        modifier.selectable(isSelected, interactionSource = null, indication = null, role = Role.Tab, onClick = onOpen)
            .semantics { contentDescription = if (isSomeoneWaiting) "$label. $waiting" else label },
    )
}

/**
 * Held to talk. In its other looks it is tapped. It never moves or changes its size, so a talk does not end by itself
 * while a finger lies on it.
 */
@Composable
private fun TalkButton(talk: TalkKey, look: BarLook, modifier: Modifier, slide: TabSlide?) {
    val key by rememberUpdatedState(talk)
    var isHeld by remember { mutableStateOf(false) }
    Box(
        modifier.heldToTalk(talk.description, { key }) {
            isHeld = it
            slide?.isTalkHeld = it
        }
            .drawBehind { look.run { drawTalk(talk.look, isHeld) } },
    )
}

/**
 * The most that one picture moves the container on, in milliseconds. Opening a page can hold up the next picture. Then
 * the container goes on from where it stands, a little later, instead of jumping over the time that was lost.
 */
private const val MOST_STEP = 34f
private const val NANOS_IN_MILLI = 1_000_000f

/** The container on its way. Its place is read only while drawing. */
internal class Movement(places: TabPlaces, tab: Int) {
    var glide by mutableStateOf(TabGlide.at(places, tab))
        private set
    private var now by mutableFloatStateOf(0f)

    fun frame(): TabFrame = glide.frame(now)

    /** Where a finger holds the container, [part] of the way to [tab]. */
    fun follow(tab: Int, part: Float) {
        if (glide.tab != tab) glide = glide.turnTo(tab, now)
        now = glide.timeFor(part)
    }

    /** With the phone's animations off it is there at once. */
    suspend fun goTo(tab: Int) {
        if (tab != glide.tab) {
            glide = glide.turnTo(tab, now)
            now = 0f
        }
        var last: Long? = null
        while (now < glide.millis) {
            val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
            withFrameNanos { time ->
                val step = ((time - (last ?: time)) / NANOS_IN_MILLI).coerceAtMost(MOST_STEP)
                last = time
                now = if (scale == 0f) glide.millis else minOf(now + step / (SLOWNESS * scale), glide.millis)
            }
        }
    }

    fun putAt(places: TabPlaces, tab: Int) {
        glide = TabGlide.at(places, tab)
        now = 0f
    }
}

@Composable
private fun rememberMovement(places: TabPlaces, tab: Int?, slide: TabSlide?): Movement {
    var last by remember { mutableStateOf(tab) }
    val movement = remember(places) { Movement(places, tab ?: last ?: 0) }
    // For a moment at the start, no tab is known yet. Then there is nothing to come from.
    val target = tab ?: last ?: return movement
    LaunchedEffect(movement, target, slide) {
        snapshotFlow { slide?.to }.collectLatest { finger ->
            if (finger != null) {
                movement.follow(finger.tab, finger.part)
            } else {
                if (last == null) movement.putAt(places, target) else movement.goTo(target)
                last = target
            }
        }
    }
    return movement
}

/** The time of a talk. It fades in and out, so the last value stays for a moment after the talk. */
internal class TalkTime(val secondsLeft: Int, val shown: () -> Float, val filled: () -> Float)

@Composable
private fun rememberTalkTime(look: TalkLook): TalkTime {
    val seconds = (look as? TalkLook.Talking)?.secondsLeft
    var last by remember { mutableStateOf(MAX_TALK_SECONDS) }
    if (seconds != null) last = seconds
    val shown = animateFloatAsState(
        if (seconds != null) 1f else 0f, if (seconds != null) Flow.open() else Flow.gather(), label = "talk",
    )
    // It runs towards the next second, so it is full when the time is up.
    val filled = animateFloatAsState(
        if (seconds == null) 0f else 1f - (seconds - 1f) / MAX_TALK_SECONDS,
        if (seconds == null) tween(0, delayMillis = Flow.GATHER) else tween(1_000, easing = LinearEasing),
        label = "time",
    )
    return TalkTime(last, { shown.value }, { filled.value })
}
