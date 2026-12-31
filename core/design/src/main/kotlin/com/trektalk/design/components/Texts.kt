package com.trektalk.design.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.R
import com.trektalk.design.theme.*
import kotlinx.coroutines.delay

/** The arrow at the end of a row that opens something. */
@Composable
fun Chevron(size: Dp = 24.dp, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(size), color)

/** A screen without content yet: what will be here, and the one thing to do about it. */
@Composable
fun EmptyState(
    text: String, @DrawableRes icon: Int, modifier: Modifier = Modifier, action: @Composable () -> Unit = {},
) = Box(modifier.fillMaxSize(), Alignment.Center) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).widthIn(max = MaxWidth.text).padding(Space.xl),
        Arrangement.spacedBy(Space.l), Alignment.CenterHorizontally,
    ) {
        // Shaped like the key that will fill this screen.
        Box(
            Modifier.size(width = 112.dp, height = 88.dp).background(LocalDeckColors.current.ground, PointedShape),
            Alignment.Center,
        ) { Icon(painterResource(icon), null, Modifier.size(40.dp), tint = LocalDeckColors.current.content) }
        Text(text, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        action()
    }
}

/** Says that something is loading, but only if it takes long enough to be noticed. */
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    var isSlow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(400)
        isSlow = true
    }
    Box(modifier.fillMaxSize().padding(Space.xl), Alignment.Center) {
        if (isSlow) Text(stringResource(R.string.loading), color = LocalContentColor.current)
    }
}

/** The words of a page without content yet, below the drawing of its [land]. */
@Composable
fun EmptyWords(
    land: EmptyLand, title: String, text: String, modifier: Modifier = Modifier,
    action: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier.widthIn(max = MaxWidth.text).padding(Space.xl), horizontalAlignment = Alignment.CenterHorizontally,
) {
    val type = MaterialTheme.typography
    EmptyRidges(land, Modifier.widthIn(max = 300.dp))
    MainText(title, Modifier.padding(top = Space.xl).semantics { heading() }, type.titleLarge, TextAlign.Center)
    QuietText(
        text, Modifier.padding(top = Space.s, bottom = Space.xl).widthIn(max = 320.dp), type.bodyLarge,
        TextAlign.Center,
    )
    action()
}

/** A name, and a [figure] at the end of its line. With large text the figure stands below the name. */
@Composable
fun NameAndFigure(name: String, figure: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    val type = MaterialTheme.typography
    val title = @Composable { place: Modifier ->
        MainText(name, place.semantics { heading() }, type.titleMedium, maxLines = maxLines)
    }
    val end = @Composable { place: Modifier -> QuietText(figure, place, type.labelMedium, maxLines = maxLines) }
    if (isTextLarge()) {
        Column(modifier) {
            title(Modifier)
            end(Modifier)
        }
    } else {
        Row(modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m)) {
            title(Modifier.weight(1f).alignByBaseline())
            end(Modifier.alignByBaseline())
        }
    }
}
