package com.trektalk.trek.view.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.formatDuration
import com.trektalk.design.components.formatElevation
import com.trektalk.design.components.formatPace
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.pressedGently
import com.trektalk.design.components.smallUnit
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.trek.R

private enum class Sign { Dot, Ring, Triangle }

/** What the status says: the [state] with its [sign], and below it the mode or a [problem]. */
@Immutable
private data class Status(
    @StringRes val state: Int, val sign: Sign = Sign.Dot, @StringRes val mode: Int? = null,
    @StringRes val problem: Int? = null,
)

private val WaitingForGps = Status(R.string.waiting_for_gps, Sign.Ring)
private val LocationOff = Status(R.string.gps_off, Sign.Triangle)
private val NoConnection = Status(R.string.recording, problem = R.string.recording_no_connection)
private fun recordingIn(mode: TrackingMode) = Status(R.string.recording, mode = mode.label)

private val AllStatuses = TrackingMode.entries.map(::recordingIn) + WaitingForGps + LocationOff + NoConnection

/**
 * How the recording goes. Every message takes the place of a line that is already there, so that the sheet never moves.
 * Without a position nothing is recorded, so that is more important than the connection.
 */
@Composable
internal fun RecordingStatus(
    mode: TrackingMode, isGpsOn: Boolean, hasPosition: Boolean, isSquadUnreachable: Boolean,
    modifier: Modifier = Modifier,
) {
    val status = when {
        !isGpsOn -> LocationOff
        !hasPosition -> WaitingForGps
        isSquadUnreachable -> NoConnection
        else -> recordingIn(mode)
    }
    val all = if (canSheetGrow()) AllStatuses else emptyList()
    AsTallAsAll(status, all, modifier.fillMaxWidth().padding(horizontal = Space.xs)) { StatusLines(it) }
}

@Composable
private fun StatusLines(status: Status) = Column(Modifier.fillMaxWidth()) {
    val page = LocalPageColors.current
    val amber = MaterialTheme.colorScheme.error
    val style = MaterialTheme.typography.labelMedium
    val line = style.lineHeight
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        when (status.sign) {
            Sign.Triangle -> LineSign(20.sp, line) { Triangle(it, amber) }
            Sign.Dot, Sign.Ring -> LineSign(12.sp, line) { size ->
                Canvas(size) {
                    val edge = this.size.minDimension / 4
                    if (status.sign == Sign.Dot) {
                        drawCircle(page.route)
                    } else {
                        drawCircle(page.route, (this.size.minDimension - edge) / 2, style = Stroke(edge))
                    }
                }
            }
        }
        // A screen reader reads only the line that has changed, and only once.
        Text(
            stringResource(status.state), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            if (status.sign == Sign.Triangle) amber else page.content,
            // No single word on the second line.
            style = style.copy(lineBreak = LineBreak.Heading),
        )
    }
    val second = (status.problem ?: status.mode)?.let { it to (status.problem != null) }
    // It fades into its room. Where no room was kept for it, the sheet glides to its new height.
    GuardedSwap(second, snap()) { line -> if (line != null) SecondLine(line.first, line.second) }
}

@Composable
private fun SecondLine(words: Int, isProblem: Boolean) {
    val page = LocalPageColors.current
    val amber = MaterialTheme.colorScheme.error
    val style = MaterialTheme.typography.labelMedium
    val line = style.lineHeight
    Row(horizontalArrangement = Arrangement.spacedBy(if (isProblem) 6.dp else Space.s)) {
        if (isProblem) LineSign(16.sp, line) { Triangle(it, amber) } else LineSign(12.sp, line) { }
        Text(
            stringResource(words),
            // The name of the mode is no news when the connection is back.
            if (isProblem) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
            if (isProblem) amber else page.quiet, style = style,
        )
    }
}

/** A sign that grows with the text, in the middle of its first [line]. */
@Composable
private fun LineSign(size: TextUnit, line: TextUnit, sign: @Composable (Modifier) -> Unit) =
    with(LocalDensity.current) {
        Box(Modifier.size(size.toDp(), line.toDp()), Alignment.Center) { sign(Modifier.size(size.toDp())) }
    }

@Composable
private fun Triangle(modifier: Modifier, color: Color) =
    Icon(painterResource(DesignR.drawable.ic_warning), null, modifier, color)

/**
 * Whether a longer message would make the sheet higher, so that its room is kept from the beginning. With very large
 * text the sheet has its greatest height already, unless the window is very high, and the room is better used.
 */
@Composable
private fun canSheetGrow(): Boolean =
    LocalDensity.current.fontScale < VERY_LARGE_TEXT || LocalWindowInfo.current.containerDpSize.height >= 1_000.dp

/**
 * Shows only [shown], but always takes the height of the tallest of [all] at this width and text size. The others are
 * measured and never drawn, and screen readers do not know them.
 */
@Composable
private fun <T> AsTallAsAll(
    shown: T, all: List<T>, modifier: Modifier = Modifier, isCentered: Boolean = false,
    content: @Composable (T) -> Unit,
) = Layout(
    listOf(
        { Box { content(shown) } },
        { for (one in all) Box(Modifier.clearAndSetSemantics { }) { content(one) } },
    ),
    modifier,
) { (seen, measured), limits ->
    val free = limits.copy(minHeight = 0)
    val part = seen.single().measure(free)
    val tallest = maxOf(part.height, measured.maxOfOrNull { it.measure(free).height } ?: 0)
    val height = tallest.coerceIn(limits.minHeight, limits.maxHeight)
    layout(part.width, height) { part.placeRelative(0, if (isCentered) (height - part.height) / 2 else 0) }
}

/**
 * The large numbers of the trek so far. [elapsed] is a function, so that a running clock draws only the time again.
 * Whether the time stands beside the distance follows from the longest usual numbers and not from those of now, or the
 * sheet would jump in the middle of a trek.
 */
@Composable
internal fun RecordingFigures(distanceMeters: Double, elapsed: () -> Long, modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    val window = LocalWindowInfo.current.containerDpSize
    // The sheet is narrower beside the map.
    val isBeside = isPanelBeside(window.width, window.height)
    val large = if (isBeside) type.displayMedium.copy(fontSize = 46.sp) else type.displayMedium
    val middle = if (isBeside) type.headlineLarge else type.displaySmall
    val measurer = rememberTextMeasurer()
    val numbersWidth = remember(measurer, large, middle) {
        measurer.width(formatDistance(LONG_METERS), large) + measurer.width(formatDuration(LONG_MILLIS), middle)
    }
    BesideOrBelow(numbersWidth, Space.l, isEven = false, modifier.padding(horizontal = Space.xs)) {
        Figure(DesignR.string.distance, large, large.fontSize) { formatDistance(distanceMeters) }
        Figure(DesignR.string.time, middle, large.fontSize) { formatDuration(elapsed()) }
    }
}

/** Only distance and time, in one line. */
@Composable
internal fun StripFigures(distanceMeters: Double, elapsed: () -> Long) = Row(
    Modifier.fillMaxWidth().padding(horizontal = Space.xs), Arrangement.SpaceBetween,
) {
    val style = MaterialTheme.typography.titleLarge
    Text(formatDistance(distanceMeters), style = style, maxLines = 1)
    Text(formatDuration(elapsed()), style = style, maxLines = 1)
}

/** The smaller numbers. The pace is drawn again only when it changes, and not every second. */
@Composable
internal fun RecordingTiles(
    distanceMeters: Double, elevationGainMeters: Double, elapsed: () -> Long, modifier: Modifier = Modifier,
) {
    val type = MaterialTheme.typography
    val measurer = rememberTextMeasurer()
    val now by rememberUpdatedState(elapsed)
    val meters by rememberUpdatedState(distanceMeters)
    val pace by remember { derivedStateOf { formatPace(meters, now()) } }
    val labels = listOf(DesignR.string.pace, DesignR.string.elevation_gain).map { stringResource(it) }
    val sign = with(LocalDensity.current) { TileSign.roundToPx() + (TileStart + TileEnd + TileGap).roundToPx() }
    val tilesWidth = remember(measurer, type, labels, sign) {
        2 * (sign + labels.maxOf { measurer.width(it, type.bodySmall) })
    }
    BesideOrBelow(tilesWidth, Space.s, isEven = true, modifier) {
        FigureTile(DesignR.drawable.ic_pace, labels[0]) { pace }
        FigureTile(DesignR.drawable.ic_up, labels[1]) { formatElevation(elevationGainMeters) }
    }
}

/** From this text size on, everything stands below each other, as in History. */
private const val VERY_LARGE_TEXT = 1.6f

/** Longer than most treks. All digits are equally wide. */
private const val LONG_METERS = 88_880.0
private const val LONG_MILLIS = 36_000_000L

private val TileStart = 14.dp
private val TileEnd = Space.s
private val TileGap = 7.dp
private val TileSign = 20.sp

private fun TextMeasurer.width(text: String, style: TextStyle) =
    measure(smallUnit(text), style, softWrap = false, maxLines = 1).size.width

/**
 * Two parts beside each other if [needed] pixels and the [space] fit, otherwise or with very large text below each
 * other. Beside each other both are equally wide if [isEven], or the second one stands at the end and is never cut.
 */
@Composable
private fun BesideOrBelow(
    needed: Int, space: Dp, isEven: Boolean, modifier: Modifier = Modifier, parts: @Composable () -> Unit,
) = Layout(parts, modifier.fillMaxWidth()) { (first, second), limits ->
    val width = limits.maxWidth
    val gap = space.roundToPx()
    val half = Constraints.fixedWidth(((width - gap) / 2).coerceAtLeast(0))
    if (fontScale < VERY_LARGE_TEXT && needed + gap <= width) {
        val end = second.measure(if (isEven) half else Constraints(maxWidth = width))
        val start = first.measure(
            if (isEven) half else Constraints(maxWidth = (width - gap - end.width).coerceAtLeast(0)),
        )
        layout(width, maxOf(start.height, end.height)) {
            start.placeRelative(0, 0)
            end.placeRelative(width - end.width, 0)
        }
    } else {
        val whole = Constraints(minWidth = if (isEven) width else 0, maxWidth = width)
        val top = first.measure(whole)
        val bottom = second.measure(whole)
        val between = if (isEven) gap else Space.s.roundToPx()
        layout(width, top.height + between + bottom.height) {
            top.placeRelative(0, 0)
            bottom.placeRelative(0, top.height + between)
        }
    }
}

/** A number is never cut off. It gets smaller if it does not fit, and its line stays where it is. */
@Composable
private fun Number(style: TextStyle, modifier: Modifier = Modifier, value: () -> String) = Text(
    // The number stays before its unit in languages that are written from right to left.
    smallUnit(value()), modifier, LocalPageColors.current.content, maxLines = 1, softWrap = false,
    style = style.copy(textDirection = TextDirection.Ltr),
    autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = style.fontSize),
)

/** Screen readers get a number and its meaning together. The number stands on the line of one as large as [room]. */
@Composable
private fun Figure(@StringRes label: Int, style: TextStyle, room: TextUnit, value: () -> String) =
    Column(Modifier.semantics(mergeDescendants = true) { }) {
        Number(style, Modifier.standsOnLine(room), value)
        Text(
            stringResource(label), color = LocalPageColors.current.quiet, style = MaterialTheme.typography.bodySmall,
        )
    }

/** The parts of the text size that a number needs above and below the line it stands on. */
private const val ABOVE_LINE = 0.94f
private const val BELOW_LINE = 0.3f

/** Takes the room of a number as large as [size], also if the number itself is smaller. */
@Composable
private fun Modifier.standsOnLine(size: TextUnit): Modifier {
    val height = with(LocalDensity.current) { size.toDp() }
    return paddingFromBaseline(top = height * ABOVE_LINE, bottom = height * BELOW_LINE)
}

@Composable
private fun FigureTile(@DrawableRes icon: Int, label: String, value: () -> String) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Column(
        Modifier.semantics(mergeDescendants = true) { }.background(page.card, SmallCard)
            .padding(start = TileStart, end = TileEnd, top = Space.s, bottom = 7.dp),
    ) {
        Row(Modifier, Arrangement.spacedBy(TileGap), Alignment.CenterVertically) {
            val size = with(LocalDensity.current) { TileSign.toDp() }
            Icon(painterResource(icon), null, Modifier.size(size), page.quiet)
            Text(label, color = page.quiet, style = type.bodySmall)
        }
        Number(type.headlineSmall, Modifier.standsOnLine(type.headlineSmall.fontSize), value)
    }
}

/** Large words need more room around them. */
private val LargeFinish = 72.dp

/**
 * Ends the trek. During an SOS it is pale and says why. It [keepsRoom] for the reason where the start of an SOS would
 * otherwise move the sheet. At the usual text size the reason needs no more room than the button has.
 */
@Composable
internal fun FinishButton(
    onClick: () -> Unit, isSosActive: Boolean, modifier: Modifier = Modifier, keepsRoom: Boolean = true,
) {
    val page = LocalPageColors.current
    // More lines come nearer to the round ends.
    val isLarge = LocalDensity.current.fontScale >= VERY_LARGE_TEXT
    val inside = if (isLarge) PaddingValues(14.dp, Space.m) else PaddingValues(Space.s, 6.dp)
    Box(
        modifier.fillMaxWidth().pressedGently(page.tile, RoundedCornerShape(32.dp), !isSosActive, onClick = onClick)
            .heightIn(min = if (isLarge && keepsRoom) LargeFinish else TouchSize.button).padding(inside),
        Alignment.Center,
    ) {
        val all = if (keepsRoom && canSheetGrow()) listOf(true) else emptyList()
        AsTallAsAll(isSosActive, all, isCentered = true) { hasReason ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val color = if (hasReason) page.quiet else page.content
                Row(Modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    val size = with(LocalDensity.current) { 20.sp.toDp() }
                    Icon(painterResource(DesignR.drawable.ic_stop), null, Modifier.size(size), color)
                    Text(
                        stringResource(R.string.finish_trek), color = color,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                if (hasReason) {
                    Text(
                        stringResource(R.string.finish_after_sos), Modifier.fillMaxWidth(), page.content,
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/** The recording stopped by itself, for example because the phone was restarted. */
@Composable
internal fun InterruptedText(modifier: Modifier = Modifier) = Column(
    modifier.fillMaxWidth().padding(horizontal = Space.xs), Arrangement.spacedBy(6.dp),
) {
    val page = LocalPageColors.current
    Text(
        stringResource(DesignR.string.interrupted_title), Modifier.semantics { heading() }, page.content,
        style = MaterialTheme.typography.titleLarge,
    )
    Text(
        stringResource(R.string.interrupted_text), color = page.quiet, style = MaterialTheme.typography.bodyLarge,
    )
}

@ScreenPreviews
@Composable
private fun RecordingPreview() = TrekTalkTheme {
    Surface(color = LocalPageColors.current.ground) {
        Column(Modifier.padding(Space.l), Arrangement.spacedBy(10.dp)) {
            RecordingStatus(TrackingMode.Endurance, isGpsOn = true, hasPosition = true, isSquadUnreachable = true)
            RecordingFigures(8_440.0, { 10_030_000 })
            RecordingTiles(8_440.0, 665.0, { 10_030_000 })
            FinishButton({}, isSosActive = true)
        }
    }
}
