package com.trektalk.profile.view.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.Space
import com.trektalk.profile.R
import com.trektalk.profile.view.screens.ProfileOwner
import com.trektalk.profile.view.screens.ProfileWays
import com.trektalk.shared.domain.sos.TextAbility
import com.trektalk.shared.presentation.profile.ProfileState

/** Stands in the place of the totals, the months and the records before the first trek. */
@Composable
internal fun NoTreksCard(onStart: () -> Unit, hasDrawing: Boolean = false) = Column(Modifier.padding(Space.xs)) {
    val type = MaterialTheme.typography
    if (hasDrawing && hasRoomForRidges()) {
        EmptyRidges(EmptyLand.Untouched, Modifier.fillMaxWidth().padding(bottom = Space.l), 24.dp, ratio = 2f)
    }
    MainText(stringResource(R.string.profile_empty_title), Modifier.semantics { heading() }, type.titleMedium)
    QuietText(
        stringResource(R.string.profile_empty_text), Modifier.padding(top = Space.s, bottom = Space.l),
        type.bodyMedium,
    )
    PillButton(stringResource(R.string.profile_go_to_trek), onStart, Modifier.fillMaxWidth())
}

/**
 * [openPoints] is how much the trek check still asks for. The row about texts leads to the question while they are not
 * allowed, and to Android's settings when they are.
 */
@Composable
internal fun SafetyCard(
    owner: ProfileOwner, openPoints: Int, onContact: () -> Unit, onCheck: () -> Unit, onTexts: () -> Unit,
) = Column {
    CardHead(stringResource(R.string.profile_safety), Modifier.padding(bottom = Space.xs))
    val first = owner.contacts.firstOrNull()?.shownName
    val more = owner.contacts.size - 1
    PageRow(
        R.drawable.ic_profile_phone,
        stringResource(if (more > 0) R.string.profile_contacts_title else R.string.profile_contact_title),
        when {
            first == null -> stringResource(R.string.profile_not_set)
            more > 0 -> stringResource(R.string.profile_contacts_more, first, more)
            else -> first
        },
        onContact, isProblem = first == null,
    )
    if (first != null && owner.textAbility != TextAbility.Impossible) {
        val isAllowed = owner.textAbility == TextAbility.Allowed
        PageRow(
            DesignR.drawable.ic_sms, stringResource(R.string.profile_sos_text),
            stringResource(if (isAllowed) R.string.profile_sos_text_itself else R.string.profile_sos_text_by_hand),
            onTexts, isProblem = !isAllowed,
        )
    }
    PageRow(
        R.drawable.ic_profile_list, stringResource(R.string.profile_trek_check),
        if (openPoints > 0) {
            pluralStringResource(R.plurals.profile_check_points, openPoints, openPoints)
        } else {
            stringResource(R.string.profile_check_ready)
        },
        onCheck, isProblem = openPoints > 0,
    )
}

/** Everything that is seldom changed. [ways] leads to the pages behind it. */
@Composable
internal fun SettingsCard(
    state: ProfileState, version: String, onMode: () -> Unit, onAppearance: () -> Unit, onPhotos: () -> Unit,
    ways: ProfileWays,
) = Column {
    PageRow(
        R.drawable.ic_profile_mode, stringResource(R.string.profile_usual_mode),
        stringResource(state.usualMode.words.title), onMode,
    )
    PageRow(
        R.drawable.ic_profile_moon, stringResource(R.string.profile_light_or_dark),
        stringResource(state.appearance.words.title), onAppearance,
    )
    PageRow(
        R.drawable.ic_profile_photo, stringResource(R.string.profile_photos),
        stringResource(state.photoLoading.words.title), onPhotos,
    )
    // The test is on the Trek check page.
    PageRow(
        DesignR.drawable.ic_call, stringResource(R.string.profile_ring),
        stringResource(R.string.profile_ring_text), ways.onCheck,
    )
    PageRow(
        R.drawable.ic_profile_lock, stringResource(R.string.profile_privacy),
        stringResource(R.string.profile_privacy_text), ways.onPrivacy,
    )
    PageRow(
        R.drawable.ic_profile_trek, stringResource(R.string.profile_tutorial),
        stringResource(R.string.profile_tutorial_text), ways.onTutorial,
    )
    PageRow(
        R.drawable.ic_profile_about, stringResource(R.string.profile_about_title),
        stringResource(R.string.profile_version, version), ways.onAbout,
    )
}
