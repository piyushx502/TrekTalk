package com.trektalk.squad.view.screens

import android.os.BatteryManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.presentation.chat.*
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.R
import com.trektalk.squad.view.components.*
import com.trektalk.squad.view.components.chat.*
import com.trektalk.squad.view.components.details.shareInvite
import com.trektalk.squad.view.components.list.*
import com.trektalk.squad.view.components.photos.savePhotosViewModel
import com.trektalk.squad.view.components.talk.VoiceLine
import com.trektalk.squad.view.navigation.SquadChat
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun SquadRoute(
    viewModel: SquadViewModel, voiceViewModel: VoiceViewModel, sosButton: @Composable (Modifier) -> Unit,
    onMessage: (String) -> Unit, card: ChatCard, onOpen: (SquadChat) -> Unit, glidesIn: () -> Boolean,
    listViewModel: ChatListViewModel = koinViewModel(), photosViewModel: SavePhotosViewModel = savePhotosViewModel(),
) {
    val context = LocalContext.current
    val message by rememberUpdatedState(onMessage)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val voice by voiceViewModel.state.collectAsStateWithLifecycle()
    val chats by listViewModel.state.collectAsStateWithLifecycle()
    val left by photosViewModel.leftChats.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.setWatching(true, null)
        onPauseOrDispose { viewModel.setWatching(false) }
    }
    val actions = remember(viewModel, listViewModel, context) {
        actionsOf(
            viewModel, squadNews, context::shareInvite, onMessage = { message(it) }, onSearch = listViewModel::search,
        )
    }
    val now = rememberSeconds()
    SquadScreen(
        state, voice, chats, actions, sosButton,
        onOpen = { roomId, hit, from ->
            val chat = SquadChat(roomId, hit?.message?.id?.key())
            if (from != null) card.open(chat, from, viewModel, listViewModel, roomId, hit, now::longValue)
            onOpen(chat)
        },
        squadNews, card = card.place, left = left.orEmpty(), glidesIn = glidesIn,
    )
}

private fun ChatCard.open(
    chat: SquadChat, from: Rect, viewModel: SquadViewModel, listViewModel: ChatListViewModel, roomId: String,
    hit: ChatHit?, now: () -> Long,
) {
    val words = listViewModel.state.value.found?.words.orEmpty()
    open(
        chat, from, if (hit == null) 0.dp else HitRadius,
        ground = {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val page = LocalPageColors.current
            when {
                hit != null -> page.card
                state.trekSquad?.roomId == roomId -> page.chat.row
                else -> page.ground
            }
        },
    ) {
        val state by viewModel.state.collectAsStateWithLifecycle()
        val chats by listViewModel.state.collectAsStateWithLifecycle()
        val squad = state.squad(roomId) ?: return@open
        if (hit != null) {
            HitCard(hit, squad, words, now)
        } else {
            SquadRow(squad, chats.previews[roomId], state.trekSquad?.roomId == roomId, state.isOffline, now)
        }
    }
}

/**
 * How full this phone's battery is, as the others see it. Null if it does not say. It is read again when [detailsOf]
 * changes, because a chat can stay open for hours.
 */
@Composable
internal fun rememberBattery(detailsOf: String?): Int? {
    val context = LocalContext.current
    return remember(context, detailsOf) {
        context.getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 1..100 }
    }
}

/** [onOpen] opens a chat, with the message that the search found, and gets the place that the chat grows out of. */
@Composable
internal fun SquadScreen(
    state: SquadState, voice: VoiceState, chats: ChatListState, actions: SquadActions,
    sosButton: @Composable (Modifier) -> Unit, onOpen: (roomId: String, ChatHit?, Rect?) -> Unit = { _, _, _ -> },
    news: SquadNews = remember { SquadNews() }, card: OpenCard = remember { OpenCard() },
    /** Squads that this phone was removed from, whose chats can still be read. */
    left: List<LeftChat> = emptyList(),
    glidesIn: () -> Boolean = { false },
) {
    val page = LocalPageColors.current
    if (!state.isSetUp) {
        Box(Modifier.background(page.ground)) {
            EmptyState(stringResource(R.string.squad_not_set_up), DesignR.drawable.ic_squad, Modifier.aboveTabs())
        }
        return
    }
    var adding by rememberSaveable { mutableStateOf<AddStep?>(null) }
    fun add(step: AddStep) {
        news.clear()
        // One that could not be shown must not close the sheet for the next squad.
        news.created = null
        adding = step
    }

    var searched by rememberSaveable { mutableStateOf<String?>(null) }
    var wantsFocus by remember { mutableStateOf(false) }
    val isEmpty = state.squads.isEmpty() && state.waitingNumber == null && left.isEmpty()
    // Whoever left their last squad has nothing to search in.
    val search = ChatSearch(searched.takeIf { !isEmpty }, { searched = it }, wantsFocus)
    LaunchedEffect(search.text) { actions.onSearch(search.text.orEmpty()) }
    BackHandler(search.text != null) { searched = null }

    val whole = remember { Ref<LayoutCoordinates>() }
    fun open(roomId: String, hit: ChatHit?, row: LayoutCoordinates?) {
        wantsFocus = false
        onOpen(roomId, hit, whole.value.boxOf(row, clipBounds = false))
    }

    val list = rememberLazyListState()
    val now = rememberSeconds()
    CompositionLocalProvider(LocalContentColor provides page.content) {
        Column(
            Modifier.fillMaxSize().background(page.ground).onPlaced { whole.value = it }.aboveTabs(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SquadHead(state.isOffline, state.isBusy, search, sosButton)
            // Nothing that happens to a squad may take the menu away under a finger on the SOS button.
            WithRowMenu(keptDuringSos(state), news, actions, Modifier.weight(1f).glidesIn(glidesIn)) { onOptions ->
                val ways = ListWays(
                    onOpen = { roomId, row -> open(roomId, null, row) },
                    onOptions = onOptions,
                    onSearch = {
                        wantsFocus = true
                        searched = ""
                    },
                    onTakeBack = actions.onCancelRequest,
                    onAdd = { add(AddStep.Choose) },
                    isHidden = { card.hides(SquadChat(it)) },
                )
                // Nothing for a moment, or everybody would be told at every start that they have no squad.
                if (state.isKnown) {
                    FirstSquad(
                        isEmpty,
                        empty = { NoSquad(state.isBusy, { add(AddStep.Create) }, { add(AddStep.Join) }) },
                    ) {
                        if (search.text == null) {
                            SquadList(state, chats, left, list, now::longValue, ways)
                        } else {
                            FoundList(
                                search.text, chats.found, state.squads, now::longValue,
                                onOpen = { hit, row -> open(hit.roomId, hit, row) },
                                isHidden = { card.hides(SquadChat(it.roomId, it.message.id.key())) },
                            )
                        }
                    }
                }
            }
            VoiceLine(voice)
        }
    }

    // Nothing that happens to a squad may take a sheet away from under a finger on its SOS button.
    AddSheet(adding, { adding = it }, keptDuringSos(state), news, actions, sosButton)
}

/**
 * From another tab, the list glides in below the head. The SOS button in the head stands in its place at once, so the
 * page itself does not move.
 */
@Composable
private fun Modifier.glidesIn(isWanted: () -> Boolean): Modifier {
    val away = remember { Animatable(if (isWanted()) 1f else 0f) }
    val width = LocalWindowInfo.current.containerDpSize.width
    LaunchedEffect(away) { away.animateTo(0f, Flow.glide(width)) }
    val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1 else -1
    return graphicsLayer { translationX = away.value * size.width * side }
}
