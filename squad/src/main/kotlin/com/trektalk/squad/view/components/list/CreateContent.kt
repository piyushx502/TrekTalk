package com.trektalk.squad.view.components.list

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.SquadTile
import com.trektalk.design.components.isTextLarge
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.SQUAD_COLORS
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.squad.R
import com.trektalk.squad.view.components.details.*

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
    val ownName = rememberOwnName(needsOwnName)
    val create = {
        wasTried = true
        // It comes first, so that both fields say what is missing.
        if (ownName.isReady() && name.isNotBlank() && !isBusy) onCreate(ownName.new, name.trim(), color)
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
    OwnNameField(ownName)
    ColorChoice(stringResource(R.string.squad_colour), color) { color = it }
    PillButton(stringResource(R.string.squad_create_now), create, Modifier.fillMaxWidth(), enabled = !isBusy)
}
