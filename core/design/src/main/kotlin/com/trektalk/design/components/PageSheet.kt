package com.trektalk.design.components

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.glide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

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
    if (title != null) {
        Text(
            title, Modifier.padding(horizontal = Space.xs).semantics { heading() }, LocalPageColors.current.content,
            style = MaterialTheme.typography.titleLarge,
        )
    }
    content()
}
