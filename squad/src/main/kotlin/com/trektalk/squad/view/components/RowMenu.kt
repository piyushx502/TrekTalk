package com.trektalk.squad.view.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.growsFrom
import com.trektalk.design.components.soft
import com.trektalk.design.theme.GLIDE_MILLIS
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.SquadSummary

private val Seed = DpSize(240.dp, 10.dp)
private val Corner = 24.dp

/**
 * What a held row offers, as a menu that grows out of that row. It lies over the list only, so the head with its SOS
 * button stays as it is. [squad] is null if no row is held. [below] is where the row ends on the list, in pixels.
 */
@Composable
internal fun BoxScope.RowMenu(
    squad: SquadSummary?, below: Float, onClose: () -> Unit, onPinned: (String, Boolean) -> Unit,
    onMuted: (String, Boolean) -> Unit,
) {
    var last by remember { mutableStateOf(squad) }
    if (squad != null) last = squad
    val isOpen = squad != null
    val part = remember { Animatable(0f) }
    LaunchedEffect(isOpen) { part.animateTo(if (isOpen) 1f else 0f, tween(GLIDE_MILLIS, easing = LinearEasing)) }
    val isSeen by remember { derivedStateOf { part.value > 0f } }
    val shown = last ?: return
    if (!isOpen && !isSeen) return
    BackHandler(isOpen, onClose)
    val dim = LocalPageColors.current.chat.dim
    val closeLabel = stringResource(DesignR.string.cancel)
    Box(Modifier.matchParentSize().gone(!isOpen)) {
        Box(
            Modifier.fillMaxSize().drawBehind { drawRect(dim, alpha = dim.alpha * soft(part.value)) }
                .clickable(null, indication = null, onClickLabel = closeLabel, onClick = onClose),
        )
        val name = shown.name()
        Box(
            Modifier.align(Alignment.TopCenter).layout { menu, limits ->
                val placed = menu.measure(limits.copy(minHeight = 0))
                val most = (limits.maxHeight - placed.height).coerceAtLeast(0)
                layout(placed.width, placed.height) { placed.place(0, below.toInt().coerceIn(0, most)) }
            }.widthIn(max = MaxWidth.list).fillMaxWidth().padding(horizontal = Space.l)
                .growsFrom(Alignment.TopCenter, Seed, Corner) { part.value }
                .background(LocalPageColors.current.card, RoundedCornerShape(Corner))
                .semantics { paneTitle = name }.pointerInput(Unit) { },
        ) {
            RowOptions(shown, { onPinned(shown.roomId, it) }, { onMuted(shown.roomId, it) })
        }
    }
}
