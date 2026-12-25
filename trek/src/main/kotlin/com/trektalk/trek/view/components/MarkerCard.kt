package com.trektalk.trek.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.CardSign
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.agoText
import com.trektalk.design.components.formatAway
import com.trektalk.design.components.scrollsVisibly
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.MarkerLook
import com.trektalk.shared.domain.trek.metersBetween
import com.trektalk.trek.R

/** It covers no more of the map than it needs to. */
private val CardWidth = 340.dp

/** The same as on the squad's page. */
private const val LOW_BATTERY = 20

/** From this size of the text on, the card is too narrow for the usual sizes beside SOS. */
private const val LARGE_TEXT = 1.5f

/** Still as large as an ordinary text at the usual size. */
private val LeastName = 15.dp

/** Small enough that the longest word of the [name] fits into the [room]. Only an extremely long one is divided. */
@Composable
private fun TextStyle.withWholeWords(name: String, room: Dp): TextStyle {
    val measurer = rememberTextMeasurer()
    return with(LocalDensity.current) {
        val longest = name.split(' ').maxOf { measurer.measure(it, this@withWholeWords, softWrap = false).size.width }
        val least = (LeastName.toPx() / fontSize.toPx()).coerceAtMost(1f)
        val part = (room.toPx() / longest.coerceAtLeast(1)).coerceIn(least, 1f)
        copy(fontSize = fontSize * part, lineHeight = lineHeight * part, hyphens = Hyphens.Auto)
    }
}

/** About the member whose marker was tapped. How far away they are is the largest, because it says where to go. */
@Composable
fun MarkerCard(marker: Marker, whereabouts: Whereabouts, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    val page = LocalPageColors.current
    val isLarge = LocalDensity.current.fontScale >= LARGE_TEXT
    // A surface, because a touch must not go through to the map.
    Surface(
        modifier.widthIn(max = CardWidth).fillMaxWidth(), RoundedCornerShape(28.dp), page.card, page.content,
    ) {
        Column(
            Modifier.scrollsVisibly(page.quiet, outside = (-6).dp, ends = 14.dp)
                .padding(start = Space.l, end = 6.dp, top = Space.s, bottom = 14.dp),
        ) {
            Row {
                BoxWithConstraints(Modifier.weight(1f).padding(top = 10.dp)) {
                    Text(
                        marker.name,
                        // Only the name is announced. How long ago it was changes all the time.
                        Modifier.semantics {
                            heading()
                            liveRegion = LiveRegionMode.Polite
                        },
                        style = (if (isLarge) type.titleMedium else type.titleLarge)
                            .withWholeWords(marker.name, maxWidth),
                    )
                }
                CardSign(DesignR.drawable.ic_close, stringResource(DesignR.string.close), onClose)
            }
            whereabouts.position?.let {
                val away = formatAway(metersBetween(it.latitude, it.longitude, marker.latitude, marker.longitude))
                Text(
                    largeFigure(
                        stringResource(DesignR.string.away_from_you, away), away,
                        if (isLarge) type.headlineSmall else type.displaySmall,
                    ),
                    // If it needs two lines, no single word stands on the second one.
                    style = (if (isLarge) type.bodyMedium else type.bodyLarge).copy(lineBreak = LineBreak.Heading),
                )
            }
            FlowRow(Modifier.fillMaxWidth().padding(end = Space.m), Arrangement.SpaceBetween) {
                Text(
                    stringResource(R.string.seen_ago, agoText(whereabouts.now - marker.time)),
                    Modifier.padding(end = Space.l), page.quiet, style = type.bodyMedium,
                )
                marker.batteryPercent?.let { percent ->
                    val isLow = percent <= LOW_BATTERY
                    Text(
                        stringResource(if (isLow) R.string.seen_battery_low else DesignR.string.battery, percent),
                        color = if (isLow) MaterialTheme.colorScheme.error else page.quiet, style = type.bodyMedium,
                    )
                }
            }
        }
    }
}

@ScreenPreviews
@Composable
private fun MarkerCardPreview() = TrekTalkTheme {
    MarkerCard(
        Marker(1, "Meera", 30.1, 79.2, null, 64, 0, MarkerLook.Fresh), Whereabouts(now = 340), onClose = {},
    )
}
