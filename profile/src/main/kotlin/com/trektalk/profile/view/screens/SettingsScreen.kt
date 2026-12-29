package com.trektalk.profile.view.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.CardPage
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.card
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.profile.R
import com.trektalk.profile.view.components.AppearanceSheet
import com.trektalk.profile.view.components.MapsCard
import com.trektalk.profile.view.components.ModeSheet
import com.trektalk.profile.view.components.PhotoSheet
import com.trektalk.profile.view.components.SettingsCard
import com.trektalk.shared.data.settings.Appearance
import com.trektalk.shared.data.settings.PhotoLoading
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState
import com.trektalk.shared.domain.maps.Place
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.presentation.maps.OfflineMapsState
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.profile.ProfileState
import com.trektalk.shared.presentation.profile.ProfileViewModel

/** What can be changed on the page Settings. */
@Immutable
class SettingsChanges(
    val onMode: (TrackingMode?) -> Unit = {}, val onAppearance: (Appearance) -> Unit = {},
    val onPhotos: (PhotoLoading) -> Unit = {},
)

@Composable
internal fun SettingsRoute(
    viewModel: ProfileViewModel, offlineMapsViewModel: OfflineMapsViewModel, version: String, ways: ProfileWays,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val areas by offlineMapsViewModel.overview.collectAsStateWithLifecycle()
    // The place is only for the small map, and only if there is no area that it could show.
    val needsPlace = areas?.none { it.bounds != null } == true
    val place by produceState<Place?>(null, needsPlace) { if (needsPlace) value = offlineMapsViewModel.place() }
    val maps = OfflineMapsState(areas, position = place)
    val changes = remember(viewModel) {
        SettingsChanges(viewModel::setUsualMode, viewModel::setAppearance, viewModel::setPhotoLoading)
    }
    SettingsScreen(state, maps, version, ways, changes)
}

private enum class SettingsSheet { Mode, Appearance, Photos }

@Composable
fun SettingsScreen(
    state: ProfileState, maps: OfflineMapsState, version: String, ways: ProfileWays = ProfileWays(),
    changes: SettingsChanges = SettingsChanges(), list: LazyListState = rememberLazyListState(),
) {
    var open by rememberSaveable { mutableStateOf<SettingsSheet?>(null) }
    CardPage(stringResource(R.string.profile_settings), hasBack = true, list = list) {
        card(
            list, "maps", padding = PaddingValues(start = 10.dp, top = 10.dp, end = 10.dp, bottom = 14.dp),
            onClick = ways.onMaps,
        ) { MapsCard(maps) }
        card(list, "settings", padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
            SettingsCard(
                state.usualMode, state.appearance, state.photoLoading, version,
                onMode = { open = SettingsSheet.Mode }, onAppearance = { open = SettingsSheet.Appearance },
                onPhotos = { open = SettingsSheet.Photos }, ways,
            )
        }
    }
    val close = { open = null }
    when (open) {
        SettingsSheet.Mode -> ModeSheet(state.usualMode, changes.onMode, close)
        SettingsSheet.Appearance -> AppearanceSheet(state.appearance, changes.onAppearance, close)
        SettingsSheet.Photos -> PhotoSheet(state.photoLoading, changes.onPhotos, close)
        null -> Unit
    }
}

@ScreenPreviews
@Composable
private fun SettingsPreview() = TrekTalkTheme {
    val area = Area(1, "Triund", AreaState.Downloading, percent = 46, bytes = 17_000_000)
    SettingsScreen(ProfileState(), OfflineMapsState(listOf(area)), "0.8.0")
}
