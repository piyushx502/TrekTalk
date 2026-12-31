package com.trektalk.trek.view.components

import android.graphics.Typeface
import android.text.Spanned
import android.text.style.StyleSpan
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.MainText
import com.trektalk.design.components.QuietText
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.trek.R
import java.text.NumberFormat

private val Steps = listOf(
    R.string.location_refused_step_settings, R.string.location_refused_step_permissions,
    R.string.location_refused_step_allow, R.string.location_refused_step_precise,
)

/**
 * That the location is not allowed, and how to allow it. Android soon stops asking, and then only its settings help.
 * The first card is short, so that all of it is in sight with very large text too.
 */
@Composable
internal fun LocationRefused(modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(10.dp)) {
    val colors = MaterialTheme.colorScheme
    // Screen readers say it as one piece as soon as the location was refused.
    Card(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).background(colors.errorContainer, RoundedCornerShape(16.dp)), Alignment.Center,
            ) {
                Icon(
                    painterResource(DesignR.drawable.ic_my_location), null, Modifier.size(26.dp),
                    tint = colors.onErrorContainer,
                )
            }
            CardTitle(R.string.location_refused_title)
        }
        QuietText(stringResource(R.string.location_refused_text), style = MaterialTheme.typography.bodyMedium)
    }
    Card {
        CardTitle(R.string.location_refused_help)
        // With large text a step has two lines, so more room must show where the next one begins.
        Column(verticalArrangement = Arrangement.spacedBy(with(LocalDensity.current) { 6.sp.toDp() })) {
            Steps.forEachIndexed { i, step -> Step(i + 1, boldResource(step)) }
        }
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.cardGround(), Arrangement.spacedBy(Space.s), content = content)

/** For all cards on the page that asks for the location. */
@Composable
internal fun Modifier.cardGround(): Modifier =
    fillMaxWidth().background(LocalPageColors.current.card, RoundedCornerShape(28.dp))
        .padding(horizontal = Space.l, vertical = 14.dp)

@Composable
private fun CardTitle(@StringRes text: Int) = MainText(stringResource(text), Modifier.semantics { heading() })

/** The number and the words are one item for a screen reader. */
@Composable
private fun Step(number: Int, text: AnnotatedString) {
    val page = LocalPageColors.current
    val spoken = stringResource(R.string.location_refused_step, number, text.text)
    // The circle grows with its number.
    val side = with(LocalDensity.current) { 24.sp.toDp() }
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(side).background(page.tile, CircleShape), Alignment.Center) {
            MainText(NumberFormat.getIntegerInstance().format(number), style = MaterialTheme.typography.labelSmall)
        }
        Text(
            text, Modifier.weight(1f).heightIn(min = side).wrapContentHeight(), page.content,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** A text whose `<b>` words are bold. The font has a file of its own for that, or Android would only smear it. */
@Composable
private fun boldResource(@StringRes id: Int): AnnotatedString {
    val text = LocalResources.current.getText(id)
    val bold = MaterialTheme.typography.titleSmall.run { SpanStyle(fontWeight = fontWeight, fontFamily = fontFamily) }
    return buildAnnotatedString {
        append(text.toString())
        if (text is Spanned) {
            for (span in text.getSpans(0, text.length, StyleSpan::class.java)) {
                if (span.style == Typeface.BOLD) addStyle(bold, text.getSpanStart(span), text.getSpanEnd(span))
            }
        }
    }
}

private const val TITLE_SIZE = 28f
private val TitleLine = (33 / TITLE_SIZE).em

/** How much larger the title may get. It is large already, and the words below it need the height. */
private val TitleScales = listOf(1.3f, 1.2f, 1.1f, 1f)

/** How the title of the page looks. If it is not [isBeside] SOS, it scrolls with the words. */
internal class TitleLook(val style: TextStyle, val isBeside: Boolean)

/** While the location is refused: the largest title that needs at most two lines in the [room] beside SOS. */
@Composable
internal fun refusedTitle(title: String, room: Dp): TitleLook {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val usual = MaterialTheme.typography.headlineMedium
    val width = with(density) { room.roundToPx() }
    // The sizes count in dp here, because the size of the phone's text is in the scale already.
    val styles = TitleScales.map { minOf(it, density.fontScale.coerceAtLeast(1f)) }.distinct().map {
        usual.copy(fontSize = with(density) { (TITLE_SIZE * it).dp.toSp() }, lineHeight = TitleLine)
    }
    val fitting = styles.find { measurer.fitsTwoLines(title, it, width) }
    return TitleLook(fitting ?: styles.first(), isBeside = fitting != null)
}

/** Whether the [text] needs at most two lines in so many pixels, without breaking a word. */
internal fun TextMeasurer.fitsTwoLines(text: String, style: TextStyle, width: Int): Boolean {
    if (width <= 0) return false
    val result = measure(text, style, constraints = Constraints(maxWidth = width))
    return result.lineCount <= 2 && result.multiParagraph.intrinsics.minIntrinsicWidth <= width
}
