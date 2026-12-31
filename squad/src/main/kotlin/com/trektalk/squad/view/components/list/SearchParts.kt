package com.trektalk.squad.view.components.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.presentation.chat.FoundMessages
import com.trektalk.shared.presentation.chat.key
import com.trektalk.squad.R
import com.trektalk.squad.view.components.chat.*
import com.trektalk.squad.view.components.name
import com.trektalk.squad.view.components.tappable

/** Looks like the field that it opens. */
@Composable
internal fun SearchPill(onSearch: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().tappable(onTap = onSearch)
        .background(LocalPageColors.current.card, CircleShape).heightIn(min = TouchSize.least)
        .padding(horizontal = 18.dp, vertical = 6.dp),
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    Icon(painterResource(R.drawable.ic_chat_search), null, Modifier.size(24.dp), LocalPageColors.current.quiet)
    QuietText(stringResource(R.string.chat_search), style = MaterialTheme.typography.bodyLarge)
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
                    QuietText(
                        stringResource(R.string.chat_search_short), style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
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
    typed: String, found: FoundMessages?, squads: List<SquadSummary>, now: () -> Long,
    onOpen: (ChatHit, LayoutCoordinates?) -> Unit, isHidden: (ChatHit) -> Boolean,
) = LazyColumn(
    Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.l),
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
                .tappable(stringResource(R.string.squad_open_chat)) { onOpen(hit, place.value) },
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
    val name = squad.name()
    SquadTile(name, squad.look.color, squad.look.picture?.bytes, size = 56.dp, radius = 17.dp)
    Column(Modifier.weight(1f)) {
        MainText(name, maxLines = if (isTextLarge()) 2 else 1, overflow = TextOverflow.Ellipsis)
        val time = shortTimeText(hit.message.time, now())
        QuietText(stringResource(R.string.chat_person_and_time, hit.message.person.shownName(), time))
        Text(
            markWords(hit.message.body.shortText(), words, page.content), Modifier.padding(top = Space.xs), page.quiet,
            maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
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
