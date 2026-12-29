package com.trektalk.squad.view.screens

import android.os.BatteryManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.EmptyState
import com.trektalk.design.components.FlowSwap
import com.trektalk.design.components.OpenCard
import com.trektalk.design.components.aboveTabs
import com.trektalk.design.components.keptDuringSos
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.presentation.chat.ChatListState
import com.trektalk.shared.presentation.chat.ChatListViewModel
import com.trektalk.shared.presentation.chat.SavePhotosViewModel
import com.trektalk.shared.presentation.chat.key
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.R
import com.trektalk.squad.view.components.AddButton
import com.trektalk.squad.view.components.AddContent
import com.trektalk.squad.view.components.AddSheet
import com.trektalk.squad.view.components.ChatCard
import com.trektalk.squad.view.components.ChatSearch
import com.trektalk.squad.view.components.CreateContent
import com.trektalk.squad.view.components.FirstSquad
import com.trektalk.squad.view.components.FoundList
import com.trektalk.squad.view.components.HitCard
import com.trektalk.squad.view.components.HitRadius
import com.trektalk.squad.view.components.InviteContent
import com.trektalk.squad.view.components.JoinContent
import com.trektalk.squad.view.components.ListWays
import com.trektalk.squad.view.components.NoSquad
import com.trektalk.squad.view.components.RowMenu
import com.trektalk.squad.view.components.SheetHead
import com.trektalk.squad.view.components.SquadHead
import com.trektalk.squad.view.components.SquadList
import com.trektalk.squad.view.components.SquadNews
import com.trektalk.squad.view.components.SquadRow
import com.trektalk.squad.view.components.SquadSheet
import com.trektalk.squad.view.components.Staying
import com.trektalk.squad.view.components.VoiceLine
import com.trektalk.squad.view.components.freshColor
import com.trektalk.squad.view.components.name
import com.trektalk.squad.view.components.rememberSeconds
import com.trektalk.squad.view.components.savePhotosViewModel
import com.trektalk.squad.view.components.shareInvite
import com.trektalk.squad.view.components.squadNews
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

/** No squad is connected, so the page says it once. */
private val SquadState.isOffline: Boolean
    get() = squads.any { it.link == LinkState.NoConnection } && squads.none { it.link == LinkState.Connected }

/** [onOpen] opens a chat, with the message that the search found, and gets the place that the chat grows out of. */
@Composable
internal fun SquadScreen(
    state: SquadState, voice: VoiceState, chats: ChatListState, actions: SquadActions,
    sosButton: @Composable (Modifier) -> Unit, onOpen: (roomId: String, ChatHit?, Rect?) -> Unit = { _, _, _ -> },
    news: SquadNews = remember { SquadNews() }, card: OpenCard = remember { OpenCard() },
    list: LazyListState = rememberLazyListState(),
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
    var adding by rememberSaveable { mutableStateOf<AddSheet?>(null) }
    var optionsOf by rememberSaveable { mutableStateOf<String?>(null) }
    var searched by rememberSaveable { mutableStateOf<String?>(null) }
    var wantsFocus by remember { mutableStateOf(false) }
    val now = rememberSeconds()
    val add: (AddSheet) -> Unit = {
        news.clear()
        // One that could not be shown must not close the sheet for the next squad.
        news.created = null
        adding = it
    }
    val isEmpty = state.squads.isEmpty() && state.waitingNumber == null && left.isEmpty()
    // Whoever left their last squad has nothing to search in.
    val search = ChatSearch(searched.takeIf { !isEmpty }, { searched = it }, wantsFocus)
    LaunchedEffect(search.text) { actions.onSearch(search.text.orEmpty()) }
    BackHandler(search.text != null) { searched = null }
    // Where the held row ends, on the list.
    val area = remember { Ref<LayoutCoordinates>() }
    var below by rememberSaveable { mutableFloatStateOf(0f) }
    val whole = remember { Ref<LayoutCoordinates>() }
    val open: (String, ChatHit?, LayoutCoordinates?) -> Unit = { roomId, hit, place ->
        val from = place?.takeIf { it.isAttached }
        wantsFocus = false
        onOpen(
            roomId, hit,
            from?.let { row -> whole.value?.takeIf { it.isAttached }?.localBoundingBoxOf(row, clipBounds = false) },
        )
    }
    CompositionLocalProvider(LocalContentColor provides page.content) {
        Column(
            Modifier.fillMaxSize().background(page.ground).onPlaced { whole.value = it }.aboveTabs(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SquadHead(state.isOffline, state.isBusy, search, sosButton)
            Box(Modifier.weight(1f).glidesIn(glidesIn).onPlaced { area.value = it }, Alignment.TopCenter) {
                val text = search.text
                if (!state.isKnown) {
                    // Nothing for a moment, or everybody would be told at every start that they have no squad.
                } else {
                    FirstSquad(
                        isEmpty,
                        empty = {
                            NoSquad(state.isBusy, onCreate = { add(AddSheet.Create) }, onJoin = { add(AddSheet.Join) })
                        },
                    ) {
                        if (text != null) {
                            FoundList(
                                text, chats.found, state.squads, now::longValue, rememberLazyListState(),
                                onOpen = { hit, place -> open(hit.roomId, hit, place) },
                                isHidden = { card.hides(SquadChat(it.roomId, it.message.id.key())) },
                            )
                        } else {
                            SquadList(
                                state, chats, state.isOffline, list, now::longValue,
                                ListWays(
                                    onOpen = { roomId, place -> open(roomId, null, place) },
                                    onOptions = { roomId, row ->
                                        news.clear()
                                        val whole = area.value?.takeIf { it.isAttached }
                                        val box = row?.takeIf { it.isAttached }?.let { whole?.localBoundingBoxOf(it) }
                                        below = box?.bottom ?: 0f
                                        optionsOf = roomId
                                    },
                                    onSearch = {
                                        wantsFocus = true
                                        searched = ""
                                    },
                                    onTakeBack = actions.onCancelRequest,
                                    isHidden = { card.hides(SquadChat(it)) },
                                ),
                                left,
                            )
                            Box(Modifier.widthIn(max = MaxWidth.list).fillMaxSize(), Alignment.BottomEnd) {
                                AddButton({ add(AddSheet.Choose) }, Modifier.padding(Space.l))
                            }
                        }
                    }
                }
                // Nothing that happens to a squad may take the menu away under a finger on the SOS button.
                RowMenu(
                    keptDuringSos(state).squad(optionsOf), below, { optionsOf = null }, actions.onPinned,
                    actions.onMuted,
                )
            }
            VoiceLine(voice)
        }
    }

    // Nothing that happens to a squad may take a sheet away from under a finger on its SOS button.
    val sheetState = keptDuringSos(state)
    AddSheets(adding, { adding = it }, sheetState, news, actions, sosButton)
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

/** The steps of the one sheet behind the plus button. */
private enum class AddStep { Choose, Create, Join, Invite }

/**
 * The plus button, and what follows from it. It is one sheet, whose height flows while its words change. After a squad
 * was made, it shows the code of that squad.
 */
@Composable
private fun AddSheets(
    open: AddSheet?, onOpen: (AddSheet?) -> Unit, state: SquadState, news: SquadNews, actions: SquadActions,
    sosButton: @Composable (Modifier) -> Unit,
) {
    val created = state.squad(news.created)
    val step = when {
        created != null -> AddStep.Invite
        open == AddSheet.Choose -> AddStep.Choose
        open == AddSheet.Create -> AddStep.Create
        open == AddSheet.Join -> AddStep.Join
        else -> return
    }
    val close = {
        onOpen(null)
        if (step == AddStep.Invite) news.created = null
    }
    SquadSheet(news, close, sosButton, head = { FlowSwap(step) { AddHead(it, created) } }) { sink ->
        FlowSwap(step) { shown ->
            Staying(shown != step) {
                Column(Modifier.fillMaxWidth()) {
                    when (shown) {
                        AddStep.Choose -> AddContent(
                            state.isBusy, onCreate = { if (step == shown) onOpen(AddSheet.Create) },
                            onJoin = { if (step == shown) onOpen(AddSheet.Join) },
                        )

                        AddStep.Create -> {
                            // A second tap before the code is there would make a second squad.
                            val isBusy = state.isBusy || news.created != null
                            CreateContent(
                                state.name.isBlank(), freshColor(state.squads), isBusy,
                            ) { ownName, name, color ->
                                if (step == shown) {
                                    if (ownName != null) actions.onName(ownName)
                                    actions.onCreate(name, color)
                                }
                            }
                        }

                        AddStep.Join -> {
                            // The question whether to ask lies over everything, so this sheet is no longer needed.
                            LaunchedEffect(state.offered) { if (state.offered != null) sink {} }
                            val refused = stringResource(R.string.squad_camera_refused)
                            JoinContent(actions.onInviteText, onCameraRefused = { actions.onProblem(refused) })
                        }

                        AddStep.Invite -> if (created != null) {
                            InviteContent(created.invite, actions.onShareInvite, onDone = { sink {} })
                        }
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

    AddStep.Invite -> SheetHead(
        stringResource(R.string.squad_invite_to, created?.name().orEmpty()),
        stringResource(R.string.squad_invite_scan),
    )
}
