package com.trektalk.design.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.areAnimationsOn

/** Shows that the app is working on something. It keeps its place when it is not, so that nothing below it jumps. */
@Composable
fun BusyBar(isBusy: Boolean, modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(4.dp)) {
    if (!isBusy) return@Box
    if (areAnimationsOn()) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        // Without animations the moving bar would draw nothing at all.
        Box(Modifier.progressSemantics()) {
            LinearProgressIndicator({ 0.4f }, Modifier.fillMaxWidth().clearAndSetSemantics { })
        }
    }
}
