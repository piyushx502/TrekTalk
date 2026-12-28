package com.trektalk.profile.view.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.CardPage
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.card
import com.trektalk.design.components.openAppSettings
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.design.theme.head
import com.trektalk.profile.R
import com.trektalk.profile.view.components.AllDistance
import com.trektalk.profile.view.components.AppCard
import com.trektalk.profile.view.components.AppearanceSheet
import com.trektalk.profile.view.components.ContactsSheet
import com.trektalk.profile.view.components.MapsCard
import com.trektalk.profile.view.components.ModeSheet
import com.trektalk.profile.view.components.NameRow
import com.trektalk.profile.view.components.NameSheet
import com.trektalk.profile.view.components.NoTreksCard
import com.trektalk.profile.view.components.PhotoSheet
import com.trektalk.profile.view.components.RecordsCard
import com.trektalk.profile.view.components.SafetyCard
import com.trektalk.profile.view.components.TotalTiles
import com.trektalk.profile.view.components.YearCard
import com.trektalk.profile.view.components.tiles
import com.trektalk.shared.data.settings.Appearance
import com.trektalk.shared.data.settings.PhotoLoading
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState
import com.trektalk.shared.domain.maps.Place
import com.trektalk.shared.domain.sos.SosContact
import com.trektalk.shared.domain.sos.TextAbility
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.TrekCalendar
import com.trektalk.shared.domain.trek.TrekRecord
import com.trektalk.shared.domain.trek.TrekSums
import com.trektalk.shared.domain.trek.TrekTotals
import com.trektalk.shared.domain.trek.TrekYear
import com.trektalk.shared.presentation.maps.OfflineMapsState
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.profile.ProfileState
import com.trektalk.shared.presentation.profile.ProfileViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import org.koin.compose.viewmodel.koinViewModel

/** Where the page leads to. */
@Immutable
class ProfileWays(
    val onStart: () -> Unit = {}, val onHistory: () -> Unit = {}, val onTrek: (Long) -> Unit = {},
    val onMaps: () -> Unit = {},
    val onCheck: () -> Unit = {}, val onPrivacy: () -> Unit = {}, val onAbout: () -> Unit = {},
)

/** What can be changed on the page. */
@Immutable
class ProfileChanges(
    val onName: (String) -> Unit = {}, val onContacts: (List<SosContact>) -> Unit = {},
    val onMode: (TrackingMode?) -> Unit = {}, val onAppearance: (Appearance) -> Unit = {},
    val onTexts: () -> Unit = {}, val onPhotos: (PhotoLoading) -> Unit = {},
)

@Composable
internal fun ProfileRoute(
    squadViewModel: SquadViewModel, sosViewModel: SosViewModel, offlineMapsViewModel: OfflineMapsViewModel,
    version: String, openPoints: Int, ways: ProfileWays, viewModel: ProfileViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val areas by offlineMapsViewModel.overview.collectAsStateWithLifecycle()
    // The place is only for the small map, and only if there is no area that it could show.
    val needsPlace = areas?.none { it.bounds != null } == true
    val place by produceState<Place?>(null, needsPlace) { if (needsPlace) value = offlineMapsViewModel.place() }
    val maps = OfflineMapsState(areas, position = place)
    // Both of these change all the time for reasons that do not matter here.
    val squad = squadViewModel.state.collectAsStateWithLifecycle()
    val name by remember(squad) { derivedStateOf { squad.value.name } }
    val canRename by remember(squad) { derivedStateOf { squad.value.isSetUp } }
    val sos = sosViewModel.state.collectAsStateWithLifecycle()
    val number by remember(sos) { derivedStateOf { sos.value.emergencyNumber } }
    val textAbility by remember(sos) { derivedStateOf { sos.value.textAbility } }
    val textsItself by remember(sos) { derivedStateOf { sos.value.textsItself } }
    val contacts by remember(sos) { derivedStateOf { sos.value.contacts } }
    val context = LocalContext.current
    val changes = remember(squadViewModel, sosViewModel, viewModel) {
        ProfileChanges(
            squadViewModel::setName, sosViewModel::setContacts, viewModel::setUsualMode,
            viewModel::setAppearance,
            onTexts = {
                if (textAbility == TextAbility.Allowed) context.openAppSettings() else sosViewModel.askToText()
            },
            onPhotos = viewModel::setPhotoLoading,
        )
    }
    ProfileScreen(
        state, name, canRename, number, openPoints, maps, version, ways, changes, textAbility = textAbility,
        textsItself = textsItself, contacts = contacts,
    )
}

private enum class OpenSheet { Name, Contact, Mode, Appearance, Photos }

/** Room around a card with rows, which have a little room of their own. */
private val RowPadding = PaddingValues(start = 14.dp, top = 18.dp, end = 14.dp, bottom = 8.dp)

/** [openPoints] is how much the trek check still asks for. */
@Composable
fun ProfileScreen(
    state: ProfileState, name: String, canRename: Boolean, emergencyNumber: String, openPoints: Int,
    maps: OfflineMapsState, version: String, ways: ProfileWays = ProfileWays(),
    changes: ProfileChanges = ProfileChanges(), list: LazyListState = rememberLazyListState(),
    textAbility: TextAbility = TextAbility.Impossible, textsItself: Boolean = false,
    contacts: List<SosContact> = listOf(SosContact(emergencyNumber)).filter { it.number.isNotBlank() },
) {
    var open by rememberSaveable { mutableStateOf<OpenSheet?>(null) }
    val totals = state.totals
    val hasTreks = totals?.count != 0
    CardPage(stringResource(R.string.profile_title), list = list) {
        card(
            list, "name", { LocalPageColors.current.head },
            PaddingValues(start = 18.dp, top = 18.dp, end = 20.dp, bottom = if (hasTreks) 14.dp else 18.dp),
        ) {
            Column {
                NameRow(name, canRename, onRename = { open = OpenSheet.Name })
                if (hasTreks) AllDistance(totals?.sums?.distanceMeters, Modifier.padding(top = 14.dp))
            }
        }
        if (hasTreks) {
            // The tiles are cards themselves.
            card(list, "totals", color = null, PaddingValues(0.dp)) { TotalTiles(tiles(totals, ways.onHistory)) }
            card(list, "year", padding = PaddingValues(start = 14.dp, top = 18.dp, end = 14.dp, bottom = 12.dp)) {
                YearCard(totals?.sums?.calendar)
            }
            card(list, "records", padding = RowPadding) { RecordsCard(totals?.sums, ways.onTrek) }
        } else {
            card(list, "empty") { NoTreksCard(ways.onStart) }
        }
        card(
            list, "maps", padding = PaddingValues(start = 10.dp, top = 10.dp, end = 10.dp, bottom = 14.dp),
            onClick = ways.onMaps,
        ) { MapsCard(maps) }
        card(list, "safety", padding = RowPadding) {
            SafetyCard(
                emergencyNumber, openPoints, onContact = { open = OpenSheet.Contact }, ways.onCheck, ways.onPrivacy,
                textAbility, changes.onTexts, contacts.firstOrNull()?.name.orEmpty(), contacts.size - 1,
            )
        }
        card(list, "app", padding = RowPadding) {
            AppCard(
                state.usualMode, state.appearance, state.photoLoading, version, onMode = { open = OpenSheet.Mode },
                onAppearance = { open = OpenSheet.Appearance }, onPhotos = { open = OpenSheet.Photos }, ways.onAbout,
            )
        }
    }
    val close = { open = null }
    when (open) {
        OpenSheet.Name -> NameSheet(name, changes.onName, close)
        OpenSheet.Contact -> ContactsSheet(contacts, textsItself, changes.onContacts, close)
        OpenSheet.Mode -> ModeSheet(state.usualMode, changes.onMode, close)
        OpenSheet.Appearance -> AppearanceSheet(state.appearance, changes.onAppearance, close)
        OpenSheet.Photos -> PhotoSheet(state.photoLoading, changes.onPhotos, close)
        null -> Unit
    }
}

@ScreenPreviews
@Composable
private fun ProfilePreview() = TrekTalkTheme {
    val day = TrekRecord(18_400.0, 1_791_700_000_000, trekId = 1)
    val year = TrekYear(2026, List(12) { month -> List(30) { month * 7 % 12 * 97.0 } })
    val calendar = TrekCalendar(listOf(year), month = 11, day = 24)
    val sums = TrekSums(214_300.0, 8_420.0, day, day.copy(value = 1_140.0), day.copy(value = 2_875.0), calendar)
    val area = Area(1, "Triund", AreaState.Downloading, percent = 46, bytes = 17_000_000)
    ProfileScreen(
        ProfileState(TrekTotals(23, 222_000_000, sums)), "Asha", canRename = true, "98000 00000", openPoints = 2,
        OfflineMapsState(listOf(area)), "0.8.0",
    )
}

@ScreenPreviews
@Composable
private fun EmptyProfilePreview() = TrekTalkTheme {
    ProfileScreen(
        ProfileState(TrekTotals(0, 0, null)), "", canRename = true, "", openPoints = 1, OfflineMapsState(emptyList()),
        "0.8.0",
    )
}
