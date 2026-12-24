package com.trektalk.squad.view.screens

import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.EmptyState
import com.trektalk.design.components.aboveTabs
import com.trektalk.design.components.keptDuringSos
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.R
import com.trektalk.squad.view.components.AddContent
import com.trektalk.squad.view.components.AddSheet
import com.trektalk.squad.view.components.CreateContent
import com.trektalk.squad.view.components.DetailsSheet
import com.trektalk.squad.view.components.InviteSheet
import com.trektalk.squad.view.components.JoinContent
import com.trektalk.squad.view.components.NoSquad
import com.trektalk.squad.view.components.SheetHead
import com.trektalk.squad.view.components.SquadHead
import com.trektalk.squad.view.components.SquadList
import com.trektalk.squad.view.components.SquadNews
import com.trektalk.squad.view.components.SquadSheet
import com.trektalk.squad.view.components.VoiceLine
import com.trektalk.squad.view.components.freshColor
import com.trektalk.squad.view.components.rememberSeconds
import com.trektalk.squad.view.components.shareInvite
import com.trektalk.squad.view.components.squadNews

@Composable
internal fun SquadRoute(
    viewModel: SquadViewModel,
    voiceViewModel: VoiceViewModel,
    sosButton: @Composable (Modifier) -> Unit,
    emergencyContact: @Composable (Modifier) -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val message by rememberUpdatedState(onMessage)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val voice by voiceViewModel.state.collectAsStateWithLifecycle()
    var openRoomId by remember { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(viewModel, openRoomId) {
        viewModel.setWatching(true, openRoomId)
        onPauseOrDispose { viewModel.setWatching(false) }
    }
    val actions = remember(viewModel, voiceViewModel, context) {
        actionsOf(
            viewModel, voiceViewModel, squadNews, context::shareInvite, onMessage = { message(it) },
            onDetails = { openRoomId = it },
        )
    }
    SquadScreen(state, voice, actions, sosButton, emergencyContact, squadNews, rememberBattery())
}

/** How full this phone's battery is, as the others see it. Null if it does not say. */
@Composable
private fun rememberBattery(): Int? {
    val context = LocalContext.current
    return remember(context) {
        context.getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 1..100 }
    }
}

@Composable
internal fun SquadScreen(
    state: SquadState,
    voice: VoiceState,
    actions: SquadActions,
    sosButton: @Composable (Modifier) -> Unit,
    emergencyContact: @Composable (Modifier) -> Unit,
    news: SquadNews = remember { SquadNews() },
    ownBattery: Int? = null,
    list: LazyListState = rememberLazyListState(),
) {
    val page = LocalPageColors.current
    if (!state.isSetUp) {
        Box(Modifier.background(page.ground)) {
            EmptyState(stringResource(R.string.squad_not_set_up), DesignR.drawable.ic_squad, Modifier.aboveTabs())
        }
        return
    }
    var adding by rememberSaveable { mutableStateOf<AddSheet?>(null) }
    var details by rememberSaveable { mutableStateOf<String?>(null) }
    val now = rememberSeconds()
    val add: (AddSheet) -> Unit = {
        news.clear()
        // One that could not be shown must not close the sheet for the next squad.
        news.created = null
        adding = it
    }
    val isEmpty = state.squads.isEmpty() && state.waitingNumber == null
    val isOffline = state.squads.run {
        any { it.link == LinkState.NoConnection } && none { it.link == LinkState.Connected }
    }
    CompositionLocalProvider(LocalContentColor provides page.content) {
        Column(
            Modifier.fillMaxSize().background(page.ground).aboveTabs(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SquadHead(isOffline, state.isBusy, if (isEmpty) null else ({ add(AddSheet.Choose) }), sosButton)
            Box(Modifier.weight(1f)) {
                if (!state.isKnown) {
                    // Nothing for a moment, or everybody would be told at every start that they have no squad.
                } else if (isEmpty) {
                    NoSquad(
                        state.isBusy, onCreate = { add(AddSheet.Create) }, onJoin = { add(AddSheet.Join) },
                        emergencyContact,
                    )
                } else {
                    SquadList(state, isOffline, list, now::longValue, actions, emergencyContact) {
                        news.clear()
                        details = it
                    }
                }
            }
            VoiceLine(voice)
        }
    }

    LaunchedEffect(details) { actions.onDetails(details) }
    // Nothing that happens to a squad may take a sheet away from under a finger on its SOS button.
    val sheetState = keptDuringSos(state)
    details?.let { roomId ->
        key(roomId) {
            DetailsSheet(roomId, sheetState, voice.playing, ownBattery, news, actions, now::longValue, sosButton) {
                details = null
            }
        }
    }
    AddSheets(adding, { adding = it }, sheetState, news, actions, sosButton)
    // After the sheet with the name has sunk.
    val created = sheetState.squad(news.created)
    if (created != null && adding == null) {
        InviteSheet(created, news, actions, sosButton) { news.created = null }
    }
}

/** The plus button, and what follows from it. */
@Composable
private fun AddSheets(
    open: AddSheet?, onOpen: (AddSheet?) -> Unit, state: SquadState, news: SquadNews, actions: SquadActions,
    sosButton: @Composable (Modifier) -> Unit,
) {
    val close = { onOpen(null) }
    when (open) {
        AddSheet.Choose -> SquadSheet(
            news, close, head = { SheetHead(stringResource(R.string.squad_another), sosButton) },
        ) { sink ->
            AddContent(
                state.isBusy, onCreate = { sink { onOpen(AddSheet.Create) } },
                onJoin = { sink { onOpen(AddSheet.Join) } },
            )
        }

        AddSheet.Create -> SquadSheet(
            news, close, head = { SheetHead(stringResource(R.string.squad_create), sosButton) },
        ) { sink ->
            LaunchedEffect(news.created) { if (news.created != null) sink {} }
            // A second tap while the sheet sinks would make a second squad.
            val isBusy = state.isBusy || news.created != null
            CreateContent(state.name.isBlank(), freshColor(state.squads), isBusy) { ownName, name, color ->
                if (ownName != null) actions.onName(ownName)
                actions.onCreate(name, color)
            }
        }

        AddSheet.Join -> SquadSheet(
            news, close, head = { SheetHead(stringResource(R.string.squad_join), sosButton) },
        ) { sink ->
            // The question whether to ask lies over everything, so this sheet is no longer needed.
            LaunchedEffect(state.offered) { if (state.offered != null) sink {} }
            val refused = stringResource(R.string.squad_camera_refused)
            JoinContent(actions.onInviteText, onCameraRefused = { actions.onProblem(refused) })
        }

        null -> Unit
    }
}
