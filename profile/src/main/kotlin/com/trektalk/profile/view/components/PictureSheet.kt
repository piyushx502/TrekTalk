package com.trektalk.profile.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.PillButton
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.profile.R

/** What can be done with the own picture. */
@Composable
internal fun PictureSheet(
    hasPicture: Boolean, isOnlyHere: Boolean, onChoose: () -> Unit, onTake: () -> Unit, onRemove: () -> Unit,
    onClose: () -> Unit,
) = PageSheet(stringResource(R.string.profile_picture), onClose) { close ->
    PictureForm(hasPicture, isOnlyHere, { close(onChoose) }, { close(onTake) }, { close(onRemove) })
}

@Composable
internal fun PictureForm(
    hasPicture: Boolean, isOnlyHere: Boolean, onChoose: () -> Unit, onTake: () -> Unit, onRemove: () -> Unit,
) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.s)) {
    Text(
        stringResource(if (isOnlyHere) R.string.profile_picture_waiting else R.string.profile_picture_seen),
        Modifier.padding(start = Space.xs, end = Space.xs, top = Space.xs, bottom = Space.s),
        LocalPageColors.current.quiet, style = MaterialTheme.typography.bodyMedium,
    )
    PillButton(stringResource(R.string.profile_picture_choose), onChoose, Modifier.fillMaxWidth())
    PillButton(stringResource(R.string.profile_picture_take), onTake, Modifier.fillMaxWidth(), isQuiet = true)
    if (hasPicture) {
        PillButton(stringResource(R.string.profile_picture_remove), onRemove, Modifier.fillMaxWidth(), isQuiet = true)
    }
}
