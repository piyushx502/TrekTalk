package com.trektalk.design.components

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.*
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalPageColors
import kotlin.reflect.KClass

/**
 * The pages that glide over the map of the Trek tab, which cannot move itself. The app says which page comes or goes.
 * [sos] is where the SOS button of the map is in the window. [isRound] tells whether a finger just slid round between
 * the last tab and the first.
 */
class PagesOverMap(val isRound: () -> Boolean, val sos: () -> IntRect?) {
    var coming: KClass<*>? = null
    var going: KClass<*>? = null

    /** The side where a page comes from and goes to: 1 is where reading ends, -1 where it begins. */
    var side = 1

    /** How far the map goes on above the other pages, and at their start. */
    var reach by mutableStateOf(DpSize.Zero)
}

/** Null where pages are shown alone, as in pictures and tests. */
val LocalPagesOverMap = staticCompositionLocalOf<PagesOverMap?> { null }

/** What one page has begun stays true until it is at rest, also if another page is opened meanwhile. */
private class WayOverMap(val isComing: Boolean, var side: Int) {
    private var isLeaving = false
    var isGoing = false
        private set

    fun now(isLeaving: Boolean, isGoing: Boolean, isAtRest: Boolean, side: Int) {
        if (isLeaving && !this.isLeaving) {
            this.isGoing = isGoing
            // One that turns around halfway goes back to where it came from.
            if (isGoing && isAtRest) this.side = side
        }
        if (!isLeaving) this.isGoing = false
        this.isLeaving = isLeaving
    }
}

/**
 * Lets the [page] glide in over the map and away from it. The one that goes leaves out the place of SOS, so that the
 * button of the map is seen and can be held from the first moment, and takes no touch itself. The [content] is told
 * whether it goes, because its own SOS button must not glide.
 */
@Composable
fun AnimatedContentScope.OverMap(page: KClass<*>, content: @Composable (isGoing: Boolean) -> Unit) {
    val pages = LocalPagesOverMap.current ?: return content(false)
    val way = remember { WayOverMap(pages.coming == page, pages.side) }
    way.now(
        transition.targetState == EnterExitState.PostExit, pages.going == page,
        isAtRest = transition.currentState == EnterExitState.Visible, pages.side,
    )
    val width = LocalWindowInfo.current.containerDpSize.width
    val part = transition.animateFloat(
        transitionSpec = {
            val moves = way.isGoing || (way.isComing && targetState == EnterExitState.Visible)
            if (moves) tween(Flow.time(width), easing = Flow.Glide) else snap()
        },
        label = "over the map",
    ) {
        when (it) {
            EnterExitState.PreEnter -> if (way.isComing) 0f else 1f
            EnterExitState.Visible -> 1f
            EnterExitState.PostExit -> if (way.isGoing) 0f else 1f
        }
    }
    val isGoing = way.isGoing
    val isMoving = isGoing || (way.isComing && transition.currentState != transition.targetState)
    val place = remember { arrayOf(Offset.Zero) }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val ground = LocalPageColors.current.ground
    Box(Modifier.fillMaxSize().onPlaced { place[0] = it.positionInWindow() }, propagateMinConstraints = true) {
        Box(
            Modifier.graphicsLayer {
                val whole = wholePage(size, pages.reach, isRtl)
                translationX = (1 - part.value) * way.side * (if (isRtl) -1 else 1) * whole.width
                clip = isGoing
                shape = if (isGoing) {
                    val sos = pages.sos()?.toRect()?.inflate(Line.strong.toPx())
                    WithoutSos(whole, sos?.translate(-place[0].x - translationX, -place[0].y))
                } else {
                    RectangleShape
                }
            }.drawBehind {
                if (!isMoving) return@drawBehind
                val whole = wholePage(size, pages.reach, isRtl)
                drawRect(ground, whole.topLeft, whole.size)
            }.leaving(isGoing),
            propagateMinConstraints = true,
        ) { content(isGoing) }
    }
}

/** A page of this [size] with what lies around it, so that no strip of the map is seen before the page is gone. */
private fun Density.wholePage(size: Size, reach: DpSize, isRtl: Boolean): Rect {
    val start = reach.width.toPx()
    return Rect(if (isRtl) 0f else -start, -reach.height.toPx(), size.width + if (isRtl) start else 0f, size.height)
}

/** The [whole] page but for the round place of [sos]. What is cut out takes no touch either. */
internal data class WithoutSos(val whole: Rect, val sos: Rect?) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        if (sos == null) {
            Outline.Rectangle(whole)
        } else {
            Outline.Generic(
                Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(whole)
                    addRoundRect(RoundRect(sos, CornerRadius(sos.height / 2)))
                },
            )
        }
}

/** Where the sheet over the map is. A page without one has no map either. */
class SheetPlace {
    internal var at: LayoutCoordinates? = null

    /** Whether this [position] in the window belongs to a map, and not to its sheet. */
    fun isOnMap(position: Offset): Boolean =
        at?.takeIf { it.isAttached }?.let { !it.boundsInWindow().contains(position) } == true
}

val LocalSheetPlace = staticCompositionLocalOf<SheetPlace?> { null }
