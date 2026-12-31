package com.trektalk.history.view.components

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.*
import com.trektalk.design.components.*
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.following
import kotlin.math.abs

/**
 * How the parts of the details fold in their [list]. Everything is read only while drawing. Without animations,
 * nothing folds.
 */
@Stable
internal class Folding(val list: LazyListState, private val isOn: Boolean) {
    /** Below the part with this [key] are so many pixels of room, which do not belong to it. */
    fun of(key: Any, gap: Float): Fold? = if (isOn) list.layoutInfo.fold(key, gap) else null
}

/** Scrolls until a folded part is there in full. False if it was not folded. */
internal suspend fun LazyListState.unfold(fold: Fold?, hasAnimations: Boolean = true): Boolean {
    if (fold == null) return false
    val way = if (fold.top > 0f) -fold.top else fold.bottom
    // The list moves by whole pixels.
    if (abs(way) < 1f) return false
    if (hasAnimations) animateScrollBy(way, Flow.glideFor(UNFOLD_MILLIS)) else dispatchRawDelta(way)
    return true
}

/** The width follows the height a little late, like a liquid. */
internal val Fold.liquidWidth: Float get() = 0.94f + 0.06f * following(left)

/** What is drawn without a list, and what is not folded. */
internal fun Fold?.orWhole(height: Float) = this ?: Fold(0f, 0f, height)

/** The middle of the side where a line begins. */
@Composable
internal fun startOfLine(): TransformOrigin =
    TransformOrigin(if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else 0f, 0.5f)

internal fun GraphicsLayerScope.scaleTo(scale: Float, from: TransformOrigin) {
    scaleX = scale
    scaleY = scale
    transformOrigin = from
}

/** Cuts a rounded area down to what is left of it. */
internal fun GraphicsLayerScope.cutTo(fold: Fold, radius: Dp) {
    val inset = size.width * (1 - fold.liquidWidth) / 2
    alpha = fold.alpha
    shape = Cutout(
        Rect(inset, fold.top, size.width - inset, fold.top + fold.height), minOf(radius.toPx(), fold.height / 2),
    )
    clip = true
}

/** What is left of a drawing is all of it, only flatter. It ends exactly at the line. */
internal fun Modifier.foldsFlat(fold: () -> Fold?): Modifier = graphicsLayer {
    val now = fold().orWhole(size.height)
    alpha = soft(part(now.left, 0f, 0.5f))
    scaleX = now.liquidWidth
    scaleY = now.left
    transformOrigin = TransformOrigin(0.5f, if (now.isFolded) now.top / (now.top + now.bottom) else 0.5f)
}

/** Words get smaller and fade, but are never squeezed. */
@Composable
internal fun Modifier.foldsWords(fold: () -> Fold?): Modifier {
    val start = startOfLine()
    return graphicsLayer {
        val now = fold().orWhole(size.height)
        alpha = soft(part(now.left, 0.3f, 0.8f))
        translationY = now.shift
        scaleTo(now.distanceScale, start)
    }
}

/** A rounded area that gets flatter, with content in its middle that gets smaller. */
@Composable
internal fun FoldingBox(
    fold: () -> Fold?, color: () -> Color, radius: Dp, modifier: Modifier = Modifier, inner: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val start = startOfLine()
    Box(
        modifier.graphicsLayer { cutTo(fold().orWhole(size.height), radius) }.drawBehind { drawRect(color()) },
        Alignment.CenterStart,
    ) {
        Box(
            inner.graphicsLayer {
                val now = fold().orWhole(size.height)
                alpha = now.contentAlpha
                translationY = now.shift
                scaleTo(now.distanceScale, start)
            },
            Alignment.CenterStart, content = content,
        )
    }
}

internal val BoxRadius = 20.dp
