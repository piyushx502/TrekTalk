package com.trektalk.squad.view.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.squad.R

/** As large as the sheet allows: the larger the code, the farther away it can be read. */
private val CodeSize = 334.dp

@Composable
internal fun InviteContent(invite: Invite, onShare: (link: String) -> Unit, onDone: () -> Unit) {
    val link = remember(invite) { invite.toLink() }
    val height = LocalWindowInfo.current.containerDpSize.height
    val code = @Composable { modifier: Modifier ->
        MountainCode(link, stringResource(R.string.squad_invite_code), modifier.aspectRatio(1f))
    }
    val answers = @Composable { modifier: Modifier ->
        Answers(
            Answer(stringResource(R.string.squad_invite_done), onClick = onDone),
            Answer(
                stringResource(R.string.squad_invite_share_short), stringResource(R.string.squad_invite_share),
            ) { onShare(link) },
            modifier,
        )
    }
    if (height < 480.dp) {
        // The whole code must be in sight, or no camera can read it.
        Row(horizontalArrangement = Arrangement.spacedBy(Space.l), verticalAlignment = Alignment.CenterVertically) {
            code(Modifier.width((height - 190.dp).coerceIn(150.dp, CodeSize)))
            answers(Modifier.weight(1f))
        }
    } else {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            code(Modifier.widthIn(max = CodeSize).fillMaxWidth())
            answers(Modifier.padding(top = Space.l))
        }
    }
    SheetText(stringResource(R.string.squad_invite_warning), Modifier.padding(top = 14.dp))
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
