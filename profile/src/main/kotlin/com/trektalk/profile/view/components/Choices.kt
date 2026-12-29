package com.trektalk.profile.view.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.FlowMark
import com.trektalk.design.components.flowMark
import com.trektalk.design.components.markPlace
import com.trektalk.design.components.rememberFlowMark
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.profile.R
import com.trektalk.shared.data.settings.Appearance
import com.trektalk.shared.data.settings.PhotoLoading
import com.trektalk.shared.domain.trek.TrackingMode

@get:StringRes
internal val TrackingMode?.title: Int
    get() = when (this) {
        TrackingMode.Endurance -> R.string.profile_endurance
        TrackingMode.Performance -> R.string.profile_performance
        null -> R.string.profile_ask
    }

@get:StringRes
private val TrackingMode?.text: Int
    get() = when (this) {
        TrackingMode.Endurance -> R.string.profile_endurance_text
        TrackingMode.Performance -> R.string.profile_performance_text
        null -> R.string.profile_ask_text
    }

@get:StringRes
internal val Appearance.title: Int
    get() = when (this) {
        Appearance.LikePhone -> R.string.profile_like_phone
        Appearance.Light -> R.string.profile_always_light
        Appearance.Dark -> R.string.profile_always_dark
    }

@get:StringRes
private val Appearance.text: Int
    get() = when (this) {
        Appearance.LikePhone -> R.string.profile_like_phone_text
        Appearance.Light -> R.string.profile_always_light_text
        Appearance.Dark -> R.string.profile_always_dark_text
    }

@get:StringRes
internal val PhotoLoading.title: Int
    get() = when (this) {
        PhotoLoading.Always -> R.string.profile_photos_always
        PhotoLoading.OnlyWifi -> R.string.profile_photos_wifi
        PhotoLoading.AfterTap -> R.string.profile_photos_tap
    }

@get:StringRes
private val PhotoLoading.text: Int
    get() = when (this) {
        PhotoLoading.Always -> R.string.profile_photos_always_text
        PhotoLoading.OnlyWifi -> R.string.profile_photos_wifi_text
        PhotoLoading.AfterTap -> R.string.profile_photos_tap_text
    }

@Composable
internal fun ModeChoices(chosen: TrackingMode?, onChoose: (TrackingMode?) -> Unit) = ChoiceArea(chosen.title) { mark ->
    for (mode in TrackingMode.entries + null) {
        val place = Modifier.markPlace(mark, mode.title)
        ChoiceRow(stringResource(mode.title), stringResource(mode.text), mode == chosen, place) { onChoose(mode) }
    }
}

@Composable
internal fun AppearanceChoices(chosen: Appearance, onChoose: (Appearance) -> Unit) = ChoiceArea(chosen.title) { mark ->
    for (appearance in Appearance.entries) {
        val place = Modifier.markPlace(mark, appearance.title)
        ChoiceRow(stringResource(appearance.title), stringResource(appearance.text), appearance == chosen, place) {
            onChoose(appearance)
        }
    }
}

@Composable
internal fun PhotoChoices(chosen: PhotoLoading, onChoose: (PhotoLoading) -> Unit) = ChoiceArea(chosen.title) { mark ->
    for (loading in PhotoLoading.entries) {
        val place = Modifier.markPlace(mark, loading.title)
        ChoiceRow(stringResource(loading.title), stringResource(loading.text), loading == chosen, place) {
            onChoose(loading)
        }
    }
}

@Composable
private fun ChoiceArea(chosen: Int, rows: @Composable (FlowMark) -> Unit) {
    val page = LocalPageColors.current
    val mark = rememberFlowMark()
    Column(
        Modifier.padding(vertical = Space.l).fillMaxWidth().background(page.card, RoundedCornerShape(24.dp))
            .padding(6.dp).flowMark(mark, chosen, page.tile, 18.dp).selectableGroup(),
    ) { rows(mark) }
}

@Composable
private fun ChoiceRow(title: String, text: String, isChosen: Boolean, place: Modifier, onChoose: () -> Unit) {
    val page = LocalPageColors.current
    Row(
        place.fillMaxWidth().heightIn(min = TouchSize.button)
            .selectable(
                isChosen, interactionSource = null, indication = null, role = Role.RadioButton, onClick = onChoose,
            )
            .padding(horizontal = 14.dp, vertical = Space.m),
        Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(title, color = page.content, style = MaterialTheme.typography.titleSmall)
            Text(text, color = page.quiet, style = MaterialTheme.typography.bodySmall)
        }
        // Its room stays, so that the words do not move.
        Icon(
            painterResource(DesignR.drawable.ic_check), null, Modifier.size(24.dp),
            tint = page.content.copy(alpha = if (isChosen) 1f else 0f),
        )
    }
}
