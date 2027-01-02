package com.trektalk.squad.view.screens

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.presentation.chat.*
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.R
import com.trektalk.squad.view.components.chat.*
import com.trektalk.squad.view.components.details.shareInvite
import com.trektalk.squad.view.components.photos.*
import com.trektalk.squad.view.components.squadNews
import com.trektalk.squad.view.components.talk.TalkKey
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The chat of one squad. [at] is the message that the search found, or null. */
@Composable
internal fun ChatRoute(
    roomId: String, at: MessageId?, growth: ChatGrowth, squadViewModel: SquadViewModel,
    voiceViewModel: VoiceViewModel, talk: () -> TalkKey, sosButton: @Composable (Modifier) -> Unit,
    onMessage: (String) -> Unit, onBack: () -> Unit, onOpen: (String) -> Unit, onGone: () -> Unit,
    onSos: (ChatEntry.Sos) -> Unit, onJoinTrek: () -> Unit,
    viewModel: ChatViewModel = koinViewModel { parametersOf(roomId) }, first: ChatPart? = null,
) {
    val context = LocalContext.current
    val message by rememberUpdatedState(onMessage)
    val back by rememberUpdatedState(onBack)
    val openOther by rememberUpdatedState(onOpen)
    val gone by rememberUpdatedState(onGone)
    val openSos by rememberUpdatedState(onSos)
    val joinTrek by rememberUpdatedState(onJoinTrek)
    val squads by squadViewModel.state.collectAsStateWithLifecycle()
    val voice by voiceViewModel.state.collectAsStateWithLifecycle()
    val chat by viewModel.state.collectAsStateWithLifecycle()
    val recording = viewModel.recording.collectAsStateWithLifecycle()
    val playing = viewModel.playing.collectAsStateWithLifecycle()
    val waitingIn by viewModel.waitingIn.collectAsStateWithLifecycle()
    val readBy by viewModel.readBy.collectAsStateWithLifecycle()
    var detailsOf by remember { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(squadViewModel, detailsOf) {
        squadViewModel.setWatching(true, detailsOf)
        onPauseOrDispose { squadViewModel.setWatching(false) }
    }
    val drafts = chatDrafts(roomId)
    TellEffects(viewModel, onUnsent = { drafts.wordsLeft = it }) { message(it) }
    val squadActions = remember(squadViewModel, context) {
        actionsOf(
            squadViewModel, squadNews, context::shareInvite, onMessage = { message(it) },
            onDetails = { detailsOf = it },
        )
    }
    val actions = remember(viewModel) {
        actionsOf(viewModel, { back() }, { openOther(it) }, { gone() }, { openSos(it) }, { joinTrek() })
    }
    val data = ChatData(
        roomId, squads, chat, ChatSounds({ recording.value }, { playing.value }, voice, waitingIn), readBy,
        photosOf(roomId, viewModel), rememberBattery(detailsOf),
        talk = if (squads.trekSquad?.roomId == roomId) talk() else null,
    )
    ChatScreen(data, actions, squadActions, squadNews, ChatStart(at, first, growth), sosButton, { message(it) })
}

@Composable
private fun TellEffects(viewModel: ChatViewModel, onUnsent: (String) -> Unit, onMessage: (String) -> Unit) {
    val resources by rememberUpdatedState(LocalResources.current)
    LaunchedEffect(viewModel) {
        viewModel.effects.collect {
            val words = when (it) {
                ChatEffect.HoldToRecord -> R.string.chat_hold_to_record
                ChatEffect.RecordingElsewhere -> R.string.chat_recording_elsewhere
                ChatEffect.MicrophoneFailed -> R.string.squad_microphone_failed

                ChatEffect.PlayingFailed -> R.string.chat_sound_failed

                is ChatEffect.NotSaved -> if (it.text.isEmpty()) {
                    R.string.chat_storage_full
                } else {
                    onUnsent(it.text)
                    R.string.chat_storage_full_text
                }
            }
            onMessage(resources.getString(words))
        }
    }
}

/** Everything about photos and places, which comes from other places than the messages. */
@Composable
private fun photosOf(roomId: String, viewModel: ChatViewModel): ChatPhotos {
    val context = LocalContext.current
    val saveViewModel = savePhotosViewModel()
    val placeViewModel = placeViewModel()
    val saving by saveViewModel.state.collectAsStateWithLifecycle()
    val expiring by saveViewModel.expiring.collectAsStateWithLifecycle()
    val leftChats by saveViewModel.leftChats.collectAsStateWithLifecycle()
    val found by placeViewModel.found.collectAsStateWithLifecycle()
    // It may change in the settings of the phone.
    var hasNotices by remember { mutableStateOf(true) }
    LifecycleResumeEffect(context) {
        hasNotices = isPhotoWarningOn(context)
        onPauseOrDispose { }
    }
    val actions = remember(viewModel, saveViewModel) { photoActionsOf(roomId, viewModel, saveViewModel) }
    val left = leftChats?.find { it.roomId == roomId }
    // No notification tells about the chat of a squad that this phone is no longer in.
    val mustWarn = saveViewModel.canSave && (!hasNotices || left != null)
    return ChatPhotos(
        actions, saveWaysOf(saveViewModel, saving),
        PlaceSearch(found, placeViewModel::look, placeViewModel::lookAgain, placeViewModel::stop),
        soon = if (mustWarn) expiring.find { it.roomId == roomId && it.count > 0 } else null,
        left = left, isLeftKnown = leftChats != null,
    )
}

private fun photoActionsOf(roomId: String, viewModel: ChatViewModel, saveViewModel: SavePhotosViewModel): PhotoActions {
    val save: suspend (ChatEntry.Message, String) -> Boolean? =
        { message, squad -> saveViewModel.save(roomId, squad, message.id, message.time) }
    return PhotoActions(
        pictures = PhotoPictures(viewModel::photo),
        onSendPhotos = viewModel::sendPhotos,
        onSendPlace = viewModel::sendPlace,
        onLoad = viewModel::loadPhoto,
        onSave = save.takeIf { saveViewModel.canSave },
        findPlace = { placeFinder()?.find() ?: PlaceFinder.Result.NotFound },
    )
}
