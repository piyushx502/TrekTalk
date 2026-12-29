package com.trektalk.trek.view.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.CardPage
import com.trektalk.design.components.FlowSwap
import com.trektalk.design.components.PillBar
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.RidgedHead
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.card
import com.trektalk.design.components.flowIn
import com.trektalk.design.components.openSettings
import com.trektalk.design.theme.LocalBarColors
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.design.theme.head
import com.trektalk.design.theme.onHead
import com.trektalk.design.theme.quietOnHead
import com.trektalk.shared.data.push.PushState
import com.trektalk.shared.presentation.push.PushViewModel
import com.trektalk.shared.presentation.push.TestAlarm
import com.trektalk.trek.R
import com.trektalk.trek.view.components.Check
import com.trektalk.trek.view.components.TestAlarmCard
import com.trektalk.trek.view.components.canTest
import com.trektalk.trek.view.components.largeFigure
import com.trektalk.trek.view.components.needsAutostart
import com.trektalk.trek.view.components.rememberChecks

@Composable
fun TrekCheckRoute(viewModel: PushViewModel) {
    val context = LocalContext.current
    val push by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.look() }
    TrekCheckScreen(
        rememberChecks(push.push), onSettings = context::openSettings, onAsk = viewModel::ask,
        test = push.test.takeIf { push.push.canTest }, onTest = viewModel::sendTestAlarm,
        hasAutostart = needsAutostart && push.push != PushState.NoSquad,
    )
}

private val CardPadding = PaddingValues(18.dp)

/**
 * Each open point has a card of its own, because something has to be done. What is ready needs only a glance. [test]
 * is null if this phone cannot get a test alarm.
 */
@Composable
fun TrekCheckScreen(
    checks: List<Check>, onSettings: (Intent) -> Unit, list: LazyListState = rememberLazyListState(),
    onAsk: () -> Unit = {}, test: TestAlarm? = null, onTest: () -> Unit = {}, hasAutostart: Boolean = false,
) {
    val (ready, open) = checks.partition { it.isReady }
    CardPage(stringResource(R.string.trek_check), hasBack = true, list = list) {
        card(list, "summary", { LocalPageColors.current.head }, PaddingValues(0.dp)) {
            RidgedHead { Summary(ready.size, checks.size) }
        }
        for (check in open) {
            card(list, "open ${check.title}", padding = CardPadding, glides = true) {
                OpenPoint(check, onSettings, onAsk)
            }
        }
        if (ready.isNotEmpty()) card(list, "ready", padding = CardPadding, glides = true) { ReadyPoints(ready) }
        if (test != null) card(list, "test", padding = CardPadding, glides = true) { TestAlarmCard(test, onTest) }
        card(list, "before", padding = CardPadding, glides = true) { BeforeYouGo(hasAutostart) }
    }
}

/** How many points are ready. The bar moves when one was just fixed in Android's settings. */
@Composable
private fun Summary(ready: Int, all: Int) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val isDone = ready == all
    Column(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(Space.xs)) {
        FlowSwap(ready) { count ->
            if (count == all) {
                Text(stringResource(R.string.check_all_ready), color = page.onHead, style = type.displaySmall)
            } else {
                val words = stringResource(R.string.check_count, count, all)
                val figure = largeFigure(words, count.toString(), type.displayMedium)
                Text(figure, color = page.onHead, style = type.titleLarge)
            }
        }
        Text(
            stringResource(if (isDone) R.string.check_all_ready_text else R.string.check_some_open_text),
            color = page.quietOnHead, style = type.bodyLarge,
        )
        PillBar(
            ready.toFloat() / all.coerceAtLeast(1), Modifier.padding(top = Space.m),
            color = LocalBarColors.current.mark, track = page.onHead.copy(alpha = 0.2f),
        )
    }
}

/** Something to fix. The button is below the text, because beside it large text would have no room. */
@Composable
private fun OpenPoint(check: Check, onSettings: (Intent) -> Unit, onAsk: () -> Unit) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val title = stringResource(check.title)
    val state = stringResource(R.string.check_open)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.semantics(mergeDescendants = true) { stateDescription = state }, Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                painterResource(DesignR.drawable.ic_warning), null, Modifier.size(26.dp),
                tint = MaterialTheme.colorScheme.error,
            )
            Column(Modifier.weight(1f), Arrangement.spacedBy(Space.xs)) {
                Text(title, color = page.content, style = type.titleMedium)
                Text(stringResource(check.advice), color = page.quiet, style = type.bodyLarge)
            }
        }
        if (check.isQuestion) PillButton(stringResource(DesignR.string.allow), onAsk, Modifier.fillMaxWidth())
        check.settings?.let { settings ->
            PillButton(
                stringResource(DesignR.string.open_settings), { onSettings(settings) }, Modifier.fillMaxWidth(),
                description = stringResource(R.string.open_settings_for, title),
            )
        }
    }
}

@Composable
private fun CardTitle(text: String) = Text(
    text, Modifier.semantics { heading() }, LocalPageColors.current.content,
    style = MaterialTheme.typography.titleMedium,
)

@Composable
private fun ReadyPoints(checks: List<Check>) = Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
    val sign = LocalBarColors.current
    val state = stringResource(R.string.check_ready)
    CardTitle(state)
    // A point that becomes ready while the page is open opens its room.
    val before = remember { checks.map { it.title }.toSet() }
    for (check in checks) {
        key(check.title) {
            val shown = remember { MutableTransitionState(check.title in before).apply { targetState = true } }
            AnimatedVisibility(shown, enter = flowIn()) {
                Row(
                    Modifier.fillMaxWidth().semantics(mergeDescendants = true) { stateDescription = state },
                    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(26.dp).background(sign.mark, CircleShape), Alignment.Center) {
                        Icon(painterResource(DesignR.drawable.ic_check), null, Modifier.size(18.dp), sign.onMark)
                    }
                    Text(
                        stringResource(check.title), color = LocalPageColors.current.content,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

/** What the app cannot check by itself. */
@Composable
private fun BeforeYouGo(hasAutostart: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
    val page = LocalPageColors.current
    CardTitle(stringResource(R.string.check_more))
    for ((icon, text) in listOfNotNull(
        (R.drawable.ic_trek_phone to R.string.check_more_autostart).takeIf { hasAutostart },
        R.drawable.ic_trek_map to R.string.check_more_map, R.drawable.ic_trek_squad to R.string.check_more_squad,
        R.drawable.ic_trek_phone to R.string.check_more_tell,
    )) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(painterResource(icon), null, Modifier.size(26.dp), tint = page.content)
            Text(stringResource(text), color = page.quiet, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@ScreenPreviews
@Composable
private fun TrekCheckPreview() = TrekTalkTheme {
    TrekCheckScreen(
        listOf(
            Check(R.string.check_battery_setting, false, R.string.check_battery_setting_advice, Intent()),
            Check(R.string.check_location, true, R.string.check_location_advice, null),
            Check(R.string.check_battery_level, false, R.string.check_battery_level_advice, null),
        ),
        onSettings = {},
    )
}
