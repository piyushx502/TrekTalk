package com.trektalk.profile.view.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.FlowSwap
import com.trektalk.design.components.growsFrom
import com.trektalk.design.components.rememberPicture
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalBarColors
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.isDark
import com.trektalk.profile.R
import com.trektalk.shared.domain.trek.TrekTotals
import java.util.Locale

/** The landscape is drawn in these measures and then stretched over the page. */
private const val WIDTH = 300f
private const val HEIGHT = 372f

/** The same for the path, which is as high on every phone. */
private const val TRAIL_HEIGHT = 200f

/** On a wider page the places would stand too far from each other. */
private val WidestTrail = 600.dp

private val stars = listOf(
    Offset(22f, 52f), Offset(56f, 26f), Offset(96f, 44f), Offset(204f, 40f), Offset(238f, 22f), Offset(278f, 56f),
)

private fun path(data: String) = PathParser().parsePathString(data).toPath()

/** Mountains that begin and end in the colour of the page. In the dark there are stars. */
@Composable
private fun Modifier.landscape(): Modifier {
    val page = LocalPageColors.current
    val far = remember { path("M0 132L74 62L128 114L190 38L300 142V372H0Z") }
    val middle = remember { path("M0 218Q80 158 160 194T300 166V372H0Z") }
    val end = remember { path("M0 350Q90 318 170 340T300 330V372H0Z") }
    return drawBehind {
        drawRect(Brush.verticalGradient(0f to page.ground, 0.2f to page.hills.sky))
        if (page.isDark) {
            for (star in stars) {
                drawCircle(
                    page.content, 1.2.dp.toPx(), Offset(star.x / WIDTH * size.width, star.y / HEIGHT * size.height),
                )
            }
        }
        scale(size.width / WIDTH, size.height / HEIGHT, Offset.Zero) {
            drawPath(far, page.hills.far)
            drawPath(middle, page.hills.middle)
            drawPath(end, page.ground)
        }
    }
}

/** The own letter and name in the mountains, and the totals as places on the way there. */
@Composable
internal fun TrailTop(
    name: String, canRename: Boolean, onRename: () -> Unit, totals: TrekTotals?, hasTreks: Boolean,
    onHistory: () -> Unit, picture: ByteArray? = null, onPicture: () -> Unit = {},
) = BoxWithConstraints(Modifier.fillMaxWidth().landscape()) {
    val hasTrail = !isLargeText() && maxWidth < WidestTrail
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Portrait(firstLetter(name), picture, onPicture)
        Owner(name, canRename, onRename)
        when {
            !hasTreks -> Box(Modifier.height(72.dp))
            hasTrail -> Trail(totals, onHistory)
            else -> PlaceList(totals, onHistory)
        }
    }
}

/** Without a squad server the name cannot be changed, because nobody would see it. */
@Composable
private fun Owner(name: String, canRename: Boolean, onRename: () -> Unit) {
    val hasName = name.isNotBlank()
    val touch = if (canRename) {
        Modifier.clickable(
            interactionSource = null, indication = null, role = Role.Button, onClick = onRename,
            onClickLabel = stringResource(if (hasName) R.string.profile_change_name else R.string.profile_add_name),
        )
    } else {
        Modifier.semantics(mergeDescendants = true) { }
    }
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Column(
        Modifier.widthIn(max = MaxWidth.text).then(touch)
            .padding(start = Space.l, end = Space.l, bottom = Space.xs),
        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
    ) {
        Row(Modifier, Arrangement.spacedBy(Space.s), Alignment.CenterVertically) {
            val shown = if (hasName) name else stringResource(R.string.profile_your_name)
            FlowSwap(shown, Modifier.weight(1f, fill = false), Alignment.Center) { words ->
                Text(
                    words, Modifier.semantics { heading() }, page.content, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, style = type.headlineMedium,
                )
            }
            if (canRename) Icon(painterResource(R.drawable.ic_profile_pen), null, Modifier.size(20.dp), page.content)
        }
        if (!canRename || !hasName) {
            Text(
                stringResource(if (canRename) R.string.profile_tap_to_add_name else R.string.profile_no_squads),
                color = page.content, textAlign = TextAlign.Center, style = type.bodyMedium,
            )
        }
    }
}

/** The own picture, or the first letter of the name. The camera in its corner shows that it can be tapped. */
@Composable
private fun Portrait(letter: String?, picture: ByteArray?, onPicture: () -> Unit) {
    val spoken = stringResource(R.string.profile_picture_change)
    Box(
        Modifier.padding(top = Space.l, bottom = 6.dp).semantics { contentDescription = spoken }.clickable(
            interactionSource = null, indication = null, role = Role.Button, onClick = onPicture,
        ),
    ) {
        Letter(letter, picture)
        Box(
            Modifier.align(Alignment.BottomEnd).offset(6.dp, 6.dp).size(36.dp)
                .background(LocalPageColors.current.card, RoundedCornerShape(14.dp)),
            Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_profile_camera), null, Modifier.size(20.dp),
                LocalPageColors.current.content,
            )
        }
    }
}

@Composable
private fun Letter(letter: String?, picture: ByteArray?) {
    val sign = LocalBarColors.current
    val shape = RoundedCornerShape(38.dp)
    val image = rememberPicture(picture)
    // A picture that comes while the page is there opens in the square.
    val hadNone = remember { picture == null }
    Box(
        Modifier.size(116.dp).background(sign.mark, shape).clearAndSetSemantics { },
        Alignment.Center,
    ) {
        FlowSwap(image to letter, alignment = Alignment.Center) { (picture, first) ->
            if (picture != null) {
                val part = remember { Animatable(if (hadNone) 0f else 1f) }
                LaunchedEffect(Unit) { part.animateTo(1f, tween(Flow.OPEN, easing = LinearEasing)) }
                val opening = Modifier.growsFrom(Alignment.Center, DpSize(Space.l, Space.l), 38.dp) { part.value }
                Image(picture, null, opening.size(116.dp).clip(shape), contentScale = ContentScale.Crop)
            } else if (first == null) {
                Icon(painterResource(R.drawable.ic_profile_person), null, Modifier.size(64.dp), sign.onMark)
            } else {
                // The square does not grow with the text, so the letter does not either.
                val size = with(LocalDensity.current) { 60.dp.toSp() }
                Text(
                    first, color = sign.onMark, maxLines = 1, softWrap = false,
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = size, lineHeight = size),
                )
            }
        }
        // Over the picture, so that it has a frame too.
        Box(Modifier.size(116.dp).border(4.dp, LocalPageColors.current.card, shape))
    }
}

/** A [value] of null is not known. With [onOpen] a tap leads on. */
private class Place(val label: String, val value: String?, val onOpen: (() -> Unit)? = null)

@Composable
private fun distance(totals: TrekTotals?) =
    Place(stringResource(R.string.profile_all_treks), totals?.sums?.distanceMeters?.let(::kilometersText))

@Composable
private fun treks(totals: TrekTotals?, onHistory: () -> Unit) = Place(
    stringResource(R.string.profile_treks), totals?.let { String.format(Locale.getDefault(), "%,d", it.count) },
    onHistory,
)

@Composable
private fun climb(totals: TrekTotals?) =
    Place(stringResource(R.string.profile_climb), totals?.sums?.climbMeters?.let(::metersText))

@Composable
private fun Trail(totals: TrekTotals?, onHistory: () -> Unit) = Box(
    Modifier.widthIn(max = 460.dp).fillMaxWidth().height(TRAIL_HEIGHT.dp),
) {
    val way = remember { path("M150 6C150 26 92 18 78 44C62 82 262 62 258 106C254 150 190 142 110 160") }
    val color = LocalPageColors.current.hills.way
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(Modifier.matchParentSize()) {
        // The places change their sides in a language that is written from right to left, and the path with them.
        scale(if (isRtl) -1f else 1f, 1f) {
            // The dots stay round, so the path itself is stretched and not its line.
            val wide = Path().apply {
                addPath(way)
                transform(Matrix().apply { scale(size.width / WIDTH, size.height / TRAIL_HEIGHT) })
            }
            val dots = PathEffect.dashPathEffect(floatArrayOf(1f, 11.dp.toPx()))
            drawPath(wide, color, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, pathEffect = dots))
        }
    }
    val large = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp)
    PlaceSign(climb(totals), Modifier.align(Alignment.TopStart).padding(start = 20.dp, top = 12.dp))
    PlaceSign(treks(totals, onHistory), Modifier.align(Alignment.TopEnd).padding(end = 18.dp, top = 68.dp))
    PlaceSign(distance(totals), Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 10.dp), large)
}

/** With large text or beside the tabs, the places stand below each other. */
@Composable
private fun PlaceList(totals: TrekTotals?, onHistory: () -> Unit) = Column(
    Modifier.widthIn(max = MaxWidth.list).fillMaxWidth()
        .padding(start = Space.l, end = Space.l, top = Space.m, bottom = Space.xl),
    Arrangement.spacedBy(Space.s),
) {
    for (place in listOf(distance(totals), treks(totals, onHistory), climb(totals))) {
        PlaceSign(place, Modifier.fillMaxWidth())
    }
}

/** Screen readers get a number and its meaning together. */
@Composable
private fun PlaceSign(
    place: Place, modifier: Modifier, style: TextStyle = MaterialTheme.typography.headlineSmall,
) {
    val page = LocalPageColors.current
    val touch = if (place.onOpen == null) {
        Modifier.semantics(mergeDescendants = true) { }
    } else {
        Modifier.clickable(
            interactionSource = null, indication = null, role = Role.Button,
            onClickLabel = stringResource(R.string.profile_open_history), onClick = place.onOpen,
        )
    }
    Column(
        modifier.widthIn(min = 76.dp).background(page.card, RoundedCornerShape(18.dp)).then(touch)
            .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = Space.s),
    ) {
        Row(Modifier, Arrangement.spacedBy(Space.xs), Alignment.CenterVertically) {
            Text(place.label, color = page.quiet, style = MaterialTheme.typography.bodySmall)
            if (place.onOpen != null) {
                Icon(painterResource(DesignR.drawable.ic_chevron), null, Modifier.size(16.dp), page.quiet)
            }
        }
        Figure(place.value, style = style)
    }
}
