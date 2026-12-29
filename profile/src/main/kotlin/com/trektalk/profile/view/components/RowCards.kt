package com.trektalk.profile.view.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.EmptyLand
import com.trektalk.design.components.EmptyRidges
import com.trektalk.design.components.PageRow
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.hasRoomForRidges
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.profile.R
import com.trektalk.profile.view.screens.ProfileWays
import com.trektalk.shared.data.settings.Appearance
import com.trektalk.shared.data.settings.PhotoLoading
import com.trektalk.shared.domain.sos.TextAbility
import com.trektalk.shared.domain.trek.TrackingMode

/** Stands in the place of the totals, the months and the records before the first trek. */
@Composable
internal fun NoTreksCard(onStart: () -> Unit, hasDrawing: Boolean = false) = Column(Modifier.padding(Space.xs)) {
    val page = LocalPageColors.current
    if (hasDrawing && hasRoomForRidges()) {
        EmptyRidges(EmptyLand.Untouched, Modifier.fillMaxWidth().padding(bottom = Space.l), 24.dp, ratio = 2f)
    }
    Text(
        stringResource(R.string.profile_empty_title), Modifier.semantics { heading() }, page.content,
        style = MaterialTheme.typography.titleMedium,
    )
    Text(
        stringResource(R.string.profile_empty_text), Modifier.padding(top = Space.s, bottom = Space.l), page.quiet,
        style = MaterialTheme.typography.bodyMedium,
    )
    PillButton(stringResource(R.string.profile_go_to_trek), onStart, Modifier.fillMaxWidth())
}

/**
 * [openPoints] is how much the trek check still asks for. The row about texts leads to the question while they are not
 * allowed, and to Android's settings when they are.
 */
@Composable
internal fun SafetyCard(
    emergencyNumber: String, openPoints: Int, onContact: () -> Unit, onCheck: () -> Unit,
    textAbility: TextAbility = TextAbility.Impossible, onTexts: () -> Unit = {},
    /** The name of the first contact, and how many more there are. */
    name: String = "",
    more: Int = 0,
) = Column {
    CardHead(stringResource(R.string.profile_safety), Modifier.padding(bottom = Space.xs))
    val hasNumber = emergencyNumber.isNotBlank()
    val first = name.ifEmpty { phoneNumberText(emergencyNumber) }
    PageRow(
        R.drawable.ic_profile_phone,
        stringResource(if (more > 0) R.string.profile_contacts_title else R.string.profile_contact_title),
        when {
            !hasNumber -> stringResource(R.string.profile_not_set)
            more > 0 -> stringResource(R.string.profile_contacts_more, first, more)
            else -> first
        },
        onContact, isProblem = !hasNumber,
    )
    if (hasNumber && textAbility != TextAbility.Impossible) {
        val isAllowed = textAbility == TextAbility.Allowed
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
    usualMode: TrackingMode?, appearance: Appearance, photoLoading: PhotoLoading, version: String, onMode: () -> Unit,
    onAppearance: () -> Unit, onPhotos: () -> Unit, ways: ProfileWays,
) = Column {
    PageRow(
        R.drawable.ic_profile_mode, stringResource(R.string.profile_usual_mode),
        stringResource(usualMode.title), onMode,
    )
    PageRow(
        R.drawable.ic_profile_moon, stringResource(R.string.profile_light_or_dark), stringResource(appearance.title),
        onAppearance,
    )
    PageRow(
        R.drawable.ic_profile_photo, stringResource(R.string.profile_photos), stringResource(photoLoading.title),
        onPhotos,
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
        R.drawable.ic_profile_about, stringResource(R.string.profile_about_title),
        stringResource(R.string.profile_version, version),
        ways.onAbout,
    )
}
