package com.trektalk.squad.view.components.list

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.node.Ref
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.view.components.*
import com.trektalk.squad.view.screens.SquadActions

private val Seed = DpSize(240.dp, 10.dp)
private val Corner = 24.dp

/** The [list], and over it the menu of the row that is held. */
@Composable
internal fun WithRowMenu(
    state: SquadState, news: SquadNews, actions: SquadActions, modifier: Modifier,
    list: @Composable (onOptions: (roomId: String, row: LayoutCoordinates?) -> Unit) -> Unit,
) {
    var heldRoomId by rememberSaveable { mutableStateOf<String?>(null) }
    // Where the held row ends, on the list.
    var below by rememberSaveable { mutableFloatStateOf(0f) }
    val area = remember { Ref<LayoutCoordinates>() }
    Box(modifier.onPlaced { area.value = it }, Alignment.TopCenter) {
        list { roomId, row ->
            news.clear()
            below = area.value.boxOf(row)?.bottom ?: 0f
            heldRoomId = roomId
        }
        RowMenu(state.squad(heldRoomId), below, { heldRoomId = null }, actions.onPinned, actions.onMuted)
    }
}

/**
 * What a held row offers, as a menu that grows out of that row. It lies over the list only, so the head with its SOS
 * button stays as it is. [squad] is null if no row is held. [below] is where the row ends on the list, in pixels.
 */
@Composable
private fun BoxScope.RowMenu(
    squad: SquadSummary?, below: Float, onClose: () -> Unit, onPinned: (String, Boolean) -> Unit,
    onMuted: (String, Boolean) -> Unit,
) {
    val isOpen = squad != null
    val part = remember { Animatable(0f) }
    LaunchedEffect(isOpen) { part.animateTo(if (isOpen) 1f else 0f, tween(GLIDE_MILLIS, easing = LinearEasing)) }
    val isSeen by remember { derivedStateOf { part.value > 0f } }
    val shown = lastOf(squad) ?: return
    if (!isOpen && !isSeen) return
    BackHandler(isOpen, onClose)
    val dim = LocalPageColors.current.chat.dim
    val closeLabel = stringResource(DesignR.string.cancel)
    Box(Modifier.matchParentSize().leaving(!isOpen)) {
        Box(
            Modifier.fillMaxSize().drawBehind { drawRect(dim, alpha = dim.alpha * soft(part.value)) }
                .clickable(null, indication = null, onClickLabel = closeLabel, onClick = onClose),
        )
        val name = shown.name()
        Box(
            Modifier.align(Alignment.TopCenter).startsAt(below)
                .widthIn(max = MaxWidth.list).fillMaxWidth().padding(horizontal = Space.l)
                .growsFrom(Alignment.TopCenter, Seed, Corner) { part.value }
                .background(LocalPageColors.current.card, RoundedCornerShape(Corner))
                .semantics { paneTitle = name }.pointerInput(Unit) { },
        ) {
            RowOptions(shown, { onPinned(shown.roomId, it) }, { onMuted(shown.roomId, it) })
        }
    }
}

/** At this [top], or as far down as there is room. */
private fun Modifier.startsAt(top: Float) = layout { menu, limits ->
    val placed = menu.measure(limits.copy(minHeight = 0))
    val most = (limits.maxHeight - placed.height).coerceAtLeast(0)
    layout(placed.width, placed.height) { placed.place(0, top.toInt().coerceIn(0, most)) }
}
