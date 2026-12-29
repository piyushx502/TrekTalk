package com.trektalk.design.components

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.R
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space

/** The corners of a card, and the room below it. */
private val Radius = 28.dp
private val Gap = 10.dp

/** The name of a page in the new look. With [hasBack] an arrow does the same as the phone's own way back. */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier, hasBack: Boolean = false) {
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Row(
        modifier.fillMaxWidth().padding(horizontal = Space.l).padding(top = if (hasBack) Space.s else Space.m),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        if (hasBack) PillSign(R.drawable.ic_back, stringResource(R.string.back), onClick = { back?.onBackPressed() })
        Text(
            text, Modifier.weight(1f).semantics { heading() }, LocalPageColors.current.content,
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}

/**
 * A page of cards in the new look. The title stands still. The cards fold below it and above the tabs, or above what
 * is [below] them, such as a button that always stays in sight. A page without a [title] begins with its own drawing.
 */
@Composable
fun CardPage(
    title: String?, modifier: Modifier = Modifier, hasBack: Boolean = false,
    list: LazyListState = rememberLazyListState(), below: (@Composable () -> Unit)? = null,
    cards: LazyListScope.() -> Unit,
) {
    val page = LocalPageColors.current
    CompositionLocalProvider(LocalContentColor provides page.content) {
        Column(
            modifier.fillMaxSize().background(page.ground).aboveTabs(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (title != null) {
                PageTitle(title, Modifier.widthIn(max = MaxWidth.list).padding(bottom = Space.s), hasBack)
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(), list, horizontalAlignment = Alignment.CenterHorizontally,
                content = cards,
            )
            if (below != null) {
                Box(
                    Modifier.widthIn(max = MaxWidth.list).fillMaxWidth()
                        .padding(horizontal = Space.l, vertical = Space.s),
                ) { below() }
            }
        }
    }
}

/**
 * A card of a [CardPage]. [color] is null for something that has no ground of its own. Its content stays where the
 * list has put it and fades at the line, because a large card would otherwise move under the finger. One that can come
 * and go [glides], and the others make way for it.
 */
fun LazyListScope.card(
    list: LazyListState, key: String, color: (@Composable () -> Color)? = { LocalPageColors.current.card },
    padding: PaddingValues = PaddingValues(Space.l), onClick: (() -> Unit)? = null, clickLabel: String? = null,
    glides: Boolean = false, content: @Composable BoxScope.() -> Unit,
) = item(key, contentType = "card") {
    val gap = with(LocalDensity.current) { Gap.toPx() }
    FoldingCard(
        { list.layoutInfo.foldAt(key, gap, topLine = 0f) }, color?.invoke() ?: Color.Transparent,
        (if (glides) flowItem() else Modifier).widthIn(max = MaxWidth.list).fillMaxWidth()
            .padding(start = Space.l, end = Space.l, bottom = Gap),
        padding, Radius, onClick, clickLabel, content,
    )
}

/** Words between the cards, which do not fold. */
fun LazyListScope.plain(
    key: String, glides: Boolean = false, content: @Composable BoxScope.() -> Unit,
) = item(key, contentType = "plain") {
    Box(
        (if (glides) flowItem() else Modifier).widthIn(max = MaxWidth.list).fillMaxWidth()
            .padding(start = Space.l + Space.xs, end = Space.l + Space.xs, bottom = Gap),
        content = content,
    )
}

/** [fold] is read only while drawing, so scrolling stays smooth. */
@Composable
private fun FoldingCard(
    fold: () -> Fold?, color: Color, modifier: Modifier, padding: PaddingValues, radius: Dp, onClick: (() -> Unit)?,
    clickLabel: String?, content: @Composable BoxScope.() -> Unit,
) = Box(
    modifier.graphicsLayer {
        val now = fold() ?: Fold(0f, 0f, size.height)
        val inset = size.width * (1 - now.width) / 2
        alpha = now.alpha
        shape = Cutout(
            Rect(inset, now.top, size.width - inset, now.top + now.height), minOf(radius.toPx(), now.height / 2),
        )
        clip = true
    }.drawBehind { drawRect(color) }.then(
        if (onClick == null) {
            Modifier
        } else {
            Modifier.clickable(
                interactionSource = null,
                indication = null,
                enabled = fold()?.canBeTouched != false,
                onClickLabel = clickLabel,
                role = Role.Button,
                onClick = onClick,
            )
        },
    ),
) {
    Box(
        Modifier.fillMaxWidth().graphicsLayer { alpha = (fold() ?: Fold(0f, 0f, size.height)).contentAlpha }
            .padding(padding).heightIn(min = Space.l),
        content = content,
    )
}
