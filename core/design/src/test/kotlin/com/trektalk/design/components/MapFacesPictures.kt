package com.trektalk.design.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.trektalk.design.*
import com.trektalk.design.theme.DrawnMapColors
import com.trektalk.design.theme.MapColors
import org.junit.Test

/** People on the map with a picture and with a letter: fresh with a direction, older and long ago without one. */
class MapFacesPictures : Pictures() {
    @Test
    fun faces() = picture("map-faces", Look.Light) {
        val face = sampleFace()
        val person = MapColors.Person.toArgb()
        val old = MapColors.PersonLongAgo.toArgb()
        val all = listOf(
            faceImage(face, 2f, person, isPale = false, isGrey = false) to person,
            faceImage(face, 2f, person, isPale = true, isGrey = false) to null,
            faceImage(face, 2f, old, isPale = false, isGrey = true) to null,
            MapColors.Trail.toArgb().let { faceImage(face, 2f, it, isPale = false, isGrey = false) to it },
            letterImage("Kim", 2f, person, isFull = true) to person,
            letterImage("Sam", 2f, person, isFull = false) to null,
            letterImage("Lou", 2f, old, isFull = false) to null,
        )
        Column(
            Modifier.fillMaxSize().background(DrawnMapColors.Land).padding(16.dp), Arrangement.spacedBy(8.dp),
        ) {
            for ((image, color) in all) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        if (color != null) Image(pointerImage(2f, color).asImageBitmap(), null)
                        Image(image.asImageBitmap(), null)
                    }
                }
            }
        }
    }
}
