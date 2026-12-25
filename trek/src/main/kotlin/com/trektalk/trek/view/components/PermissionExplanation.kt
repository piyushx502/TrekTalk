package com.trektalk.trek.view.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.pageEdges
import com.trektalk.design.components.placeSos
import com.trektalk.design.components.scrollsVisibly
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.trek.R

/** On a lower page, or with large text, the words need the height. The tabs do not count. */
private val RoomForDrawing = 620.dp

/** How far the drawing goes on below the SOS button. */
private val DrawingBelowSos = 114.dp

/** From this size of the text on, a sign beside the words would leave them too little width. */
private const val LARGE_TEXT = 1.5f

private enum class Part { Edges, Page, Sos }

/**
 * Why the location is needed, before the map can be shown. SOS is where it is on the map, and nothing is ever behind
 * it but the drawing. The text scrolls below it. The buttons stay in sight, in a wide window beside the text.
 */
@Composable
fun PermissionExplanation(
    sosButton: @Composable (Modifier) -> Unit, denied: Boolean, onAllow: () -> Unit, onSettings: () -> Unit,
) {
    val scroll = rememberScrollState()
    // There is only one place for the button, so turning the phone never makes a second one.
    SubcomposeLayout(Modifier.fillMaxSize().background(LocalPageColors.current.ground)) { limits ->
        val height = limits.maxHeight
        val edges = pageEdges(Part.Edges)
        // Measured first, because it is larger with large text, and everything else goes around it.
        val sos = placeSos(Part.Sos, limits, edges, sosButton)
        val free = (sos.mapEnd - edges.start).coerceAtLeast(0)
        val side = if (sos.isBeside) sos.side - edges.end else 0
        val corner = DpSize((sos.mapEnd - sos.start).toDp(), sos.bottom.toDp())
        val page = subcompose(Part.Page) {
            Page(
                DpSize(free.toDp(), (height - edges.tabs).toDp()), side.toDp(), corner, sos.top.toDp(), denied, scroll,
            ) {
                val wide = Modifier.fillMaxWidth()
                PillButton(
                    stringResource(DesignR.string.allow), onAllow, if (denied) wide else wide.heightIn(min = 60.dp),
                )
                if (denied) PillButton(stringResource(DesignR.string.open_settings), onSettings, wide, isQuiet = true)
            }
        }.first().measure(Constraints.fixed(free + side, (height - edges.tabs).coerceAtLeast(0)))
        layout(limits.maxWidth, height) {
            page.placeRelative(edges.start, 0)
            sos.button.placeRelative(sos.start, sos.top)
        }
    }
}

/**
 * Everything but the SOS button, which begins at [sosTop] and takes the [corner] at the top end of the [free] part.
 * The buttons are below the text, or in a part of their own beside it that is [side] wide. The drawing begins at the
 * very top of the screen.
 */
@Composable
private fun Page(
    free: DpSize, side: Dp, corner: DpSize, sosTop: Dp, denied: Boolean, scroll: ScrollState,
    buttons: @Composable ColumnScope.() -> Unit,
) {
    val hasDrawing = !denied &&
        free.height >= RoomForDrawing * LocalDensity.current.fontScale.coerceAtLeast(1f)
    val top = if (hasDrawing) corner.height + DrawingBelowSos else corner.height
    Box {
        if (hasDrawing) Hills(Modifier.fillMaxWidth().height(top))
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                // The words stand in the middle of a wide page, so the button may be partly beside them already.
                val beside = (free.width - MaxWidth.text).coerceAtLeast(0.dp) / 2
                val titleRoom = free.width.coerceAtMost(MaxWidth.text) - Space.l - Space.s -
                    (corner.width - beside).coerceAtLeast(Space.s)
                val refused = if (denied) {
                    refusedTitle(stringResource(R.string.permission_title), titleRoom - Space.s)
                } else {
                    null
                }
                val titleStyle = refused?.style ?: MaterialTheme.typography.headlineMedium
                val isTitleBeside = refused?.isBeside ?: (!hasDrawing && fitsTitle(titleRoom - Space.s))
                if (isTitleBeside) {
                    Box(
                        Modifier.widthIn(max = MaxWidth.text).fillMaxWidth().heightIn(min = top)
                            .padding(start = Space.l, top = sosTop),
                        Alignment.CenterStart,
                    ) { Title(titleStyle, Modifier.width(titleRoom)) }
                } else {
                    Box(Modifier.height(top))
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().scrollsVisibly(LocalPageColors.current.quiet, state = scroll),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        Modifier.widthIn(max = MaxWidth.text).fillMaxWidth()
                            .padding(start = Space.l, end = Space.l, bottom = Space.m)
                            .padding(top = if (hasDrawing) Space.l else Space.s),
                        Arrangement.spacedBy(10.dp),
                    ) {
                        if (!isTitleBeside) Title(titleStyle)
                        Reasons(denied)
                    }
                }
                if (side == 0.dp) {
                    Column(
                        Modifier.widthIn(max = MaxWidth.action).fillMaxWidth()
                            .padding(start = Space.l, end = Space.l, top = Space.m, bottom = Space.s),
                        Arrangement.spacedBy(10.dp), content = buttons,
                    )
                }
            }
            if (side > 0.dp) {
                Column(
                    Modifier.width(side).fillMaxHeight().padding(Space.l),
                    Arrangement.spacedBy(10.dp, Alignment.Bottom), content = buttons,
                )
            }
        }
    }
}

/** Beside the SOS button the title may take two lines. With large text it scrolls with the words below. */
@Composable
private fun fitsTitle(room: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val width = with(LocalDensity.current) { room.roundToPx() }
    if (width <= 0) return false
    val text = measurer.measure(
        stringResource(R.string.permission_title), MaterialTheme.typography.headlineMedium,
        constraints = Constraints(maxWidth = width),
    )
    return text.lineCount <= 2 && text.multiParagraph.intrinsics.minIntrinsicWidth <= width
}

@Composable
private fun Title(style: TextStyle, modifier: Modifier = Modifier) = Text(
    stringResource(R.string.permission_title), modifier.padding(horizontal = Space.xs).semantics { heading() },
    LocalPageColors.current.content, style = style,
)

@Composable
private fun Reasons(denied: Boolean) {
    if (denied) LocationRefused()
    Reason(
        DesignR.drawable.ic_my_location,
        stringResource(if (denied) R.string.permission_location_why else R.string.check_location),
        stringResource(R.string.permission_location),
    )
    Reason(
        R.drawable.ic_trek_bell, stringResource(R.string.check_notifications),
        stringResource(R.string.permission_notification),
    )
}

@Composable
private fun Reason(@DrawableRes icon: Int, title: String, text: String) {
    val page = LocalPageColors.current
    val card = Modifier.fillMaxWidth().background(page.card, RoundedCornerShape(28.dp))
        .padding(horizontal = Space.l, vertical = 14.dp)
    val sign = @Composable {
        Box(Modifier.size(44.dp).background(page.tile, RoundedCornerShape(14.dp)), Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(26.dp), tint = page.content)
        }
    }
    val words = @Composable { modifier: Modifier ->
        Column(modifier, Arrangement.spacedBy(2.dp)) {
            Text(
                title, Modifier.semantics { heading() }, page.content, style = MaterialTheme.typography.titleSmall,
            )
            Text(text, color = page.quiet, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (LocalDensity.current.fontScale >= LARGE_TEXT) {
        Column(card, Arrangement.spacedBy(Space.s)) {
            sign()
            words(Modifier)
        }
    } else {
        Row(card, Arrangement.spacedBy(14.dp)) {
            sign()
            words(Modifier.weight(1f))
        }
    }
}

private const val WIDTH = 390f
private const val HEIGHT = 210f

private fun path(data: String) = PathParser().parsePathString(data).toPath()

/** A route over hills. It says nothing that the words below it do not say. */
@Composable
private fun Hills(modifier: Modifier) {
    val colors = LocalPageColors.current.hills
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val far = remember { path("M0 120C60 60 110 70 160 100S270 40 390 90V210H0Z") }
    val middle = remember { path("M0 160C70 110 130 130 200 150S320 110 390 140V210H0Z") }
    val near = remember { path("M0 190C90 160 180 170 250 180S350 165 390 172V210H0Z") }
    val way = remember { path("M60 210C110 176 150 186 176 158S236 140 262 112S280 84 300 78") }
    Canvas(modifier.clipToBounds()) {
        drawRect(colors.sky)
        // The route leads to the SOS button, also where that is on the left.
        scale(if (isRtl) -1f else 1f, 1f) {
            scale(size.width / WIDTH, size.height / HEIGHT, Offset.Zero) {
                drawPath(far, colors.far)
                drawPath(middle, colors.middle)
                drawPath(near, colors.near)
                drawPath(way, colors.way, style = Stroke(5f, cap = StrokeCap.Round))
            }
        }
    }
}

@ScreenPreviews
@Composable
private fun PermissionPreview() = TrekTalkTheme {
    Surface { PermissionExplanation(sosButton = {}, denied = true, onAllow = {}, onSettings = {}) }
}
