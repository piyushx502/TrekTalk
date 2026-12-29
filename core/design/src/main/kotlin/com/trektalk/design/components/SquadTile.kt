package com.trektalk.design.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.LocalPageColors

/** The longest side of a squad's picture. A larger one was not made by this app, and could fill the memory. */
private const val MAX_SIDE = 512

/** A squad's picture, or its colour with the first letter of [title]. The name stands beside it, so it is silent. */
@Composable
fun SquadTile(
    title: String, color: Int, picture: ByteArray?, modifier: Modifier = Modifier, size: Dp = 56.dp,
    radius: Dp = size * 0.28f,
) {
    val page = LocalPageColors.current
    val image = rememberPicture(picture)
    Box(
        modifier.size(size).clip(RoundedCornerShape(radius)).background(page.squads[color.mod(page.squads.size)])
            .clearAndSetSemantics { },
        Alignment.Center,
    ) {
        if (image != null) {
            Image(image, null, Modifier.size(size), contentScale = ContentScale.Crop)
        } else {
            // The letter belongs to the picture, so it does not grow with the phone's text.
            val height = with(LocalDensity.current) { (size * 0.46f).toSp() }
            Text(firstLetter(title), color = page.content, fontSize = height, fontWeight = FontWeight.Bold)
        }
    }
}

/** The first sign as people see it, so that an emoji is not cut in half. */
private fun firstLetter(title: String): String = title.trim().let {
    if (it.isEmpty()) "" else it.substring(0, it.offsetByCodePoints(0, 1)).uppercase()
}

/** A small picture of a person or squad, read once. Null if there is none, or if it cannot be read. */
@Composable
fun rememberPicture(bytes: ByteArray?): ImageBitmap? = remember(bytes) { bytes?.let(::readPicture)?.asImageBitmap() }

/** Null if it is no picture, or a suspicious one. */
internal fun readPicture(bytes: ByteArray): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    if (options.outWidth !in 1..MAX_SIDE || options.outHeight !in 1..MAX_SIDE) return null
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}
