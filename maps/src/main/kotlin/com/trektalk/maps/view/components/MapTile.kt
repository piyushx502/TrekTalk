package com.trektalk.maps.view.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntSize
import com.trektalk.design.components.mapPicture
import com.trektalk.design.components.squareAround
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.shared.domain.maps.Bounds

private const val TILE_DP = 88

/** A small still map of an area. It is plain until there is a picture. */
@Composable
internal fun MapTile(bounds: Bounds?, modifier: Modifier = Modifier) {
    val picture = mapPicture(bounds?.run { squareAround(south, west, north, east, TILE_DP) })
    // A picture that was already there does not fade in again.
    val pictured by animateFloatAsState(if (picture == null) 0f else 1f, tween(300), label = "picture")
    Canvas(
        modifier.size(TILE_DP.dp).clip(RoundedCornerShape(16.dp)).background(LocalPageColors.current.tile),
    ) { if (picture != null) drawImage(picture, dstSize = size.roundToIntSize(), alpha = pictured) }
}
