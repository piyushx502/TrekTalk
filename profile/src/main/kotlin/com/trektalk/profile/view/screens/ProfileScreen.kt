package com.trektalk.profile.view.screens

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.*
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.profile.view.components.*
import com.trektalk.shared.domain.sos.SosContact
import com.trektalk.shared.domain.sos.TextAbility
import com.trektalk.shared.domain.trek.*
import com.trektalk.shared.presentation.profile.ProfileState
import com.trektalk.shared.presentation.profile.ProfileViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel

/** Where Profile and its pages lead to. */
@Immutable
class ProfileWays(
    val onStart: () -> Unit = {}, val onHistory: () -> Unit = {}, val onTrek: (Long) -> Unit = {},
    val onMaps: () -> Unit = {}, val onCheck: () -> Unit = {}, val onPrivacy: () -> Unit = {},
    val onAbout: () -> Unit = {}, val onStatistics: () -> Unit = {}, val onSettings: () -> Unit = {},
    val onTutorial: () -> Unit = {},
)

/** Whose phone this is. The first of the [contacts] is texted first. */
@Immutable
data class ProfileOwner(
    val name: String = "", val canRename: Boolean = true, val contacts: List<SosContact> = emptyList(),
    val textAbility: TextAbility = TextAbility.Impossible, val textsItself: Boolean = false,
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
    val sos = sosViewModel.state.collectAsStateWithLifecycle()
    val owner by remember(squad, sos) {
        derivedStateOf {
            ProfileOwner(
                squad.value.name, squad.value.isSetUp, sos.value.contacts, sos.value.textAbility,
                sos.value.textsItself,
            )
        }
    }
    val context = LocalContext.current
    val changes = remember(squadViewModel, sosViewModel, viewModel) {
        ProfileChanges(
            squadViewModel::setName, sosViewModel::setContacts,
            onTexts = {
                val isAllowed = sos.value.textAbility == TextAbility.Allowed
                if (isAllowed) context.openAppSettings() else sosViewModel.askToText()
            },
            onPicture = viewModel::setPicture,
        )
    }
    ProfileScreen(state, owner, openPoints, ways, changes)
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

/** [openPoints] is how much the trek check still asks for. */
@Composable
fun ProfileScreen(
    state: ProfileState, owner: ProfileOwner, openPoints: Int, ways: ProfileWays = ProfileWays(),
    changes: ProfileChanges = ProfileChanges(), list: LazyListState = rememberLazyListState(),
) {
    var open by rememberSaveable { mutableStateOf<OpenSheet?>(null) }
    var cropping by rememberSaveable { mutableStateOf<String?>(null) }
    val sources = rememberPictureSources { cropping = it }
    val app = LocalContext.current.applicationContext
    LaunchedEffect(app) { withContext(Dispatchers.IO) { deleteOldCameraPhotos(app) } }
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
                state.totals, owner, state.picture, onRename = { open = OpenSheet.Name }, ways.onHistory,
                onPicture = { open = OpenSheet.Picture },
            )
        }
        if (state.totals?.count == 0) card(list, "empty") { NoTreksCard(ways.onStart) }
        card(list, "safety", padding = RowPadding) {
            SafetyCard(
                owner, openPoints, onContact = { open = OpenSheet.Contact }, ways.onCheck, changes.onTexts,
            )
        }
        // The tiles are cards themselves.
        card(list, "pages", color = null, PaddingValues(0.dp)) { PageTiles(ways.onStatistics, ways.onSettings) }
    }
    val close = { open = null }
    when (open) {
        OpenSheet.Name -> NameSheet(owner.name, changes.onName, close)
        OpenSheet.Contact -> ContactsSheet(owner.contacts, owner.textsItself, changes.onContacts, close)
        OpenSheet.Picture -> PictureSheet(
            state.picture != null, state.isPictureOnlyHere, sources.onGallery, sources.onCamera,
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
    val owner = ProfileOwner("Asha", contacts = listOf(SosContact("98000 00000")))
    ProfileScreen(ProfileState(TrekTotals(23, 222_000_000, sums)), owner, openPoints = 2)
}

@ScreenPreviews
@Composable
private fun EmptyProfilePreview() = TrekTalkTheme {
    ProfileScreen(ProfileState(TrekTotals(0, 0, null)), ProfileOwner(), openPoints = 1)
}
