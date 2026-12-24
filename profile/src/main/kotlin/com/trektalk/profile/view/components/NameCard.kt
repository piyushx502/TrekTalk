package com.trektalk.profile.view.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.theme.LocalBarColors
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.onHead
import com.trektalk.design.theme.quietOnHead
import com.trektalk.profile.R

/** A mint square with a sign, a name and a line below it. Profile and About begin with this. */
@Composable
internal fun HeadRow(
    title: String, detail: String, modifier: Modifier = Modifier, @DrawableRes icon: Int = R.drawable.ic_profile_person,
    iconSize: Dp = 40.dp, letter: String? = null, hasPen: Boolean = false,
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(Space.l), Alignment.CenterVertically) {
        val sign = LocalBarColors.current
        Box(
            Modifier.size(68.dp).background(sign.mark, RoundedCornerShape(25.dp)).clearAndSetSemantics { },
            Alignment.Center,
        ) {
            if (letter == null) {
                Icon(painterResource(icon), null, Modifier.size(iconSize), tint = sign.onMark)
            } else {
                // The square does not grow with the text, so the letter does not either.
                val size = with(LocalDensity.current) { 38.dp.toSp() }
                Text(
                    letter, color = sign.onMark, maxLines = 1, softWrap = false,
                    style = type.headlineMedium.copy(fontSize = size, lineHeight = size),
                )
            }
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(
                title, color = page.onHead, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = type.headlineMedium.copy(fontSize = 26.sp, lineHeight = 30.sp),
            )
            Text(detail, color = page.quietOnHead, style = type.bodySmall)
        }
        if (hasPen) {
            Icon(painterResource(R.drawable.ic_profile_pen), null, Modifier.size(24.dp), tint = page.quietOnHead)
        }
    }
}

/** The own name. Without a squad server it cannot be changed, because nobody would see it. */
@Composable
internal fun NameRow(name: String, canRename: Boolean, onRename: () -> Unit) {
    val hasName = name.isNotBlank()
    val label = stringResource(if (hasName) R.string.profile_change_name else R.string.profile_add_name)
    HeadRow(
        if (hasName) name else stringResource(R.string.profile_your_name),
        stringResource(
            when {
                !canRename -> R.string.profile_no_squads
                hasName -> R.string.profile_squad_sees_name
                else -> R.string.profile_tap_to_add_name
            },
        ),
        if (canRename) {
            Modifier.clickable(
                interactionSource = null, indication = null, onClickLabel = label, role = Role.Button,
                onClick = onRename,
            )
        } else {
            Modifier.semantics(mergeDescendants = true) { }
        },
        letter = firstLetter(name), hasPen = canRename,
    )
}

/** The distance of all treks together. [meters] is null until it is known. */
@Composable
internal fun AllDistance(meters: Double?, modifier: Modifier = Modifier) {
    val page = LocalPageColors.current
    val together = modifier.fillMaxWidth().semantics(mergeDescendants = true) { }
    val figure: @Composable (Modifier) -> Unit = {
        Figure(
            meters?.let(::kilometersText), it, color = page.onHead,
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 54.sp, lineHeight = 58.sp),
        )
    }
    val words: @Composable (Modifier) -> Unit = {
        Text(
            stringResource(R.string.profile_in_all_treks), it, page.quietOnHead,
            style = MaterialTheme.typography.labelMedium,
        )
    }
    if (isLargeText()) {
        Column(together) {
            figure(Modifier)
            words(Modifier.padding(bottom = Space.xs))
        }
    } else {
        Row(together, Arrangement.spacedBy(Space.m)) {
            // The box takes the room and not the number, so that the number begins where words begin in every language.
            Box(Modifier.weight(1f).alignByBaseline()) { figure(Modifier) }
            words(Modifier.alignByBaseline())
        }
    }
}
