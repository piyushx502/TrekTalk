package com.trektalk.profile.view.components

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.trektalk.design.components.hasPermission
import com.trektalk.profile.R
import java.io.File
import java.io.IOException

/** The two ways to a photo. Both lead out of the app and bring back the address of one. */
internal class PictureSources(val onCamera: () -> Unit, val onGallery: () -> Unit)

private const val OLD_PHOTO_MILLIS = 24 * 60 * 60 * 1000L

/** Photos of the camera that were never used, because the page was left. Not new ones, which may still be needed. */
internal fun deleteOldCameraPhotos(context: Context, now: Long = System.currentTimeMillis()) {
    File(context.cacheDir, "camera").listFiles()?.filter { now - it.lastModified() > OLD_PHOTO_MILLIS }
        ?.forEach { it.delete() }
}

/** It stands on the page, because Android may close the app while the camera is open. */
@Composable
internal fun rememberPictureSources(onPhoto: (String) -> Unit): PictureSources {
    val context = LocalContext.current
    val found by rememberUpdatedState(onPhoto)
    var taking by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(TakePicture()) { isTaken ->
        val file = taking?.let(::File)
        taking = null
        when {
            file == null -> Unit
            // Some camera apps say no although they wrote the photo.
            isTaken || file.length() > 0 -> found(Uri.fromFile(file).toString())
            else -> file.delete()
        }
    }
    val failed = { file: File? ->
        taking = null
        file?.delete()
        context.say(R.string.profile_camera_missing)
    }
    val take = {
        var file: File? = null
        try {
            // The only folder from which the app lets another app write.
            val folder = File(context.cacheDir, "camera").apply { mkdirs() }
            file = File.createTempFile("photo", ".jpg", folder)
            taking = file.path
            camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", file))
        } catch (_: ActivityNotFoundException) {
            failed(file)
        } catch (_: SecurityException) {
            failed(file)
        } catch (_: IOException) {
            failed(file)
        }
    }
    val taken by rememberUpdatedState(take)
    // The app has this permission for the QR code of an invite. Then Android wants it for the camera app too.
    val allow = rememberLauncherForActivityResult(RequestPermission()) {
        if (it) taken() else context.say(R.string.profile_camera_refused)
    }
    val gallery = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let { found(it.toString()) } }
    return remember(context) {
        PictureSources(
            onCamera = {
                val camera = Manifest.permission.CAMERA
                if (context.hasPermission(camera)) taken() else allow.launch(camera)
            },
            onGallery = {
                try {
                    gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                } catch (_: ActivityNotFoundException) {
                    context.say(R.string.profile_gallery_missing)
                }
            },
        )
    }
}

private fun Context.say(text: Int) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
