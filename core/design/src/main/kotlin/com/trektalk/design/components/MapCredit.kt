package com.trektalk.design.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.trektalk.design.R
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import kotlinx.coroutines.delay

/** OpenStreetMap allows its name to go by itself after five seconds, but not before. */
private const val CREDIT_MILLIS = 6_000L

/**
 * Names the source of the map while it opens, because its licence asks for it, and then goes. About TrekTalk in Profile
 * always has it.
 */
@Composable
internal fun MapCredit(isReady: Boolean, modifier: Modifier = Modifier) {
    var isOver by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(isReady) {
        if (!isReady || isOver) return@LaunchedEffect
        delay(CREDIT_MILLIS)
        isOver = true
    }
    AnimatedVisibility(isReady && !isOver, modifier, enter = fadeIn(Flow.open()), exit = fadeOut(Flow.gather())) {
        val page = LocalPageColors.current
        Text(
            stringResource(R.string.map_credit),
            Modifier.background(page.card, CircleShape).padding(horizontal = Space.s, vertical = Space.xs),
            page.content, style = MaterialTheme.typography.labelSmall,
        )
    }
}
