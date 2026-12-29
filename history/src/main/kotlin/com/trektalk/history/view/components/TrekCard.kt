package com.trektalk.history.view.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntSize
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Cutout
import com.trektalk.design.components.Fold
import com.trektalk.design.components.MapSquare
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.formatDuration
import com.trektalk.design.components.formatElevation
import com.trektalk.design.components.mapPicture
import com.trektalk.design.components.smallUnit
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MapColors
import com.trektalk.design.theme.Space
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

private val Unfolded = Fold(0f, 0f, 1f)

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
                val now = fold() ?: Fold(0f, 0f, size.height)
                val inset = size.width * (1 - now.liquidWidth) / 2
                alpha = if (isHidden()) 0f else now.alpha
                shape = Cutout(
                    Rect(inset, now.top, size.width - inset, now.top + now.height),
                    minOf(CardRadius.toPx(), now.height / 2),
                )
                clip = true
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
    ) { CardFace(trek, fold = { fold() ?: Unfolded }) }
}

/** What stands on a card. Without [hasTile] its place stays empty, because the page draws it on its own. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CardFace(
    trek: FinishedTrek, modifier: Modifier = Modifier, hasTile: Boolean = true, fold: () -> Fold = { Unfolded },
) {
    val page = LocalPageColors.current
    val summary = trek.summary
    val picture = if (hasTile) trek.picture() else null
    // A picture that was already there does not fade in again.
    val pictured by animateFloatAsState(if (picture == null) 0f else 1f, Flow.open(), label = "picture")
    val known by animateFloatAsState(if (summary == null) 0f else 1f, Flow.open(), label = "known")
    val ahead = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val start = TransformOrigin(if (ahead > 0f) 0f else 1f, 0.5f)

    var width by remember { mutableFloatStateOf(0f) }

    /** How large the tile still is. */
    fun tile(now: Fold, dp: Float): Float =
        if (now.isFolded) (now.height / dp - 24 * minOf(1f, now.left * 1.5f)).coerceIn(0f, TileSize.value) else 88f
    Row(
        modifier.fillMaxWidth().onSizeChanged { width = it.width.toFloat() }
            .graphicsLayer {
                val now = fold()
                alpha = now.contentAlpha
                translationY = now.shift
                translationX = ahead * size.width * (1 - now.liquidWidth) / 2
            }
            .padding(Space.m),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(TileSize)
                .graphicsLayer {
                    val scale = tile(fold(), density) / TileSize.value
                    transformOrigin = start
                    scaleX = scale
                    scaleY = scale
                }
                .then(
                    if (hasTile) Modifier.clip(RoundedCornerShape(TileRadius)).background(page.tile) else Modifier,
                ),
        ) {
            if (hasTile && summary != null) {
                Canvas(Modifier.size(TileSize).graphicsLayer { alpha = known }) {
                    if (picture != null) drawImage(picture, dstSize = size.roundToIntSize(), alpha = pictured)
                    val unit = size.width * ROUTE_PART
                    drawRoute(summary.route, center, unit, RouteEdge.toPx(), MapColors.Edge, pictured)
                    val color = lerp(page.route, MapColors.Trail, pictured)
                    drawRoute(summary.route, center, unit, RouteWidth.toPx(), color)
                }
            }
        }
        Column(
            Modifier.weight(1f).heightIn(min = TileSize).graphicsLayer {
                translationX = ahead * (tile(fold(), density) - TileSize.value).dp.toPx()
            },
            Arrangement.Center,
        ) {
            // Both move towards the distance while they fade.
            fun detail(way: Float) = Modifier.graphicsLayer {
                val now = fold()
                alpha = now.detailAlpha
                translationY = way * 22.dp.toPx() * (1 - now.left)
            }
            Text(trek.trek.dayText(), detail(1f), page.quiet, style = cardText(), maxLines = 1)
            Text(
                summary?.let { smallUnit(formatDistance(it.distanceMeters)) } ?: smallUnit(" "),
                Modifier.graphicsLayer {
                    val scale = fold().distanceScale
                    alpha = known
                    transformOrigin = start
                    scaleX = scale
                    scaleY = scale
                },
                page.content, maxLines = 1, softWrap = false, style = distanceText(),
                autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = distanceText().fontSize),
            )
            FlowRow(detail(-1f), Arrangement.spacedBy(14.dp)) {
                Text(formatDuration(trek.trek.durationMillis), color = page.content, style = cardText(), maxLines = 1)
                val climbed = summary?.elevationGainMeters
                if (climbed != null) {
                    Text(
                        stringResource(R.string.climbed, formatElevation(climbed)),
                        Modifier.graphicsLayer { alpha = known }, page.content, style = cardText(), maxLines = 1,
                    )
                }
            }
        }
        Icon(
            painterResource(DesignR.drawable.ic_chevron), null,
            Modifier.size(20.dp).graphicsLayer {
                // The card is narrower at both sides, and the row has already moved by one of them.
                translationX = -ahead * width * (1 - fold().liquidWidth)
            },
            tint = page.quiet,
        )
    }
}

@Composable
private fun cardText(): TextStyle = MaterialTheme.typography.labelMedium.copy(fontSize = 16.sp, lineHeight = 20.sp)

@Composable
private fun distanceText(): TextStyle = MaterialTheme.typography.displaySmall
    .copy(fontSize = 36.sp, lineHeight = 40.sp, textDirection = TextDirection.Ltr)

/** A route around a [middle]. Its longer side is as long as [unit]. A single place is a dot. */
internal fun DrawScope.drawRoute(
    route: List<ShapePoint>, middle: Offset, unit: Float, width: Float, color: Color, alpha: Float = 1f,
) {
    fun at(point: ShapePoint) = Offset(middle.x + point.x * unit, middle.y + point.y * unit)
    if (route.size == 1) drawCircle(color, width * 1.5f, at(route.first()), alpha)
    if (route.size < 2) return
    val path = Path()
    route.forEachIndexed { i, point ->
        val to = at(point)
        if (i == 0) path.moveTo(to.x, to.y) else path.lineTo(to.x, to.y)
    }
    drawPath(path, color, alpha, Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** How long the two sides of a route are. The longer one is 1. */
internal fun extent(route: List<ShapePoint>): Size = if (route.isEmpty()) {
    Size.Zero
} else {
    Size(route.maxOf { it.x } - route.minOf { it.x }, route.maxOf { it.y } - route.minOf { it.y })
}
