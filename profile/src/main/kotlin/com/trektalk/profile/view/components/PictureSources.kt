package com.trektalk.profile.view.components

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.trektalk.profile.R
import java.io.File
import java.io.IOException

/** The two ways to a photo. Both lead out of the app and bring back the address of one. */
internal class PictureSources(val onCamera: () -> Unit, val onGallery: () -> Unit)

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
                val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                val isAllowed = permission == PackageManager.PERMISSION_GRANTED
                if (isAllowed) taken() else allow.launch(Manifest.permission.CAMERA)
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
