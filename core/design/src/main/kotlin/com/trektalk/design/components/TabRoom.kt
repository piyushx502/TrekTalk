package com.trektalk.design.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How much of the bottom of a screen lies behind the floating tabs, with the phone's own bar. The app sets it. It is
 * nothing while the tabs stand at the side.
 */
val LocalTabRoom = compositionLocalOf { WindowInsets() }

/**
 * How much lower the page begins because a red SOS bar is there: the height of the bar without the part that is behind
 * the clock of the phone. The app sets it. A page counts it as height when it decides whether something stands beside
 * its map, so that a bar moves the SOS button only down and never to the side.
 */
val LocalBarHeight = compositionLocalOf { 0.dp }

/** Keeps the content above the floating tabs. Above an open keyboard, which covers the tabs, no room is left. */
@Composable
fun Modifier.aboveTabs(): Modifier = windowInsetsPadding(LocalTabRoom.current)

/** The same room as a height, for the end of a list that scrolls behind the tabs. */
@Composable
fun tabRoom(): Dp = LocalTabRoom.current.asPaddingValues().calculateBottomPadding()
