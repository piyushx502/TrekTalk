package com.trektalk.design.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.R
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize

/** A problem on a page of the new look: amber, always with a triangle. The red is only for an SOS. */
@Composable
fun ProblemLine(text: String, modifier: Modifier = Modifier) =
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        val color = MaterialTheme.colorScheme.error
        Icon(painterResource(R.drawable.ic_warning), null, Modifier.size(16.dp), tint = color)
        Text(text, color = color, style = MaterialTheme.typography.labelMedium)
    }

/** One line of a card that leads on: a sign, a name, and how it stands now. */
@Composable
fun PageRow(
    @DrawableRes icon: Int, title: String, detail: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    isProblem: Boolean = false,
) {
    val page = LocalPageColors.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.xs, vertical = Space.s),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(26.dp), tint = page.content)
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(title, color = page.content, style = MaterialTheme.typography.titleSmall)
            if (isProblem) {
                ProblemLine(detail)
            } else {
                Text(detail, color = page.quiet, style = MaterialTheme.typography.bodySmall)
            }
        }
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(20.dp), tint = page.quiet)
    }
}

/**
 * How far something is. It glides to its new value. Say the number in words beside it, because this has none. On a dark
 * green card it needs another [color] and [track].
 */
@Composable
fun PillBar(
    part: Float, modifier: Modifier = Modifier, isMoving: Boolean = true,
    color: Color = LocalPageColors.current.run { if (isMoving) key else bar },
    track: Color = LocalPageColors.current.tile,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val progress = animateFloatAsState(part, ProgressIndicatorDefaults.ProgressAnimationSpec, label = "progress")
    Box(
        modifier.fillMaxWidth().height(8.dp).drawBehind {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = round)
            val width = size.width * progress.value.coerceIn(0f, 1f)
            val left = if (isRtl) size.width - width else 0f
            drawRoundRect(color, Offset(left, 0f), Size(width, size.height), round)
        },
    )
}

/** A field with its name above it. [problem] says why the text cannot be used, and takes the place of the [hint]. */
@Composable
fun PageField(
    text: String, onText: (String) -> Unit, label: String, modifier: Modifier = Modifier, hint: String? = null,
    problem: String? = null, keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default, style: TextStyle = MaterialTheme.typography.titleMedium,
) {
    val page = LocalPageColors.current
    Column(modifier) {
        Text(
            label, Modifier.padding(start = Space.xs, end = Space.xs, bottom = 6.dp), page.quiet,
            style = MaterialTheme.typography.labelMedium,
        )
        BasicTextField(
            text, onText, Modifier.fillMaxWidth().semantics { contentDescription = label },
            textStyle = style.copy(color = page.content),
            keyboardOptions = keyboard, keyboardActions = actions, singleLine = true,
            cursorBrush = SolidColor(page.content),
        ) { field ->
            val shape = RoundedCornerShape(20.dp)
            Box(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).background(page.card, shape)
                    .border(2.dp, page.content, shape).padding(horizontal = 18.dp, vertical = Space.m),
                Alignment.CenterStart,
            ) { field() }
        }
        val below = Modifier.padding(start = Space.xs, end = Space.xs, top = 10.dp)
        when {
            problem != null -> ProblemLine(problem, below.semantics { liveRegion = LiveRegionMode.Polite })
            hint != null -> Text(hint, below, page.quiet, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A sign inside a card that can be touched. It has no ground, because the card is one already. */
@Composable
fun CardSign(@DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Box(
    modifier.size(TouchSize.least).semantics { contentDescription = description }
        .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick),
    Alignment.Center,
) { Icon(painterResource(icon), null, Modifier.size(24.dp), tint = LocalPageColors.current.quiet) }
