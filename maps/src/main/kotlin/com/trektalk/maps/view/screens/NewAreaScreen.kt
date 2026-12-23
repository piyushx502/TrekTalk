package com.trektalk.maps.view.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.FramedMap
import com.trektalk.design.components.MainButton
import com.trektalk.design.components.MapAndPanel
import com.trektalk.design.components.MapPoint
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.ScreenTitle
import com.trektalk.design.components.StateLine
import com.trektalk.design.components.StateLook
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.tabRoom
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.maps.R
import com.trektalk.maps.view.components.SizeCheckDialog
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.maps.MAX_AREA_TILES
import com.trektalk.shared.domain.maps.tileCount
import com.trektalk.shared.presentation.maps.OfflineMapsState
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import kotlinx.coroutines.delay

/** Height for the title, some map, the field and the button together. */
private val ROOM_FOR_ALL = 280.dp

/** Beside the map, a lower window needs a smaller key, so that nothing above it must be scrolled. */
private val HeightForWideKey = 400.dp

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

    // The keyboard closes first. The frame then grows, and what is measured must be what is seen and downloaded.
    val focusManager = LocalFocusManager.current
    var wantsCheck by remember { mutableStateOf(false) }
    LaunchedEffect(wantsCheck) {
        if (!wantsCheck) return@LaunchedEffect
        delay(600)
        bounds?.let(onCheck)
        wantsCheck = false
    }

    val tiles = bounds?.tileCount()
    val hint = @Composable { FrameHint(isTooLarge = tiles != null && tiles > MAX_AREA_TILES) }
    val checkButton = @Composable { modifier: Modifier, isWide: Boolean ->
        MainButton(
            stringResource(R.string.check_size),
            onClick = {
                focusManager.clearFocus()
                wantsCheck = true
            },
            modifier = modifier,
            isWide = isWide,
            enabled = tiles != null && tiles <= MAX_AREA_TILES && name.isNotBlank() && check == null && !wantsCheck,
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = maxHeight - tabRoom()
        val isTight = isKeyboardTight(with(LocalDensity.current) { height.roundToPx() })
        val isBeside = isPanelBeside(maxWidth, maxHeight)
        // Above the map, unless it would take too much from the map or from the field.
        val hasNormalText = LocalDensity.current.fontScale < 1.3f
        val isHintAbove = !isTight && !isBeside && hasNormalText
        // Beside the field, the key can be pressed while the keyboard is open.
        val isKeyInRow = isTight && !isBeside && hasNormalText
        val isWide = !isBeside || height >= HeightForWideKey
        Column {
            if (!isTight) ScreenTitle(stringResource(R.string.new_area), hasBack = true)
            MapAndPanel(
                map = {
                    FramedMap(
                        start = state.position?.let { MapPoint(it.latitude, it.longitude) },
                        onBounds = { frame -> bounds = frame?.run { Bounds(south, west, north, east) } },
                    )
                },
                readout = if (isHintAbove) {
                    { hint() }
                } else {
                    null
                },
                panel = {
                    // The field comes first, so that it is in sight on a small phone and above the keyboard.
                    // Always in this row, because a field that moves elsewhere loses the keyboard.
                    Row(
                        Modifier.align(Alignment.CenterHorizontally),
                        horizontalArrangement = Arrangement.spacedBy(Space.m),
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(40) },
                            label = { Text(stringResource(R.string.area_name)) },
                            // Says why the button is grey. The line stays, or the map would be resized while typing.
                            supportingText = {
                                Text(if (name.isBlank()) stringResource(R.string.area_name_first) else "")
                            },
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            colors = fieldColors(),
                            modifier = Modifier.weight(1f, fill = false).widthIn(max = MaxWidth.action).fillMaxWidth(),
                        )
                        // In the middle of the field, which begins below the room for its label.
                        if (isKeyInRow) checkButton(Modifier.padding(top = Space.m), false)
                    }
                    if (isTight && !isKeyInRow) checkButton(Modifier.align(Alignment.CenterHorizontally), false)
                    if (!isHintAbove) hint()
                },
                actions = { if (!isTight) checkButton(Modifier.align(Alignment.CenterHorizontally), isWide) },
            )
        }
    }

    if (check != null) {
        SizeCheckDialog(
            name.trim(), check, onDownload = { onDownload(name.trim(), it) }, onCancel = onCancelCheck,
        )
    }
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

/** A field on the deck lies a little lower, so that it does not look like the grey key below it. */
@Composable
private fun fieldColors() = LocalDeckColors.current.run {
    OutlinedTextFieldDefaults.colors(
        focusedTextColor = content, unfocusedTextColor = content,
        focusedContainerColor = recess, unfocusedContainerColor = recess,
        focusedBorderColor = content, unfocusedBorderColor = content, cursorColor = content,
        focusedLabelColor = content, unfocusedLabelColor = content,
        focusedSupportingTextColor = quietContent, unfocusedSupportingTextColor = quietContent,
    )
}

/**
 * What to do with the frame. Both texts always take their place: the frame would otherwise change its height with
 * them, and they with the frame, without end.
 */
@Composable
private fun FrameHint(isTooLarge: Boolean) = Box {
    val hidden = Modifier.alpha(0f).clearAndSetSemantics { }
    Text(
        stringResource(R.string.area_fits), if (isTooLarge) hidden else Modifier,
        style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading),
    )
    StateLine(stringResource(R.string.area_too_large), StateLook.Problem, if (isTooLarge) Modifier else hidden)
}

@ScreenPreviews
@Composable
private fun NewAreaPreview() = TrekTalkTheme {
    Surface { NewAreaScreen(OfflineMapsState(), onCheck = {}, onCancelCheck = {}, onDownload = { _, _ -> }) }
}
