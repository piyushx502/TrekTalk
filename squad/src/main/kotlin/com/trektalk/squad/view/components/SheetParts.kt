package com.trektalk.squad.view.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.LocalSheetRoom
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.components.rememberPicture
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.head
import com.trektalk.squad.R
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.take

/** What a sheet needs besides its head and its body: the handle and the edge below. */
private val AroundSheet = 68.dp

/** A strip of the page above a sheet that stands alone. */
private val AboveSheet = 32.dp

/** In a lower window the whole sheet scrolls, and not only its body. */
private val LeastBody = 150.dp

/**
 * A sheet of the Squad tab. The [head] stays in sight, and the SOS button stands where it is on the page. What became
 * of something that was done here is told in the sheet.
 */
@Composable
internal fun SquadSheet(
    news: SquadNews, onClose: () -> Unit, sosButton: @Composable (Modifier) -> Unit, head: @Composable () -> Unit,
    content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit,
) {
    DisposableEffect(news) {
        news.sheetOpened()
        onDispose { news.sheetClosed() }
    }
    PageSheet(null, onClose, sosButton) { close -> SheetBody(head, news.problem) { content(close) } }
}

@Composable
internal fun SheetBody(
    head: @Composable () -> Unit, problem: String? = null, content: @Composable ColumnScope.() -> Unit,
) = Column(Modifier.fillMaxWidth()) {
    val density = LocalDensity.current
    var headHeight by remember { mutableStateOf(0.dp) }
    Column(Modifier.fillMaxWidth().onSizeChanged { headHeight = with(density) { it.height.toDp() } }) {
        head()
        Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            if (problem != null) ProblemLine(problem, Modifier.padding(horizontal = Space.xs, vertical = Space.s))
        }
    }
    val bars = WindowInsets.safeDrawing.asPaddingValues()
    val most = LocalSheetRoom.current ?: (
        LocalWindowInfo.current.containerDpSize.height - AboveSheet - bars.calculateTopPadding() -
            bars.calculateBottomPadding()
        )
    val room = most - headHeight - AroundSheet
    Column(
        Modifier.padding(top = Space.m).fillMaxWidth().heightIn(max = room.coerceAtLeast(LeastBody))
            .verticalScroll(rememberScrollState()),
        content = content,
    )
}

@Composable
internal fun SheetHead(title: String, text: String? = null) = Column {
    Text(
        title, Modifier.padding(horizontal = Space.xs).semantics { heading() }, LocalPageColors.current.content,
        maxLines = 4, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge,
    )
    if (text != null) SheetText(text, Modifier.padding(top = Space.s))
}

@Composable
internal fun SheetText(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.padding(horizontal = Space.xs), LocalPageColors.current.quiet,
    style = MaterialTheme.typography.bodyMedium,
)

/** A group of rows in a sheet. */
@Composable
internal fun SheetCard(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(LocalPageColors.current.card, RoundedCornerShape(24.dp))
        .padding(vertical = 6.dp),
    content = content,
)

@Composable
internal fun CardTitle(text: String) = Text(
    text, Modifier.padding(horizontal = 14.dp, vertical = 6.dp).semantics { heading() },
    LocalPageColors.current.content, style = MaterialTheme.typography.titleMedium,
)

/** The first letter of a person. The name stands beside it, so it is silent. */
@Composable
internal fun LetterTile(name: String, color: Color = LocalPageColors.current.tile, picture: ByteArray? = null) = Box(
    Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(color).clearAndSetSemantics { },
    Alignment.Center,
) {
    val image = rememberPicture(picture)
    if (image != null) {
        Image(image, null, Modifier.size(44.dp), contentScale = ContentScale.Crop)
    } else {
        // The square does not grow with the phone's text, so the letter does not either.
        val height = with(LocalDensity.current) { 21.dp.toSp() }
        Text(
            firstLetter(name), color = LocalPageColors.current.content, fontSize = height, lineHeight = height,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** The first sign as people see it, so that an emoji is not cut in half. */
internal fun firstLetter(name: String): String = name.trim().let {
    if (it.isEmpty()) "?" else it.substring(0, it.offsetByCodePoints(0, 1)).uppercase()
}

/** An answer with its words for screen readers, if the [text] alone is not enough. */
internal class Answer(val text: String, val spoken: String? = null, val onClick: () -> Unit)

/** Two answers beside each other, or below each other if the text is large. */
@Composable
internal fun Answers(quiet: Answer, main: Answer, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val first = @Composable { place: Modifier ->
        PillButton(quiet.text, quiet.onClick, place, isQuiet = true, enabled = enabled, description = quiet.spoken)
    }
    val second = @Composable { place: Modifier ->
        PillButton(main.text, main.onClick, place, enabled = enabled, description = main.spoken)
    }
    if (isTextLarge()) {
        Column(modifier, Arrangement.spacedBy(10.dp)) {
            second(Modifier.fillMaxWidth())
            first(Modifier.fillMaxWidth())
        }
    } else {
        Row(modifier, Arrangement.spacedBy(10.dp)) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    }
}

private const val FOLD_MILLIS = 460

/** The first [few] of something, and a line that brings out the rest. */
@Composable
internal fun <T> FirstFew(all: List<T>, few: Int, row: @Composable (T) -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    // A line that brings out only one more would take as much room as that one.
    val canFold = all.size > few + 1
    val first = if (canFold) few else all.size
    for (one in all.take(first)) row(one)
    if (!canFold) return
    AnimatedVisibility(
        isOpen, enter = expandVertically(tween(FOLD_MILLIS)), exit = shrinkVertically(tween(FOLD_MILLIS)),
    ) { Column { for (one in all.drop(first)) row(one) } }
    val words = if (isOpen) {
        stringResource(R.string.squad_show_less)
    } else {
        stringResource(R.string.squad_show_more, all.size - first)
    }
    Text(
        words,
        Modifier.fillMaxWidth()
            .clickable(interactionSource = null, indication = null, role = Role.Button) { isOpen = !isOpen }
            .heightIn(min = TouchSize.least).wrapContentHeight().padding(horizontal = 14.dp),
        LocalPageColors.current.content, style = MaterialTheme.typography.titleSmall,
    )
}
