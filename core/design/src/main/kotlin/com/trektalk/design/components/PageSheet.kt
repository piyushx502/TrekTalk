package com.trektalk.design.components

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trektalk.design.R
import com.trektalk.design.theme.*
import kotlinx.coroutines.*

/** Everything in a sheet moves as the sheet itself does. */
private object CalmMotion : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = glide()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = glide()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = glide()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = glide()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = glide()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = glide()
}

/** So long an answer may need until it takes the sheet away. */
private const val STILL_OPEN_MILLIS = 500L

/**
 * Something to choose or to answer. It rises from below over the page and the tabs. The [content] gets a function that
 * lets the sheet sink first and then does what it is given. Only the first answer counts, and nothing takes it back,
 * not even a touch while the sheet sinks. If the sheet is still there after [onClose] and the answer, it rises again.
 * The [sosButton] stays above the sheet, where it is on the page, because the sheet's window takes every touch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageSheet(
    title: String?, onClose: () -> Unit, sosButton: (@Composable (Modifier) -> Unit)? = null,
    content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit,
) = MaterialTheme(motionScheme = CalmMotion) {
    val page = LocalPageColors.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val closed by rememberUpdatedState(onClose)
    var isClosing by remember { mutableStateOf(false) }
    val finish: (sink: suspend () -> Unit, then: () -> Unit) -> Unit = { sink, then ->
        if (!isClosing) {
            isClosing = true
            scope.launch {
                SosTouch.awaitEnd()
                sink()
                // The SOS button can also be touched while the sheet sinks.
                SosTouch.awaitEnd()
                closed()
                then()
                delay(STILL_OPEN_MILLIS)
                isClosing = false
                sheet.show()
            }
        }
    }
    // A moving sheet would take every touch for a drag.
    val canDrag = !isClosing && !sheet.isAnimationRunning
    val inside = @Composable { SheetContent(title) { content { then -> finish({ sheet.sink() }, then) } } }
    if (sosButton != null) {
        SosSheet(
            sheet, canDrag, onLeave = { finish({ sheet.sink() }, {}) }, onGone = { finish({}, {}) }, sosButton,
        ) { inside() }
    } else {
        ModalBottomSheet(
            onDismissRequest = { finish({}, {}) }, Modifier.opensWide(sheet), sheetState = sheet,
            sheetMaxWidth = MaxWidth.text,
            sheetGesturesEnabled = canDrag, shape = SheetShape,
            containerColor = page.ground, contentColor = page.content, dragHandle = { SheetHandle() },
        ) { SheetWithMessages { inside() } }
    }
}

/** How much of its width a sheet keeps on each side until it arrives. */
private val Narrow = 7.dp

/** It opens to the edges shortly before it is there. */
private const val OPENS_AFTER = 230

/** A sheet rises a little narrower, opens to the edges when it arrives, and gathers again when it sinks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Modifier.opensWide(sheet: SheetState): Modifier {
    val isUp = sheet.targetValue != SheetValue.Hidden
    val open = animateFloatAsState(
        if (isUp) 1f else 0f, if (isUp) Flow.open(delay = OPENS_AFTER) else Flow.gather(), label = "wide",
    )
    return graphicsLayer {
        if (size.width > 0) scaleX = 1 - 2 * Narrow.toPx() / size.width * (1 - open.value)
    }
}

internal val SheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

@Composable
internal fun SheetHandle() = Box(
    Modifier.padding(top = 10.dp, bottom = Space.l).size(40.dp, 5.dp).alpha(0.55f)
        .background(LocalPageColors.current.quiet, CircleShape),
)

/** Sinks until it is gone, or until something else moves the sheet. */
@OptIn(ExperimentalMaterial3Api::class)
private suspend fun SheetState.sink() {
    try {
        hide()
    } catch (_: CancellationException) {
        // If the sheet itself is gone, the answer is too.
        currentCoroutineContext().ensureActive()
    }
}

/** What stands in a [PageSheet]. Pictures of sheets show it alone. */
@Composable
fun SheetContent(title: String?, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(start = Space.l, end = Space.l, bottom = Space.xl),
) {
    if (title != null) SheetHead(title)
    content()
}

/** The title of a sheet, and what it says about itself. */
@Composable
fun SheetHead(title: String, text: String? = null) = Column {
    MainText(
        title, Modifier.padding(horizontal = Space.xs).semantics { heading() }, MaterialTheme.typography.titleLarge,
        maxLines = 4, overflow = TextOverflow.Ellipsis,
    )
    if (text != null) SheetText(text, Modifier.padding(top = Space.s))
}

@Composable
fun SheetText(text: String, modifier: Modifier = Modifier) = QuietText(
    text, modifier.padding(horizontal = Space.xs), style = MaterialTheme.typography.bodyMedium,
)

/** Asks before something is deleted. */
@Composable
fun DeleteSheet(question: String, onDelete: () -> Unit, onClose: () -> Unit, text: String? = null) {
    val haptics = LocalHapticFeedback.current
    PageSheet(question, onClose) { close ->
        DeleteOrKeep(
            onDelete = {
                close {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onDelete()
                }
            },
            onKeep = { close { } }, text,
        )
    }
}

/** What stands below the question of a [DeleteSheet]. */
@Composable
fun DeleteOrKeep(onDelete: () -> Unit, onKeep: () -> Unit, text: String? = null) =
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.s)) {
        if (text != null) {
            QuietText(
                text, Modifier.padding(start = Space.xs, end = Space.xs, top = Space.s, bottom = Space.l),
                MaterialTheme.typography.bodyLarge,
            )
        } else {
            Spacer(Modifier.height(Space.s))
        }
        PillButton(stringResource(R.string.delete), onDelete, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.keep), onKeep, Modifier.fillMaxWidth(), isQuiet = true)
    }
