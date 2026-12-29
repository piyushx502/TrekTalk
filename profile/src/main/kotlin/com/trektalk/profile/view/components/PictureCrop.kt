package com.trektalk.profile.view.components

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.trektalk.design.components.CardPage
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.growsFrom
import com.trektalk.design.components.plain
import com.trektalk.design.components.smallSquare
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.GLIDE_MILLIS
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.profile.R
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Enough pixels to enlarge a face several times, and few enough for the memory. */
private const val MOST_SIDE = 1280
private const val MOST_ZOOM = 6f
private val LowWindow = 500.dp

/** Null while it is read. */
private class Opened(val photo: Bitmap?)

/** Which part of a photo of [width] times [height] pixels the square shows. */
internal data class Framing(val width: Int, val height: Int, val x: Float, val y: Float, val zoom: Float = 1f) {
    /** The side of the square, in pixels of the photo. */
    val side: Float get() = minOf(width, height) / zoom

    /** [panX] and [panY] are parts of the square that the finger went. The square never leaves the photo. */
    fun moved(panX: Float, panY: Float, zoomBy: Float): Framing {
        val zoomed = (zoom * zoomBy).coerceIn(1f, MOST_ZOOM)
        val half = minOf(width, height) / zoomed / 2
        return copy(
            x = (x - panX * side).coerceIn(half, maxOf(half, width - half)),
            y = (y - panY * side).coerceIn(half, maxOf(half, height - half)),
            zoom = zoomed,
        )
    }

    fun cut(photo: Bitmap): Bitmap {
        val pixels = side.toInt().coerceIn(1, minOf(width, height))
        val left = (x - side / 2).roundToInt().coerceIn(0, width - pixels)
        val top = (y - side / 2).roundToInt().coerceIn(0, height - pixels)
        return Bitmap.createBitmap(photo, left, top, pixels, pixels)
    }

    companion object {
        fun middleOf(width: Int, height: Int) = Framing(width, height, width / 2f, height / 2f)
    }
}

/** The decoder turns the photo as it was held. Null if it cannot be read. */
private fun open(source: ImageDecoder.Source): Bitmap? = try {
    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val longer = maxOf(info.size.width, info.size.height)
        if (longer > MOST_SIDE) {
            decoder.setTargetSize(
                (info.size.width.toLong() * MOST_SIDE / longer).toInt().coerceAtLeast(1),
                (info.size.height.toLong() * MOST_SIDE / longer).toInt().coerceAtLeast(1),
            )
        }
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
    }
} catch (_: IOException) {
    null
} catch (_: SecurityException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

/**
 * The photo at [address] is moved and enlarged until it fits. It takes the place of the page and not a window of its
 * own, so that an alarm still comes in front.
 */
@Composable
internal fun PictureCrop(address: String, onUse: (ByteArray) -> Unit, onOther: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val opened by produceState<Opened?>(null, address) {
        value = null
        value = withContext(Dispatchers.IO) {
            Opened(open(ImageDecoder.createSource(context.contentResolver, Uri.parse(address))))
        }
    }
    BackHandler(onBack = onClose)
    // The page rises from below, once. A turn of the phone does not bring it up again.
    var hasRisen by rememberSaveable { mutableStateOf(false) }
    val rise = remember { Animatable(if (hasRisen) 1f else 0f) }
    LaunchedEffect(Unit) {
        rise.animateTo(1f, Flow.glideFor(GLIDE_MILLIS))
        hasRisen = true
    }
    Box(Modifier.fillMaxSize().background(LocalPageColors.current.ground)) {
        Box(Modifier.graphicsLayer { translationY = (1 - rise.value) * size.height }) {
            PictureCropPage(opened?.photo, isUnreadable = opened != null && opened?.photo == null, onUse, onOther)
        }
    }
}

@Composable
internal fun PictureCropPage(photo: Bitmap?, isUnreadable: Boolean, onUse: (ByteArray) -> Unit, onOther: () -> Unit) {
    var framing by remember(photo) { mutableStateOf(photo?.let { Framing.middleOf(it.width, it.height) }) }
    var isBusy by remember(photo) { mutableStateOf(false) }
    var hasFailed by remember(photo) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val page = LocalPageColors.current
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val side = min(320.dp, window * 0.42f)
    // The square opens once there is something to see in it. Even in time, because growsFrom shapes it itself.
    val circle = remember { Animatable(0f) }
    val hasSomething = photo != null || isUnreadable
    LaunchedEffect(hasSomething) {
        if (hasSomething) circle.animateTo(1f, tween(Flow.OPEN, easing = LinearEasing))
    }
    CardPage(
        stringResource(R.string.profile_picture_move), hasBack = true,
        below = {
            val use = @Composable { modifier: Modifier ->
                PillButton(
                    stringResource(R.string.profile_picture_use),
                    onClick = {
                        val now = framing
                        if (photo != null && now != null) {
                            isBusy = true
                            scope.launch {
                                val small = small(photo, now)
                                isBusy = false
                                if (small == null) hasFailed = true else onUse(small)
                            }
                        }
                    },
                    modifier, enabled = photo != null && !isBusy,
                )
            }
            val other = @Composable { modifier: Modifier ->
                PillButton(stringResource(R.string.profile_picture_other), onOther, modifier, isQuiet = true)
            }
            // On its side the phone is low, so the buttons stand beside each other.
            if (window < LowWindow) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.s)) {
                    other(Modifier.weight(1f))
                    use(Modifier.weight(1f))
                }
            } else {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.s)) {
                    use(Modifier.fillMaxWidth())
                    other(Modifier.fillMaxWidth())
                }
            }
        },
    ) {
        plain("photo") {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m), Alignment.CenterHorizontally) {
                val spoken = stringResource(R.string.profile_picture_move_hint)
                Box(
                    Modifier.size(side)
                        .growsFrom(Alignment.Center, DpSize(Space.l, Space.l), side * 0.33f) { circle.value }
                        .clip(RoundedCornerShape(side * 0.33f)).semantics {
                            contentDescription = spoken
                        }.pointerInput(photo) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                framing = framing?.moved(pan.x / size.width, pan.y / size.height, zoom)
                            }
                        },
                ) {
                    val image = remember(photo) { photo?.asImageBitmap() }
                    Canvas(Modifier.size(side)) {
                        drawRect(page.tile)
                        val now = framing
                        if (image != null && now != null) {
                            val scale = size.width / now.side
                            val left = size.width / 2 - now.x * scale
                            val top = size.height / 2 - now.y * scale
                            drawImage(
                                image, srcOffset = IntOffset.Zero, srcSize = IntSize(image.width, image.height),
                                dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                                dstSize = IntSize(
                                    (image.width * scale).roundToInt(), (image.height * scale).roundToInt(),
                                ),
                            )
                        }
                    }
                }
                val text = when {
                    isUnreadable || hasFailed -> R.string.profile_picture_unreadable
                    else -> R.string.profile_picture_seen
                }
                Text(
                    stringResource(text), color = page.content, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    spoken, Modifier.padding(horizontal = Space.l), page.quiet, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private suspend fun small(photo: Bitmap, framing: Framing): ByteArray? = withContext(Dispatchers.Default) {
    try {
        smallSquare(framing.cut(photo))
    } catch (e: CancellationException) {
        throw e
    } catch (_: IOException) {
        null
    }
}
