package com.trektalk.squad.view.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.flowIn
import com.trektalk.design.components.leaving
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.GLIDE_MILLIS

/** Gives what is new in a column its room. What was there before is simply there. */
@Composable
internal fun Arriving(isNew: Boolean, content: @Composable () -> Unit) {
    val shown = remember { MutableTransitionState(!isNew).apply { targetState = true } }
    AnimatedVisibility(shown, enter = flowIn()) { content() }
}

/** How far something that has just come has opened, evenly in time. It is 1 for what was there before. */
@Composable
internal fun rememberArrival(isNew: Boolean): () -> Float {
    val part = remember { Animatable(if (isNew) 0f else 1f) }
    LaunchedEffect(part) { part.animateTo(1f, tween(GLIDE_MILLIS, easing = LinearEasing)) }
    return remember(part) { { part.value } }
}

/** The newest [value], or while there is none the one before. It is for what can still be seen while it goes away. */
@Composable
internal fun <T : Any> lastOf(value: T?): T? {
    val last = remember { Ref<T>() }
    if (value != null) last.value = value
    return last.value
}

/** Where [part] stands on this. Null if one of the two is not on the screen. */
internal fun LayoutCoordinates?.boxOf(part: LayoutCoordinates?, clipBounds: Boolean = true): Rect? {
    if (this == null || part == null) return null
    if (!isAttached || !part.isAttached) return null
    return localBoundingBoxOf(part, clipBounds)
}

/** The ring around the chosen one of several of the same size, which glides to the next. */
@Stable
internal class Ring {
    val places = mutableStateMapOf<Int, Rect>()
    private val seats = mutableMapOf<Int, LayoutCoordinates>()
    private var holder: LayoutCoordinates? = null

    fun seat(key: Int, at: LayoutCoordinates) {
        seats[key] = at
        measure(key, at)
    }

    /** The holder can be told its place after what it holds, so everything is measured again then. */
    fun hold(at: LayoutCoordinates) {
        holder = at
        seats.forEach { (key, seat) -> measure(key, seat) }
    }

    private fun measure(key: Int, at: LayoutCoordinates) {
        places[key] = holder.boxOf(at, clipBounds = false) ?: return
    }
}

internal fun Modifier.ringPlace(ring: Ring, key: Int): Modifier = onGloballyPositioned { ring.seat(key, it) }

/** For what holds all of them. */
@Composable
internal fun Modifier.ringHolder(ring: Ring, chosen: Int, color: Color, radius: Dp): Modifier {
    val place = ring.places[chosen]
    val at = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var last by remember { mutableStateOf<Int?>(null) }
    val density = LocalDensity.current
    LaunchedEffect(chosen, place) {
        if (place == null) return@LaunchedEffect
        if (last == null || last == chosen) {
            at.snapTo(place.topLeft)
        } else {
            val way = with(density) { (place.topLeft - at.value).getDistance().toDp() }
            at.animateTo(place.topLeft, Flow.glide(way))
        }
        last = chosen
    }
    return onGloballyPositioned(ring::hold).drawWithContent {
        drawContent()
        if (place == null) return@drawWithContent
        val wide = 3.dp.toPx()
        val corner = if (last == null) place.topLeft else at.value
        drawRoundRect(
            color, corner + Offset(wide / 2, wide / 2), Size(place.width - wide, place.height - wide),
            CornerRadius(radius.toPx() - wide / 2), style = Stroke(wide),
        )
    }
}

/** A box that lets what is in it be touched and read only while it stays. */
@Composable
internal fun Staying(isGone: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Box(modifier.leaving(isGone), propagateMinConstraints = true) { content() }
