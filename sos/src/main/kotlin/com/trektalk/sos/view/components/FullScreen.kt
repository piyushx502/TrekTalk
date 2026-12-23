package com.trektalk.sos.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.scrollsVisibly
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.Space
import com.trektalk.sos.view.util.RedDialogWindow

/** How much room a red page has. */
internal enum class Room {
    /** Enough also for the large dial. */
    Tall,
    Enough,

    /** Too low for everything: a small phone or very large text. Only the most important keys keep their place. */
    Low,

    /** Wide. The keys stand beside the rest. */
    Beside,
}

/** What stands where on a red page. Every part is told how much room there is. */
internal class RedParts(
    /** Who needs help, or how far the own SOS got. */
    val status: @Composable ColumnScope.(Room) -> Unit,
    /** What is known. If it is too long, only this scrolls. */
    val facts: @Composable ColumnScope.(Room) -> Unit,
    /** Keys above Call 112. They may come, go and grow, always upwards. */
    val actions: @Composable ColumnScope.(Room) -> Unit,
    val call: @Composable () -> Unit,
    /**
     * Keys below Call 112. They must always have the same height, or Call 112 would move. With [Room.Low], a page that
     * has them keeps only Call 112 in sight, and its facts must have all the other keys.
     */
    val below: (@Composable ColumnScope.() -> Unit)? = null,
)

/** Red over everything. Screen readers say the [title] when it opens. */
@Composable
internal fun FullScreen(title: String, onDismiss: () -> Unit, parts: RedParts) = Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(
        dismissOnClickOutside = false,
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
    ),
) {
    RedDialogWindow()
    RedPage(title, parts)
}

// Heights for text of the ordinary size. With larger text, a window counts as lower than it is.

/** Lower than this, the keys would push everything else out of sight. */
private val EnoughHeight = 640.dp

private val TallHeight = 780.dp

/** Call 112 has a fixed place in every window, and nothing that changes above it can move it. */
@Composable
internal fun RedPage(title: String, parts: RedParts) =
    Surface(Modifier.fillMaxSize().semantics { paneTitle = title }, color = SosRed, contentColor = Color.White) {
        BoxWithConstraints(Modifier.safeDrawingPadding(), Alignment.TopCenter) {
            if (isPanelBeside(maxWidth, maxHeight)) {
                Beside(parts)
            } else {
                val height = maxHeight / LocalDensity.current.fontScale
                val room = when {
                    height < EnoughHeight -> Room.Low
                    height < TallHeight -> Room.Enough
                    else -> Room.Tall
                }
                Stacked(parts, maxHeight, room)
            }
        }
    }

@Composable
private fun Stacked(parts: RedParts, height: Dp, room: Room) = Column(
    Modifier.widthIn(max = MaxWidth.action).fillMaxSize(),
) {
    if (room == Room.Low) {
        Column(Modifier.weight(1f).scrollsVisibly(Color.White)) {
            parts.status(this, room)
            Facts(parts, room)
        }
    } else {
        // A list of long names scrolls by itself before it could push the keys away.
        Column(Modifier.heightIn(max = height * 0.4f).scrollsVisibly(Color.White)) { parts.status(this, room) }
        Column(Modifier.weight(1f).scrollsVisibly(Color.White)) { Facts(parts, room) }
    }
    WhiteLine(Modifier.fillMaxWidth().height(Line.strong))
    Column(Modifier.padding(horizontal = Space.l).padding(top = Space.m, bottom = Space.l)) {
        if (room != Room.Low || parts.below == null) {
            Column(
                Modifier.padding(bottom = Space.m).heightIn(max = height * 0.4f)
                    .scrollsVisibly(Color.White, outside = Space.m),
                Arrangement.spacedBy(Space.m),
            ) { parts.actions(this, room) }
        }
        parts.call()
        if (room != Room.Low && parts.below != null) {
            Column(Modifier.padding(top = Space.m), Arrangement.spacedBy(Space.m), content = parts.below)
        }
    }
}

@Composable
private fun Beside(parts: RedParts) = Row(Modifier.widthIn(max = MaxWidth.action * 2).fillMaxHeight()) {
    Column(Modifier.weight(1.15f).fillMaxHeight().scrollsVisibly(Color.White)) {
        parts.status(this, Room.Beside)
        Facts(parts, Room.Beside)
    }
    WhiteLine(Modifier.fillMaxHeight().widthIn(min = Line.strong))
    Column(Modifier.weight(1f).padding(horizontal = Space.l).padding(top = Space.m, bottom = Space.l)) {
        Box(Modifier.weight(1f), Alignment.BottomCenter) {
            Column(Modifier.scrollsVisibly(Color.White, outside = Space.m), Arrangement.spacedBy(Space.m)) {
                parts.below?.invoke(this)
                parts.actions(this, Room.Beside)
            }
        }
        Box(Modifier.padding(top = Space.m)) { parts.call() }
    }
}

@Composable
private fun Facts(parts: RedParts, room: Room) = Column(
    Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.m), Arrangement.spacedBy(Space.l),
) { parts.facts(this, room) }

/** Where the keys begin. */
@Composable
private fun WhiteLine(modifier: Modifier) = Box(modifier.background(Color.White))
