package com.trektalk.design.components

import android.view.Window
import android.view.WindowManager.LayoutParams
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.BottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scrim
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.R as UiR
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize

/** Where the SOS button of the open page is in the window. Null if the page has none at the top. */
private var placeOnPage: IntRect? by mutableStateOf(null, referentialEqualityPolicy())

/** How many sheets with an SOS button of their own are open. */
private var sheets by mutableIntStateOf(0)

/**
 * Around an SOS button lower on the page, where no sheet can leave it free. It is out of sight while a sheet shows its
 * own, because two would only confuse. A button that is held stays.
 */
@Composable
internal fun SosBelowSheets(content: @Composable () -> Unit) {
    val isHidden = sheets > 0 && !SosTouch.isHeld
    Box(if (isHidden) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier) { content() }
}

/** Around the SOS button of a page. The button of every sheet over this page is at exactly the same place. */
@Composable
fun SosOnPage(content: @Composable () -> Unit) {
    val last = remember { arrayOfNulls<IntRect>(1) }
    DisposableEffect(Unit) {
        // The next page may have said where its button is already.
        onDispose { if (placeOnPage === last[0]) placeOnPage = null }
    }
    Box(
        Modifier.onGloballyPositioned {
            val place = IntRect(it.positionInWindow().round(), it.size)
            // Two pages can have it at the same place. The one that comes says so too, or it goes with the other.
            if (last[0] != place) {
                last[0] = place
                placeOnPage = place
            }
        },
    ) { content() }
}

/** How high a sheet with an SOS button above it can be, without what the phone covers. Null in every other sheet. */
val LocalSheetRoom = compositionLocalOf<Dp?> { null }

/** Between the SOS button and the highest sheet. */
private val BelowSos = 38.dp

/** In a window lower than this, the sheet stands beside the SOS button if it can be this wide. */
private val LowWindow = 480.dp
private val LeastWidth = 400.dp

/** If not even this is left below the SOS button, the sheet goes on behind it. */
private val LeastHeight = 160.dp

/** Where a sheet may be, from the edges of the window. */
private class SheetEdges(val top: Dp, val left: Dp = 0.dp, val right: Dp = 0.dp)

/**
 * A sheet below the SOS button. The button lies over the dimmed page and never moves with the sheet, so it is as easy
 * to find and to hold as without a sheet. It is in the window of the sheet, because that window takes every touch.
 * [onLeave] is for a tap beside the sheet, [onGone] for a sheet that was dragged away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SosSheet(
    state: SheetState, canDrag: Boolean, onLeave: () -> Unit, onGone: () -> Unit,
    sosButton: @Composable (Modifier) -> Unit, content: @Composable ColumnScope.() -> Unit,
) = Dialog(
    onLeave,
    DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
) {
    SheetWindow()
    DisposableEffect(Unit) {
        sheets++
        onDispose { sheets-- }
    }
    val message = remember { SheetMessage() }
    BoxWithConstraints(Modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
        val button = keptDuringSos(placeOnPage ?: usualPlace(maxWidth))
        val edges = sheetEdges(button, maxWidth, maxHeight)
        val covered = with(LocalDensity.current) { WindowInsets.safeDrawing.getBottom(this).toDp() }
        val dimmed by animateFloatAsState(
            if (state.targetValue == SheetValue.Hidden) 0f else 1f, MaterialTheme.motionScheme.defaultEffectsSpec(),
        )
        Scrim(stringResource(UiR.string.close_sheet), onClick = onLeave, alpha = { dimmed })
        Box(Modifier.absolutePadding(edges.left, edges.top, edges.right).fillMaxSize()) {
            BottomSheet(
                Modifier.align(Alignment.TopCenter), state, onGone, MaxWidth.text, canDrag,
                dragHandle = { SheetHandle() },
                contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom) },
                shape = SheetShape, containerColor = LocalPageColors.current.ground,
                contentColor = LocalPageColors.current.content,
            ) {
                val room = this@BoxWithConstraints.maxHeight - edges.top - covered
                CompositionLocalProvider(LocalSheetRoom provides room) {
                    SheetWithMessages(message) { content() }
                }
            }
        }
        // Screen readers come to it after the sheet, and before what closes the sheet.
        Box(
            Modifier.absoluteOffset { button.topLeft }.semantics {
                isTraversalGroup = true
                traversalIndex = 0.5f
            },
        ) { CompositionLocalProvider(LocalSheetMessage provides message::show) { sosButton(Modifier) } }
    }
    LaunchedEffect(state) { if (state.targetValue == SheetValue.Hidden) state.show() }
}

/** The place at the top of the Squad tab, for sheets over a page without an SOS button there. */
@Composable
private fun usualPlace(width: Dp): IntRect = with(LocalDensity.current) {
    val direction = LocalLayoutDirection.current
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val size = IntSize(TouchSize.sos.roundToPx(), TouchSize.sosHeight.roundToPx())
    val left = if (direction == LayoutDirection.Rtl) {
        bars.getLeft(this, direction) + Space.l.roundToPx()
    } else {
        width.roundToPx() - bars.getRight(this, direction) - Space.l.roundToPx() - size.width
    }
    IntRect(IntOffset(left, bars.getTop(this) + Space.l.roundToPx()), size)
}

@Composable
private fun sheetEdges(button: IntRect, width: Dp, height: Dp): SheetEdges = with(LocalDensity.current) {
    val barTop = WindowInsets.systemBars.union(WindowInsets.displayCutout).getTop(this).toDp()
    val isLeft = button.center.x.toDp() < width / 2
    val taken = Space.s + if (isLeft) button.right.toDp() else width - button.left.toDp()
    if (height < LowWindow && width - taken >= LeastWidth) {
        return if (isLeft) SheetEdges(barTop, left = taken) else SheetEdges(barTop, right = taken)
    }
    val lowest = height - WindowInsets.safeDrawing.getBottom(this).toDp() - LeastHeight
    SheetEdges((button.bottom.toDp() + BelowSos).coerceAtMost(lowest).coerceAtLeast(barTop))
}

/** The sheet dims the page itself. The window comes at once, or its own movement would move the SOS button too. */
@Composable
private fun SheetWindow() {
    val view = LocalView.current
    val window: Window = (view.parent as? DialogWindowProvider)?.window ?: return
    val isLight = LocalPageColors.current.content.luminance() <= 0.5f
    SideEffect {
        window.clearFlags(LayoutParams.FLAG_DIM_BEHIND)
        window.setWindowAnimations(0)
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = isLight
            isAppearanceLightNavigationBars = isLight
        }
    }
}
