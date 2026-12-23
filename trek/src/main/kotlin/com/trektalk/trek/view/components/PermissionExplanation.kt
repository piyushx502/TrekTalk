package com.trektalk.trek.view.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.MainButton
import com.trektalk.design.components.MapAndPanel
import com.trektalk.design.components.Notice
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.SecondButton
import com.trektalk.design.components.SectionTitle
import com.trektalk.design.components.SosCorner
import com.trektalk.design.components.alongRuler
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.scrollsVisibly
import com.trektalk.design.theme.MapColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.trek.R

/** On a lower screen, or with large text, the words need the height. */
private val RoomForDrawing = 700.dp

/** The text scrolls. SOS and the keys stay in sight, SOS in the corner where it is on the map too. */
@Composable
fun PermissionExplanation(
    sosButton: @Composable (Modifier) -> Unit, denied: Boolean, onAllow: () -> Unit, onSettings: () -> Unit,
) = MapAndPanel(
    map = {
        val window = LocalWindowInfo.current.containerDpSize
        // Text must never run behind the SOS corner. A low screen has more room beside it than above it.
        val besideCorner = if (isPanelBeside(window.width, window.height)) {
            Modifier.padding(end = SosCorner.width)
        } else {
            Modifier.padding(bottom = SosCorner.height)
        }
        Column(
            Modifier.fillMaxSize().then(besideCorner).scrollsVisibly(MaterialTheme.colorScheme.outline),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (window.height >= RoomForDrawing * LocalDensity.current.fontScale.coerceAtLeast(1f)) RouteDrawing()
            Column(
                Modifier.widthIn(max = MaxWidth.text).padding(Space.l), Arrangement.spacedBy(Space.xl),
            ) {
                Text(
                    stringResource(R.string.permission_title), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                if (denied) Notice(stringResource(R.string.permission_denied), isProblem = true)
                Reason(stringResource(R.string.check_location), stringResource(R.string.permission_location))
                Reason(stringResource(R.string.check_notifications), stringResource(R.string.permission_notification))
            }
        }
    },
    panel = {},
    actions = {
        MainButton(stringResource(DesignR.string.allow), onAllow)
        if (denied) SecondButton(stringResource(DesignR.string.open_settings), onSettings)
    },
    corner = { sosButton(Modifier) },
)

@Composable
private fun Reason(title: String, text: String) = Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
    SectionTitle(title)
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

/** Where the saved positions of the drawing are, as parts of its width and height. */
private val Route = listOf(
    0.05f to 0.82f, 0.15f to 0.66f, 0.27f to 0.78f, 0.40f to 0.70f, 0.43f to 0.46f, 0.35f to 0.28f, 0.45f to 0.14f,
    0.57f to 0.24f, 0.60f to 0.50f, 0.70f to 0.68f, 0.82f to 0.58f, 0.84f to 0.34f, 0.94f to 0.20f,
)

/** What the location is needed for: positions, and the route that they make. It looks as it does on the map. */
@Composable
private fun RouteDrawing() = Canvas(
    Modifier.fillMaxWidth().height(132.dp).background(MaterialTheme.colorScheme.surfaceDim).clearAndSetSemantics { },
) {
    val places = Route.map { (x, y) -> Offset(alongRuler(x * size.width), y * size.height) }
    val line = Path().apply {
        places.forEachIndexed { i, place -> if (i == 0) moveTo(place.x, place.y) else lineTo(place.x, place.y) }
    }
    for ((color, width) in listOf(MapColors.Edge to 9.dp, MapColors.Trail to 5.dp)) {
        drawPath(line, color, style = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    fun square(place: Offset, color: Color, side: Dp) {
        val half = side.toPx() / 2
        drawRect(color, place - Offset(half, half), Size(2 * half, 2 * half))
    }
    for (place in places) {
        // Where the phone is now is the largest.
        val more = if (place == places.last()) 8.dp else 0.dp
        square(place, MapColors.Edge, 13.dp + more)
        square(place, MapColors.Trail, 9.dp + more)
    }
}

@ScreenPreviews
@Composable
private fun PermissionPreview() = TrekTalkTheme {
    Surface { PermissionExplanation(sosButton = {}, denied = true, onAllow = {}, onSettings = {}) }
}
