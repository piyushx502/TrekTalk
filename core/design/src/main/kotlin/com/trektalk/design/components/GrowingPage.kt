package com.trektalk.design.components

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.flowing
import com.trektalk.design.theme.following
import kotlin.reflect.KClass

/** The pages that grow out of the place that was tapped. The app says which page opens or closes. */
class GrownPages {
    private val places = mutableMapOf<KClass<*>, Offset>()

    /** The page that is just being opened. Every other one is there at once. */
    var opening: KClass<*>? = null

    /** The page that goes back into its place. */
    var closing: KClass<*>? = null

    /** Null if no finger opened it. It then grows out of the middle. */
    fun from(page: KClass<*>, place: Offset?) {
        if (place == null) places.remove(page) else places[page] = place
    }

    fun placeOf(page: KClass<*>): Offset? = places[page]
}

/** Null where pages are shown alone, as in pictures and tests. */
val LocalGrownPages = staticCompositionLocalOf<GrownPages?> { null }

/** The round place that a page grows out of. */
private val Seed = 56.dp
private val SeedRound = 28.dp
private val Rise = 14.dp

/** What of a page of this [whole] size can be seen, or null if nothing is cut off. */
internal fun pageArea(at: Offset?, whole: Rect, seed: Float, part: Float): Rect? =
    if (part >= 1f) null else flowing(Rect(at ?: whole.center, seed / 2), whole, part.coerceAtLeast(0f))

/** How much of what is on the page is seen. It comes when the page is nearly open. */
internal fun contentShown(part: Float): Float =
    if (part >= 1f) 1f else Flow.Soft.transform((following(part) - 0.32f) / 0.42f)

/**
 * A page that grows out of the tapped place like a liquid, and goes back into it. It belongs to the change of the
 * screens, so a finger that swipes back moves it too, and it can turn around at any moment.
 */
@Composable
fun AnimatedContentScope.GrowingPage(page: KClass<*>, content: @Composable () -> Unit) {
    val grown = LocalGrownPages.current ?: return content()
    val wasOpening = remember { grown.opening == page }
    val place = remember { grown.placeOf(page) }
    val window = LocalWindowInfo.current.containerDpSize
    val part = transition.animateFloat(
        transitionSpec = {
            val moves = grown.closing == page || (wasOpening && targetState == EnterExitState.Visible)
            if (moves) tween(Flow.time(window.height), easing = LinearEasing) else snap()
        },
        label = "grow",
    ) {
        when (it) {
            EnterExitState.PreEnter -> if (wasOpening) 0f else 1f
            EnterExitState.Visible -> 1f
            EnterExitState.PostExit -> if (grown.closing == page) 0f else 1f
        }
    }
    Box(Modifier.fillMaxSize().grownFrom(place) { part.value }, propagateMinConstraints = true) {
        Box(
            Modifier.graphicsLayer {
                val seen = contentShown(part.value)
                alpha = seen
                translationY = (1 - seen) * Rise.toPx()
            },
            propagateMinConstraints = true,
        ) { content() }
    }
}

/** Cuts the page to where it has come, on a ground that changes from a card's colour to the page's. */
private fun Modifier.grownFrom(place: Offset?, part: () -> Float): Modifier = composed {
    val colors = LocalPageColors.current
    graphicsLayer {
        val now = part()
        // The last bit of the round place fades, or it would leave with a blink.
        alpha = (now * FADE_PART).coerceIn(0f, 1f)
        val area = pageArea(place, Rect(Offset.Zero, size), Seed.toPx(), now)
        if (area != null) {
            val round = SeedRound.toPx() * (1 - following(now))
            shape = Cutout(area, round.coerceAtMost(area.minDimension / 2))
            clip = true
        }
    }.drawBehind { drawRect(lerp(colors.card, colors.ground, Flow.Soft.transform(following(part()) * 1.3f))) }
}

private const val FADE_PART = 8f

/** For what lies over something that stands still, such as a map: it only appears, softly. */
fun Modifier.appearsSoftly(): Modifier = composed {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(shown) { shown.animateTo(1f, Flow.open()) }
    graphicsLayer { alpha = shown.value }
}
