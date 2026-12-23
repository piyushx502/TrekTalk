package com.trektalk.trek.view.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Chevron
import com.trektalk.design.components.Deck
import com.trektalk.design.components.InfoRow
import com.trektalk.design.components.Rule
import com.trektalk.design.components.RulerBar
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.ScreenTitle
import com.trektalk.design.components.SecondButton
import com.trektalk.design.components.SectionTitle
import com.trektalk.design.components.aboveTabs
import com.trektalk.design.components.alongRuler
import com.trektalk.design.components.scrollsVisibly
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.trek.R
import com.trektalk.trek.view.components.Check
import com.trektalk.trek.view.components.largeFigure
import com.trektalk.trek.view.components.rememberChecks

@Composable
fun TrekCheckRoute(onPrivacy: () -> Unit) {
    val context = LocalContext.current
    TrekCheckScreen(rememberChecks(), onSettings = context::openSettings, onPrivacy)
}

/** The open points come first and stand on the deck, because they have keys. What is done needs only a glance. */
@Composable
fun TrekCheckScreen(checks: List<Check>, onSettings: (Intent) -> Unit, onPrivacy: () -> Unit) {
    val (ready, open) = checks.partition { it.isReady }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenTitle(stringResource(R.string.trek_check), Modifier.widthIn(max = MaxWidth.text), hasBack = true)
        Column(
            Modifier.weight(1f).scrollsVisibly(MaterialTheme.colorScheme.outline).fillMaxWidth().aboveTabs(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Summary(ready.size, checks.size)
            if (open.isNotEmpty()) {
                Deck(isAtBottom = false) {
                    Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = MaxWidth.text)) {
                        open.forEachIndexed { i, check ->
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = Space.l), color = lineOnDeck())
                            OpenPoint(check, onSettings)
                        }
                    }
                    // Here the deck is not at the bottom of the screen, so it needs an end too.
                    HorizontalDivider(thickness = Line.strong, color = lineOnDeck())
                }
            }
            Column(Modifier.widthIn(max = MaxWidth.text).padding(top = Space.l)) {
                for (check in ready) ReadyPoint(check)
                BeforeYouGo()
                Rule()
                InfoRow(
                    stringResource(R.string.privacy), Modifier.clickable(role = Role.Button, onClick = onPrivacy),
                    trailing = { Chevron() },
                )
            }
        }
    }
}

@Composable
private fun lineOnDeck() = LocalDeckColors.current.line

/** How many points are still open, and a ruler that is full once all are ready. */
@Composable
private fun Summary(ready: Int, all: Int) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    // Moves when a point was just fixed in Android's settings.
    val done by animateFloatAsState(
        ready.toFloat() / all.coerceAtLeast(1), MaterialTheme.motionScheme.slowEffectsSpec(), label = "ready",
    )
    Column(
        Modifier.widthIn(max = MaxWidth.text).fillMaxWidth()
            .padding(start = Space.l, end = Space.l, bottom = Space.l),
        Arrangement.spacedBy(Space.xs),
    ) {
        if (ready == all) {
            Text(stringResource(R.string.check_ready), style = type.displaySmall)
        } else {
            val count = (all - ready).toString()
            Text(
                largeFigure(stringResource(R.string.check_count, all - ready), count, type.displayMedium),
                style = type.titleLarge,
            )
        }
        RulerBar({ done }, all.coerceAtLeast(1), longEvery = 1, colors.onSurface, colors.onSurfaceVariant)
    }
}

/** Something to fix. The key is below the text, because beside it large text would have no room. */
@Composable
private fun OpenPoint(check: Check, onSettings: (Intent) -> Unit) {
    val type = MaterialTheme.typography
    val title = stringResource(check.title)
    val state = stringResource(R.string.check_open)
    Row(Modifier.fillMaxWidth().padding(Space.l), Arrangement.spacedBy(Space.m)) {
        Icon(painterResource(DesignR.drawable.ic_warning), null, tint = MaterialTheme.colorScheme.error)
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.m)) {
            Column(
                Modifier.semantics(mergeDescendants = true) { stateDescription = state },
                Arrangement.spacedBy(Space.xs),
            ) {
                Text(title, style = type.titleLarge)
                Text(stringResource(check.advice), style = type.bodyLarge)
            }
            check.settings?.let { settings ->
                SecondButton(
                    stringResource(DesignR.string.open_settings), onClick = { onSettings(settings) }, isWide = false,
                    description = stringResource(R.string.open_settings_for, title),
                )
            }
        }
    }
}

@Composable
private fun ReadyPoint(check: Check) {
    val state = stringResource(R.string.check_ready)
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { stateDescription = state }
            .padding(horizontal = Space.l, vertical = Space.xs),
        Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
    ) {
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Icon(painterResource(DesignR.drawable.ic_check), null, tint = color)
        Text(stringResource(check.title), color = color, style = MaterialTheme.typography.bodyLarge)
    }
}

/** What the app cannot check by itself. */
@Composable
private fun BeforeYouGo() = Column(Modifier.padding(Space.l), Arrangement.spacedBy(Space.s)) {
    SectionTitle(stringResource(R.string.check_more), Modifier.padding(top = Space.s))
    val color = MaterialTheme.colorScheme.onSurface
    for (text in listOf(R.string.check_more_map, R.string.check_more_squad, R.string.check_more_tell)) {
        Text(
            stringResource(text),
            Modifier.drawBehind {
                val size = Space.s.toPx()
                val x = (Space.xl.toPx() - size) / 2
                drawRect(color, Offset(alongRuler(x, size), 8.sp.toPx()), Size(size, size))
            }.padding(start = Space.xl + Space.m),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

private fun Context.openSettings(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

@ScreenPreviews
@Composable
private fun TrekCheckPreview() = TrekTalkTheme {
    Surface {
        TrekCheckScreen(
            listOf(
                Check(R.string.check_battery_setting, false, R.string.check_battery_setting_advice, Intent()),
                Check(R.string.check_location, true, R.string.check_location_advice, null),
                Check(R.string.check_battery_level, false, R.string.check_battery_level_advice, null),
            ),
            onSettings = {}, onPrivacy = {},
        )
    }
}
