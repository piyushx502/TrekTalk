package com.trektalk.squad.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.SquadTile
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.SQUAD_COLORS
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.squad.R

/** A colour that no other squad has, so that the new card is easy to tell apart. */
internal fun freshColor(squads: List<SquadSummary>): Int {
    val used = squads.map { it.look.color.mod(SQUAD_COLORS) }
    return (0 until SQUAD_COLORS).firstOrNull { it !in used } ?: (squads.size % SQUAD_COLORS)
}

/** [onCreate] gets this phone's own name only if it was missing until now. */
@Composable
internal fun CreateContent(
    needsOwnName: Boolean, firstColor: Int, isBusy: Boolean,
    onCreate: (ownName: String?, name: String, color: Int) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Space.l)) {
    var name by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableIntStateOf(firstColor) }
    var wasTried by rememberSaveable { mutableStateOf(false) }
    // The field stays after the name was saved, or it would vanish while the squad is being made.
    val asksOwnName = rememberSaveable { needsOwnName }
    val ownName = rememberOwnName()
    val create = {
        wasTried = true
        val own = if (asksOwnName) ownName.take() else null
        val isOwnReady = own != null || !asksOwnName
        if (name.isNotBlank() && isOwnReady && !isBusy) onCreate(own, name.trim(), color)
    }
    val tile = @Composable { SquadTile(name, color, null, size = 88.dp, radius = 28.dp) }
    val field = @Composable { modifier: Modifier ->
        SquadNameField(name, { name = it }, wasTried && name.isBlank(), create, modifier)
    }
    if (isTextLarge()) {
        tile()
        field(Modifier)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            tile()
            field(Modifier.weight(1f))
        }
    }
    if (asksOwnName) OwnNameField(ownName)
    ColorChoice(stringResource(R.string.squad_colour), color) { color = it }
    PillButton(stringResource(R.string.squad_create_now), create, Modifier.fillMaxWidth(), enabled = !isBusy)
}
