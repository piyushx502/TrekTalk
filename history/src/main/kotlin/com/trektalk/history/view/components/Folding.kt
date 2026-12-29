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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.Cutout
import com.trektalk.design.components.Fold
import com.trektalk.design.components.part
import com.trektalk.design.components.soft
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

    /** True if the part was folded. It then comes out in full. */
    suspend fun unfold(key: Any, gap: Float): Boolean {
        val fold = of(key, gap)?.takeIf { it.isFolded } ?: return false
        val way = if (fold.top > 0f) -fold.top else fold.bottom
        // The list moves by whole pixels.
        if (abs(way) < 1f) return false
        list.animateScrollBy(way, Flow.glideFor(UNFOLD_MILLIS))
        return true
    }
}

/** The width follows the height a little late, like a liquid. */
internal val Fold.liquidWidth: Float get() = 0.94f + 0.06f * following(left)

/** What is drawn without a list, and what is not folded. */
private fun Fold?.orWhole(height: Float) = this ?: Fold(0f, 0f, height)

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
    val startX = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else 0f
    return graphicsLayer {
        val now = fold().orWhole(size.height)
        alpha = soft(part(now.left, 0.3f, 0.8f))
        translationY = now.shift
        scaleX = now.distanceScale
        scaleY = now.distanceScale
        transformOrigin = TransformOrigin(startX, 0.5f)
    }
}

/** A rounded area that gets flatter, with content in its middle that gets smaller. */
@Composable
internal fun FoldingBox(
    fold: () -> Fold?, color: () -> Color, radius: Dp, modifier: Modifier = Modifier, inner: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.CenterStart, content: @Composable BoxScope.() -> Unit,
) {
    val startX = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else 0f
    Box(
        modifier.graphicsLayer {
            val now = fold().orWhole(size.height)
            val inset = size.width * (1 - now.liquidWidth) / 2
            alpha = now.alpha
            shape = Cutout(
                Rect(inset, now.top, size.width - inset, now.top + now.height), minOf(radius.toPx(), now.height / 2),
            )
            clip = true
        }.drawBehind { drawRect(color()) },
        contentAlignment,
    ) {
        Box(
            inner.graphicsLayer {
                val now = fold().orWhole(size.height)
                alpha = now.contentAlpha
                translationY = now.shift
                scaleX = now.distanceScale
                scaleY = now.distanceScale
                val isMiddle = contentAlignment == Alignment.Center
                transformOrigin = TransformOrigin(if (isMiddle) 0.5f else startX, 0.5f)
            },
            contentAlignment, content = content,
        )
    }
}

internal val BoxRadius = 20.dp
