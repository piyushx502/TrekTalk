package com.trektalk.history.view.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.*
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.history.R
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.ShapePoint

internal val CardRadius = 28.dp
internal val CardGap = 10.dp
internal val TileSize = 88.dp
internal val TileRadius = 16.dp
internal val RouteWidth = 3.dp

/** The white edge of a route, on the map only. */
private val RouteEdge = 6.dp

/** So much of the tile the longer side of a route takes. */
internal const val ROUTE_PART = 0.77f

/** The map below the small route of a card. */
@Composable
internal fun FinishedTrek.picture(): ImageBitmap? = mapPicture(
    summary?.area?.let {
        MapSquare(it.latitude, it.longitude, it.meters / (TileSize.value * ROUTE_PART), TileSize.value.toInt())
    },
)

/** Everything that a screen reader says about a trek in the list. */
@Composable
private fun FinishedTrek.spoken(): String = listOfNotNull(
    trek.spokenDate(),
    summary?.let { formatDistance(it.distanceMeters) },
    stringResource(R.string.duration_spoken, spokenDuration(trek.durationMillis)),
    summary?.elevationGainMeters?.let { stringResource(R.string.climbed, formatElevation(it)) },
).joinToString()

/** One trek in the list. [fold] and [isHidden] are read only while drawing, so scrolling stays smooth. */
@Composable
internal fun TrekCard(
    trek: FinishedTrek, onOpen: () -> Unit, modifier: Modifier = Modifier, fold: () -> Fold? = { null },
    isHidden: () -> Boolean = { false },
) {
    val page = LocalPageColors.current
    val spoken = trek.spoken()
    Box(
        modifier.fillMaxWidth()
            .graphicsLayer {
                cutTo(fold().orWhole(size.height), CardRadius)
                if (isHidden()) alpha = 0f
            }
            .drawBehind { drawRect(page.card) }
            .clickable(interactionSource = null, indication = null) { if (fold()?.canBeTouched != false) onOpen() }
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick {
                    onOpen()
                    true
                }
            },
    ) { CardFace(trek, fold = { fold().orWhole(1f) }) }
}

/** What stands on a card. Without [hasTile] its place stays empty, because the page draws it on its own. */
@Composable
internal fun CardFace(trek: FinishedTrek, hasTile: Boolean = true, fold: () -> Fold = { Fold(0f, 0f, 1f) }) {
    val known = animateFloatAsState(if (trek.summary == null) 0f else 1f, Flow.open(), label = "known")
    // To the right, or to the left where a line begins at the right.
    val ahead = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    var width by remember { mutableFloatStateOf(0f) }
    Row(
        Modifier.fillMaxWidth().onSizeChanged { width = it.width.toFloat() }
            .graphicsLayer {
                val now = fold()
                alpha = now.contentAlpha
                translationY = now.shift
                translationX = ahead * size.width * (1 - now.liquidWidth) / 2
            }
            .padding(Space.m),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        if (hasTile) CardTile(trek, { known.value }, fold) else Spacer(Modifier.size(TileSize))
        CardText(
            trek, { known.value }, fold,
            Modifier.weight(1f).heightIn(min = TileSize).graphicsLayer {
                translationX = ahead * (fold().tileSize(density) - TileSize.value).dp.toPx()
            },
        )
        Icon(
            painterResource(DesignR.drawable.ic_chevron), null,
            Modifier.size(20.dp).graphicsLayer {
                // The card is narrower at both sides, and the row has already moved by one of them.
                translationX = -ahead * width * (1 - fold().liquidWidth)
            },
            tint = LocalPageColors.current.quiet,
        )
    }
}

/** How large the tile still is, in dp. */
private fun Fold.tileSize(density: Float): Float {
    if (!isFolded) return TileSize.value
    return (height / density - 24 * minOf(1f, left * 1.5f)).coerceIn(0f, TileSize.value)
}

/** The route of a trek on a small map. [known] is how much of the route can be seen, from 0 to 1. */
@Composable
private fun CardTile(trek: FinishedTrek, known: () -> Float, fold: () -> Fold) {
    val page = LocalPageColors.current
    val start = startOfLine()
    val picture = trek.picture()
    // A picture that was already there does not fade in again.
    val pictured by animateFloatAsState(if (picture == null) 0f else 1f, Flow.open(), label = "picture")
    Box(
        Modifier.size(TileSize).graphicsLayer { scaleTo(fold().tileSize(density) / TileSize.value, start) }
            .clip(RoundedCornerShape(TileRadius)).background(page.tile),
    ) {
        val route = trek.summary?.route
        if (route != null) {
            Canvas(Modifier.size(TileSize).graphicsLayer { alpha = known() }) {
                if (picture != null) drawImage(picture, dstSize = size.roundToIntSize(), alpha = pictured)
                val unit = size.width * ROUTE_PART
                drawRoute(route, center, unit, RouteEdge.toPx(), MapColors.Edge, pictured)
                drawRoute(route, center, unit, RouteWidth.toPx(), lerp(page.route, MapColors.Trail, pictured))
            }
        }
    }
}

/** The day, the distance, and below it the time and the climb. */
@Composable
private fun CardText(trek: FinishedTrek, known: () -> Float, fold: () -> Fold, modifier: Modifier) =
    Column(modifier, Arrangement.Center) {
        val page = LocalPageColors.current
        val start = startOfLine()
        val small = MaterialTheme.typography.labelMedium.copy(fontSize = 16.sp, lineHeight = 20.sp)
        val large = MaterialTheme.typography.displaySmall
            .copy(fontSize = 36.sp, lineHeight = 40.sp, textDirection = TextDirection.Ltr)
        Text(trek.trek.dayText(), Modifier.foldsDetail(fold, 22.dp), page.quiet, style = small, maxLines = 1)
        Text(
            smallUnit(trek.summary?.let { formatDistance(it.distanceMeters) } ?: " "),
            Modifier.graphicsLayer {
                alpha = known()
                scaleTo(fold().distanceScale, start)
            },
            page.content, maxLines = 1, softWrap = false, style = large,
            autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = large.fontSize),
        )
        FlowRow(Modifier.foldsDetail(fold, (-22).dp), Arrangement.spacedBy(14.dp)) {
            Text(formatDuration(trek.trek.durationMillis), color = page.content, style = small, maxLines = 1)
            val climbed = trek.summary?.elevationGainMeters
            if (climbed != null) {
                Text(
                    stringResource(R.string.climbed, formatElevation(climbed)),
                    Modifier.graphicsLayer { alpha = known() }, page.content, style = small, maxLines = 1,
                )
            }
        }
    }

/** It moves towards the distance, so far down, while it fades. */
private fun Modifier.foldsDetail(fold: () -> Fold, down: Dp) = graphicsLayer {
    val now = fold()
    alpha = now.detailAlpha
    translationY = down.toPx() * (1 - now.left)
}

/** A line from each place to the next one. */
internal fun lineThrough(places: List<Offset>) = Path().apply {
    places.forEachIndexed { i, place -> if (i == 0) moveTo(place.x, place.y) else lineTo(place.x, place.y) }
}

/** A route around a [middle]. Its longer side is as long as [unit]. A single place is a dot. */
internal fun DrawScope.drawRoute(
    route: List<ShapePoint>, middle: Offset, unit: Float, width: Float, color: Color, alpha: Float = 1f,
) {
    val places = route.map { Offset(middle.x + it.x * unit, middle.y + it.y * unit) }
    when (places.size) {
        0 -> return
        1 -> drawCircle(color, width * 1.5f, places.single(), alpha)
        else -> {
            val stroke = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawPath(lineThrough(places), color, alpha, stroke)
        }
    }
}

/** How long the two sides of a route are. The longer one is 1. */
internal fun extent(route: List<ShapePoint>): Size {
    if (route.isEmpty()) return Size.Zero
    return Size(route.maxOf { it.x } - route.minOf { it.x }, route.maxOf { it.y } - route.minOf { it.y })
}
