package com.trektalk.maps.view.screens

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.maps.R
import com.trektalk.maps.view.components.MapWithPanel
import com.trektalk.maps.view.components.SizeCheckSheet
import com.trektalk.shared.domain.maps.*
import com.trektalk.shared.presentation.maps.OfflineMapsState
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import kotlinx.coroutines.delay

/** Height for the title, some map, the field and the button together. */
private val ROOM_FOR_ALL = 280.dp

@Composable
internal fun NewAreaRoute(viewModel: OfflineMapsViewModel, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DisposableEffect(viewModel) { onDispose { viewModel.cancelCheck() } }
    NewAreaScreen(
        state,
        onCheck = viewModel::check,
        onCancelCheck = viewModel::cancelCheck,
        onDownload = { name, bounds ->
            viewModel.download(name, bounds)
            onDone()
        },
    )
}

@Composable
internal fun NewAreaScreen(
    state: OfflineMapsState,
    onCheck: (Bounds) -> Unit,
    onCancelCheck: () -> Unit,
    onDownload: (name: String, bounds: Bounds) -> Unit,
) {
    val check = state.check
    var name by rememberSaveable { mutableStateOf("") }
    var bounds by remember { mutableStateOf<Bounds?>(null) }
    val isTooLarge = bounds.isTooLarge()

    // The keyboard closes first. The frame then grows, and what is measured must be what is seen and downloaded.
    val focusManager = LocalFocusManager.current
    val latestOnCheck by rememberUpdatedState(onCheck)
    var wantsCheck by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(wantsCheck) {
        if (!wantsCheck) return@LaunchedEffect
        delay(600)
        bounds?.takeIf { !it.isTooLarge() && name.isNotBlank() }?.let(latestOnCheck)
        wantsCheck = false
    }

    val checkButton = @Composable { modifier: Modifier ->
        PillButton(
            stringResource(R.string.check_size),
            onClick = {
                focusManager.clearFocus()
                wantsCheck = true
            },
            modifier = modifier,
            enabled = bounds != null && !isTooLarge && name.isNotBlank() && check == null && !wantsCheck,
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(LocalPageColors.current.ground)) {
        val height = maxHeight - tabRoom()
        val isTight = isKeyboardTight(with(LocalDensity.current) { height.roundToPx() })
        val isBeside = isPanelBeside(maxWidth, maxHeight)
        MapWithPanel(
            isBeside,
            map = {
                FramedMap(
                    start = state.position?.let { MapPoint(it.latitude, it.longitude) },
                    onBounds = { frame -> bounds = frame?.run { Bounds(south, west, north, east) } },
                )
            },
            sign = { if (!isTight) Box(Modifier.appearsSoftly()) { BackSign() } },
            title = { if (!isTight) Title(Wide.appearsSoftly()) },
            body = { AreaForm(name, { name = it }, isTooLarge, isTight, isBeside, checkButton) },
            action = {
                if (!isTight) {
                    checkButton(
                        Modifier.padding(start = Space.l, end = Space.l, top = Space.xs, bottom = Space.l)
                            .then(Wide).appearsSoftly(),
                    )
                }
            },
        )
    }

    if (check != null) {
        SizeCheckSheet(
            name.trim(), check, onDownload = { onDownload(name.trim(), it) }, onCancel = onCancelCheck,
        )
    }
}

private val Wide = Modifier.widthIn(max = MaxWidth.action).fillMaxWidth()

private fun Bounds?.isTooLarge() = this != null && tileCount() > MAX_AREA_TILES

/** The field for the name and what to do with the frame. With an open keyboard, the button is here too. */
@Composable
private fun AreaForm(
    name: String, onName: (String) -> Unit, isTooLarge: Boolean, isTight: Boolean, isBeside: Boolean,
    checkButton: @Composable (Modifier) -> Unit,
) {
    // Above the field, unless that would hide the field in a low window or with large text.
    val hasNormalText = !isTextLarge()
    val isHintAbove = !isTight && !isBeside && hasNormalText
    // Beside the field, the button can be pressed while the keyboard is open.
    val isButtonInRow = isTight && !isBeside && hasNormalText
    if (isHintAbove) FrameHint(isTooLarge)
    Column(Wide.appearsSoftly()) {
        // Always in this row, because a field that moves elsewhere loses the keyboard.
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m), verticalAlignment = Alignment.Bottom) {
            PageField(
                name, { onName(takeCodePoints(it, 40)) }, stringResource(R.string.area_name), Modifier.weight(1f),
            )
            // The field is a little higher than the button.
            if (isButtonInRow) checkButton(Modifier.padding(bottom = 2.dp))
        }
        NameFirst(isShown = name.isBlank())
    }
    if (isTight && !isButtonInRow) checkButton(Wide)
    if (!isHintAbove) FrameHint(isTooLarge)
    // The panel covers the lower edge of the map, where the map itself names its source.
    if (!isBeside) Credits(Wide)
}

/** True if the keyboard leaves so little height that a title and a fixed button would hide the field for the name. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun isKeyboardTight(height: Int): Boolean {
    val density = LocalDensity.current
    val keyboard = WindowInsets.imeAnimationTarget
    val isTight by remember(density, keyboard, height) {
        derivedStateOf {
            val covered = keyboard.getBottom(density)
            covered > 0 && height - covered < with(density) { ROOM_FOR_ALL.toPx() }
        }
    }
    return isTight
}

/** Does the same as the phone's own way back. */
@Composable
private fun BackSign() {
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    PillSign(DesignR.drawable.ic_back, stringResource(DesignR.string.back), onClick = { back?.onBackPressed() })
}

@Composable
private fun Title(modifier: Modifier) = Text(
    stringResource(R.string.new_area),
    Modifier.padding(start = Space.l, end = Space.l, bottom = Space.s).then(modifier).semantics { heading() },
    LocalPageColors.current.content, style = MaterialTheme.typography.titleLarge,
)

/** Says why the button is grey. It keeps its place, or the map would be resized while typing. */
@Composable
private fun NameFirst(isShown: Boolean) = QuietText(
    stringResource(R.string.area_name_first),
    Modifier.padding(start = Space.xs, end = Space.xs, top = Space.s)
        .then(if (isShown) Modifier else Modifier.alpha(0f).clearAndSetSemantics { }),
)

/**
 * What to do with the frame. Both texts always take their place: the frame would otherwise change its height with
 * them, and they with the frame, without end.
 */
@Composable
private fun FrameHint(isTooLarge: Boolean) = Box(Wide.appearsSoftly()) {
    val hidden = Modifier.alpha(0f).clearAndSetSemantics { }
    Text(
        stringResource(R.string.area_fits), if (isTooLarge) hidden else Modifier, LocalPageColors.current.quiet,
        style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
    )
    val spoken = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
    ProblemLine(stringResource(R.string.area_too_large), if (isTooLarge) spoken else hidden)
}

/** Cuts text to at most [limit] code points so emoji surrogate pairs are never split. */
private fun takeCodePoints(text: String, limit: Int): String =
    if (text.codePointCount(0, text.length) <= limit) text else text.substring(0, text.offsetByCodePoints(0, limit))

@ScreenPreviews
@Composable
private fun NewAreaPreview() = TrekTalkTheme {
    NewAreaScreen(OfflineMapsState(), onCheck = {}, onCancelCheck = {}, onDownload = { _, _ -> })
}
