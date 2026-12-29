package com.trektalk.profile.view.screens

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.CardPage
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.card
import com.trektalk.design.components.openAppSettings
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.profile.view.components.ContactsSheet
import com.trektalk.profile.view.components.NameSheet
import com.trektalk.profile.view.components.NoTreksCard
import com.trektalk.profile.view.components.PageTiles
import com.trektalk.profile.view.components.PictureCrop
import com.trektalk.profile.view.components.PictureSheet
import com.trektalk.profile.view.components.SafetyCard
import com.trektalk.profile.view.components.TrailTop
import com.trektalk.profile.view.components.rememberPictureSources
import com.trektalk.shared.domain.sos.SosContact
import com.trektalk.shared.domain.sos.TextAbility
import com.trektalk.shared.domain.trek.TrekCalendar
import com.trektalk.shared.domain.trek.TrekRecord
import com.trektalk.shared.domain.trek.TrekSums
import com.trektalk.shared.domain.trek.TrekTotals
import com.trektalk.shared.presentation.profile.ProfileViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import java.io.File
import org.koin.compose.viewmodel.koinViewModel

/** Where Profile and its pages lead to. */
@Immutable
class ProfileWays(
    val onStart: () -> Unit = {}, val onHistory: () -> Unit = {}, val onTrek: (Long) -> Unit = {},
    val onMaps: () -> Unit = {}, val onCheck: () -> Unit = {}, val onPrivacy: () -> Unit = {},
    val onAbout: () -> Unit = {}, val onStatistics: () -> Unit = {}, val onSettings: () -> Unit = {},
)

/** What can be changed on the page. */
@Immutable
class ProfileChanges(
    val onName: (String) -> Unit = {}, val onContacts: (List<SosContact>) -> Unit = {}, val onTexts: () -> Unit = {},
    /** Null removes it. */
    val onPicture: (ByteArray?) -> Unit = {},
)

@Composable
internal fun ProfileRoute(
    squadViewModel: SquadViewModel, sosViewModel: SosViewModel, openPoints: Int, ways: ProfileWays,
    viewModel: ProfileViewModel = keptProfileViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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
            squadViewModel::setName, sosViewModel::setContacts,
            onTexts = {
                if (textAbility == TextAbility.Allowed) context.openAppSettings() else sosViewModel.askToText()
            },
            onPicture = viewModel::setPicture,
        )
    }
    ProfileScreen(
        state.totals, name, canRename, number, openPoints, ways, changes, textAbility = textAbility,
        textsItself = textsItself, contacts = contacts, picture = state.picture,
        isPictureOnlyHere = state.isPictureOnlyHere,
    )
}

/**
 * Kept for as long as the app is open, not only while Profile is. Every visit would otherwise show dashes first and
 * then fill in the numbers, so that the page seems to open more than once.
 */
@Composable
internal fun keptProfileViewModel(): ProfileViewModel =
    koinViewModel(viewModelStoreOwner = LocalActivity.current as ComponentActivity)

private enum class OpenSheet { Name, Contact, Picture }

/** Room around a card with rows, which have a little room of their own. */
internal val RowPadding = PaddingValues(start = 14.dp, top = 18.dp, end = 14.dp, bottom = 8.dp)

/** [openPoints] is how much the trek check still asks for. [totals] is null until the treks are loaded. */
@Composable
fun ProfileScreen(
    totals: TrekTotals?, name: String, canRename: Boolean, emergencyNumber: String, openPoints: Int,
    ways: ProfileWays = ProfileWays(), changes: ProfileChanges = ProfileChanges(),
    list: LazyListState = rememberLazyListState(),
    textAbility: TextAbility = TextAbility.Impossible, textsItself: Boolean = false,
    contacts: List<SosContact> = listOf(SosContact(emergencyNumber)).filter { it.number.isNotBlank() },
    picture: ByteArray? = null, isPictureOnlyHere: Boolean = false,
) {
    var open by rememberSaveable { mutableStateOf<OpenSheet?>(null) }
    val hasTreks = totals?.count != 0
    var cropping by rememberSaveable { mutableStateOf<String?>(null) }
    val sources = rememberPictureSources { cropping = it }
    val address = cropping
    if (address != null) {
        val done = {
            deleteCameraPhoto(address)
            cropping = null
        }
        PictureCrop(
            address,
            onUse = {
                changes.onPicture(it)
                done()
            },
            onOther = {
                open = OpenSheet.Picture
                done()
            },
            onClose = done,
        )
        return
    }
    CardPage(title = null, list = list) {
        item("top", contentType = "top") {
            TrailTop(
                name, canRename, onRename = { open = OpenSheet.Name }, totals, hasTreks, ways.onHistory, picture,
                onPicture = { open = OpenSheet.Picture },
            )
        }
        if (!hasTreks) card(list, "empty") { NoTreksCard(ways.onStart) }
        card(list, "safety", padding = RowPadding) {
            SafetyCard(
                emergencyNumber, openPoints, onContact = { open = OpenSheet.Contact }, ways.onCheck,
                textAbility, changes.onTexts, contacts.firstOrNull()?.name.orEmpty(), contacts.size - 1,
            )
        }
        // The tiles are cards themselves.
        card(list, "pages", color = null, PaddingValues(0.dp)) { PageTiles(ways.onStatistics, ways.onSettings) }
    }
    val close = { open = null }
    when (open) {
        OpenSheet.Name -> NameSheet(name, changes.onName, close)
        OpenSheet.Contact -> ContactsSheet(contacts, textsItself, changes.onContacts, close)
        OpenSheet.Picture -> PictureSheet(
            picture != null, isPictureOnlyHere, sources.onGallery, sources.onCamera,
            onRemove = { changes.onPicture(null) }, close,
        )

        null -> Unit
    }
}

/** The camera wrote into a file of the app. A photo from the gallery is not touched. */
private fun deleteCameraPhoto(address: String) {
    Uri.parse(address).takeIf { it.scheme == "file" }?.path?.let { File(it).delete() }
}

@ScreenPreviews
@Composable
private fun ProfilePreview() = TrekTalkTheme {
    val day = TrekRecord(18_400.0, 1_791_700_000_000, trekId = 1)
    val sums = TrekSums(214_300.0, 8_420.0, day, day, day, TrekCalendar(emptyList(), month = 11, day = 24))
    ProfileScreen(TrekTotals(23, 222_000_000, sums), "Asha", canRename = true, "98000 00000", openPoints = 2)
}

@ScreenPreviews
@Composable
private fun EmptyProfilePreview() = TrekTalkTheme {
    ProfileScreen(TrekTotals(0, 0, null), "", canRename = true, "", openPoints = 1)
}
