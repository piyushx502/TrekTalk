package com.trektalk.squad.view.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.EmptyLand
import com.trektalk.design.components.EmptyRidges
import com.trektalk.design.components.PillButton
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.squad.R

private val Widest = 300.dp

/** Stands in the place of the list before the first squad. All of it scrolls. */
@Composable
internal fun NoSquad(isBusy: Boolean, onCreate: () -> Unit, onJoin: () -> Unit) = Box(
    Modifier.fillMaxSize(), Alignment.TopCenter,
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Column(
        Modifier.verticalScroll(rememberScrollState()).widthIn(max = MaxWidth.text)
            .padding(horizontal = Space.xl, vertical = Space.l),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyRidges(EmptyLand.Together, Modifier.widthIn(max = Widest))
        Text(
            stringResource(R.string.squad_none), Modifier.padding(top = Space.xl).semantics { heading() },
            page.content, style = type.titleLarge, textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.squad_none_text),
            Modifier.widthIn(max = Widest).padding(top = 6.dp, bottom = 20.dp), page.quiet,
            style = type.bodyLarge, textAlign = TextAlign.Center,
        )
        val wide = Modifier.widthIn(max = Widest).fillMaxWidth()
        PillButton(stringResource(R.string.squad_create), onCreate, wide, enabled = !isBusy)
        Spacer(Modifier.height(10.dp))
        PillButton(stringResource(R.string.squad_join), onJoin, wide, isQuiet = true, enabled = !isBusy)
    }
}
