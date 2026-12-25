package com.trektalk.squad.view.components

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.trektalk.design.components.hasPermission
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.shared.domain.chat.MAX_PHOTOS_AT_ONCE
import com.trektalk.squad.R
import java.io.File
import java.io.IOException

/** The ways to a photo. Both lead out of the app and bring back what [rememberPhotoSources] puts into the draft. */
internal class PhotoSources(val onCamera: () -> Unit, val onGallery: () -> Unit)

/** The camera app may write into this one file, and only until it is done. */
private fun Context.shared(file: File): Uri = FileProvider.getUriForFile(this, "$packageName.files", file)

/**
 * It stands on the page and not in a sheet, because Android may close the app while the camera is open, and what the
 * camera brings then must find its way back.
 */
@Composable
internal fun rememberPhotoSources(
    drafts: ChatDrafts, onMessage: (String) -> Unit, uriOf: Context.(File) -> Uri = Context::shared,
): PhotoSources {
    val context = LocalContext.current
    val draft = drafts.photos
    val message by rememberUpdatedState(onMessage)
    val refused by rememberUpdatedState(stringResource(R.string.chat_camera_refused))
    val noCamera by rememberUpdatedState(stringResource(R.string.chat_camera_missing))
    val noGallery by rememberUpdatedState(stringResource(R.string.chat_photos_missing))
    val tooMany by rememberUpdatedState(stringResource(R.string.chat_photos_most, MAX_PHOTOS_AT_ONCE))
    var taking by rememberSaveable { mutableStateOf<String?>(null) }
    val add: (List<Uri>, Boolean) -> Unit = { uris, isFromGallery ->
        if (!drafts.add(uris, isFromGallery)) message(tooMany)
    }

    val camera = rememberLauncherForActivityResult(TakePicture()) { isTaken ->
        val file = taking?.let(::File)
        taking = null
        when {
            file == null -> Unit
            // Some camera apps say no although they wrote the photo.
            isTaken || file.length() > 0 -> add(listOf(Uri.fromFile(file)), false)
            else -> file.delete()
        }
    }
    val take = {
        val file = try {
            PhotoFiles(context).empty()
        } catch (_: IOException) {
            null
        }
        try {
            if (file == null) throw ActivityNotFoundException()
            taking = file.path
            camera.launch(context.uriOf(file))
        } catch (_: ActivityNotFoundException) {
            taking = null
            file?.delete()
            message(noCamera)
        } catch (_: SecurityException) {
            // It was allowed a moment ago.
            taking = null
            file?.delete()
            message(refused)
        }
    }
    val taken by rememberUpdatedState(take)
    // The app has this permission for the QR code of an invite. Then Android wants it for the camera app too.
    val allow = rememberLauncherForActivityResult(RequestPermission()) { if (it) taken() else message(refused) }

    val several = rememberLauncherForActivityResult(
        remember(draft.room) { PickMultipleVisualMedia(draft.room.coerceAtLeast(2)) },
    ) { if (it.isNotEmpty()) add(it, true) }
    val one = rememberLauncherForActivityResult(PickVisualMedia()) { if (it != null) add(listOf(it), true) }

    return remember(context, draft) {
        PhotoSources(
            onCamera = {
                if (context.hasPermission(Manifest.permission.CAMERA)) {
                    taken()
                } else {
                    allow.launch(Manifest.permission.CAMERA)
                }
            },
            onGallery = {
                val images = PickVisualMediaRequest(PickVisualMedia.ImageOnly)
                try {
                    when (draft.room) {
                        0 -> message(tooMany)
                        1 -> one.launch(images)
                        else -> several.launch(images)
                    }
                } catch (_: ActivityNotFoundException) {
                    message(noGallery)
                }
            },
        )
    }
}

/** What the plus button in the field offers. */
@Composable
internal fun AddToChatContent(onCamera: () -> Unit, onPhotos: () -> Unit, onPlace: () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SourceRow(
            R.drawable.ic_chat_camera, stringResource(R.string.chat_camera), stringResource(R.string.chat_camera_text),
            onCamera,
        )
        SourceRow(
            R.drawable.ic_chat_photo, stringResource(R.string.chat_photos),
            stringResource(R.string.chat_photos_text, MAX_PHOTOS_AT_ONCE), onPhotos,
        )
        SourceRow(
            R.drawable.ic_chat_place, stringResource(R.string.chat_my_place),
            stringResource(R.string.chat_my_place_text), onPlace,
        )
    }

@Composable
private fun SourceRow(@DrawableRes icon: Int, title: String, text: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(null, indication = null, role = Role.Button, onClick = onClick)
        .background(LocalPageColors.current.card, RoundedCornerShape(28.dp))
        .padding(horizontal = 14.dp, vertical = 12.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    SignTile(icon)
    Column(Modifier.weight(1f)) {
        Text(title, color = page.content, style = MaterialTheme.typography.titleMedium)
        Text(text, color = page.quiet, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun AddToChatHead() = SheetHead(stringResource(R.string.chat_add_title))
