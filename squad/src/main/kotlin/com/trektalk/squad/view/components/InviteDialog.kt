package com.trektalk.squad.view.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.MainButton
import com.trektalk.design.components.SecondButton
import com.trektalk.design.components.TrekTalkDialog
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.squad.R

/** What title, buttons and edges of the dialog need, so that the code beside them is never cut off. */
private val AroundCode = 216.dp

@Composable
internal fun InviteDialog(invite: Invite, onShare: (link: String) -> Unit, onClose: () -> Unit) {
    val link = remember(invite) {
        invite.toLink()
    }
    val window = LocalWindowInfo.current.containerDpSize
    val isLow = window.height < 480.dp
    val side = if (isLow) window.height - AroundCode else window.height * 0.55f
    TrekTalkDialog(
        onDismiss = onClose,
        title = stringResource(R.string.invite),
        confirm = {
            MainButton(
                stringResource(R.string.share_invite), onClick = { onShare(link) }, icon = DesignR.drawable.ic_share,
                isWide = false,
            )
        },
        dismiss = { SecondButton(stringResource(DesignR.string.close), onClose, isWide = false) },
    ) {
        if (isLow) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.l), verticalAlignment = Alignment.CenterVertically) {
                Code(link, side)
                Text(stringResource(R.string.invite_warning), Modifier.weight(1f))
            }
        } else {
            Code(link, side, Modifier.align(Alignment.CenterHorizontally))
            Text(stringResource(R.string.invite_warning))
        }
    }
}

/** The picture has a white edge of its own, which a camera needs to find the code, also in dark mode. */
@Composable
private fun Code(link: String, side: Dp, modifier: Modifier = Modifier) {
    val code = remember(link) { qrCode(link).asImageBitmap() }
    Image(
        code,
        contentDescription = stringResource(R.string.qr_description),
        filterQuality = FilterQuality.None,
        modifier = modifier
            .widthIn(max = side.coerceAtLeast(120.dp))
            .aspectRatio(1f),
    )
}

private fun qrCode(text: String): Bitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0)
    val pixels = IntArray(matrix.width * matrix.height) { i ->
        if (matrix[i % matrix.width, i / matrix.width]) Color.BLACK else Color.WHITE
    }
    return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
}

internal fun Context.shareInvite(link: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, getString(R.string.share_text, link))
    try {
        startActivity(Intent.createChooser(send, null))
    } catch (_: ActivityNotFoundException) {
        // No app on this phone can share text.
    }
}
