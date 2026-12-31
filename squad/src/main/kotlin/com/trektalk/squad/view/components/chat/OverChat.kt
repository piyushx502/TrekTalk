package com.trektalk.squad.view.components.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.trektalk.design.components.*
import com.trektalk.design.components.part
import com.trektalk.design.theme.*
import com.trektalk.squad.view.components.*

/**
 * A page that lies over the chat, below the SOS button of the chat. So the button stays the same one at the same
 * place, whatever opens or closes. [page] is null if there is none. It keeps its content while it goes. A page that
 * [isRising] comes up like a sheet. One with a place [from] which it was opened grows out of there and goes back.
 */
@Composable
internal fun <T : Any> OverChat(
    page: T?, key: (T) -> Any, onBack: () -> Unit, isRising: (T) -> Boolean = { false }, from: (T) -> Rect? = { null },
    content: @Composable (T) -> Unit,
) {
    // A page never goes away from under a finger on the SOS button.
    BackHandler(page != null) { if (!SosTouch.isHeld) onBack() }
    AnimatedContent(
        page, Modifier.fillMaxSize(),
        transitionSpec = { EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished using null },
        contentKey = { it?.let(key) }, label = "over the chat",
    ) { shown ->
        if (shown == null) return@AnimatedContent
        val start = remember { from(shown) }
        val rises = remember { isRising(shown) }
        // Even in time. Each movement has its own pace on top of it.
        val way by transition.animateFloat({ tween(GLIDE_MILLIS, easing = LinearEasing) }, label = "page") {
            if (it == EnterExitState.Visible) 1f else 0f
        }
        Staying(transition.targetState != EnterExitState.Visible, Modifier.fillMaxSize().comes(rises, start) { way }) {
            content(shown)
        }
    }
}

private fun Modifier.comes(rises: Boolean, from: Rect?, way: () -> Float): Modifier = graphicsLayer {
    val now = way()
    when {
        rises -> {
            alpha = if (now <= 0f) 0f else 1f
            translationY = (1 - Flow.Glide.transform(now)) * size.height
            if (now < 1f) {
                shape = RoundedCornerShape(topStart = PageRadius, topEnd = PageRadius)
                clip = true
            }
        }

        from != null -> {
            alpha = soft(part(now, 0f, SEEN))
            if (now < 1f) {
                val box = flowing(from, Rect(Offset.Zero, size), now)
                shape = Cutout(box, BubbleRadius.toPx() * (1 - Flow.Glide.transform(now)))
                clip = true
            }
        }

        else -> alpha = soft(now)
    }
}

private val PageRadius = 32.dp
private val BubbleRadius = 22.dp

/** A growing page is whole to see after this part of its way. */
private const val SEEN = 0.25f

/** Fills the page and also the bar of the phone, which is above the page. */
@Composable
internal fun Modifier.groundAndBar(color: Color, alpha: () -> Float = { 1f }): Modifier {
    val insets = ViewCompat.getRootWindowInsets(LocalView.current)
    val bar = insets?.getInsets(WindowInsetsCompat.Type.systemBars())?.top ?: 0
    return drawBehind {
        drawRect(color, Offset(0f, -bar.toFloat()), Size(size.width, size.height + bar), alpha())
    }
}

/** Nothing below it can be touched. */
@Composable
internal fun OverPage(title: String, content: @Composable BoxScope.() -> Unit) = Box(
    Modifier.fillMaxSize().semantics { paneTitle = title }.pointerInput(Unit) { }
        .groundAndBar(LocalPageColors.current.ground),
    content = content,
)

/** As high as the head of the chat, and it leaves room for the SOS button too. */
@Composable
internal fun OverHead(
    icon: Int, close: String, title: String, text: String, onClose: () -> Unit, modifier: Modifier = Modifier,
) = Row(
    modifier.widthIn(max = MaxWidth.list).fillMaxWidth().padding(horizontal = Space.l, vertical = Space.xs)
        .heightIn(min = HeadHeight),
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    PillSign(icon, close, onClose)
    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
        Text(
            title, color = page.content, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp),
        )
        QuietText(text, maxLines = if (isTextLarge()) 2 else 1, overflow = TextOverflow.Ellipsis)
    }
    Spacer(Modifier.width(TouchSize.sos))
}
