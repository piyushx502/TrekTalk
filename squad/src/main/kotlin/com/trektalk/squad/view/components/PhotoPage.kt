package com.trektalk.squad.view.components

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.panelWidth
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.PhotoPage
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.squad.R
import kotlinx.coroutines.launch

private const val DAY_SECONDS = 24 * 60 * 60L

/** Long words never push the photo away. They scroll. */
private const val MOST_WORDS = 0.3f
private const val COMES_MILLIS = 460

/** What can be done with a photo in full. Null where it cannot be done. */
internal class PhotoWays(
    /** Returns true once it is in the gallery. */
    val onSave: (suspend (ChatEntry.Message) -> Boolean)? = null,
    val onReply: ((MessageId) -> Unit)? = null,
    val onClose: () -> Unit = {},
)

/** One photo in full, on a dark page. */
@Composable
internal fun PhotoPageContent(message: ChatEntry.Message, now: () -> Long, ways: PhotoWays) =
    CompositionLocalProvider(LocalPageColors provides PhotoPage) {
        LightBarSigns()
        val name = message.person.shownName()
        OverPage(name) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val isBeside = isPanelBeside(maxWidth, maxHeight)
                val most = maxHeight * MOST_WORDS
                val side = panelWidth(maxWidth)
                Column(
                    Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val time = stringResource(
                        R.string.chat_person_and_time, dayText(message.time, now()), clockText(message.time),
                    )
                    OverHead(DesignR.drawable.ic_back, stringResource(R.string.chat_to_chat), name, time, ways.onClose)
                    if (isBeside) {
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            WholePhoto(message.id, Modifier.weight(1f).fillMaxHeight())
                            Column(
                                Modifier.widthIn(max = side).fillMaxHeight().verticalScroll(rememberScrollState())
                                    .padding(horizontal = Space.l).padding(bottom = Space.m),
                            ) {
                                // Before the words, which may be long.
                                PhotoKeys(message, ways, isNarrow = true)
                                AboutPhoto(message, now)
                            }
                        }
                    } else {
                        // Measured last, so that the buttons are always whole.
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                            val mostWords = minOf(most, maxHeight / 2)
                            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                                WholePhoto(message.id, Modifier.weight(1f).fillMaxWidth())
                                Column(
                                    Modifier.widthIn(max = MaxWidth.list).fillMaxWidth().heightIn(max = mostWords)
                                        .verticalScroll(rememberScrollState()).padding(horizontal = Space.l),
                                ) { AboutPhoto(message, now) }
                            }
                        }
                        Box(
                            Modifier.widthIn(max = MaxWidth.list).fillMaxWidth().padding(horizontal = Space.l)
                                .padding(bottom = Space.m),
                        ) { PhotoKeys(message, ways) }
                    }
                }
            }
        }
    }

/** The clock and the battery of the phone lie over the dark page, so they are light meanwhile. */
@Composable
private fun LightBarSigns() {
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        val bars = activity?.bars()
        val wasDark = bars?.isAppearanceLightStatusBars == true
        bars?.isAppearanceLightStatusBars = false
        onDispose { if (wasDark) bars.isAppearanceLightStatusBars = true }
    }
}

private fun Activity.bars() = WindowCompat.getInsetsController(window, window.decorView)

/** So many whole days are left. */
internal fun daysLeft(time: Long, now: Long): Int = ((time + KEEP_CHAT_SECONDS - now) / DAY_SECONDS).toInt()

@Composable
private fun AboutPhoto(message: ChatEntry.Message, now: () -> Long) {
    val page = LocalPageColors.current
    val words = (message.body as? ChatBody.Photo)?.text.orEmpty()
    if (words.isNotEmpty()) {
        Text(
            words, Modifier.padding(horizontal = Space.xs).padding(top = Space.m), page.content,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    val days = daysLeft(message.time, now())
    Text(
        if (days > 0) {
            pluralStringResource(R.plurals.chat_photo_days, days, days)
        } else {
            stringResource(R.string.chat_photo_last_day)
        },
        Modifier.padding(horizontal = Space.xs, vertical = Space.m), page.quiet,
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun PhotoKeys(message: ChatEntry.Message, ways: PhotoWays, isNarrow: Boolean = false) {
    val scope = rememberCoroutineScope()
    var isSaving by remember { mutableStateOf(false) }
    var isSaved by rememberSaveable { mutableStateOf(false) }
    val save = if (ways.onSave == null) {
        null
    } else {
        @Composable { modifier: Modifier ->
            PillButton(
                stringResource(if (isSaved) R.string.chat_photo_is_saved else R.string.squad_save),
                {
                    // The second of two quick taps comes before the button is switched off.
                    if (!isSaving) {
                        isSaving = true
                        scope.launch {
                            try {
                                isSaved = ways.onSave(message)
                            } finally {
                                isSaving = false
                            }
                        }
                    }
                },
                modifier, if (isSaved) DesignR.drawable.ic_check else R.drawable.ic_chat_load,
                enabled = !isSaving && !isSaved,
            )
        }
    }
    val reply = if (ways.onReply == null) {
        null
    } else {
        @Composable { modifier: Modifier ->
            PillButton(
                stringResource(R.string.chat_reply), { ways.onReply(message.id) }, modifier, R.drawable.ic_chat_reply,
                isQuiet = true,
            )
        }
    }
    if (isNarrow || isTextLarge()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            save?.invoke(Modifier.fillMaxWidth())
            reply?.invoke(Modifier.fillMaxWidth())
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            save?.invoke(Modifier.weight(1f))
            reply?.invoke(Modifier.weight(1f))
            if (save == null && reply == null) Spacer(Modifier)
        }
    }
}

@Composable
private fun WholePhoto(id: MessageId, modifier: Modifier) {
    val pictures = LocalPhotoPictures.current
    // The small one is there at once, and the sharp one follows.
    var picture by remember(id) { mutableStateOf(pictures.kept(id)) }
    var isDamaged by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, pictures) {
        val whole = pictures.whole(id)
        if (whole != null) picture = whole
        isDamaged = picture == null
    }
    Box(modifier.clipToBounds(), Alignment.Center) {
        if (isDamaged) {
            Text(
                stringResource(R.string.chat_photo_damaged), color = LocalPageColors.current.quiet,
                style = MaterialTheme.typography.titleSmall,
            )
        }
        Crossfade(picture, Modifier.fillMaxSize(), tween(COMES_MILLIS), label = "photo") {
            if (it != null) ZoomPicture(it)
        }
    }
}

private const val LARGEST = 5f
private const val DOUBLE_TAP = 2.5f
private const val ZOOM_MILLIS = 300

/** How far a picture is enlarged and moved. It never leaves its [area]. */
@Stable
internal class Zoom(private val picture: Size) {
    var scale by mutableStateOf(1f)
        private set
    var moved by mutableStateOf(Offset.Zero)
        private set
    var area = Size.Zero

    /** [at] is what stays under the fingers, seen from the middle of the area. */
    fun change(by: Float, at: Offset, pan: Offset) {
        val next = (scale * by).coerceIn(1f, LARGEST)
        val real = next / scale
        set(next, at - (at - moved) * real + pan)
    }

    fun set(scale: Float, moved: Offset) {
        this.scale = scale
        // The picture may be smaller than the area in one direction. Then it stays in the middle there.
        val fit = if (picture.isEmpty()) 1f else minOf(area.width / picture.width, area.height / picture.height)
        val x = ((picture.width * fit * scale - area.width) / 2).coerceAtLeast(0f)
        val y = ((picture.height * fit * scale - area.height) / 2).coerceAtLeast(0f)
        this.moved = Offset(moved.x.coerceIn(-x, x), moved.y.coerceIn(-y, y))
    }

    /** To the double size around [at], or back to the whole picture. */
    suspend fun toggle(at: Offset) {
        val from = scale
        val start = moved
        val to = if (scale > 1.05f) 1f else DOUBLE_TAP
        val end = if (to == 1f) Offset.Zero else at - (at - moved) * (to / from)
        Animatable(0f).animateTo(1f, tween(ZOOM_MILLIS, easing = FastOutSlowInEasing)) {
            set(lerp(from, to, value), lerp(start, end, value))
        }
    }
}

/** Two fingers or a double tap enlarge it. Then one finger moves it. */
@Composable
internal fun ZoomPicture(picture: ImageBitmap, modifier: Modifier = Modifier) {
    val zoom = remember(picture.width, picture.height) {
        Zoom(Size(picture.width.toFloat(), picture.height.toFloat()))
    }
    val scope = rememberCoroutineScope()
    val description = stringResource(R.string.chat_photo_full)
    // The scale itself changes with every picture of a pinch.
    val isLarge by remember(zoom) { derivedStateOf { zoom.scale > 1f } }
    val label = stringResource(if (isLarge) R.string.chat_photo_smaller else R.string.chat_photo_larger)
    Image(
        picture, null,
        modifier.fillMaxSize().onSizeChanged {
            zoom.area = it.toSize()
            zoom.set(zoom.scale, zoom.moved)
        }.semantics {
            contentDescription = description
            // A screen reader has no two fingers for this.
            customActions = listOf(
                CustomAccessibilityAction(label) {
                    scope.launch { zoom.toggle(Offset.Zero) }
                    true
                },
            )
        }.pointerInput(zoom) {
            val middle = { at: Offset -> at - Offset(size.width / 2f, size.height / 2f) }
            detectTapGestures(onDoubleTap = { at -> scope.launch { zoom.toggle(middle(at)) } })
        }.pointerInput(zoom) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val event = awaitPointerEvent()
                    val by = event.calculateZoom()
                    val pan = event.calculatePan()
                    val isMoved = zoom.scale > 1f && pan != Offset.Zero
                    if (by != 1f || isMoved) {
                        val at = event.calculateCentroid(useCurrent = false)
                        if (at.isValid() && at != Offset.Unspecified) {
                            zoom.change(by, at - Offset(size.width / 2f, size.height / 2f), pan)
                        }
                        for (finger in event.changes) if (finger.positionChanged()) finger.consume()
                    }
                } while (event.changes.any { it.pressed })
            }
        }.graphicsLayer {
            scaleX = zoom.scale
            scaleY = zoom.scale
            translationX = zoom.moved.x
            translationY = zoom.moved.y
        },
        contentScale = ContentScale.Fit,
    )
}
