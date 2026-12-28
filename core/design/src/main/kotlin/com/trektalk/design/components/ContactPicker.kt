package com.trektalk.design.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.trektalk.design.R

/** The one person who was chosen. Never written to the log. */
class PickedContact(val number: String, val name: String)

/** The phone's own contact list, to choose one number. It needs no permission: Android opens up only that one. */
class PickPhoneNumber : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit) = Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent?.data?.takeIf { resultCode == Activity.RESULT_OK }
}

/** Reads the chosen row and nothing else. Null if there is none, or it cannot be read. */
fun ContentResolver.pickedContact(row: Uri): PickedContact? = try {
    query(row, arrayOf(Phone.NUMBER, Phone.DISPLAY_NAME), null, null, null)?.use {
        val number = if (it.moveToFirst()) it.getString(0) else null
        number?.let { found -> PickedContact(found, it.getString(1).orEmpty()) }
    }
} catch (_: SecurityException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

/** Only there if the phone has a contact list. */
@Composable
fun ChooseFromContacts(onPick: (PickedContact) -> Unit) {
    val context = LocalContext.current
    val picked by rememberUpdatedState(onPick)
    val canChoose = remember(context) {
        Intent(Intent.ACTION_PICK, Phone.CONTENT_URI).resolveActivity(context.packageManager) != null
    }
    val list = rememberLauncherForActivityResult(PickPhoneNumber()) { row ->
        row?.let { context.contentResolver.pickedContact(it) }?.let { picked(it) }
    }
    if (!canChoose) return
    PillButton(
        stringResource(R.string.contact_choose),
        {
            try {
                list.launch(Unit)
            } catch (_: ActivityNotFoundException) {
                // It went away meanwhile. The number can still be typed.
            }
        },
        Modifier.fillMaxWidth(), isQuiet = true,
    )
}
