package com.trektalk.squad.view.components

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.DrawnMap
import com.trektalk.design.components.MapSquare
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.formatAway
import com.trektalk.design.components.mapPicture
import com.trektalk.design.components.openAppSettings
import com.trektalk.design.components.openSettings
import com.trektalk.design.components.placeMark
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.GLIDE_MILLIS
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.domain.chat.FoundPlace
import com.trektalk.shared.domain.chat.PlaceSent
import com.trektalk.squad.R
import kotlin.math.hypot
import kotlinx.coroutines.launch

/** Looks for the place of this phone. */
internal class PlaceSearch(
    /** Null while the phone is looking. */
    val found: PlaceFinder.Result? = null,
    /** Begins, if it is not looking already, and keeps the place new. */
    val look: () -> Unit = {},
    /** Forgets the place that is shown, because it is too old. */
    val lookAgain: () -> Unit = {},
    val stop: () -> Unit = {},
)

private val MapHeight = 190.dp

/** In a lower window there would be no room for the words. */
private val LowMapHeight = 110.dp
private val LowWindow = 600.dp

/** The map shows about a kilometre, or more if the place is not exact. */
private const val METERS_PER_DP = 3.0

@Composable
internal fun MyPlaceSheet(
    news: SquadNews, search: PlaceSearch, drafts: ChatDrafts, sosButton: @Composable (Modifier) -> Unit,
    onSend: suspend (FoundPlace, String, String) -> PlaceSent, onMessage: (String) -> Unit, onClose: () -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val draft = drafts.place
    val wasOld = stringResource(R.string.chat_place_again)
    val notInSquad = stringResource(R.string.chat_not_in_squad)
    // What an earlier sheet sent does not close this one.
    var sending by rememberSaveable { mutableStateOf<String?>(null) }
    var isRefused by rememberSaveable { mutableStateOf(false) }
    val allow = rememberLauncherForActivityResult(RequestMultiplePermissions()) { answers ->
        isRefused = answers.values.none { it }
        if (!isRefused) search.look()
    }
    // Also after the settings of the phone, where everything may have changed.
    LifecycleResumeEffect(Unit) {
        search.look()
        onPauseOrDispose { }
    }
    // Nobody waits for a place while the app is closed.
    LifecycleStartEffect(Unit) {
        onStopOrDispose { if (activity?.isChangingConfigurations != true) search.stop() }
    }
    SquadSheet(
        news,
        {
            search.stop()
            drafts.dropPlace()
            onClose()
        },
        sosButton, head = { PlaceHead(search.found) },
    ) { close ->
        val result = draft.result
        LaunchedEffect(result) {
            if (result == null) return@LaunchedEffect
            draft.result = null
            if (result.id != sending) return@LaunchedEffect
            sending = null
            when (result.what) {
                PlaceSent.Sent -> close {}

                PlaceSent.TooOld -> {
                    // The user looks at the new place first.
                    news.tell(wasOld)
                    search.lookAgain()
                }

                PlaceSent.NotInSquad -> {
                    onMessage(notInSquad)
                    close {}
                }
            }
        }
        val send: () -> Unit = {
            val place = (search.found as? PlaceFinder.Result.Found)?.place
            if (place != null && !draft.isSending) {
                sending = draft.id
                news.clear()
                drafts.sendPlace(place, onSend)
            }
        }
        MyPlaceContent(
            search.found, draft.words, { if (!draft.isSending) draft.words = it }, isRefused, send, search.look,
            onAllow = {
                if (isRefused) {
                    context.openAppSettings()
                } else {
                    allow.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                }
            },
            onSettings = { context.openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
        )
    }
}

@Composable
internal fun PlaceHead(found: PlaceFinder.Result?) {
    val accuracy = (found as? PlaceFinder.Result.Found)?.place?.accuracy
    SheetHead(
        stringResource(R.string.chat_place_send),
        when (found) {
            null, is PlaceFinder.Result.Found -> if (accuracy == null) {
                stringResource(R.string.chat_place_text)
            } else {
                stringResource(R.string.chat_place_exact, formatAway(accuracy.toDouble()))
            }

            else -> null
        },
    )
}

@Composable
internal fun MyPlaceContent(
    found: PlaceFinder.Result?, words: TextFieldValue, onWords: (TextFieldValue) -> Unit, isRefused: Boolean,
    onSend: () -> Unit, onAgain: () -> Unit, onAllow: () -> Unit, onSettings: () -> Unit,
) {
    when (found) {
        null, is PlaceFinder.Result.Found -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WhereIAm((found as? PlaceFinder.Result.Found)?.place)
            MessageField(words, onWords, label = stringResource(R.string.chat_place_words))
            PillButton(
                stringResource(R.string.chat_place_send), onSend, Modifier.fillMaxWidth(), R.drawable.ic_chat_place,
                enabled = found != null,
            )
        }

        PlaceFinder.Result.NotFound -> Problem(
            stringResource(R.string.chat_place_not_found), stringResource(R.string.chat_try_again), onAgain,
        )

        PlaceFinder.Result.NotAllowed -> Problem(
            stringResource(if (isRefused) R.string.chat_place_refused else R.string.chat_place_not_allowed),
            stringResource(if (isRefused) DesignR.string.open_settings else DesignR.string.allow), onAllow,
        )

        PlaceFinder.Result.SwitchedOff -> Problem(
            stringResource(R.string.chat_place_off), stringResource(DesignR.string.open_settings), onSettings,
        )
    }
}

@Composable
private fun Problem(text: String, way: String, onWay: () -> Unit) {
    SheetText(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    PillButton(way, onWay, Modifier.padding(top = Space.l).fillMaxWidth())
}

/** The real map if the phone has it, and otherwise a drawn one. */
@Composable
private fun WhereIAm(place: FoundPlace?) {
    val isLow = LocalWindowInfo.current.containerDpSize.height < LowWindow
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(if (isLow) LowMapHeight else MapHeight).clip(RoundedCornerShape(24.dp))
            .background(LocalPageColors.current.chat.photo),
        Alignment.Center,
    ) {
        val meters = maxOf(METERS_PER_DP, (place?.accuracy ?: 0f) / 60.0)
        val picture = mapPicture(
            place?.let {
                MapSquare(it.latitude, it.longitude, meters, maxWidth.value.toInt(), maxHeight.value.toInt())
            },
        )
        val opened = remember { Animatable(0f) }
        LaunchedEffect(picture != null) {
            if (picture != null) opened.animateTo(1f, Flow.glideFor(GLIDE_MILLIS)) else opened.snapTo(0f)
        }
        Crossfade(place != null, Modifier.fillMaxSize(), Flow.open(), label = "place") { isFound ->
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                when {
                    !isFound -> Text(
                        stringResource(R.string.chat_place_looking),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(Space.m),
                        LocalPageColors.current.quiet, style = MaterialTheme.typography.titleSmall,
                    )

                    picture != null -> Image(
                        picture, null,
                        Modifier.fillMaxSize().opensFromMiddle { opened.value },
                        contentScale = ContentScale.Crop,
                    )

                    else -> DrawnMap(Modifier.fillMaxSize())
                }
                if (isFound && picture != null) {
                    Box(Modifier.fillMaxSize().drawBehind { placeMark(Offset(size.width / 2, size.height / 2)) })
                }
            }
        }
    }
}

/** A circle that grows from the middle until nothing is cut off any more. */
private data class Circle(val part: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = hypot(size.width, size.height) / 2 * part
        return Outline.Generic(Path().apply { addOval(Rect(size.center, radius)) })
    }
}

private fun Modifier.opensFromMiddle(part: () -> Float): Modifier = graphicsLayer {
    val now = part()
    if (now < 1f) {
        shape = Circle(now)
        clip = true
    }
}
