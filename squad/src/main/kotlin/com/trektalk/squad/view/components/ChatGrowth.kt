package com.trektalk.squad.view.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.trektalk.design.components.OpenCard
import com.trektalk.design.components.part
import com.trektalk.design.components.soft
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.PhotoPage
import com.trektalk.design.theme.flowing

/**
 * How a chat grows out of its row, or out of what the search found. [from] is where that stood, and [face] is what was
 * to be seen there. [part] goes from 0 to 1 and is read only while drawing. Without [from] the chat only fades.
 */
internal class ChatGrowth(
    val from: Rect? = null,
    val part: () -> Float = { 1f },
    /** On the way back to the list, which has an SOS button of its own at the same place. */
    val isLeaving: Boolean = false,
    val ground: @Composable () -> Color = { Color.Transparent },
    val radius: Dp = 0.dp,
    val face: @Composable () -> Unit = {},
)

/** One [area] of a page without the [hole], where the button of the page below can be seen and touched. */
private data class PageCut(val area: Rect, val radius: Float, val hole: Rect?) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val whole = RoundRect(area, CornerRadius(radius))
        if (hole == null) return Outline.Rounded(whole)
        val button = Path().apply { addRoundRect(RoundRect(hole, CornerRadius(hole.height / 2))) }
        return Outline.Generic(
            Path().apply {
                addRoundRect(whole)
                op(this, button, PathOperation.Difference)
            },
        )
    }
}

private const val FACE_GONE = 0.28f

/** The page of a chat. [sos] lies over it and is never cut off, because the button must be whole at every moment. */
@Composable
internal fun GrowingPage(
    growth: ChatGrowth, sosButton: @Composable (Modifier) -> Unit, over: @Composable BoxScope.() -> Unit,
    /** A dark page lies over this one, so the SOS button needs its light outline. */
    isDark: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) = Box(Modifier.fillMaxSize()) {
    val from = growth.from
    val at = growth.part
    val radius = with(LocalDensity.current) { growth.radius.toPx() }
    val ground = LocalPageColors.current.ground
    val first = growth.ground()
    val page = remember { Ref<LayoutCoordinates>() }
    var button by remember { mutableStateOf<Rect?>(null) }
    val newest by rememberUpdatedState(growth)

    fun box(size: Size) = Rect(Offset.Zero, size).let { if (from == null) it else flowing(from, it, at()) }
    Box(
        Modifier.fillMaxSize().onPlaced { page.value = it }.graphicsLayer {
            val now = at()
            alpha = when {
                now <= 0f -> 0f
                from == null -> now
                else -> 1f
            }
            val hole = button.takeIf { newest.isLeaving }
            if (now < 1f || hole != null) {
                shape = PageCut(box(size), if (from == null) 0f else radius * (1 - Flow.Glide.transform(now)), hole)
                clip = true
            }
            // Nothing below the page can be touched, also while it is still small.
        }.pointerInput(Unit) { }
            .drawBehind {
                val part = Flow.Glide.transform(at())
                drawRect(if (from == null) ground else lerp(first.compositeOver(ground), ground, part))
            },
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                if (from == null) return@graphicsLayer
                alpha = soft(part(at(), 0.3f, 0.8f))
                translationY = box(size).top
            },
            content = content,
        )
        if (from != null) {
            val showsFace by remember(at) { derivedStateOf { at() < FACE_GONE } }
            val density = LocalDensity.current
            if (showsFace) {
                Box(
                    Modifier.requiredWidth(with(density) { from.width.toDp() }).graphicsLayer {
                        val now = box(page.value?.size?.toSize() ?: size)
                        alpha = 1 - soft(part(at(), 0f, FACE_GONE))
                        translationX = now.left
                        translationY = now.top
                    }.align(AbsoluteAlignment.TopLeft).clearAndSetSemantics { },
                ) { growth.face() }
            }
        }
        over()
    }
    if (!growth.isLeaving) {
        CompositionLocalProvider(LocalPageColors provides if (isDark) PhotoPage else LocalPageColors.current) {
            ChatSos(sosButton, Modifier.align(Alignment.TopCenter)) { place ->
                page.value?.takeIf { it.isAttached }?.let { button = it.localBoundingBoxOf(place, clipBounds = false) }
            }
        }
    }
}

/** What a chat grows out of, and shrinks back to. It outlives the list and the chat. */
@Stable
class ChatCard {
    internal val place = OpenCard()
    private var ground: @Composable () -> Color = { Color.Transparent }
    private var radius = 0.dp
    private var face: @Composable () -> Unit = {}

    /** The [face] must be as up to date on the way back as the list, so it reads what it shows by itself. */
    internal fun open(
        key: Any, at: Rect, radius: Dp, ground: @Composable () -> Color, face: @Composable () -> Unit,
    ) {
        this.radius = radius
        this.ground = ground
        this.face = face
        place.open(key, at)
    }

    internal fun growth(key: Any, part: () -> Float, isLeaving: Boolean) =
        ChatGrowth(place.placeOf(key), part, isLeaving, ground, radius, face)
}
