package com.trektalk.profile.view.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.profile.R
import com.trektalk.shared.domain.trek.TrekTotals
import java.util.Locale

/** A [value] of null is not known. With [onOpen] a tap leads on. */
internal class Tile(
    @DrawableRes val icon: Int, @StringRes val label: Int, val value: String?, val spoken: String? = null,
    val onOpen: (() -> Unit)? = null,
)

internal fun tiles(totals: TrekTotals?, onHistory: () -> Unit): List<Tile> = listOf(
    Tile(
        DesignR.drawable.ic_top, R.string.profile_treks,
        totals?.let { String.format(Locale.getDefault(), "%,d", it.count) }, onOpen = onHistory,
    ),
    Tile(
        DesignR.drawable.ic_time, DesignR.string.time, totals?.let { hoursText(it.durationMillis) },
        totals?.let { spokenHours(it.durationMillis) },
    ),
    Tile(DesignR.drawable.ic_up, R.string.profile_climb, totals?.sums?.climbMeters?.let(::metersText)),
)

/** The larger the text, the fewer tiles stand beside each other. */
internal fun tilesInRow(fontScale: Float): Int = when {
    fontScale >= 1.6f -> 1
    fontScale >= 1.3f -> 2
    else -> 3
}

@Composable
internal fun TotalTiles(tiles: List<Tile>) =
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.s)) {
        for (row in tiles.chunked(tilesInRow(LocalDensity.current.fontScale))) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(Space.s)) {
                for (tile in row) TotalTile(tile, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }

/** Screen readers get a number and its meaning together. */
@Composable
private fun TotalTile(tile: Tile, modifier: Modifier) {
    val page = LocalPageColors.current
    val small = MaterialTheme.typography.bodySmall
    val touch = if (tile.onOpen == null) {
        Modifier.semantics(mergeDescendants = true) { }
    } else {
        Modifier.clickable(
            interactionSource = null, indication = null, role = Role.Button,
            onClickLabel = stringResource(R.string.profile_open_history), onClick = tile.onOpen,
        )
    }
    Column(
        modifier.background(page.card, RoundedCornerShape(20.dp)).then(touch)
            .padding(start = Space.m, end = Space.xs, top = 11.dp, bottom = 9.dp),
    ) {
        Row(Modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Icon(painterResource(tile.icon), null, Modifier.size(18.dp), tint = page.quiet)
            Text(
                stringResource(tile.label), Modifier.weight(1f), page.quiet, maxLines = 1, style = small,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = small.fontSize),
            )
            if (tile.onOpen != null) {
                Icon(
                    painterResource(DesignR.drawable.ic_chevron), null, Modifier.padding(end = Space.xs).size(16.dp),
                    tint = page.quiet,
                )
            }
        }
        Figure(tile.value, spoken = tile.spoken)
    }
}
