package com.trektalk.squad.view.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.trektalk.design.components.PillSign
import com.trektalk.design.components.SosTouch
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize

private const val FADE_MILLIS = 460

/**
 * A page that lies over the chat, below the SOS button of the chat. So the button stays the same one at the same
 * place, whatever opens or closes. [page] is null if there is none. It keeps its content while it fades.
 */
@Composable
internal fun <T : Any> OverChat(page: T?, key: (T) -> Any, onBack: () -> Unit, content: @Composable (T) -> Unit) {
    // A page never goes away from under a finger on the SOS button.
    BackHandler(page != null) { if (!SosTouch.isHeld) onBack() }
    AnimatedContent(
        page, Modifier.fillMaxSize(),
        transitionSpec = {
            fadeIn(tween(FADE_MILLIS, easing = FastOutSlowInEasing)) togetherWith
                fadeOut(tween(FADE_MILLIS, easing = FastOutSlowInEasing)) using null
        },
        contentKey = { it?.let(key) }, label = "over the chat",
    ) { shown -> if (shown != null) content(shown) }
}

/** The ground also lies behind the bar of the phone, which is above the page. Nothing below it can be touched. */
@Composable
internal fun OverPage(title: String, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val ground = LocalPageColors.current.ground
    val barTop = LocalView.current.let { view ->
        ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.systemBars())?.top ?: 0
    }
    Box(
        modifier.fillMaxSize().semantics { paneTitle = title }.pointerInput(Unit) { }.drawBehind {
            drawRect(ground, Offset(0f, -barTop.toFloat()), Size(size.width, size.height + barTop))
        },
        content = content,
    )
}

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
        Text(
            text, color = page.quiet, maxLines = if (isTextLarge()) 2 else 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    Spacer(Modifier.width(TouchSize.sos))
}
