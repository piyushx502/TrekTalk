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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.LocalPageColors
import java.text.BreakIterator

/** The longest side of a squad's picture. A larger one was not made by this app, and could fill the memory. */
private const val MAX_SIDE = 512

/** A squad's picture, or its colour with the first letter of [title]. The name stands beside it, so it is silent. */
@Composable
fun SquadTile(
    title: String, color: Int, picture: ByteArray?, modifier: Modifier = Modifier, size: Dp = 56.dp,
    radius: Dp = size * 0.28f,
) {
    val colors = LocalPageColors.current.squads
    LetterTile(title, colors[color.mod(colors.size)], picture, modifier, size, radius, nameless = "")
}

/** Like [SquadTile], but round, because it is a person. The [color] is any number that always stays the same. */
@Composable
fun FaceTile(name: String, color: Int, picture: ByteArray?, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val colors = LocalPageColors.current.squads
    LetterTile(name, colors[color.mod(colors.size)], picture, modifier, size, nameless = "")
}

/**
 * The [picture] of a person or squad, or the first letter of the [name], which stands beside it. So it is silent. A
 * person is round, and a squad is a square with round corners.
 */
@Composable
fun LetterTile(
    name: String, ground: Color = LocalPageColors.current.tile, picture: ByteArray? = null,
    modifier: Modifier = Modifier, size: Dp = 44.dp, radius: Dp = size / 2, nameless: String = "?",
) = Box(
    modifier.size(size).clip(RoundedCornerShape(radius)).background(ground).clearAndSetSemantics { }, Alignment.Center,
) {
    val image = rememberPicture(picture)
    if (image != null) {
        Image(image, null, Modifier.size(size), contentScale = ContentScale.Crop)
    } else {
        // The letter belongs to the picture, so it does not grow with the phone's text.
        val height = with(LocalDensity.current) { (size * 0.46f).toSp() }
        Text(
            firstLetter(name) ?: nameless, color = LocalPageColors.current.content, fontSize = height,
            lineHeight = height, fontWeight = FontWeight.Bold,
        )
    }
}

/** What a reader sees as the first letter, which can be several characters. Null if there is no name. */
fun firstLetter(name: String): String? {
    val text = name.trim { it.isWhitespace() }
    if (text.isEmpty()) return null
    val end = BreakIterator.getCharacterInstance().apply { setText(text) }.next()
    return text.substring(0, end).uppercase()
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
