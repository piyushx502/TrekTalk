package com.trektalk.design.components

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.trektalk.design.R
import com.trektalk.design.theme.KeyShape
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import kotlinx.coroutines.delay

/** The name of a screen. With [hasBack] an arrow does the same as the phone's own way back. */
@Composable
fun ScreenTitle(
    text: String, modifier: Modifier = Modifier, hasBack: Boolean = false, action: @Composable () -> Unit = {},
) {
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp)
            .padding(start = if (hasBack) Space.xs else Space.l, end = Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasBack) IconAction(R.drawable.ic_back, stringResource(R.string.back), onClick = { back?.onBackPressed() })
        Text(
            text,
            Modifier.weight(1f).padding(start = if (hasBack) Space.xs else 0.dp, top = Space.s, bottom = Space.s)
                .semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
        )
        action()
    }
}

/** The name of a part of a screen. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)

/** A thin line between rows. */
@Composable
fun Rule(modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().heightIn(min = Line.rule).background(MaterialTheme.colorScheme.outlineVariant))

/** Something the user should know. A problem has a triangle and an amber ground, never the red of an SOS. */
@Composable
fun Notice(
    text: String, modifier: Modifier = Modifier, isProblem: Boolean = false,
    action: @Composable () -> Unit = {
    },
) {
    val colors = MaterialTheme.colorScheme
    val content = if (isProblem) colors.onErrorContainer else colors.onSurface
    Column(
        modifier.fillMaxWidth()
            .background(if (isProblem) colors.errorContainer else colors.surfaceContainer, MaterialTheme.shapes.small)
            .padding(Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            Icon(painterResource(if (isProblem) R.drawable.ic_warning else R.drawable.ic_info), null, tint = content)
            Text(
                text, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                color = content, style = MaterialTheme.typography.bodyLarge,
            )
        }
        action()
    }
}

enum class StateLook { Good, Waiting, Problem }

/** The state of something in a few words. A full square, an empty one or a triangle says the same. */
@Composable
fun StateLine(
    text: String, look: StateLook, modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleSmall,
) {
    val colors = MaterialTheme.colorScheme
    val color = when (look) {
        StateLook.Good -> colors.tertiary
        StateLook.Waiting -> colors.onSurfaceVariant
        StateLook.Problem -> colors.error
    }
    Row(modifier, Arrangement.spacedBy(Space.s), Alignment.CenterVertically) {
        if (look == StateLook.Problem) {
            Icon(painterResource(R.drawable.ic_warning), null, Modifier.size(20.dp), tint = color)
        } else {
            // Not round, because only the SOS button is.
            Canvas(Modifier.size(14.dp)) {
                val width = Line.strong.toPx()
                if (look == StateLook.Good) {
                    drawRect(color)
                } else {
                    val inner = Size(size.width - width, size.height - width)
                    drawRect(color, Offset(width / 2, width / 2), inner, style = Stroke(width))
                }
            }
        }
        Text(
            text,
            Modifier.weight(1f, fill = false).semantics {
                liveRegion = LiveRegionMode.Polite
            },
            color, style = style,
        )
    }
}

/** A row that opens something or holds one fact. The whole row is as wide as the screen, up to the width of a list. */
@Composable
fun InfoRow(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) = Row(
    modifier.fillMaxWidth().heightIn(min = TouchSize.button).padding(horizontal = Space.l, vertical = Space.m),
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    leading?.invoke()
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (detail != null) {
            Text(
                detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    trailing?.invoke()
}

/** The arrow at the end of a row that opens something. */
@Composable
fun Chevron() = Icon(painterResource(R.drawable.ic_chevron), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)

/** A screen without content yet: what will be here, and the one thing to do about it. */
@Composable
fun EmptyState(
    text: String, @DrawableRes icon: Int, modifier: Modifier = Modifier, action: @Composable () -> Unit = {},
) = Box(modifier.fillMaxSize(), Alignment.Center) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).widthIn(max = MaxWidth.text).padding(Space.xl),
        Arrangement.spacedBy(Space.l), Alignment.CenterHorizontally,
    ) {
        // Shaped like the key that will fill this screen.
        Box(
            Modifier.size(width = 112.dp, height = 88.dp).background(LocalDeckColors.current.ground, KeyShape.Go),
            Alignment.Center,
        ) { Icon(painterResource(icon), null, Modifier.size(40.dp), tint = LocalDeckColors.current.content) }
        Text(text, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        action()
    }
}

/** Says that something is loading, but only if it takes long enough to be noticed. */
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    var isSlow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(400)
        isSlow = true
    }
    Box(modifier.fillMaxSize().padding(Space.xl), Alignment.Center) {
        if (isSlow) Text(stringResource(R.string.loading), color = LocalContentColor.current)
    }
}
