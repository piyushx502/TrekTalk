package com.trektalk.squad.view.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.squad.R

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

/** Something that a tap does. Nothing flashes, and screen readers call it a button and say the [label]. */
internal fun Modifier.tappable(label: String? = null, enabled: Boolean = true, onTap: () -> Unit): Modifier = clickable(
    interactionSource = null, indication = null, enabled = enabled, onClickLabel = label, role = Role.Button,
    onClick = onTap,
)

/** An answer with its words for screen readers, if the [text] alone is not enough. */
internal class Answer(val text: String, val spoken: String? = null, val onClick: () -> Unit)

/** Two answers beside each other, or below each other if the text is large. */
@Composable
internal fun Answers(quiet: Answer, main: Answer, modifier: Modifier = Modifier, enabled: Boolean = true) {
    if (isTextLarge()) {
        Column(modifier, Arrangement.spacedBy(10.dp)) {
            AnswerButton(main, enabled, Modifier.fillMaxWidth())
            AnswerButton(quiet, enabled, Modifier.fillMaxWidth(), isQuiet = true)
        }
    } else {
        Row(modifier, Arrangement.spacedBy(10.dp)) {
            AnswerButton(quiet, enabled, Modifier.weight(1f), isQuiet = true)
            AnswerButton(main, enabled, Modifier.weight(1f))
        }
    }
}

@Composable
private fun AnswerButton(answer: Answer, enabled: Boolean, modifier: Modifier, isQuiet: Boolean = false) =
    PillButton(answer.text, answer.onClick, modifier, null, isQuiet, enabled, answer.spoken)

/** The first [few] of something, and a line that brings out the rest. */
@Composable
internal fun <T> FirstFew(all: List<T>, few: Int, row: @Composable (T) -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    // A line that brings out only one more would take as much room as that one.
    val first = if (all.size > few + 1) few else all.size
    for (one in all.take(first)) row(one)
    if (first == all.size) return
    FlowRoom(isOpen) { Staying(!isOpen) { Column { for (one in all.drop(first)) row(one) } } }
    val words = if (isOpen) {
        stringResource(R.string.squad_show_less)
    } else {
        stringResource(R.string.squad_show_more, all.size - first)
    }
    Text(
        words,
        Modifier.fillMaxWidth().tappable { isOpen = !isOpen }
            .heightIn(min = TouchSize.least).wrapContentHeight().padding(horizontal = 14.dp),
        LocalPageColors.current.content, style = MaterialTheme.typography.titleSmall,
    )
}
