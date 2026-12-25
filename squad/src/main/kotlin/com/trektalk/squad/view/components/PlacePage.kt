package com.trektalk.squad.view.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.PillSign
import com.trektalk.design.components.PlaceMap
import com.trektalk.design.components.formatAway
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.panelWidth
import com.trektalk.design.theme.DrawnMapColors
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.FoundPlace
import com.trektalk.shared.domain.trek.metersBetween
import com.trektalk.shared.presentation.chat.directionTo
import com.trektalk.squad.R
import java.util.Locale

/** From here on, the user should know that the mark is only about right. */
private const val INEXACT_METERS = 50f

/** About two lines. */
private const val MOST_TITLE = 60

/** The map never becomes lower than this because of long words. */
private const val MOST_PANEL = 0.6f

/** Only the place itself. Who sent it, and what they wrote, is nobody else's business. */
internal fun mapIntent(latitude: Double, longitude: Double): Intent {
    val at = String.format(Locale.ROOT, "%.6f,%.6f", latitude, longitude)
    return Intent(Intent.ACTION_VIEW, Uri.parse("geo:$at?q=$at"))
}

private fun Context.hasMapApp(intent: Intent) = intent.resolveActivity(packageManager) != null

/** A place that somebody sent, on our own map. [findPlace] tells where this phone is, if it may know. */
@Composable
internal fun PlacePage(
    message: ChatEntry.Message, now: () -> Long, findPlace: suspend () -> PlaceFinder.Result, onClose: () -> Unit,
) {
    val place = message.body as? ChatBody.Place ?: return
    var own by remember { mutableStateOf<FoundPlace?>(null) }
    LaunchedEffect(message.id) { own = (findPlace() as? PlaceFinder.Result.Found)?.place }
    // Long words stand below, or they would push away who was here and when.
    val isLong = place.text.length > MOST_TITLE
    val title = if (isLong) place.copy(text = "").shortText() else place.shortText()
    OverPage(title) {
        BoxWithConstraints(Modifier.fillMaxSize().background(DrawnMapColors.Land)) {
            val panel = @Composable { modifier: Modifier ->
                PlacePanel(message, place, title, now, own, onClose, modifier)
            }
            val side = panelWidth(maxWidth)
            if (isPanelBeside(maxWidth, maxHeight)) {
                Row(Modifier.fillMaxSize()) {
                    PlaceMap(place.latitude, place.longitude, Modifier.weight(1f).fillMaxHeight())
                    // Its words begin below the SOS button.
                    Box(
                        Modifier.width(side).fillMaxHeight()
                            .background(LocalPageColors.current.ground).padding(top = HeadHeight),
                    ) { panel(Modifier) }
                }
            } else {
                val most = maxHeight * MOST_PANEL
                Column(Modifier.fillMaxSize()) {
                    PlaceMap(place.latitude, place.longitude, Modifier.weight(1f).fillMaxWidth())
                    panel(
                        Modifier.heightIn(max = most).background(
                            LocalPageColors.current.ground, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                        ).padding(top = Space.l),
                    )
                }
            }
        }
        Box(
            Modifier.align(Alignment.TopCenter).widthIn(max = MaxWidth.list).fillMaxWidth()
                .padding(horizontal = Space.l, vertical = Space.xs).height(HeadHeight),
            Alignment.CenterStart,
        ) { PillSign(DesignR.drawable.ic_back, stringResource(R.string.chat_to_chat), onClose) }
    }
}

@Composable
private fun PlacePanel(
    message: ChatEntry.Message, place: ChatBody.Place, title: String, now: () -> Long, own: FoundPlace?,
    onClose: () -> Unit, modifier: Modifier,
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val context = LocalContext.current
    val intent = remember(place) { mapIntent(place.latitude, place.longitude) }
    var hasApp by remember(intent) { mutableStateOf(context.hasMapApp(intent)) }
    Column(
        modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            .padding(horizontal = Space.l).padding(bottom = Space.l),
        Arrangement.spacedBy(Space.l),
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = Space.xs)) {
            Text(title, Modifier.semantics { heading() }, page.content, style = type.titleLarge)
            Column(Modifier.padding(top = Space.xs).semantics(mergeDescendants = true) { }) {
                Text(message.wasHere(now()), color = page.quiet, style = type.bodyMedium)
                if (own != null) Text(own.awayText(place), color = page.quiet, style = type.bodyMedium)
                val inexact = place.accuracy?.takeIf { it >= INEXACT_METERS }
                if (inexact != null) {
                    Text(
                        stringResource(R.string.chat_place_inexact, formatAway(inexact.toDouble())), color = page.quiet,
                        style = type.bodyMedium,
                    )
                }
            }
            if (place.text.length > MOST_TITLE) {
                Text(place.text, Modifier.padding(top = Space.s), page.content, style = type.bodyLarge)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hasApp) {
                PillButton(
                    stringResource(R.string.chat_place_elsewhere),
                    {
                        try {
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                            hasApp = false
                        }
                    },
                    Modifier.fillMaxWidth(), R.drawable.ic_chat_elsewhere,
                )
            }
            PillButton(stringResource(R.string.chat_to_chat), onClose, Modifier.fillMaxWidth(), isQuiet = true)
        }
    }
}

@Composable
private fun ChatEntry.Message.wasHere(now: Long): String {
    // It stands within a sentence here.
    val day = dayText(time, now).let { if (isRecentDay(time, now)) it.replaceFirstChar(Char::lowercase) else it }
    val clock = clockText(time)
    return if (person.isMe) {
        stringResource(R.string.chat_place_you_were_here, day, clock)
    } else {
        stringResource(R.string.chat_place_was_here, person.shownName(), day, clock)
    }
}

private val Ways = listOf(
    R.string.chat_place_away_north, R.string.chat_place_away_north_east, R.string.chat_place_away_east,
    R.string.chat_place_away_south_east, R.string.chat_place_away_south, R.string.chat_place_away_south_west,
    R.string.chat_place_away_west, R.string.chat_place_away_north_west,
)

/** How far, and in which of eight directions. */
@Composable
internal fun FoundPlace.awayText(place: ChatBody.Place): String {
    val meters = metersBetween(latitude, longitude, place.latitude, place.longitude)
    val direction = directionTo(place.latitude, place.longitude)
    return when {
        direction != null -> stringResource(Ways[direction], formatAway(meters))
        meters < NEAR_METERS -> stringResource(R.string.chat_place_near)
        else -> stringResource(R.string.chat_place_away, formatAway(meters))
    }
}

private const val NEAR_METERS = 25.0
