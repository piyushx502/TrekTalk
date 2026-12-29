package com.trektalk.squad.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.CardSign
import com.trektalk.design.components.EmptyLand
import com.trektalk.design.components.EmptyRidges
import com.trektalk.design.components.SquadTile
import com.trektalk.design.components.hasRoomForRidges
import com.trektalk.design.components.plain
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.presentation.chat.FoundMessages
import com.trektalk.shared.presentation.chat.key
import com.trektalk.squad.R

/** Looks like the field that it opens. */
@Composable
internal fun SearchPill(onSearch: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().clickable(null, indication = null, role = Role.Button, onClick = onSearch)
        .background(LocalPageColors.current.card, CircleShape).heightIn(min = TouchSize.least)
        .padding(horizontal = 18.dp, vertical = 6.dp),
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    val quiet = LocalPageColors.current.quiet
    Icon(painterResource(R.drawable.ic_chat_search), null, Modifier.size(24.dp), tint = quiet)
    Text(stringResource(R.string.chat_search), color = quiet, style = MaterialTheme.typography.bodyLarge)
}

@Composable
internal fun SearchField(text: String, onText: (String) -> Unit, wantsFocus: Boolean) {
    val page = LocalPageColors.current
    val label = stringResource(R.string.chat_search)
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { if (wantsFocus) focus.requestFocus() }
    BasicTextField(
        text, onText, Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = label },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = page.content), singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }), cursorBrush = SolidColor(page.content),
    ) { field ->
        Row(
            Modifier.background(page.card, RoundedCornerShape(26.dp)).heightIn(min = 52.dp).padding(start = Space.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (text.isEmpty()) {
                    Text(
                        stringResource(R.string.chat_search_short), color = page.quiet, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                    )
                }
                field()
            }
            if (text.isEmpty()) {
                Spacer(Modifier.width(Space.l))
            } else {
                CardSign(DesignR.drawable.ic_close, stringResource(R.string.chat_search_clear), { onText("") })
            }
        }
    }
}

/** The messages with the words, the newest first. The last ones stay while somebody types on. */
@Composable
internal fun FoundList(
    typed: String, found: FoundMessages?, squads: List<SquadSummary>, now: () -> Long, list: LazyListState,
    onOpen: (ChatHit, LayoutCoordinates?) -> Unit, isHidden: (ChatHit) -> Boolean = { false },
) = LazyColumn(
    Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = Space.l),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    if (typed.isBlank() || found == null) {
        plain("hint") { FoundText(if (typed.isBlank()) stringResource(R.string.chat_search_hint) else "") }
        return@LazyColumn
    }
    // One whose squad was just left cannot be opened.
    val hits = found.hits.filter { hit -> squads.any { it.roomId == hit.roomId } }
    plain("count") {
        FoundText(
            if (hits.isEmpty()) {
                stringResource(R.string.chat_found_nothing)
            } else {
                pluralStringResource(R.plurals.chat_found, hits.size, hits.size)
            },
        )
    }
    if (hits.isEmpty()) {
        item("nothing") {
            if (hasRoomForRidges()) {
                EmptyRidges(EmptyLand.Searched, Modifier.padding(Space.xl).widthIn(max = 300.dp))
            }
        }
    }
    items(hits, { "${it.roomId} ${it.message.id.key()}" }, { "hit" }) { hit ->
        val place = remember { Ref<LayoutCoordinates>() }
        val squad = squads.first { it.roomId == hit.roomId }
        HitCard(
            hit, squad, found.words, now,
            Modifier.widthIn(max = MaxWidth.list).padding(start = Space.l, end = Space.l, bottom = 10.dp)
                .onPlaced { place.value = it }.graphicsLayer { alpha = if (isHidden(hit)) 0f else 1f }
                .clickable(
                    null, indication = null, onClickLabel = stringResource(R.string.squad_open_chat),
                    role = Role.Button, onClick = { onOpen(hit, place.value) },
                ),
        )
    }
}

@Composable
private fun FoundText(text: String) = Text(
    text, Modifier.padding(vertical = Space.xs).semantics { liveRegion = LiveRegionMode.Polite },
    LocalPageColors.current.quiet, style = MaterialTheme.typography.labelMedium,
)

internal val HitRadius = 26.dp

@Composable
internal fun HitCard(
    hit: ChatHit, squad: SquadSummary, words: String, now: () -> Long, modifier: Modifier = Modifier,
) = Row(
    modifier.fillMaxWidth().background(LocalPageColors.current.card, RoundedCornerShape(HitRadius)).padding(Space.m),
    Arrangement.spacedBy(14.dp),
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val name = squad.name()
    SquadTile(name, squad.look.color, squad.look.picture?.bytes, size = 56.dp, radius = 17.dp)
    Column(Modifier.weight(1f)) {
        Text(
            name, color = page.content, maxLines = if (isTextLarge()) 2 else 1, overflow = TextOverflow.Ellipsis,
            style = type.titleSmall,
        )
        val time = shortTimeText(hit.message.time, now())
        Text(
            stringResource(R.string.chat_person_and_time, hit.message.person.shownName(), time), color = page.quiet,
            style = type.bodySmall,
        )
        Text(
            markWords(hit.message.body.shortText(), words, page.content), Modifier.padding(top = Space.xs), page.quiet,
            maxLines = 3, overflow = TextOverflow.Ellipsis, style = type.bodyMedium,
        )
    }
}

/** So much of a long message may stand before the first word that was found. */
private const val BEFORE_WORD = 60
private const val KEPT_BEFORE = 24

/** The found [words] are bold, and the first of them is never too far back to be seen. */
internal fun markWords(text: String, words: String, color: Color): AnnotatedString {
    val each = words.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val at = each.map { text.indexOf(it, ignoreCase = true) }.filter { it >= 0 }.minOrNull() ?: 0
    val from = if (at > BEFORE_WORD) text.indexOf(' ', at - KEPT_BEFORE).takeIf { it in 0..<at } ?: at else 0
    val shown = if (from > 0) "…" + text.substring(from).trimStart() else text
    return buildAnnotatedString {
        append(shown)
        for (word in each) {
            var next = shown.indexOf(word, ignoreCase = true)
            while (next >= 0) {
                addStyle(SpanStyle(color, fontWeight = FontWeight.Bold), next, next + word.length)
                next = shown.indexOf(word, next + word.length, ignoreCase = true)
            }
        }
    }
}
