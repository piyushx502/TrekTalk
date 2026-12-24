package com.trektalk.squad.view.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PillButton
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.squad.R

private val CodeSize = 220.dp

@Composable
internal fun InviteContent(invite: Invite, onShare: (link: String) -> Unit, onDone: () -> Unit) {
    val link = remember(invite) { invite.toLink() }
    val window = LocalWindowInfo.current.containerDpSize
    val keys = @Composable { modifier: Modifier ->
        Column(modifier, Arrangement.spacedBy(10.dp)) {
            PillButton(
                stringResource(R.string.squad_invite_share), { onShare(link) }, Modifier.fillMaxWidth(),
                DesignR.drawable.ic_share,
            )
            PillButton(stringResource(R.string.squad_invite_done), onDone, Modifier.fillMaxWidth(), isQuiet = true)
        }
    }
    if (window.height < 480.dp) {
        // The whole code must be in sight, or no camera can read it.
        val side = (window.height - 230.dp).coerceIn(120.dp, CodeSize)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.l), verticalAlignment = Alignment.CenterVertically) {
            Code(link, side)
            keys(Modifier.weight(1f))
        }
    } else {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Code(link, CodeSize)
            keys(Modifier.padding(top = Space.l))
        }
    }
    SheetText(stringResource(R.string.squad_invite_warning), Modifier.padding(top = 14.dp))
}

/** The picture has a white edge of its own, which a camera needs to find the code, also in dark mode. */
@Composable
private fun Code(link: String, side: Dp) {
    val code = remember(link) { qrCode(link).asImageBitmap() }
    Box(
        Modifier.background(LocalPageColors.current.card, RoundedCornerShape(32.dp)).padding(Space.m)
            .background(Color.White, RoundedCornerShape(20.dp)).padding(Space.xs),
    ) {
        Image(
            code, stringResource(R.string.squad_invite_code), Modifier.size(side), filterQuality = FilterQuality.None,
        )
    }
}

private fun qrCode(text: String): Bitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0)
    val pixels = IntArray(matrix.width * matrix.height) { i ->
        if (matrix[i % matrix.width, i / matrix.width]) AndroidColor.BLACK else AndroidColor.WHITE
    }
    return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
}

internal fun Context.shareInvite(link: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, getString(R.string.squad_share_text, link))
    try {
        startActivity(Intent.createChooser(send, null))
    } catch (_: ActivityNotFoundException) {
        // No app on this phone can share text.
    }
}
