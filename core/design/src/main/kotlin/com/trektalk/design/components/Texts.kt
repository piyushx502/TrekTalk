package com.trektalk.design.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.trektalk.design.R
import com.trektalk.design.theme.KeyShape
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import kotlinx.coroutines.delay

/** The arrow at the end of a row that opens something. */
@Composable
fun Chevron() = Icon(painterResource(R.drawable.ic_chevron), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)

/** A screen without content yet: what will be here, and the one thing to do about it. */
@Composable
fun EmptyState(
    text: String, @DrawableRes icon: Int, modifier: Modifier = Modifier, action: @Composable () -> Unit = {},
) = Box(modifier.fillMaxSize(), Alignment.Center) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).widthIn(max = MaxWidth.text).padding(Space.xl),
        Arrangement.spacedBy(Space.l), Alignment.CenterHorizontally,
    ) {
        // Shaped like the key that will fill this screen.
        Box(
            Modifier.size(width = 112.dp, height = 88.dp).background(LocalDeckColors.current.ground, KeyShape.Go),
            Alignment.Center,
        ) { Icon(painterResource(icon), null, Modifier.size(40.dp), tint = LocalDeckColors.current.content) }
        Text(text, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        action()
    }
}

/** Says that something is loading, but only if it takes long enough to be noticed. */
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    var isSlow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(400)
        isSlow = true
    }
    Box(modifier.fillMaxSize().padding(Space.xl), Alignment.Center) {
        if (isSlow) Text(stringResource(R.string.loading), color = LocalContentColor.current)
    }
}
