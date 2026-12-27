package com.trektalk.design.components

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.flow.first

/** A card takes so long to grow into its page, and to shrink back. */
const val GROW_MILLIS = 850

/** If the card of a page is not known, the page only fades. */
private const val NO_CARD_MILLIS = 200

/** Like [soft], but even calmer at both ends. For long ways. */
fun calm(part: Float): Float = part * part * part * (part * (part * 6 - 15) + 10)

/**
 * The card that grows into a page, and where it stood in the list. It outlives both screens, but not a turn of the
 * phone, after which the card is somewhere else. Each card has a key.
 */
@Stable
class OpenCard {
    private var key: Any? by mutableStateOf(null)
    private var place: Rect by mutableStateOf(Rect.Zero)

    /** Only a tap on a card lets the page grow. A page that comes back with its tab is there at once. */
    internal var isOpening = false
        private set

    private val closed = mutableFloatStateOf(0f)
    private var part: State<Float> by mutableStateOf(closed)

    fun open(key: Any, place: Rect) {
        this.key = key
        this.place = place
        isOpening = true
    }

    internal fun isFor(key: Any) = this.key == key

    /** Null if the page was not opened from its card, or the phone was turned since. */
    fun placeOf(key: Any): Rect? = place.takeIf { isFor(key) }

    /** The card no longer exists. */
    fun forget(key: Any) {
        if (isFor(key)) this.key = null
    }

    /** The card is not in the list while its page is on the way. */
    fun hides(key: Any) = isFor(key) && part.value > 0f

    internal fun follow(part: State<Float>) {
        this.part = part
    }

    internal fun arrived() {
        isOpening = false
    }

    internal fun left(expected: State<Float>) {
        if (part === expected) {
            part = closed
            isOpening = false
            key = null
            place = Rect.Zero
        }
    }
}

/**
 * How far the page has grown out of its card, from 0 to 1. It belongs to the change of the screens, so a finger that
 * swipes back moves it too. [isBackInList] tells whether the next screen is the list. Every other is there at once.
 */
@Composable
fun AnimatedContentScope.growth(card: OpenCard, key: Any, isBackInList: () -> Boolean): () -> Float {
    val wasTapped = remember { card.isOpening && card.isFor(key) }
    var hasArrived by remember { mutableStateOf(false) }
    val part = transition.animateFloat(
        transitionSpec = {
            val moves = if (initialState == EnterExitState.PreEnter) wasTapped else isBackInList()
            when {
                !moves -> snap()
                card.isFor(key) -> tween(GROW_MILLIS, easing = LinearEasing)
                else -> tween(NO_CARD_MILLIS, easing = LinearEasing)
            }
        },
        label = "page",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    DisposableEffect(card, part) {
        if (card.isFor(key)) card.follow(part)
        onDispose { card.left(part) }
    }
    LaunchedEffect(part) {
        snapshotFlow { part.value }.first { it >= 1f }
        hasArrived = true
        card.arrived()
    }
    return { if (wasTapped || hasArrived) part.value else 1f }
}
