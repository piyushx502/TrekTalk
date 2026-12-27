package com.trektalk.design.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.SubcomposeMeasureScope
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.R
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.design.theme.areAnimationsOn
import com.trektalk.design.theme.glide
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest

private val Corner = 32.dp
private val BelowMap = RoundedCornerShape(topStart = Corner, topEnd = Corner)
private val BesideMap = RoundedCornerShape(topStart = Corner, bottomStart = Corner)

/** A finger that moves faster than this, in dp a second, decides by its direction alone. */
private const val FLING = 400f

/** A slower finger only has to move so far, wherever it began. */
private val Pull = 32.dp

/** The part at the top of the sheet that a finger can take. The small sheet can be taken a little above it too. */
private val HandleHeight = 48.dp
private val HandleAbove = 20.dp

/** For a sheet that can be pushed down to the [strip], so that the map is free. Beside the map it stays whole. */
class SheetSlide(val isSmall: Boolean, val onSmall: (Boolean) -> Unit, val strip: @Composable () -> Unit)

/**
 * A map with a sheet over its lower end, or beside it in a wide window. The [map] goes on behind the sheet and is told
 * how much of it is covered, so a sheet that changes its height never resizes it. What is too long in the [sheet]
 * scrolls, but its [actions] always stay in sight. Put its parts into a [SheetColumn].
 *
 * The [sosButton] has one place at the top of the map. It depends on nothing else in here, never glides, and lies over
 * everything. While a finger holds it, nothing moves. Beside it is room for [start]. The [sign] stands just above the
 * sheet and goes with it. With a [slide], a finger can push the sheet down and pull it up.
 *
 * There is only one place for each part in here, so turning or folding the phone never makes a second map or a second
 * SOS button.
 */
@Composable
fun MapAndSheet(
    map: @Composable (Covered) -> Unit,
    sheet: @Composable () -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
    sosButton: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    start: @Composable () -> Unit = {},
    sign: @Composable () -> Unit = {},
    slide: SheetSlide? = null,
) {
    val glide = remember { SheetGlide() }
    LaunchedEffect(glide) { glide.follow() }
    val areOn = areAnimationsOn()
    val parts = SheetParts(
        map = { covered -> Box(propagateMinConstraints = true) { map(covered) } },
        start = { InPageColors { Box { start() } } },
        panel = { isSmall -> Panel(glide, if (isSmall && slide != null) slide.strip else sheet) },
        actions = { isSmall -> Actions { if (!isSmall) actions() } },
        slide = slide,
        handle = { Box(propagateMinConstraints = true) { if (slide != null) Handle(glide, slide) } },
        sign = { Box { sign() } },
        sosButton = sosButton,
    )
    SubcomposeLayout(modifier.fillMaxSize()) { limits -> arrange(parts, glide, limits, areOn) }
}

private class SheetParts(
    val map: @Composable (Covered) -> Unit,
    val start: @Composable () -> Unit,
    val panel: @Composable (Boolean) -> Unit,
    val actions: @Composable (Boolean) -> Unit,
    val slide: SheetSlide?,
    val handle: @Composable () -> Unit,
    val sign: @Composable () -> Unit,
    val sosButton: @Composable (Modifier) -> Unit,
)

private enum class Slot { Edges, Map, Start, Ground, Panel, Actions, Handle, Sign, Sos }

private data class Window(
    val limits: Constraints, val density: Float, val fontScale: Float, val direction: LayoutDirection,
)

/** What stays as it is while the SOS button is held, and the height of the sheet. */
private data class Kept(val window: Window, val edges: PageEdges, val sheet: Int)

/** Where the top of the sheet is. The parts are measured for the end of the movement, and only placed in between. */
private class SheetGlide {
    /** Compared by identity: the same height a second time also ends a movement that still runs. */
    private class Goal(val height: Int)

    private var goal by mutableStateOf(Goal(0), referentialEqualityPolicy())

    /** The height that is seen now. Read it only while placing or drawing. */
    var shown by mutableFloatStateOf(0f)
        private set

    /** How much of the end of the sheet is still missing. */
    val hidden: Float get() = (goal.height - shown).coerceAtLeast(0f)

    var kept: Kept? = null
        private set

    /** While a finger moves the sheet, it goes nowhere by itself. */
    private var isDragged by mutableStateOf(false)
    private var whole = 0

    fun take() {
        if (!SosTouch.isHeld) isDragged = true
    }

    fun move(by: Float) {
        if (isDragged && !SosTouch.isHeld) shown = (shown - by).coerceIn(0f, maxOf(whole, goal.height).toFloat())
    }

    /**
     * Whether the sheet is small after the finger. It moved the sheet [down] in all, and the sheet [wasSmall] before.
     * Null if it did not move it.
     */
    fun letGo(speed: Float, fling: Float, down: Float, pull: Float, wasSmall: Boolean): Boolean? {
        if (!isDragged) return null
        isDragged = false
        return when {
            SosTouch.isHeld -> null
            speed > fling -> true
            speed < -fling -> false
            down > pull -> true
            down < -pull -> false
            else -> wasSmall
        }
    }

    /**
     * Never lower than its actions ([least]), which are at their place at once, unless the sheet can slide. In a new
     * window everything is at its place at once.
     */
    fun aim(next: Kept, least: Int, areOn: Boolean, isWhole: Boolean) {
        if (isWhole) whole = next.sheet
        val last = kept
        kept = next
        if (last != next) goal = Goal(next.sheet)
        val isAtOnce = !areOn && !isDragged
        if (isAtOnce || last == null || last.copy(sheet = next.sheet) != next) {
            shown = next.sheet.toFloat()
        } else if (shown < least) {
            shown = least.toFloat()
        }
    }

    suspend fun follow() = snapshotFlow { goal to (SosTouch.isHeld || isDragged) }.collectLatest { (aim, isStopped) ->
        if (isStopped || shown == aim.height.toFloat()) return@collectLatest
        animate(shown, aim.height.toFloat(), animationSpec = glide()) { height, _ ->
            // A finger or a new goal can come in the same frame.
            if (goal === aim && !SosTouch.isHeld && !isDragged) shown = height
        }
    }
}

@Suppress("CyclomaticComplexMethod", "LongMethod") // One place decides about all parts, because they depend on it.
private fun SubcomposeMeasureScope.arrange(
    parts: SheetParts, glide: SheetGlide, limits: Constraints, areOn: Boolean,
): MeasureResult {
    val width = limits.maxWidth
    val height = limits.maxHeight
    val edge = Space.l.roundToPx()
    val gap = Space.m.roundToPx()
    fun part(slot: Slot, room: Constraints, content: @Composable () -> Unit): Placeable =
        subcompose(slot, content).first().measure(room)

    val window = Window(limits, density, fontScale, layoutDirection)
    val newEdges = pageEdges(Slot.Edges)
    val kept = glide.kept?.takeIf { SosTouch.isHeld && it.window == window }
    val edges = kept?.edges ?: newEdges

    // The SOS button comes first. Everything else gets what it leaves.
    val sos = placeSos(Slot.Sos, limits, edges, parts.sosButton)
    val isBeside = sos.isBeside
    val side = sos.side
    val mapEnd = sos.mapEnd
    val canSlide = parts.slide != null && !isBeside
    val isSmall = canSlide && parts.slide?.isSmall == true
    val bottom = if (isBeside) maxOf(edges.bottom, edges.tabs + edge) else edges.bottom
    val sign = part(Slot.Sign, Constraints(maxWidth = mapEnd, maxHeight = height), parts.sign)

    // The sheet: its actions first, then as much as fits of the rest.
    val sheetStart = if (isBeside) width - side else edges.start
    val sheetWidth = (width - edges.end - sheetStart).coerceAtLeast(0)
    val padTop = edge + if (isBeside) edges.top else 0
    val around = padTop + bottom
    val belowSos = if (isBeside) height else height - sos.bottom - gap
    val actionsMost = if (kept == null || isBeside) {
        belowSos
    } else {
        // Placing reads the height. If measuring did too, every step of the movement would measure everything again.
        minOf(kept.sheet, Snapshot.withoutReadObservation { glide.shown.toInt() })
    }
    val actions = part(
        Slot.Actions, Constraints(sheetWidth, sheetWidth, 0, (actionsMost - around).coerceAtLeast(0)),
    ) { parts.actions(isSmall) }
    val least = around + actions.height
    val most = when {
        isBeside -> height
        kept != null -> kept.sheet
        else -> minOf(
            panelMaxHeight((height - bottom).toDp()).roundToPx() + bottom,
            belowSos - if (sign.height > 0) sign.height + gap else 0,
        ).coerceAtLeast(least)
    }
    val between = if (actions.height > 0) gap else 0
    val panelMost = (most - least - between).coerceAtLeast(0)
    val panel = part(
        Slot.Panel, Constraints(sheetWidth, sheetWidth, if (isBeside) panelMost else 0, panelMost),
    ) { parts.panel(isSmall) }
    val sheet = when {
        isBeside -> height
        kept != null -> kept.sheet
        else -> least + if (panel.height > 0) panel.height + between else 0
    }
    Snapshot.withoutReadObservation {
        glide.aim(Kept(window, edges, sheet), if (kept == null && !canSlide) least else 0, areOn, isWhole = !isSmall)
    }
    val handleHeight = if (canSlide) minOf(HandleHeight.roundToPx(), sheet) else 0
    val above = if (isSmall) HandleAbove.roundToPx() else 0
    val handle = part(
        Slot.Handle,
        Constraints.fixed(sheetWidth, if (isSmall) (sheet - bottom).coerceAtLeast(0) + above else handleHeight),
        parts.handle,
    )

    // Beside the sheet, the map goes on behind its round corners.
    val mapHeight = if (isBeside) height - edges.tabs else height
    val mapWidth = if (isBeside) (mapEnd + Corner.roundToPx()).coerceAtMost(width) else width
    val covered = Covered(
        bottom = if (isBeside) 0.dp else sheet.toDp(), start = edges.start.toDp(),
        end = (mapWidth - mapEnd).toDp(),
    )
    val map = part(Slot.Map, Constraints.fixed(mapWidth, mapHeight)) { parts.map(covered) }
    // Below the map, the ground goes on past the edge of the window, so that no gap opens while the sheet sinks.
    val groundWidth = if (isBeside) side else width
    val ground = part(Slot.Ground, Constraints.fixed(groundWidth, mapHeight)) { Ground(isBeside) }

    // Only in a window that is too low for both does the sign stand beside the SOS button and not below it.
    val signTop = height - gap - sign.height - if (isBeside) bottom - gap else sheet
    val isSignBelow = sign.height == 0 || signTop >= sos.bottom + Space.s.roundToPx()
    val signStart = if (isSignBelow) mapEnd - edge - sign.width else sos.start - gap - sign.width
    val startStart = edges.start + edge
    val startEnd = if (isSignBelow) sos.start else signStart
    val startLow = when {
        isSignBelow && sign.height > 0 -> signTop - gap
        isBeside -> height - bottom
        else -> height - sheet - gap
    }
    val startRoom = Constraints(
        maxWidth = (startEnd - gap - startStart).coerceAtLeast(0), maxHeight = (startLow - sos.top).coerceAtLeast(0),
    )
    val start = part(Slot.Start, startRoom, parts.start)
    return layout(width, height) {
        val top = if (isBeside) 0 else height - glide.shown.roundToInt()
        map.placeRelative(0, 0)
        start.placeRelative(startStart, sos.top)
        ground.placeRelative(width - groundWidth, top)
        panel.placeRelative(sheetStart, top + padTop)
        // A sheet that is pushed down takes them with it.
        val actionsTop = height - bottom - actions.height
        actions.placeRelative(sheetStart, if (canSlide) maxOf(actionsTop, top + padTop) else actionsTop)
        if (canSlide) handle.placeRelative(sheetStart, top - above)
        val signNow = if (isBeside) signTop else top - gap - sign.height
        sign.placeRelative(signStart.coerceAtLeast(0), if (isSignBelow) signNow else sos.top)
        // Nothing can ever lie over it or take its touches.
        sos.button.placeRelative(sos.start, sos.top, zIndex = 1f)
    }
}

/** It takes every touch, or a finger on the sheet would move the map behind it. */
@Composable
private fun Ground(isBeside: Boolean) = Box(
    Modifier.background(LocalPageColors.current.ground, if (isBeside) BesideMap else BelowMap).pointerInput(Unit) { },
)

@Composable
private fun Panel(glide: SheetGlide, content: @Composable () -> Unit) = InPageColors {
    Box(
        // While the sheet rises, what has no room yet would lie behind the actions.
        Modifier.drawWithContent {
            clipRect(bottom = (size.height - glide.hidden).coerceAtLeast(0f)) { this@drawWithContent.drawContent() }
        }.scrollsVisibly(LocalPageColors.current.quiet, outside = -Space.xs, ends = Space.s)
            .padding(horizontal = Space.l),
        propagateMinConstraints = true,
    ) { content() }
}

private class HandlePlace {
    var at: LayoutCoordinates? = null

    /** In the window, because the handle itself moves below the finger. */
    fun height(position: Offset): Float? = at?.takeIf { it.isAttached }?.localToRoot(position)?.y
}

private suspend fun PointerInputScope.slides(
    glide: SheetGlide, place: HandlePlace, slide: () -> SheetSlide,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    val from = place.height(down.position) ?: return@awaitEachGesture
    var last = from
    val speed = VelocityTracker()
    // A quick swipe has only a few points, so the first one counts too.
    speed.addPosition(down.uptimeMillis, Offset(0f, from))
    val wasSmall = slide().isSmall
    val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
    if (start == null || SosTouch.isHeld) return@awaitEachGesture
    glide.take()
    try {
        // What comes into sight has to be there already.
        slide().onSmall(false)
        var change = start
        while (change != null) {
            val height = place.height(change.position) ?: last
            glide.move(height - last)
            last = height
            speed.addPosition(change.uptimeMillis, Offset(0f, height))
            change.consume()
            change = if (change.pressed) awaitPointerEvent().changes.find { it.id == down.id } else null
        }
        glide.letGo(speed.calculateVelocity().y, FLING.dp.toPx(), last - from, Pull.toPx(), wasSmall)
            ?.let { slide().onSmall(it) }
    } finally {
        // Also if the trek ends below the finger.
        glide.letGo(0f, 0f, 0f, 0f, wasSmall)
    }
}

/** A finger moves the sheet with it, and a tap or a screen reader changes its size. */
@Composable
private fun Handle(glide: SheetGlide, slide: SheetSlide) {
    val now by rememberUpdatedState(slide)
    val words = stringResource(if (slide.isSmall) R.string.sheet_up else R.string.sheet_down)
    val place = remember { HandlePlace() }
    Box(
        Modifier.semantics { contentDescription = words }
            .clickable(null, null, role = Role.Button) { if (!SosTouch.isHeld) now.onSmall(!now.isSmall) }
            .onPlaced { place.at = it }
            .pointerInput(glide) { slides(glide, place) { now } }
            .padding(top = if (slide.isSmall) HandleAbove else 0.dp),
        Alignment.TopCenter,
    ) {
        Box(Modifier.padding(top = 6.dp).size(36.dp, 4.dp).background(LocalPageColors.current.quiet, CircleShape))
    }
}

/** The parts of a sheet below each other. Beside the map, they share the height that is left over. */
@Composable
fun SheetColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier, Spread, content = content)

/** They scroll only in a window that is too low even for them. */
@Composable
private fun Actions(content: @Composable ColumnScope.() -> Unit) = InPageColors {
    Column(
        Modifier.pointerInput(Unit) { }.scrollsVisibly(LocalPageColors.current.quiet, outside = -Space.xs)
            .padding(horizontal = Space.l),
        Arrangement.spacedBy(Between), content = content,
    )
}

@Composable
private fun InPageColors(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalContentColor provides LocalPageColors.current.content, content)

private val Between = 10.dp
private val MostBetween = 72.dp

/** The parts share the height that is left over, but still belong together. */
private object Spread : Arrangement.Vertical {
    override val spacing = Between

    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        if (sizes.isEmpty()) return
        val gap = ((totalSize - sizes.sum()) / sizes.size).coerceIn(Between.roundToPx(), MostBetween.roundToPx())
        var y = 0
        sizes.forEachIndexed { index, size ->
            outPositions[index] = y
            y += size + gap
        }
    }
}

@ScreenPreviews
@Composable
private fun MapAndSheetPreview() = TrekTalkTheme {
    val page = LocalPageColors.current
    MapAndSheet(
        map = { Box(Modifier.background(page.tile)) },
        sheet = {
            Text("Endurance", Modifier.background(page.card, RoundedCornerShape(28.dp)).padding(Space.l))
        },
        actions = { PillButton("Start trek", {}, Modifier.fillMaxWidth()) },
        sosButton = { Box(it.size(TouchSize.sos, TouchSize.sosHeight).background(SosRed, CircleShape)) },
        start = { Text("Sahyadri group", Modifier.background(page.card, CircleShape).padding(Space.l)) },
        sign = { Box(Modifier.size(52.dp).background(page.card, RoundedCornerShape(20.dp))) },
    )
}
