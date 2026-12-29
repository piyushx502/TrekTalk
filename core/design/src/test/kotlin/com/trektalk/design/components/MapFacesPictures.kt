package com.trektalk.design.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.sampleFace
import com.trektalk.design.theme.DrawnMapColors
import com.trektalk.design.theme.MapColors
import org.junit.Test

/** Pictures on the map: fresh, older, long ago and this phone's own, each with the point for the direction. */
class MapFacesPictures : Pictures() {
    @Test
    fun faces() = picture("map-faces", Look.Light) {
        val face = sampleFace()
        val person = MapColors.Person.toArgb()
        val all = listOf(
            faceImage(face, 2f, person, isPale = false, isGrey = false) to person,
            faceImage(face, 2f, person, isPale = true, isGrey = false) to person,
            MapColors.PersonLongAgo.toArgb().let { faceImage(face, 2f, it, isPale = false, isGrey = true) to it },
            MapColors.Trail.toArgb().let { faceImage(face, 2f, it, isPale = false, isGrey = false) to it },
        )
        Column(
            Modifier.fillMaxSize().background(DrawnMapColors.Land).padding(16.dp), Arrangement.spacedBy(8.dp),
        ) {
            for ((image, color) in all) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(pointerImage(2f, color).asImageBitmap(), null)
                        Image(image.asImageBitmap(), null)
                    }
                }
            }
        }
    }
}
