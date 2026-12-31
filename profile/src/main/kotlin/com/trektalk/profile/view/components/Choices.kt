package com.trektalk.profile.view.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.profile.R
import com.trektalk.shared.data.settings.Appearance
import com.trektalk.shared.data.settings.PhotoLoading
import com.trektalk.shared.domain.trek.TrackingMode

/** What a choice is called, and what it means. */
internal class ChoiceWords(@StringRes val title: Int, @StringRes val text: Int)

internal val TrackingMode?.words: ChoiceWords
    get() = when (this) {
        TrackingMode.Endurance -> ChoiceWords(R.string.profile_endurance, R.string.profile_endurance_text)
        TrackingMode.Performance -> ChoiceWords(R.string.profile_performance, R.string.profile_performance_text)
        null -> ChoiceWords(R.string.profile_ask, R.string.profile_ask_text)
    }

internal val Appearance.words: ChoiceWords
    get() = when (this) {
        Appearance.LikePhone -> ChoiceWords(R.string.profile_like_phone, R.string.profile_like_phone_text)
        Appearance.Light -> ChoiceWords(R.string.profile_always_light, R.string.profile_always_light_text)
        Appearance.Dark -> ChoiceWords(R.string.profile_always_dark, R.string.profile_always_dark_text)
    }

internal val PhotoLoading.words: ChoiceWords
    get() = when (this) {
        PhotoLoading.Always -> ChoiceWords(R.string.profile_photos_always, R.string.profile_photos_always_text)
        PhotoLoading.OnlyWifi -> ChoiceWords(R.string.profile_photos_wifi, R.string.profile_photos_wifi_text)
        PhotoLoading.AfterTap -> ChoiceWords(R.string.profile_photos_tap, R.string.profile_photos_tap_text)
    }

/** All choices below each other. The mark behind the chosen one glides to the next. */
@Composable
internal fun <T> Choices(all: List<T>, chosen: T, words: (T) -> ChoiceWords, onChoose: (T) -> Unit) {
    val page = LocalPageColors.current
    val mark = rememberFlowMark()
    Column(
        Modifier.padding(vertical = Space.l).fillMaxWidth().background(page.card, RoundedCornerShape(24.dp))
            .padding(6.dp).flowMark(mark, words(chosen).title, page.tile, 18.dp).selectableGroup(),
    ) {
        for (one in all) {
            val place = Modifier.markPlace(mark, words(one).title)
            ChoiceRow(words(one), one == chosen, place) { onChoose(one) }
        }
    }
}

@Composable
private fun ChoiceRow(words: ChoiceWords, isChosen: Boolean, place: Modifier, onChoose: () -> Unit) = Row(
    place.fillMaxWidth().heightIn(min = TouchSize.button)
        .selectable(
            isChosen, interactionSource = null, indication = null, role = Role.RadioButton, onClick = onChoose,
        )
        .padding(horizontal = 14.dp, vertical = Space.m),
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        MainText(stringResource(words.title))
        QuietText(stringResource(words.text))
    }
    // Its room stays, so that the words do not move.
    Icon(
        painterResource(DesignR.drawable.ic_check), null, Modifier.size(24.dp),
        tint = LocalPageColors.current.content.copy(alpha = if (isChosen) 1f else 0f),
    )
}
