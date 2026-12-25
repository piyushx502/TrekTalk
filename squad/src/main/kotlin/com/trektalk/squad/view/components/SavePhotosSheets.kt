package com.trektalk.squad.view.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.shared.data.chat.PhotoSaver
import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.chat.PhotoToSave
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.presentation.chat.SavePhotosViewModel
import com.trektalk.shared.presentation.chat.SavingState
import com.trektalk.squad.R

/** Saves all photos that a sheet is about. */
internal class SaveWays(
    /** False where there is no gallery. Then nothing is offered. */
    val canSave: Boolean = false,
    val state: SavingState = SavingState(),
    val look: (roomId: String, onlySoon: Boolean) -> Unit = { _, _ -> },
    /** The name of the squad becomes the name of the album. */
    val saveAll: (squad: String) -> Unit = {},
    val close: () -> Unit = {},
    /** Deletes the chat of a squad that this phone is no longer in. */
    val forget: (roomId: String) -> Unit = {},
    /** The file of one photo, or null if it is not on this phone. */
    val photo: suspend (roomId: String, MessageId) -> ByteArray? = { _, _ -> null },
)

/** So many photos stand in a sheet. The last one says how many more there are. */
private const val PHOTOS_SHOWN = 4

internal fun saveWaysOf(viewModel: SavePhotosViewModel, state: SavingState) = SaveWays(
    viewModel.canSave, state, viewModel::look, viewModel::saveAll, viewModel::close, viewModel::forget,
    viewModel::photo,
)

/** What there is to save, or null until it is read. */
@Composable
internal fun SaveWays.photosOf(roomId: String, onlySoon: Boolean = false): List<PhotoToSave>? {
    if (!canSave) return emptyList()
    LaunchedEffect(roomId, onlySoon) { look(roomId, onlySoon) }
    return state.photos
}

@Composable
internal fun LeftChat.name(): String = title.ifBlank { stringResource(R.string.squad_no_name) }

/** The photos of a chat that are deleted within a day. */
@Composable
internal fun SoonDeletedSheet(
    roomId: String, squad: String, news: SquadNews, ways: SaveWays, now: () -> Long,
    sosButton: @Composable (Modifier) -> Unit, onClose: () -> Unit,
) {
    val photos = ways.photosOf(roomId, onlySoon = true) ?: return
    SquadSheet(
        news,
        {
            ways.close()
            onClose()
        },
        sosButton, head = { SoonDeletedHead(photos, ways.state.result, squad, now()) },
    ) { close ->
        SoonDeletedContent(photos, ways.state, squad, { ways.photo(roomId, it) }, { ways.saveAll(squad) }, { close {} })
    }
}

@Composable
internal fun SoonDeletedHead(photos: List<PhotoToSave>, result: PhotoSaver.Result?, squad: String, now: Long) {
    val count = photos.size
    when {
        count > 0 -> SheetHead(
            soonText(count, photos.count { !isDeletedLater(it.time + KEEP_CHAT_SECONDS, now) }),
            stringResource(R.string.chat_soon_text, squad),
        )

        result != null -> SheetHead(stringResource(R.string.chat_photo_is_saved))

        else -> SheetHead(stringResource(R.string.chat_soon_none), stringResource(R.string.chat_soon_none_text))
    }
}

/** How many photos go, and until when. [today] is how many of them go today. */
@Composable
internal fun soonText(count: Int, today: Int): String = pluralStringResource(
    when {
        today <= 0 -> R.plurals.chat_soon_tomorrow
        today < count -> R.plurals.chat_soon_by_tomorrow
        else -> R.plurals.chat_soon_today
    },
    count, count,
)

@Composable
internal fun SoonDeletedContent(
    photos: List<PhotoToSave>, state: SavingState, squad: String, read: suspend (MessageId) -> ByteArray?,
    onSave: () -> Unit, onClose: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (photos.isNotEmpty()) PhotoRow(photos, read, Modifier.padding(top = Space.xs, bottom = 6.dp))
    SavedText(state.result, squad)
    if (photos.isEmpty()) {
        PillButton(stringResource(DesignR.string.ok), onClose, Modifier.fillMaxWidth())
    } else {
        SaveButton(pluralStringResource(R.plurals.chat_soon_save, photos.size, photos.size), state.isSaving, onSave)
        PillButton(stringResource(R.string.chat_soon_later), onClose, Modifier.fillMaxWidth(), isQuiet = true)
    }
}

@Composable
private fun SaveButton(text: String, isSaving: Boolean, onSave: () -> Unit) = PillButton(
    if (isSaving) stringResource(R.string.chat_saving) else text, onSave, Modifier.fillMaxWidth(),
    R.drawable.ic_chat_load, enabled = !isSaving,
)

/** What became of saving. Nothing before the first try. */
@Composable
private fun SavedText(result: PhotoSaver.Result?, squad: String) =
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        if (result == null) return@Column
        if (result.saved > 0) {
            SheetText(
                pluralStringResource(
                    R.plurals.chat_photos_saved, result.saved, result.saved, PhotoSaver.albumOf(squad),
                ),
            )
        }
        if (result.failed > 0) {
            ProblemLine(
                pluralStringResource(R.plurals.chat_photos_not_saved, result.failed, result.failed),
                Modifier.padding(horizontal = Space.xs, vertical = Space.xs),
            )
        }
    }

/** The first photos, beside each other. One that is not on this phone yet shows only a sign. */
@Composable
private fun PhotoRow(
    photos: List<PhotoToSave>, read: suspend (MessageId) -> ByteArray?, modifier: Modifier = Modifier,
) {
    val side = with(LocalDensity.current) { 140.dp.roundToPx() }
    val shown = photos.take(PHOTOS_SHOWN).map { it.id }
    // One after the other, so that never more than one whole file is in the memory.
    val pictures by produceState(emptyMap<MessageId, ImageBitmap>(), shown, side) {
        for (id in shown) {
            if (id !in value) read(id)?.let { readPicture(it, side, side) }?.let { value += id to it }
        }
    }
    val words = pluralStringResource(R.plurals.chat_photo_count, photos.size, photos.size)
    Row(
        modifier.widthIn(max = MaxWidth.action).fillMaxWidth().clearAndSetSemantics { contentDescription = words },
        Arrangement.spacedBy(Space.s),
    ) {
        for (i in 0 until PHOTOS_SHOWN) {
            val photo = photos.getOrNull(i)
            if (photo == null) {
                Spacer(Modifier.weight(1f))
            } else {
                val more = if (i == PHOTOS_SHOWN - 1) photos.size - PHOTOS_SHOWN else 0
                PhotoTile(pictures[photo.id], more, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PhotoTile(picture: ImageBitmap?, more: Int, modifier: Modifier) {
    val page = LocalPageColors.current
    Box(
        modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(page.chat.photo), Alignment.Center,
    ) {
        if (picture != null) {
            Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (more <= 0) {
            Icon(painterResource(R.drawable.ic_chat_photo), null, Modifier.size(28.dp), tint = page.quiet)
        }
        if (more > 0) {
            Box(Modifier.fillMaxSize().background(page.chat.dim), Alignment.Center) {
                Text("+$more", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** This phone was removed from a squad, and nothing of its chat is deleted before the user has chosen. */
@Composable
internal fun LeftChatSheet(
    chat: LeftChat, news: SquadNews, ways: SaveWays, onMessage: (String) -> Unit,
    sosButton: @Composable (Modifier) -> Unit, onClose: () -> Unit,
) {
    val photos = ways.photosOf(chat.roomId) ?: return
    val name = chat.name()
    SquadSheet(
        news,
        {
            ways.close()
            onClose()
        },
        sosButton,
        head = {
            val text = if (photos.isEmpty()) {
                stringResource(R.string.squad_leave_chat)
            } else {
                pluralStringResource(R.plurals.squad_left_text, photos.size, photos.size)
            }
            SheetHead(stringResource(R.string.squad_left_title, name), text)
        },
    ) { close ->
        OnAllSaved(ways.state.result, name, onMessage) { close { ways.forget(chat.roomId) } }
        LeftChatContent(
            photos, ways.state, name, { ways.photo(chat.roomId, it) }, { ways.saveAll(name) },
            { close { ways.forget(chat.roomId) } },
        )
    }
}

/** Goes on only after every photo was saved. It says so, because the sheet is gone by then. */
@Composable
private fun OnAllSaved(result: PhotoSaver.Result?, squad: String, onMessage: (String) -> Unit, onDone: () -> Unit) {
    val done by rememberUpdatedState(onDone)
    val saved = result?.saved ?: 0
    val words = pluralStringResource(R.plurals.chat_photos_saved, saved, saved, PhotoSaver.albumOf(squad))
    LaunchedEffect(result) {
        if (result == null || result.failed > 0) return@LaunchedEffect
        if (saved > 0) onMessage(words)
        done()
    }
}

@Composable
internal fun LeftChatContent(
    photos: List<PhotoToSave>, state: SavingState, squad: String, read: suspend (MessageId) -> ByteArray?,
    onSave: () -> Unit, onDelete: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (photos.isNotEmpty()) {
        PhotoRow(photos, read, Modifier.padding(top = Space.xs, bottom = 6.dp))
        SavedText(state.result, squad)
        SaveButton(stringResource(R.string.squad_left_save), state.isSaving, onSave)
    }
    PillButton(
        stringResource(R.string.squad_left_delete), onDelete, Modifier.fillMaxWidth(), isQuiet = true,
        enabled = !state.isSaving,
    )
    SheetText(stringResource(R.string.squad_left_stays))
}

/** The user leaves a squad with photos that would be lost. */
@Composable
internal fun LeavePhotosContent(
    texts: List<String>, photos: List<PhotoToSave>, state: SavingState, squad: String,
    read: suspend (MessageId) -> ByteArray?, onSave: () -> Unit, onLeave: () -> Unit, onCancel: () -> Unit,
    onMessage: (String) -> Unit = {},
) {
    OnAllSaved(state.result, squad, onMessage, onLeave)
    for (text in texts) SheetText(text, Modifier.padding(bottom = Space.s))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (photos.isNotEmpty()) {
            SheetText(pluralStringResource(R.plurals.squad_leave_photos, photos.size, photos.size))
            PhotoRow(photos, read, Modifier.padding(bottom = 6.dp))
        }
        SavedText(state.result, squad)
        SaveButton(stringResource(R.string.squad_leave_save), state.isSaving, onSave)
        PillButton(
            stringResource(R.string.squad_leave_without), onLeave, Modifier.fillMaxWidth(), isQuiet = true,
            enabled = !state.isSaving,
        )
        PillButton(stringResource(DesignR.string.cancel), onCancel, Modifier.fillMaxWidth(), isQuiet = true)
    }
}
