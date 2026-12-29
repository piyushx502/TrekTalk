package com.trektalk.squad.view.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.GLIDE_MILLIS
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.chat.MAX_PHOTO_SIDE
import com.trektalk.squad.R
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val ThumbSize = 64.dp
private val ThumbRadius = 18.dp
private val ThumbShape = RoundedCornerShape(ThumbRadius)
private val LargeShape = RoundedCornerShape(28.dp)

/** The large photo is never lower than this. The rest is scrolled then. */
private val LeastPhoto = 140.dp

/** Below this, at the usual size of text, long words would leave no room for the photo. */
private val LowRoom = 400.dp
private const val LOW_LINES = 2

/** What will be sent, before anything is sent. [squad] is its name. */
@Composable
internal fun SendPhotosPage(
    draft: PhotoDraft, squad: String, onTakeOut: (ReadyPhoto) -> Unit, onAdd: () -> Unit, onClose: () -> Unit,
    onSend: () -> Unit,
) {
    val count = draft.ready.size + draft.chosen.size
    val title = pluralStringResource(R.plurals.chat_photo_count, count, count)
    OverPage(title) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Measured without the keyboard, or opening it would move everything to the other side.
            val isBeside = isPanelBeside(maxWidth, maxHeight)
            val density = LocalDensity.current
            val covered = with(density) { WindowInsets.safeDrawing.getBottom(this).toDp() }
            val isLow = maxHeight - covered < LowRoom * density.fontScale
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                OverHead(
                    DesignR.drawable.ic_close, stringResource(R.string.chat_photos_close), title,
                    stringResource(R.string.chat_photos_to, squad), onClose,
                )
                val room = Modifier.widthIn(max = MaxWidth.list).weight(1f).fillMaxWidth().padding(horizontal = Space.l)
                if (isBeside) {
                    Row(room, Arrangement.spacedBy(Space.l)) {
                        LargePhoto(draft, Modifier.weight(1f).fillMaxHeight())
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            Thumbs(draft, onAdd)
                            AboutPhotos(draft, onTakeOut)
                        }
                    }
                } else {
                    PhotoAndRest(room, { LargePhoto(draft, Modifier.fillMaxSize()) }) {
                        Column(Modifier.fillMaxWidth().padding(top = Space.m)) {
                            Thumbs(draft, onAdd)
                            AboutPhotos(draft, onTakeOut)
                        }
                    }
                }
                WordsAndSend(draft, onSend, if (isLow) LOW_LINES else MOST_LINES)
            }
        }
    }
}

/** The photo gets all the height that the rest leaves. If that is too little, both are scrolled. */
@Composable
private fun PhotoAndRest(modifier: Modifier, photo: @Composable () -> Unit, rest: @Composable () -> Unit) =
    BoxWithConstraints(modifier) {
        val all = constraints.maxHeight
        Layout(
            {
                Box { photo() }
                Box { rest() }
            },
            Modifier.verticalScroll(rememberScrollState()),
        ) { (large, below), limits ->
            val placed = below.measure(limits.copy(minHeight = 0))
            val height = (all - placed.height).coerceAtLeast(LeastPhoto.roundToPx())
            val picture = large.measure(Constraints.fixed(limits.maxWidth, height))
            layout(limits.maxWidth, height + placed.height) {
                picture.place(0, 0)
                placed.place(0, height)
            }
        }
    }

@Composable
private fun LargePhoto(draft: PhotoDraft, modifier: Modifier) {
    val description = stringResource(R.string.chat_photo_large)
    val page = LocalPageColors.current
    AnimatedContent(
        draft.shown to draft.ready.getOrNull(draft.shown),
        modifier.clip(LargeShape).background(page.chat.photo).semantics { contentDescription = description },
        transitionSpec = {
            val side = if (targetState.first >= initialState.first) 1 else -1
            if (initialState.second == null || targetState.first == initialState.first) {
                fadeIn(Flow.open()) togetherWith fadeOut(Flow.gather())
            } else {
                slideInHorizontally(Flow.glideFor(GLIDE_MILLIS)) { it * side } togetherWith
                    slideOutHorizontally(Flow.glideFor(GLIDE_MILLIS)) { -it * side }
            }
        },
        contentKey = { it.second?.file }, label = "large photo",
    ) { (_, photo) ->
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            if (photo == null) {
                Text(
                    stringResource(R.string.chat_photo_preparing), color = page.quiet,
                    style = MaterialTheme.typography.titleSmall,
                )
            } else {
                Picture(pictureOf(photo.file, MAX_PHOTO_SIDE.dp))
            }
        }
    }
}

@Composable
private fun Picture(picture: ImageBitmap?) {
    if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
}

/** Read apart from the screen. Null until it is there. */
@Composable
private fun pictureOf(file: String, side: Dp): ImageBitmap? {
    val pixels = with(LocalDensity.current) { side.roundToPx() }
    val picture by produceState<ImageBitmap?>(null, file, pixels) {
        val bytes = withContext(Dispatchers.IO) {
            try {
                File(file).readBytes()
            } catch (_: IOException) {
                null
            }
        }
        value = bytes?.let { readPicture(it, pixels, pixels) }
    }
    return picture
}

@Composable
private fun Thumbs(draft: PhotoDraft, onAdd: () -> Unit) {
    val ring = remember { Ring() }
    val page = LocalPageColors.current
    val chosen = if (draft.shown in draft.ready.indices) draft.shown else -1
    Row(
        Modifier.horizontalScroll(rememberScrollState()).ringHolder(ring, chosen, page.content, ThumbRadius)
            .selectableGroup(),
        Arrangement.spacedBy(Space.s),
    ) {
        ThumbRow(draft, ring, onAdd)
    }
}

@Composable
private fun ThumbRow(draft: PhotoDraft, ring: Ring, onAdd: () -> Unit) {
    val page = LocalPageColors.current
    draft.ready.forEachIndexed { i, photo ->
        val isShown = i == draft.shown
        val label = stringResource(R.string.chat_photo_number, i + 1)
        // Or the next one would show the picture of one that was taken out, until its own is read.
        key(photo.file) {
            Box(
                Modifier.size(ThumbSize).ringPlace(ring, i).clip(ThumbShape).background(page.chat.photo)
                    .selectable(isShown, null, indication = null, role = Role.Tab) { draft.shown = i }
                    .semantics { contentDescription = label },
            ) {
                Picture(pictureOf(photo.file, ThumbSize))
            }
        }
    }
    for (photo in draft.chosen) Box(Modifier.size(ThumbSize).background(page.chat.photo, ThumbShape))
    if (draft.room > 0) {
        val label = stringResource(R.string.chat_photo_add)
        Box(
            Modifier.size(ThumbSize).semantics { contentDescription = label }
                .clickable(null, indication = null, role = Role.Button, onClick = onAdd)
                .background(page.tile, ThumbShape),
            Alignment.Center,
        ) { Icon(painterResource(DesignR.drawable.ic_add), null, Modifier.size(26.dp), tint = page.content) }
    }
}

@Composable
private fun AboutPhotos(draft: PhotoDraft, onTakeOut: (ReadyPhoto) -> Unit) = Column {
    // Always there, so that screen readers notice when the text comes.
    Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        val unreadable = draft.unreadable
        if (unreadable.isNotEmpty()) {
            ProblemLine(
                pluralStringResource(
                    R.plurals.chat_photos_unreadable, unreadable.size, unreadable.sorted().joinToString(),
                ),
                Modifier.padding(top = Space.s),
            )
        }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = TouchSize.least), Arrangement.spacedBy(Space.m),
        Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.chat_photo_small), Modifier.weight(1f), LocalPageColors.current.quiet,
            style = MaterialTheme.typography.bodySmall,
        )
        val shown = draft.ready.getOrNull(draft.shown)
        if (shown != null) {
            val spoken = stringResource(R.string.chat_photo_take_out_spoken)
            TextKey(
                stringResource(R.string.chat_photo_take_out), Modifier.semantics { contentDescription = spoken },
            ) { onTakeOut(shown) }
        }
    }
}

@Composable
private fun WordsAndSend(draft: PhotoDraft, onSend: () -> Unit, maxLines: Int) = Row(
    Modifier.widthIn(max = MaxWidth.list).fillMaxWidth()
        .padding(start = Space.l, end = Space.l, top = Space.xs, bottom = Space.m),
    Arrangement.spacedBy(Space.s), Alignment.Bottom,
) {
    MessageField(
        draft.words, { if (!draft.isSending) draft.words = it }, Modifier.weight(1f),
        stringResource(R.string.chat_words),
        maxLines = maxLines,
    )
    val count = draft.ready.size
    // While one is still being made small, it would be left behind.
    val canSend = count > 0 && draft.chosen.isEmpty()
    val page = LocalPageColors.current
    ChatKey(
        R.drawable.ic_chat_up,
        if (canSend) {
            pluralStringResource(R.plurals.chat_photos_send, count, count)
        } else {
            stringResource(R.string.chat_photo_preparing)
        },
        { if (canSend) onSend() }, ground = if (canSend) page.key else page.tile,
        sign = if (canSend) page.onKey else page.quiet,
    )
}
