package com.trektalk.squad.view.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PageField
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.MAX_SQUAD_NAME
import com.trektalk.squad.R

/** In the order of the colours in the theme. */
private val ColorNames = listOf(
    R.string.squad_green, R.string.squad_sand, R.string.squad_blue, R.string.squad_lilac, R.string.squad_clay,
    R.string.squad_stone,
)

private val SwatchSize = 52.dp
private val LeastGap = 4.dp

/** The six colours in one row, or in two if the window is too narrow for fingers. */
@Composable
internal fun ColorChoice(label: String, chosen: Int, onChoose: (Int) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Text(
            label, Modifier.padding(horizontal = Space.xs), LocalPageColors.current.quiet,
            style = MaterialTheme.typography.labelMedium,
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val oneRow = (SwatchSize + LeastGap) * ColorNames.size - LeastGap
            val perRow = if (maxWidth < oneRow) ColorNames.size / 2 else ColorNames.size
            val gaps = if (maxWidth > oneRow * 1.4f) Arrangement.spacedBy(Space.l) else Arrangement.SpaceBetween
            val ring = remember { Ring() }
            val content = LocalPageColors.current.content
            Column(
                Modifier.ringHolder(ring, chosen, content, SwatchRadius).selectableGroup(),
                Arrangement.spacedBy(Space.s),
            ) {
                ColorNames.indices.chunked(perRow).forEach { row ->
                    Row(Modifier.fillMaxWidth(), gaps) {
                        for (color in row) {
                            Swatch(color, color == chosen, Modifier.ringPlace(ring, color)) { onChoose(color) }
                        }
                    }
                }
            }
        }
    }

@Composable
private fun Swatch(color: Int, isChosen: Boolean, modifier: Modifier, onChoose: () -> Unit) {
    val page = LocalPageColors.current
    val name = stringResource(ColorNames[color])
    val shape = RoundedCornerShape(SwatchRadius)
    Box(
        modifier.size(SwatchSize).semantics { contentDescription = name }
            .selectable(isChosen, null, indication = null, role = Role.RadioButton, onClick = onChoose)
            .background(page.squads[color], shape)
            .border(1.dp, page.quiet, shape),
        Alignment.Center,
    ) {
        CheckSign(isChosen)
    }
}

private val SwatchRadius = 18.dp

/** What the field takes of a [typed] name. An emoji at the end is not cut in half. */
internal fun squadNameFrom(typed: String): String {
    val name = typed.map { if (it.isISOControl()) ' ' else it }.joinToString("").take(MAX_SQUAD_NAME)
    return if (name.lastOrNull()?.isHighSurrogate() == true) name.dropLast(1) else name
}

@Composable
internal fun SquadNameField(
    text: String, onText: (String) -> Unit, isProblem: Boolean, onDone: () -> Unit, modifier: Modifier = Modifier,
) = Box(modifier) {
    val length = stringResource(R.string.squad_name_length, text.length, MAX_SQUAD_NAME)
    val isLarge = isTextLarge()
    PageField(
        text, { onText(squadNameFrom(it)) }, stringResource(R.string.squad_name),
        hint = length.takeIf { isLarge },
        problem = if (isProblem) stringResource(R.string.squad_name_first) else null,
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        actions = KeyboardActions(onDone = { onDone() }),
    )
    if (!isLarge) {
        Text(
            length, Modifier.align(Alignment.TopEnd).padding(horizontal = Space.xs), LocalPageColors.current.quiet,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun CheckSign(isThere: Boolean) =
    AnimatedVisibility(isThere, enter = fadeIn(Flow.open()), exit = fadeOut(Flow.gather())) {
        Icon(
            painterResource(DesignR.drawable.ic_check), null, Modifier.size(26.dp), LocalPageColors.current.content,
        )
    }
