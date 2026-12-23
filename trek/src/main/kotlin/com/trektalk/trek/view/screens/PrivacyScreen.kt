package com.trektalk.trek.view.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.ScreenTitle
import com.trektalk.design.components.SectionTitle
import com.trektalk.design.components.aboveTabs
import com.trektalk.design.components.alongRuler
import com.trektalk.design.components.scrollsVisibly
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.trek.R

/** First what never happens, then who gets what: each stop is one step further away from this phone. */
@Composable
fun PrivacyScreen() {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenTitle(stringResource(R.string.privacy), Modifier.widthIn(max = MaxWidth.text), hasBack = true)
        Column(
            Modifier.weight(1f).scrollsVisibly(MaterialTheme.colorScheme.outline).fillMaxWidth().aboveTabs(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Band { Promises() }
            Column(Modifier.widthIn(max = MaxWidth.text).padding(horizontal = Space.l, vertical = Space.xl)) {
                Stop(R.string.privacy_phone, isFirst = true) {
                    Fact(R.string.privacy_phone_stays, R.string.privacy_phone_text)
                }
                Stop(R.string.privacy_squad) {
                    Fact(R.string.privacy_squad_always)
                    Fact(R.string.privacy_squad_position, R.string.privacy_squad_position_text)
                    Fact(R.string.privacy_squad_voice, R.string.privacy_squad_voice_text)
                }
                Stop(R.string.privacy_server) {
                    Fact(R.string.privacy_server_not, R.string.privacy_server_text)
                    Fact(R.string.privacy_server_sees, R.string.privacy_server_sees_text)
                    Fact(R.string.privacy_server_keeps, R.string.privacy_server_keeps_text)
                }
                Stop(R.string.privacy_map, isLast = true) {
                    Fact(R.string.privacy_map_sees, R.string.privacy_map_text)
                }
            }
            Band {
                Text(
                    stringResource(R.string.privacy_delete), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                Fact(R.string.privacy_delete_app, R.string.privacy_delete_app_text)
                Fact(R.string.privacy_delete_leave, R.string.privacy_delete_leave_text)
                Fact(R.string.privacy_delete_last, R.string.privacy_delete_last_text)
            }
        }
    }
}

/** A part of the page on a ground of its own, from edge to edge. */
@Composable
private fun Band(content: @Composable ColumnScope.() -> Unit) = Box(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh), Alignment.TopCenter,
) {
    Column(
        Modifier.widthIn(max = MaxWidth.text).fillMaxWidth().padding(horizontal = Space.l, vertical = Space.xl),
        Arrangement.spacedBy(Space.l), content = content,
    )
}

@Composable
private fun ColumnScope.Promises() {
    SectionTitle(stringResource(R.string.privacy_never))
    Column {
        for (promise in listOf(
            R.string.privacy_no_account, R.string.privacy_no_ads, R.string.privacy_no_tracking,
            R.string.privacy_no_selling,
        )) {
            Text(stringResource(promise), style = MaterialTheme.typography.headlineMedium)
        }
    }
    Text(stringResource(R.string.privacy_never_text), style = MaterialTheme.typography.bodyLarge)
}

/** Who has something of yours. A line connects the stops, and the first is this phone. */
@Composable
private fun Stop(
    @StringRes title: Int, isFirst: Boolean = false, isLast: Boolean = false, facts: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().drawBehind {
            val mark = 14.dp.toPx()
            val line = Line.strong.toPx()
            // In the middle of the first line of the title, whatever the size of the text is.
            val top = 14.sp.toPx() - mark / 2
            val from = if (isFirst) top else 0f
            val to = if (isLast) top else size.height
            val x = alongRuler((mark - line) / 2, line)
            drawRect(colors.outline, Offset(x, from), Size(line, to - from))
            val color = if (isFirst) colors.tertiary else colors.onSurface
            drawRect(color, Offset(alongRuler(0f, mark), top), Size(mark, mark))
        }.padding(start = Space.xxl, bottom = if (isLast) 0.dp else Space.xxl),
        Arrangement.spacedBy(Space.m),
    ) {
        Text(
            stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
        )
        facts()
    }
}

/** What matters in a few words, and below it the rest. */
@Composable
private fun Fact(@StringRes title: Int, @StringRes text: Int? = null) =
    Column(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(2.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        if (text != null) Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
    }

@ScreenPreviews
@Composable
private fun PrivacyPreview() = TrekTalkTheme { Surface { PrivacyScreen() } }
