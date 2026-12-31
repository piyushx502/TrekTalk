package com.trektalk.sos.view.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.trektalk.design.components.*
import com.trektalk.design.theme.*

// What stands on SOS red. Text and lines are pure white, because anything weaker is hard to read in the sun.

/** Height of a key that must be found at once. */
internal val HugeButton = 112.dp

private val WhiteKey = KeyColors(Color.White, SosEdge, SosEdge)
private val RedKey = KeyColors(SosRed, Color.White, SosEdge, Color.White)

/** White for the one thing to do now, otherwise red with a white border. */
@Composable
internal fun SosKey(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isMain: Boolean = false,
    @DrawableRes icon: Int? = null,
    height: Dp = if (isMain) TouchSize.mainButton else TouchSize.button,
    style: TextStyle = if (isMain) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge,
) {
    val colors = if (isMain) WhiteKey else RedKey
    CompositionLocalProvider(LocalContentColor provides colors.content) {
        Key(onClick, modifier.fillMaxWidth(), MaterialTheme.shapes.medium, colors, KeyDepth.main, height) {
            if (icon != null) {
                Icon(painterResource(icon), null, Modifier.size(if (height >= HugeButton) 40.dp else 28.dp))
            }
            Text(text, Modifier.weight(1f, fill = false), style = style, textAlign = TextAlign.Center)
        }
    }
}

/** From here on, two things rarely fit beside each other. */
internal const val LARGE_TEXT = 1.3f

/** [part] of the text in another size. All of it stays one text, for screen readers and for every language. */
private fun resized(text: String, part: String, size: TextUnit): AnnotatedString = buildAnnotatedString {
    append(text)
    val start = text.indexOf(part)
    if (start >= 0 && part.isNotEmpty()) addStyle(SpanStyle(fontSize = size), start, start + part.length)
}

/** A sentence in which the [name] is by far the largest. A long name gets smaller, so that no word of it is broken. */
@Composable
internal fun NameSentence(text: String, name: String, modifier: Modifier = Modifier) = BoxWithConstraints {
    val type = MaterialTheme.typography
    val measurer = rememberTextMeasurer()
    val widest = name.split(' ').maxOf { measurer.measure(it, type.displayLarge, softWrap = false).size.width }
    val fits = (constraints.maxWidth.toFloat() / widest.coerceAtLeast(1)).coerceAtMost(1f)
    val size = maxOf(type.displayLarge.fontSize.value * fits * 0.98f, type.titleLarge.fontSize.value)
    val rest = type.displaySmall.fontSize
    Text(
        resized(text, name, (size / rest.value).em), modifier,
        // Lines with and without the name need different heights.
        style = type.displayLarge.copy(
            fontSize = rest, lineHeight = TextUnit.Unspecified, lineBreak = LineBreak.Heading,
        ),
    )
}

private val NonDigits = Regex("[^\\d.,:%]+")

/** The digits of "12 min ago" are large and the words are small. Without digits, the words are all there is. */
internal fun largeDigits(text: String): AnnotatedString = buildAnnotatedString {
    if (text.none { it.isDigit() }) {
        withStyle(SpanStyle(fontSize = 0.75.em)) { append(text) }
        return@buildAnnotatedString
    }
    append(text)
    NonDigits.findAll(text).forEach {
        addStyle(SpanStyle(fontSize = 0.55.em), it.range.first, it.range.last + 1)
    }
}

/** From here on, somebody may be somewhere else by now. The map shows the same people in grey. */
internal const val OLD_SECONDS = 10 * 60L

/** One thing that is known: the value first, because it is looked for. An age that [isOld] stands out. */
@Composable
internal fun Fact(value: AnnotatedString, label: String, isOld: Boolean = false) =
    Column(Modifier.semantics(mergeDescendants = true) { }) {
        Text(
            value, if (isOld) Modifier.beware() else Modifier, if (isOld) SosEdge else Color.Unspecified,
            style = MaterialTheme.typography.displaySmall,
        )
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }

/**
 * To be read out to 112, so it is as large as the line allows. The numbers keep their order also where people read from
 * right to left.
 */
@Composable
internal fun PlaceFact(
    coordinates: String, label: String, largest: TextStyle = MaterialTheme.typography.headlineLarge,
) = Column(Modifier.semantics(mergeDescendants = true) { }) {
    Text(
        coordinates, style = largest.copy(textDirection = TextDirection.Ltr), maxLines = 1, softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = largest.fontSize),
    )
    Text(label, style = MaterialTheme.typography.bodyLarge)
}

/** Facts beside each other, or below each other if they are too long. */
@Composable
internal fun FactRow(content: @Composable () -> Unit) = FlowRow(
    Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.xxl), Arrangement.spacedBy(Space.m),
    // So that the labels stand on one line, whatever is above them.
    itemVerticalAlignment = Alignment.Bottom,
) { content() }

/** White with dark text, for what must not be overlooked. It has no edge and square corners, so it is not a key. */
internal fun Modifier.beware(): Modifier = background(Color.White).padding(horizontal = Space.s, vertical = Space.xs)
