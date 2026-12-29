package com.trektalk.squad.view.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.DrawnMap
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.PhotoState
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.presentation.chat.key
import com.trektalk.squad.R
import kotlin.math.roundToInt

/** Around a picture in its bubble. */
internal val AroundPicture = 8.dp
private val PictureWidth = 258.dp

/** A bubble with a picture is always as wide as this, if the page is. */
internal val PictureBubbleWidth = PictureWidth + AroundPicture * 2
private val PictureShape = RoundedCornerShape(16.dp)
private val PlaceHeight = 104.dp

/** Higher or lower photos are cut in the chat. In full they are whole. */
private const val HIGHEST = 0.75f
private const val LOWEST = 2f

/** Not lower than what must be written on it before the photo is there. */
private val LeastHeight = 72.dp

/** The width of a photo as a part of its height, as it stands in the chat. */
internal fun ChatBody.Photo.shape(): Float =
    if (width <= 0 || height <= 0) 1.5f else (width.toFloat() / height).coerceIn(HIGHEST, LOWEST)

/** [onHold] is null for a copy, which cannot be touched. The area is there from the start, so nothing jumps later. */
@Composable
internal fun PhotoBody(id: MessageId, photo: ChatBody.Photo, ways: MessageWays, onHold: (() -> Unit)?) {
    val pictures = LocalPhotoPictures.current
    var picture by remember(id) { mutableStateOf(pictures.kept(id)) }
    var isDamaged by remember(id, photo.state) { mutableStateOf(false) }
    val shape = photo.shape()
    if (photo.state == PhotoState.Here && picture == null && !isDamaged) {
        val width = with(LocalDensity.current) { PictureWidth.toPx() }
        LaunchedEffect(id, pictures, width) {
            picture = pictures.small(id, width.roundToInt(), (width / shape).roundToInt())
            isDamaged = picture == null
        }
    }
    val isGone = photo.state == PhotoState.Gone && picture == null
    val area = Modifier.fillMaxWidth().clip(PictureShape)
    when {
        isGone || isDamaged -> Box(
            area.background(LocalPageColors.current.chat.photo).heightIn(min = LeastHeight).padding(Space.m),
            Alignment.Center,
        ) { PhotoWords(stringResource(if (isGone) R.string.chat_photo_gone else R.string.chat_photo_damaged)) }

        else -> Box(
            area.onPlaced { if (onHold != null) ways.places[id.key()] = it }
                .background(LocalPageColors.current.chat.photo).then(photo.touch(id, ways, onHold))
                .heightIn(min = LeastHeight).aspectRatio(shape, matchHeightConstraintsFirst = false),
            Alignment.Center,
        ) { PhotoOrWords(picture, photo) }
    }
}

@Composable
private fun ChatBody.Photo.touch(id: MessageId, ways: MessageWays, onHold: (() -> Unit)?): Modifier {
    if (onHold == null) return Modifier
    val load = loadText()
    val open = stringResource(R.string.chat_photo_open)
    return when (state) {
        PhotoState.Here -> Modifier.semantics { contentDescription = open }.combinedClickable(
            null, indication = null, role = Role.Button, onLongClick = onHold, onClick = { ways.onPhoto(id) },
        )

        PhotoState.NotLoaded -> Modifier.semantics { contentDescription = load }.combinedClickable(
            null, indication = null, role = Role.Button, onLongClick = onHold, onClick = { ways.onLoad(id) },
        )

        PhotoState.Loading, PhotoState.Gone -> Modifier
    }
}

@Composable
private fun ChatBody.Photo.loadText() =
    stringResource(R.string.chat_photo_load, (bytes / 1000f).roundToInt().coerceAtLeast(1))

@Composable
private fun PhotoOrWords(picture: ImageBitmap?, photo: ChatBody.Photo) =
    Crossfade(picture, Modifier.fillMaxSize(), Flow.open(), label = "photo") { shown ->
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            when {
                shown != null -> Image(shown, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)

                photo.state == PhotoState.NotLoaded -> Row(
                    Modifier.padding(horizontal = Space.m), Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                ) {
                    val color = LocalPageColors.current.content
                    Icon(painterResource(R.drawable.ic_chat_load), null, Modifier.size(26.dp), tint = color)
                    Text(photo.loadText(), color = color, style = MaterialTheme.typography.titleSmall)
                }

                photo.state == PhotoState.Loading -> PhotoWords(stringResource(R.string.chat_photo_loading))
            }
        }
    }

@Composable
private fun PhotoWords(text: String) = Text(
    text, color = LocalPageColors.current.quiet, textAlign = TextAlign.Center,
    style = MaterialTheme.typography.titleSmall,
)

/** The map is only drawn, so it is there without a signal too. A tap opens the real one. */
@Composable
internal fun PlaceBody(id: MessageId, ways: MessageWays, onHold: (() -> Unit)?, height: Dp = PlaceHeight) {
    val open = stringResource(R.string.chat_place_open)
    val touch = if (onHold == null) {
        Modifier
    } else {
        Modifier.semantics { contentDescription = open }.combinedClickable(
            null, indication = null, role = Role.Button, onLongClick = onHold, onClick = { ways.onPlace(id) },
        )
    }
    DrawnMap(
        Modifier.fillMaxWidth().height(height).onPlaced { if (onHold != null) ways.places[id.key()] = it }
            .clip(PictureShape).then(touch),
    )
}
