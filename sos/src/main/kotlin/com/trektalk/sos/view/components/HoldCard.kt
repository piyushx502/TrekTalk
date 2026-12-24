package com.trektalk.sos.view.components

import android.view.WindowManager.LayoutParams
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.sos.R

/** From this width on, the seconds stand beside the words. */
private val WideCard = 440.dp
private val WidestCard = 480.dp

private val Side = 20.dp
private val Edge = 22.dp
private val BeforeSeconds = Space.l
private val BeforeBar = 14.dp
private val BarHeight = 14.dp
private val CardShape = RoundedCornerShape(28.dp)

/** It only shows something. The finger stays with the button, whatever lies over the screen. */
private val OnlySeen = PopupProperties(
    flags = LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
    dismissOnBackPress = false,
    dismissOnClickOutside = false,
    excludeFromSystemGesture = false,
)

private class At(private val place: IntOffset) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize,
    ) = place
}

/** Without a trek, this says who gets the SOS and how long is left to let go. The [button] is a place in the window. */
@Composable
internal fun HoldCard(hold: SosHold, progress: () -> Float, button: IntRect) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val words = cardWords(hold)
    val room = cardRoom()
    val place = remember(density, words, room, button) {
        with(density) {
            placeCard(room, button, Space.m.roundToPx(), WidestCard.roundToPx(), fontScale) { width, textScale ->
                words.height(measurer, width, Density(this.density, textScale))
            }
        }
    }
    Popup(remember(place) { At(IntOffset(place.left, place.top)) }, properties = OnlySeen) {
        CompositionLocalProvider(LocalDensity provides Density(density.density, place.textScale)) {
            with(density) {
                CardFace(hold, progress, words, place.width >= WideCard.roundToPx(), Modifier.width(place.width.toDp()))
            }
        }
    }
}

/** The window without the phone's bars, its camera and a small edge. */
@Composable
private fun cardRoom(): IntRect {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val window = LocalWindowInfo.current.containerSize
    val bars = WindowInsets.safeDrawing
    return with(density) {
        val edge = Space.s.roundToPx()
        val side = Space.l.roundToPx()
        IntRect(
            bars.getLeft(this, direction) + side, bars.getTop(this) + edge,
            window.width - bars.getRight(this, direction) - side, window.height - bars.getBottom(this) - edge,
        )
    }
}

/** What the card says, and in which styles. The same words are measured and shown. */
internal data class CardWords(
    val title: String,
    val text: AnnotatedString,
    val secondsLeft: String,
    val squads: String?,
    val titleStyle: TextStyle,
    val textStyle: TextStyle,
    val numberStyle: TextStyle,
    val labelStyle: TextStyle,
    val squadsStyle: TextStyle,
) {
    /** How high the card is at this [width]. */
    fun height(measurer: TextMeasurer, width: Int, density: Density): Int = with(density) {
        fun sizeOf(text: AnnotatedString, style: TextStyle, most: Int, textDensity: Density) = measurer.measure(
            text, style, constraints = Constraints(maxWidth = most.coerceAtLeast(1)), density = textDensity,
        ).size
        val inner = width - 2 * Side.roundToPx()
        val number = sizeOf(AnnotatedString("5"), numberStyle, inner, numberDensity(density))
        val label = sizeOf(AnnotatedString(secondsLeft), labelStyle, inner, density)
        val isWide = width >= WideCard.roundToPx()
        val wordsWidth = if (isWide) inner - Space.xl.roundToPx() - maxOf(number.width, label.width) else inner
        val wordsHeight = sizeOf(AnnotatedString(title), titleStyle, wordsWidth, density).height +
            Space.s.roundToPx() + sizeOf(text, textStyle, wordsWidth, density).height
        val upper = if (isWide) {
            maxOf(wordsHeight, number.height + label.height)
        } else {
            wordsHeight + BeforeSeconds.roundToPx() + maxOf(number.height, label.height)
        }
        val last = squads?.let {
            BeforeBar.roundToPx() + sizeOf(AnnotatedString(it), squadsStyle, inner, density).height
        } ?: 0
        2 * Edge.roundToPx() + upper + BeforeBar.roundToPx() + BarHeight.roundToPx() + last
    }
}

/** The number is very large already, so it does not grow with the text. */
private fun numberDensity(density: Density) = Density(density.density, density.fontScale.coerceAtMost(1f))

@Composable
internal fun cardWords(hold: SosHold): CardWords {
    val squadCount = hold.squadCount
    val type = MaterialTheme.typography
    val who = stringResource(if (squadCount == 1) R.string.your_squad else R.string.all_your_squads)
    val text = stringResource(R.string.keep_holding, who)
    return CardWords(
        title = stringResource(if (hold.isOnTrek) R.string.no_squad_chosen else R.string.not_on_trek),
        text = buildAnnotatedString {
            append(text)
            val start = text.indexOf(who)
            if (start >= 0 && who.isNotEmpty()) {
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, start + who.length)
            }
        },
        secondsLeft = pluralStringResource(R.plurals.seconds_left, 5),
        squads = if (squadCount > 1) stringResource(R.string.squad_count, squadCount) else null,
        titleStyle = type.headlineMedium.copy(fontSize = 26.sp, lineHeight = 32.sp),
        textStyle = type.bodyLarge.copy(fontSize = 18.sp, lineHeight = 25.sp),
        numberStyle = type.displayLarge,
        labelStyle = type.labelLarge,
        squadsStyle = type.bodySmall,
    )
}

/** The card itself. Screen readers say all of it when it appears, and then nothing, so that they do not count aloud. */
@Composable
internal fun CardFace(hold: SosHold, progress: () -> Float, words: CardWords, isWide: Boolean, modifier: Modifier) {
    val page = LocalPageColors.current
    val spoken = "${words.title}. ${words.text}"
    Column(
        modifier.semantics { paneTitle = spoken }.background(page.card, CardShape)
            .border(Line.strong, page.sos, CardShape).padding(horizontal = Side, vertical = Edge),
    ) {
        if (isWide) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.xl)) {
                Column(Modifier.weight(1f)) { WhoGetsIt(words) }
                Column { Seconds(hold, progress, words) }
            }
        } else {
            WhoGetsIt(words)
            Row(Modifier.padding(top = BeforeSeconds), Arrangement.spacedBy(Space.s)) {
                Seconds(hold, progress, words, Modifier.alignByBaseline())
            }
        }
        Box(
            Modifier.padding(top = BeforeBar).fillMaxWidth().height(BarHeight).drawBehind {
                val round = CornerRadius(size.height / 2)
                drawRoundRect(page.sosTrack, cornerRadius = round)
                clipRect(right = size.width * progress().coerceIn(0f, 1f)) {
                    drawRoundRect(page.sos, cornerRadius = round)
                }
            },
        )
        if (words.squads != null) {
            Text(words.squads, Modifier.padding(top = BeforeBar), page.quiet, style = words.squadsStyle)
        }
    }
}

@Composable
private fun WhoGetsIt(words: CardWords) {
    val page = LocalPageColors.current
    Text(words.title, color = page.content, style = words.titleStyle)
    Text(words.text, Modifier.padding(top = Space.s), page.content, style = words.textStyle)
}

@Composable
private fun Seconds(hold: SosHold, progress: () -> Float, words: CardWords, modifier: Modifier = Modifier) {
    val page = LocalPageColors.current
    val newest by rememberUpdatedState(progress)
    val seconds by remember(hold) { derivedStateOf { hold.secondsLeft(newest()) } }
    CompositionLocalProvider(LocalDensity provides numberDensity(LocalDensity.current)) {
        Text("$seconds", modifier, page.sos, style = words.numberStyle)
    }
    Text(pluralStringResource(R.plurals.seconds_left, seconds), modifier, page.content, style = words.labelStyle)
}
