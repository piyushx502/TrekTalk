package com.trektalk.squad.view.components.list

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.zxing.client.android.Intents
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R
import com.trektalk.squad.view.components.*
import com.trektalk.squad.view.components.details.InviteContent
import com.trektalk.squad.view.components.details.InviteHead
import com.trektalk.squad.view.screens.SquadActions

/** The steps of the one sheet behind the plus button. After a squad was made, it shows the code of that squad. */
internal enum class AddStep { Choose, Create, Join, Invite }

/** The sheet behind the plus button. Its height flows while its words change. [open] is null if it is closed. */
@Composable
internal fun AddSheet(
    open: AddStep?, onOpen: (AddStep?) -> Unit, state: SquadState, news: SquadNews, actions: SquadActions,
    sosButton: @Composable (Modifier) -> Unit,
) {
    val created = state.squad(news.created)
    val step = if (created != null) AddStep.Invite else open ?: return
    val close = {
        onOpen(null)
        if (step == AddStep.Invite) news.created = null
    }
    SquadSheet(news, close, sosButton, head = { FlowSwap(step) { AddHead(it, created) } }) { sink ->
        FlowSwap(step) { shown ->
            // While one step goes, the next one is already there. Then only that one may do something.
            val isGone = shown != step
            Staying(isGone) {
                Column(Modifier.fillMaxWidth()) {
                    when (shown) {
                        AddStep.Choose -> AddContent(
                            state.isBusy, onCreate = { if (!isGone) onOpen(AddStep.Create) },
                            onJoin = { if (!isGone) onOpen(AddStep.Join) },
                        )

                        AddStep.Create -> CreateStep(state, news, isGone, actions)
                        AddStep.Join -> JoinStep(state, actions, onOffered = { sink {} })

                        AddStep.Invite ->
                            if (created != null) InviteContent(created.invite, actions.onShareInvite) { sink {} }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddHead(step: AddStep, created: SquadSummary?) = when (step) {
    AddStep.Choose -> SheetHead(stringResource(R.string.squad_another))
    AddStep.Create -> SheetHead(stringResource(R.string.squad_create))
    AddStep.Join -> SheetHead(stringResource(R.string.squad_join))
    AddStep.Invite -> InviteHead(created?.name().orEmpty())
}

@Composable
private fun CreateStep(state: SquadState, news: SquadNews, isGone: Boolean, actions: SquadActions) {
    // A second tap before the code is there would make a second squad.
    val isBusy = state.isBusy || news.created != null
    CreateContent(state.name.isBlank(), freshColor(state.squads), isBusy) { ownName, name, color ->
        if (isGone) return@CreateContent
        if (ownName != null) actions.onName(ownName)
        actions.onCreate(name, color)
    }
}

/** The question whether to ask lies over everything, so this sheet goes [onOffered]. */
@Composable
private fun JoinStep(state: SquadState, actions: SquadActions, onOffered: () -> Unit) {
    LaunchedEffect(state.offered) { if (state.offered != null) onOffered() }
    val refused = stringResource(R.string.squad_camera_refused)
    JoinContent(actions.onInviteText, onCameraRefused = { actions.onProblem(refused) })
}

@Composable
internal fun AddContent(isBusy: Boolean, onCreate: () -> Unit, onJoin: () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WayRow(
            DesignR.drawable.ic_squad, stringResource(R.string.squad_create),
            stringResource(R.string.squad_create_text), isBusy, onCreate,
        )
        WayRow(
            R.drawable.ic_squad_code, stringResource(R.string.squad_join), stringResource(R.string.squad_join_text),
            isBusy, onJoin,
        )
    }

@Composable
private fun WayRow(@DrawableRes icon: Int, title: String, text: String, isBusy: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().tappable(enabled = !isBusy, onTap = onClick)
        .background(LocalPageColors.current.card, RoundedCornerShape(28.dp)).padding(14.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    SignTile(icon)
    Column(Modifier.weight(1f)) {
        MainText(title, style = MaterialTheme.typography.titleMedium)
        QuietText(text, style = MaterialTheme.typography.bodyMedium)
    }
    Chevron(24.dp, LocalPageColors.current.quiet)
}

/** Much longer than a message with an invite. */
private const val MAX_INVITE_INPUT = 4096

/** A scanned or pasted text goes to [onInviteText]. If there is no invite in it, the sheet stays and says so. */
@Composable
internal fun JoinContent(onInviteText: (String) -> Unit, onCameraRefused: () -> Unit) {
    var pasted by rememberSaveable { mutableStateOf("") }
    val scanPrompt = stringResource(R.string.squad_scan_prompt)
    val scan = rememberLauncherForActivityResult(ScanContract()) { result ->
        when {
            result.contents != null -> onInviteText(result.contents)
            result.originalIntent?.hasExtra(Intents.Scan.MISSING_CAMERA_PERMISSION) == true -> onCameraRefused()
        }
    }
    PillButton(
        stringResource(R.string.squad_scan),
        {
            scan.launch(
                ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt(scanPrompt)
                    .setBeepEnabled(false).setOrientationLocked(false),
            )
        },
        Modifier.fillMaxWidth(), R.drawable.ic_squad_code,
    )
    PageField(
        pasted, { pasted = it.take(MAX_INVITE_INPUT) }, stringResource(R.string.squad_paste),
        Modifier.padding(vertical = Space.l),
    )
    PillButton(
        stringResource(R.string.squad_next), { onInviteText(pasted) }, Modifier.fillMaxWidth(), isQuiet = true,
        enabled = pasted.isNotBlank(),
    )
}
