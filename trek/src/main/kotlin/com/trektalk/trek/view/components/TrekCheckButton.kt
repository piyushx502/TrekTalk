package com.trektalk.trek.view.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Chevron
import com.trektalk.design.components.pressedGently
import com.trektalk.design.theme.*
import com.trektalk.shared.data.push.PushState
import com.trektalk.trek.R

/** The cards of the sheet before a trek have these corners. */
internal val SmallCard = RoundedCornerShape(22.dp)

/** Shown before a trek, with the number of things to fix. */
@Composable
fun TrekCheckButton(push: PushState, onClick: () -> Unit) =
    TrekCheckKey(rememberChecks(push).count { !it.isReady }, onClick)

/** A card as long as something is [open]. Once all is ready it lies flat, because nobody needs to press it. */
@Composable
internal fun TrekCheckKey(open: Int, onClick: () -> Unit) {
    val page = LocalPageColors.current
    val isReady = open == 0
    // The signs grow with the text, or they would be lost beside large words.
    val sign = with(LocalDensity.current) { 22.sp.toDp() }
    Row(
        Modifier.widthIn(max = MaxWidth.action).fillMaxWidth()
            .pressedGently(if (isReady) page.ground else page.card, SmallCard, onClick = onClick)
            .heightIn(min = TouchSize.button)
            .padding(start = Space.l, end = Space.m, top = Space.s, bottom = Space.s),
        Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(if (isReady) DesignR.drawable.ic_check else DesignR.drawable.ic_warning), null,
            Modifier.size(sign), tint = if (isReady) page.content else MaterialTheme.colorScheme.error,
        )
        Text(
            if (isReady) stringResource(R.string.trek_check_ready) else stringResource(R.string.trek_check_open, open),
            Modifier.weight(1f), page.content, style = MaterialTheme.typography.titleSmall,
        )
        Chevron(sign, page.quiet)
    }
}
