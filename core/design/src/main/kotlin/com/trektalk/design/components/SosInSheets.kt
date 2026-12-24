package com.trektalk.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * Whether a finger holds an SOS button. A sheet that went away under it would stop the SOS, so everything that closes a
 * sheet without being asked waits until the finger is lifted.
 */
object SosTouch {
    private var fingers by mutableIntStateOf(0)
    val isHeld: Boolean get() = fingers > 0

    /** Call it when the finger comes down, and [ended] when it is lifted or the button is gone. */
    fun began() {
        fingers++
    }

    fun ended() {
        fingers--
    }

    suspend fun awaitEnd() {
        snapshotFlow { isHeld }.first { !it }
    }
}

/** The newest [value], or while an SOS button is held the one from before. */
@Composable
fun <T> keptDuringSos(value: T): T {
    val last = remember { arrayOf<Any?>(value) }
    if (!SosTouch.isHeld) last[0] = value
    @Suppress("UNCHECKED_CAST") // Only values of this type are put in.
    return last[0] as T
}

/** Shows a short message in the sheet around it. Null outside of sheets. A sheet hides the messages of the app. */
val LocalSheetMessage = staticCompositionLocalOf<((String) -> Unit)?> { null }

private const val MESSAGE_MILLIS = 5_000L

/** The message that a sheet shows. */
internal class SheetMessage {
    var current by mutableStateOf<ShortMessage?>(null)

    fun show(text: String) {
        current = ShortMessage(text)
    }
}

/**
 * A message lies over the lower edge of a sheet, so nothing moves and the SOS button above it stays free. A tap takes
 * it away and goes no further, because a button that cannot be undone may be hidden below it.
 */
@Composable
internal fun SheetWithMessages(
    shown: SheetMessage = remember { SheetMessage() }, content: @Composable () -> Unit,
) = Box {
    val message = shown.current
    CompositionLocalProvider(LocalSheetMessage provides shown::show, content)
    val manager = LocalAccessibilityManager.current
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        // Some people have asked their phone for more time to read.
        val wanted = manager?.calculateRecommendedTimeoutMillis(MESSAGE_MILLIS, containsText = true) ?: 0
        delay(maxOf(wanted, MESSAGE_MILLIS))
        shown.current = null
    }
    // Always there, so that screen readers notice when the text comes.
    Box(
        Modifier.align(Alignment.BottomCenter).padding(Space.l).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        val page = LocalPageColors.current
        message?.let {
            Text(
                it.text,
                Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures { shown.current = null } }
                    .background(page.content, RoundedCornerShape(20.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                page.ground, style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}

/** Not a data class: the same words a second time are a new message, which stays as long as the first. */
internal class ShortMessage(val text: String)
