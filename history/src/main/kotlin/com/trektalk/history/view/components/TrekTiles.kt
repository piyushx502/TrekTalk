package com.trektalk.history.view.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Fold
import com.trektalk.design.components.formatDuration
import com.trektalk.design.components.formatElevation
import com.trektalk.design.components.formatPace
import com.trektalk.design.components.smallUnit
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.history.R
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.TrekWay

/** Written where a number would be a guess. */
internal const val UNKNOWN = "–"

internal class Tile(
    @DrawableRes val icon: Int, @StringRes val label: Int, val value: String, val spoken: String = value,
)

/** The numbers of a trek. What is not worked out yet is empty. Without heights, nobody knows how much it went up. */
internal fun FinishedTrek.tiles(view: TrekView?, way: TrekWay?): List<Tile> {
    val millis = trek.durationMillis
    val known = summary
    fun height(isLoaded: Boolean, meters: Double?) = if (isLoaded) meters?.let(::formatElevation) ?: UNKNOWN else " "
    val down = view?.stats?.elevationLossMeters?.takeIf { known?.elevationGainMeters != null }
    return listOf(
        Tile(DesignR.drawable.ic_time, DesignR.string.time, formatDuration(millis), spokenDuration(millis)),
        Tile(
            DesignR.drawable.ic_pace, DesignR.string.pace,
            known?.let { formatPace(it.distanceMeters, millis) } ?: UNKNOWN,
        ),
        Tile(DesignR.drawable.ic_up, R.string.up, height(true, known?.elevationGainMeters)),
        Tile(DesignR.drawable.ic_down, R.string.down, height(view != null, down)),
        Tile(DesignR.drawable.ic_top, R.string.highest, height(way != null, way?.highest?.altitude)),
    )
}

/** The larger the text or the narrower the sheet, the fewer tiles stand beside each other. */
internal fun List<Tile>.rows(fontScale: Float, isNarrow: Boolean): List<List<Tile>> = when {
    fontScale >= 1.6f -> chunked(1)
    fontScale >= 1.3f || isNarrow -> chunked(2)
    else -> listOf(take(2), drop(2))
}

@Composable
internal fun TileRow(tiles: List<Tile>, fold: () -> Fold?, modifier: Modifier = Modifier) {
    val page = LocalPageColors.current
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(Space.s)) {
        for (tile in tiles) {
            val label = stringResource(tile.label)
            FoldingBox(
                fold, { page.card }, BoxRadius,
                // Screen readers get a number and its meaning together.
                Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) { },
                Modifier.padding(start = Space.m, end = Space.xs, top = 9.dp, bottom = Space.s),
            ) {
                Column {
                    Row(Modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                        Icon(painterResource(tile.icon), null, Modifier.size(18.dp), tint = page.quiet)
                        Text(
                            label, color = page.quiet, maxLines = 1, style = MaterialTheme.typography.bodySmall,
                            autoSize = TextAutoSize.StepBased(
                                minFontSize = 14.sp, maxFontSize = MaterialTheme.typography.bodySmall.fontSize,
                            ),
                        )
                    }
                    Text(
                        // The number stays before its unit in languages that are written from right to left.
                        smallUnit(tile.value),
                        if (tile.spoken == tile.value) {
                            Modifier
                        } else {
                            Modifier.semantics { contentDescription = tile.spoken }
                        },
                        page.content, maxLines = 1,
                        style = MaterialTheme.typography.headlineSmall.copy(textDirection = TextDirection.Ltr),
                    )
                }
            }
        }
    }
}
