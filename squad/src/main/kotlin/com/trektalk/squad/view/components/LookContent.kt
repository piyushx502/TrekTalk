package com.trektalk.squad.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.components.SquadTile
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.PictureChange
import com.trektalk.shared.domain.squad.SQUAD_COLORS
import com.trektalk.shared.domain.squad.SquadLook
import com.trektalk.squad.R

/** What was changed in the sheet and is not saved yet. It survives a turn of the phone. */
@Stable
internal class LookDraft(
    name: MutableState<String>, color: MutableState<Int>, photo: MutableState<ByteArray?>,
    isRemoved: MutableState<Boolean>,
) {
    var name: String by name
    var color: Int by color
    var photo: ByteArray? by photo
    private var isRemoved: Boolean by isRemoved

    val change: PictureChange
        get() = photo?.let { PictureChange.New(it) } ?: if (isRemoved) PictureChange.Remove else PictureChange.Keep

    /** The picture as it would be after saving. */
    fun picture(saved: ByteArray?): ByteArray? = photo ?: saved.takeIf { !isRemoved }

    fun removePicture() {
        photo = null
        isRemoved = true
    }
}

@Composable
internal fun rememberLookDraft(look: SquadLook): LookDraft {
    val name = rememberSaveable { mutableStateOf(look.name) }
    val color = rememberSaveable { mutableStateOf(look.color.mod(SQUAD_COLORS)) }
    val photo = rememberSaveable { mutableStateOf<ByteArray?>(null) }
    val isRemoved = rememberSaveable { mutableStateOf(false) }
    return remember(name, color, photo, isRemoved) { LookDraft(name, color, photo, isRemoved) }
}

/** [title] is what the squad is called without a name of its own. [onPhoto] opens the choice of a photo. */
@Composable
internal fun LookContent(
    title: String, look: SquadLook, draft: LookDraft, isBusy: Boolean, isPhotoBad: Boolean, onPhoto: () -> Unit,
    onSave: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Space.l)) {
    var wasTried by rememberSaveable { mutableStateOf(false) }
    // Somebody may want only a picture for a squad that never had a name. A name that is there cannot be taken away.
    val isNameMissing = draft.name.isBlank() && look.name.isNotEmpty()
    val save = {
        wasTried = true
        if (!isNameMissing && !isBusy) onSave()
    }
    val picture = draft.picture(look.picture?.bytes)
    val isLarge = isTextLarge()
    Row(horizontalArrangement = Arrangement.spacedBy(Space.l), verticalAlignment = Alignment.CenterVertically) {
        SquadTile(draft.name.ifBlank { title }, draft.color, picture, size = 96.dp, radius = 28.dp)
        if (!isLarge) PhotoKeys(picture != null, isBusy, onPhoto, draft::removePicture, Modifier.weight(1f))
    }
    if (isLarge) PhotoKeys(picture != null, isBusy, onPhoto, draft::removePicture, Modifier)
    if (isPhotoBad) {
        ProblemLine(
            stringResource(R.string.squad_photo_unreadable), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    SquadNameField(draft.name, { draft.name = it }, isNameMissing && wasTried, save)
    ColorChoice(stringResource(R.string.squad_colour_no_photo), draft.color) { draft.color = it }
    PillButton(stringResource(R.string.squad_save), save, Modifier.fillMaxWidth(), enabled = !isBusy)
}

@Composable
private fun PhotoKeys(
    hasPicture: Boolean, isBusy: Boolean, onPhoto: () -> Unit, onRemove: () -> Unit, modifier: Modifier,
) = Column(modifier, Arrangement.spacedBy(Space.s)) {
    PillButton(
        stringResource(R.string.squad_choose_photo), onPhoto, Modifier.fillMaxWidth(), R.drawable.ic_squad_photo,
        isQuiet = true, enabled = !isBusy,
    )
    if (hasPicture) {
        PillButton(
            stringResource(R.string.squad_remove_photo), onRemove, Modifier.fillMaxWidth(), R.drawable.ic_squad_bin,
            isQuiet = true, enabled = !isBusy,
        )
    }
}
