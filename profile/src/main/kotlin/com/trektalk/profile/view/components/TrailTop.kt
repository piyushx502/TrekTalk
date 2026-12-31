package com.trektalk.profile.view.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.profile.R
import com.trektalk.profile.view.screens.ProfileOwner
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
    totals: TrekTotals?, owner: ProfileOwner, picture: ByteArray?, onRename: () -> Unit, onHistory: () -> Unit,
    onPicture: () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxWidth().landscape()) {
    val hasTrail = !isTextLarge() && maxWidth < WidestTrail
    val sums = totals?.sums
    val distance = Total(stringResource(R.string.profile_all_treks), sums?.distanceMeters?.let(::kilometersText))
    val climb = Total(stringResource(R.string.profile_climb), sums?.climbMeters?.let(::metersText))
    val count = totals?.let { String.format(Locale.getDefault(), "%,d", it.count) }
    val treks = Total(stringResource(R.string.profile_treks), count, onHistory)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Portrait(firstLetter(owner.name), picture, onPicture)
        OwnName(owner.name, owner.canRename, onRename)
        when {
            totals?.count == 0 -> Box(Modifier.height(72.dp))
            hasTrail -> Trail(distance, treks, climb)
            else -> TotalList(listOf(distance, treks, climb))
        }
    }
}

/** Without a squad server the name cannot be changed, because nobody would see it. */
@Composable
private fun OwnName(name: String, canRename: Boolean, onRename: () -> Unit) {
    val hasName = name.isNotBlank()
    val label = stringResource(if (hasName) R.string.profile_change_name else R.string.profile_add_name)
    val type = MaterialTheme.typography
    Column(
        Modifier.widthIn(max = MaxWidth.text).tap(label, onRename.takeIf { canRename })
            .padding(start = Space.l, end = Space.l, bottom = Space.xs),
        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
    ) {
        Row(Modifier, Arrangement.spacedBy(Space.s), Alignment.CenterVertically) {
            val shown = if (hasName) name else stringResource(R.string.profile_your_name)
            FlowSwap(shown, Modifier.weight(1f, fill = false), Alignment.Center) { words ->
                MainText(
                    words, Modifier.semantics { heading() }, type.headlineMedium, TextAlign.Center, maxLines = 2,
                    TextOverflow.Ellipsis,
                )
            }
            if (canRename) {
                Icon(
                    painterResource(R.drawable.ic_profile_pen), null, Modifier.size(20.dp),
                    LocalPageColors.current.content,
                )
            }
        }
        if (!canRename || !hasName) {
            MainText(
                stringResource(if (canRename) R.string.profile_tap_to_add_name else R.string.profile_no_squads),
                style = type.bodyMedium, textAlign = TextAlign.Center,
            )
        }
    }
}

/** The own picture, or the first letter of the name. The camera in its corner shows that it can be tapped. */
@Composable
private fun Portrait(letter: String?, picture: ByteArray?, onPicture: () -> Unit) {
    val spoken = stringResource(R.string.profile_picture_change)
    val page = LocalPageColors.current
    Box(
        Modifier.padding(top = Space.l, bottom = 6.dp).semantics { contentDescription = spoken }
            .tap(label = null, onPicture),
    ) {
        Letter(letter, picture)
        Box(
            Modifier.align(Alignment.BottomEnd).offset(6.dp, 6.dp).size(36.dp)
                .background(page.card, RoundedCornerShape(14.dp)),
            Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_profile_camera), null, Modifier.size(20.dp), page.content)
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

/** One of the totals, which stands as a place on the trail. A [value] of null is not known. [onOpen] leads on. */
private class Total(val label: String, val value: String?, val onOpen: (() -> Unit)? = null)

@Composable
private fun Trail(distance: Total, treks: Total, climb: Total) = Box(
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
    TotalSign(climb, Modifier.align(Alignment.TopStart).padding(start = 20.dp, top = 12.dp))
    TotalSign(treks, Modifier.align(Alignment.TopEnd).padding(end = 18.dp, top = 68.dp))
    TotalSign(distance, Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 10.dp), large)
}

/** With large text or beside the tabs, the places stand below each other. */
@Composable
private fun TotalList(totals: List<Total>) = Column(
    Modifier.widthIn(max = MaxWidth.list).fillMaxWidth()
        .padding(start = Space.l, end = Space.l, top = Space.m, bottom = Space.xl),
    Arrangement.spacedBy(Space.s),
) {
    for (total in totals) TotalSign(total, Modifier.fillMaxWidth())
}

/** Screen readers get a number and its meaning together. */
@Composable
private fun TotalSign(
    total: Total, modifier: Modifier, style: TextStyle = MaterialTheme.typography.headlineSmall,
) {
    val page = LocalPageColors.current
    Column(
        modifier.widthIn(min = 76.dp).background(page.card, RoundedCornerShape(18.dp))
            .tap(stringResource(R.string.profile_open_history), total.onOpen)
            .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = Space.s),
    ) {
        Row(Modifier, Arrangement.spacedBy(Space.xs), Alignment.CenterVertically) {
            QuietText(total.label)
            if (total.onOpen != null) Chevron(16.dp, page.quiet)
        }
        Figure(total.value, style = style)
    }
}
