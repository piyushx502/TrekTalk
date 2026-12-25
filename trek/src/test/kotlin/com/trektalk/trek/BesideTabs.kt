package com.trektalk.trek

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.InApp
import com.trektalk.design.Look
import com.trektalk.design.theme.LocalBarColors

/** How wide the tabs at the side are. */
internal val TabsBeside = 114.dp

/** The page goes on behind the tabs at its start, and has to keep their room free by itself. So the app does it. */
internal fun Modifier.besideTabs(): Modifier = consumeWindowInsets(StillToKeep(TabsBeside))

private data class StillToKeep(val start: Dp) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection) =
        if (layoutDirection == LayoutDirection.Ltr) -start else 0.dp

    override fun calculateRightPadding(layoutDirection: LayoutDirection) =
        if (layoutDirection == LayoutDirection.Rtl) -start else 0.dp

    override fun calculateTopPadding() = 0.dp
    override fun calculateBottomPadding() = 0.dp
}

/** Like [InApp], for a page with a map. */
@Composable
internal fun MapInApp(look: Look, content: @Composable () -> Unit) {
    if (look != Look.Sideways) return InApp(look, content)
    Box(Modifier.fillMaxSize().padding(top = 24.dp)) {
        Box(Modifier.besideTabs()) { content() }
        Box(
            Modifier.padding(start = 24.dp, top = 16.dp, bottom = 16.dp).width(76.dp).fillMaxHeight()
                .background(LocalBarColors.current.ground, CircleShape),
        )
    }
}
