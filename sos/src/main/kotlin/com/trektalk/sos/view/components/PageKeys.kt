package com.trektalk.sos.view.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.sos.SosAnswer
import com.trektalk.shared.domain.sos.SosSquad
import com.trektalk.sos.R
import com.trektalk.sos.view.util.hasIt

// What stands on the page of the own SOS, in the look of History.

/** Like every pill of the new look, a pressed one changes its colour a little. Nothing flashes over it. */
private const val PRESSED = 0.14f

/** Dark for a call or a text that matters now, otherwise pale. */
@Composable
internal fun PageKey(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isMain: Boolean = false,
    @DrawableRes icon: Int? = null,
    height: Dp = TouchSize.button,
    style: TextStyle = MaterialTheme.typography.labelLarge,
) {
    val page = LocalPageColors.current
    val face = if (isMain) page.key else page.tile
    val content = if (isMain) page.onKey else page.content
    val touches = remember { MutableInteractionSource() }
    val isDown by touches.collectIsPressedAsState()
    Row(
        modifier.fillMaxWidth()
            .background(if (isDown) lerp(face, content, PRESSED) else face, RoundedCornerShape(28.dp))
            .clickable(touches, indication = null, role = Role.Button, onClick = onClick)
            .heightIn(min = height).padding(horizontal = Space.m, vertical = Space.s),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(24.dp), tint = content)
        Text(text, Modifier.weight(1f, fill = false), content, style = style, textAlign = TextAlign.Center)
    }
}

/** Two keys beside each other, or below each other with large text. */
@Composable
internal fun KeyPair(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (LocalDensity.current.fontScale >= LARGE_TEXT) {
        first(Modifier)
        second(Modifier)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun PageCard(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(LocalPageColors.current.card, RoundedCornerShape(24.dp))
        .padding(horizontal = 14.dp, vertical = 6.dp),
    content = content,
)

/** The soft square at the start of a row. */
@Composable
internal fun PageSign(content: @Composable () -> Unit) = Box(
    Modifier.size(44.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f))
        .background(LocalPageColors.current.tile, RoundedCornerShape(13.dp)).clearAndSetSemantics { },
    Alignment.Center,
) { content() }

/** Something that is wrong: amber, with a triangle and words. */
@Composable
internal fun ProblemLine(text: String, modifier: Modifier = Modifier, isLarge: Boolean = false) = Row(
    modifier, Arrangement.spacedBy(Space.xs), Alignment.CenterVertically,
) {
    val type = MaterialTheme.typography
    val color = MaterialTheme.colorScheme.error
    Icon(painterResource(DesignR.drawable.ic_warning), null, Modifier.size(if (isLarge) 24.dp else 20.dp), color)
    Text(text, color = color, style = if (isLarge) type.titleMedium else type.labelMedium)
}

/** Something that is missing, with a key that helps. */
@Composable
internal fun PageNotice(text: String, @DrawableRes icon: Int, action: @Composable () -> Unit) = PageCard {
    Column(Modifier.padding(vertical = 6.dp), Arrangement.spacedBy(Space.m)) {
        Row(Modifier, Arrangement.spacedBy(Space.m), Alignment.Top) {
            Icon(painterResource(icon), null, Modifier.size(24.dp), MaterialTheme.colorScheme.error)
            Text(
                text, Modifier.weight(1f), LocalPageColors.current.content, style = MaterialTheme.typography.bodyLarge,
            )
        }
        action()
    }
}

/** One row for each squad. Those that do not have it yet stand apart, below the others. */
@Composable
internal fun SquadCards(squads: List<SosSquad>) {
    val numbered = squads.withIndex().toList()
    val (reached, missing) = numbered.partition { it.value.hasIt }
    for (part in listOf(reached, missing)) {
        if (part.isNotEmpty()) PageCard { for ((index, squad) in part) SquadRow(squad, index + 1) }
    }
}

/** The people in a squad without a name tell it apart. */
@Composable
private fun SquadRow(squad: SosSquad, number: Int) = Row(
    Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) { },
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val people = squad.people.map(String::trim).filter(String::isNotEmpty).joinToString()
    val name = squad.name.ifEmpty { people }.ifEmpty { stringResource(R.string.squad_number, number) }
    PageSign {
        // A letter can need two characters.
        val trimmed = name.trim { it.isWhitespace() }
        val letter = if (trimmed.isEmpty()) "?" else trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).uppercase()
        Text(letter, color = page.content, style = type.titleMedium, maxLines = 1)
    }
    Column(Modifier.weight(1f)) {
        Text(name, color = page.content, maxLines = 2, overflow = TextOverflow.Ellipsis, style = type.titleSmall)
        when {
            squad.answers.isNotEmpty() -> Text(seenBy(squad.answers), color = page.quiet, style = type.bodySmall)
            squad.hasIt -> Text(stringResource(R.string.sent_no_answer), color = page.quiet, style = type.bodySmall)
            else -> ProblemLine(stringResource(R.string.sos_not_sent))
        }
    }
}

@Composable
internal fun seenBy(answers: List<SosAnswer>): String {
    val someone = stringResource(DesignR.string.someone)
    return stringResource(R.string.seen_by, answers.joinToString { it.name ?: someone })
}
