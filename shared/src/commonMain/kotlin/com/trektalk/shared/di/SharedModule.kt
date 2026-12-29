package com.trektalk.shared.di

import com.trektalk.shared.data.chat.ChatCenter
import com.trektalk.shared.data.chat.ChatVoice
import com.trektalk.shared.data.chat.Chats
import com.trektalk.shared.data.chat.NoAlbums
import com.trektalk.shared.data.chat.OpenChat
import com.trektalk.shared.data.chat.PhoneNetwork
import com.trektalk.shared.data.chat.PhotoSaver
import com.trektalk.shared.data.chat.RealChatVoice
import com.trektalk.shared.data.chat.loadsPhotos
import com.trektalk.shared.data.chat.starts
import com.trektalk.shared.data.phone.AppVisibility
import com.trektalk.shared.data.phone.PhoneStatus
import com.trektalk.shared.data.push.Notices
import com.trektalk.shared.data.push.PushAddress
import com.trektalk.shared.data.push.PushSignals
import com.trektalk.shared.data.push.SosAlarm
import com.trektalk.shared.data.settings.AppSettings
import com.trektalk.shared.data.sos.EmergencyTexts
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.squad.OwnPicture
import com.trektalk.shared.data.squad.SquadListeners
import com.trektalk.shared.data.squad.SquadMap
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.squad.SquadStore
import com.trektalk.shared.data.squad.SquadTreks
import com.trektalk.shared.data.squad.WhereaboutsSource
import com.trektalk.shared.data.squad.isAppOpen
import com.trektalk.shared.data.squad.shouldConnect
import com.trektalk.shared.data.trek.TrekRecorder
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.data.voice.SoundTurns
import com.trektalk.shared.data.voice.Voice
import com.trektalk.shared.network.SupabaseTransport
import com.trektalk.shared.presentation.chat.ChatListViewModel
import com.trektalk.shared.presentation.chat.ChatViewModel
import com.trektalk.shared.presentation.history.HistoryViewModel
import com.trektalk.shared.presentation.history.TrekDetailsViewModel
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.profile.ProfileViewModel
import com.trektalk.shared.presentation.push.PushViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.shared.storage.TrekDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.flowOf
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

/** For work that waits for storage or the network. */
val IO = named("io")

/** For calculations. */
val BACKGROUND = named("background")

/**
 * Everything the app is made of. The platform adds storage and the network client, and the app itself adds the
 * microphone, the loudspeaker, the offline maps and what it knows about the phone.
 */
fun sharedModule(config: SharedConfig): Module = module {
    single { CoroutineScope(SupervisorJob() + Dispatchers.Main) }
    single { SquadStore(get(), get()) }
    single { AppSettings(get()) }
    single { OwnPicture(get()) }
    single { get<TrekDatabase>().trekDao() }

    single { SoundTurns() }

    // These five need the squads, which need them. They ask for the squads only when something happens.
    single { Voice(get(), get(), get(), get(), get(), { getOrNull() }, get(), get(IO)) }
    single {
        SquadMap(
            get(), { getOrNull() }, get(), get<PhoneStatus>()::batteryPercent,
            sosRooms = { get<SosCenter>().own.value?.squads.orEmpty().map { it.roomId } },
        )
    }
    single {
        SosCenter(
            get(),
            { getOrNull() },
            get<SquadStore>()::senderId,
            get(),
            get(IO),
            get<TrekRepository>()::lastPosition,
            get<PhoneStatus>()::batteryPercent,
            get<TrekRecorder>().isRecording,
            texts = get(),
        )
    }
    single {
        val store = get<SquadStore>()
        EmergencyTexts(
            get(), get(), get<TrekDatabase>().sosDao(), { store.emergencyContacts },
            get<TrekRepository>()::lastPosition, get(), get(IO),
        )
    }
    single {
        ChatCenter(
            get(), { getOrNull() }, get(), get(), get(IO), get<TrekRecorder>().isRecording, get(),
            // Without knowing the connection, every one may cost something.
            loadsPhotos(get<AppSettings>().photoLoading, getOrNull<PhoneNetwork>()?.isFree ?: flowOf(false)),
        )
    } bind Chats::class
    single {
        SquadTreks(get(), { getOrNull() }, get(), get(), get(IO), get<TrekRecorder>().isRecording)
    }
    single { PhotoSaver(get(), getOrNull() ?: NoAlbums) }
    single<ChatVoice> {
        // The chats are asked for only when something is sent or played.
        RealChatVoice(
            get(), get(), get(), { getOrNull() }, { getOrNull<SquadRepository>()?.roomIds.orEmpty() },
            get<SosCenter>().starts(), get(),
        )
    }
    single { TrekRecorder(get(), get(), { getOrNull<SquadRepository>()?.chooseCompany(null) }) }
    single {
        TrekRepository(
            get(), get(), get(IO), get(BACKGROUND), { getOrNull<SquadRepository>()?.chooseCompany(null) },
            saveWaiting = { get<TrekRecorder>().saveWaiting() },
        )
    }
    single {
        WhereaboutsSource(getOrNull(), get(), get(), get(IO), scope = get<CoroutineScope>(), motion = getOrNull())
    }

    notifications()

    if (config.hasServer) {
        single { SupabaseTransport(config.serverUrl, config.serverKey, get(), get(IO)) }
        single {
            val server = get<SupabaseTransport>()
            SquadRepository(
                server, server, get(), get(), get(),
                active = shouldConnect(
                    get<AppVisibility>().isVisible,
                    get<TrekRecorder>().isRecording,
                    get<SosCenter>().own,
                    get<TrekDatabase>().messageDao().newestUrgent(),
                    get<TrekDatabase>().messageDao().newestTrekNote(),
                ),
                io = get(IO),
                batteryPercent = get<PhoneStatus>()::batteryPercent,
                listener = SquadListeners(
                    get<Voice>(), get<SquadMap>(), get<SosCenter>(), get<ChatCenter>(), get<SquadTreks>(),
                ),
                isRecording = get<TrekRecorder>().isRecording,
                isVisible = get<AppVisibility>().isVisible,
                ownPicture = get<OwnPicture>().bytes,
            )
        }
    }

    screens()
}

/** One view model for each screen or part of it. */
private fun Module.screens() {
    viewModel { TrekViewModel(get(), get(), get(), get(), get(), getOrNull(), get(), get()) }
    viewModel { HistoryViewModel(get()) }
    viewModel { (trekId: Long) -> TrekDetailsViewModel(trekId, get(), get(BACKGROUND)) }
    viewModel { SquadViewModel(getOrNull(), get(), get(), get<SosCenter>().own) }
    viewModel { VoiceViewModel(get()) }
    viewModel { ChatListViewModel(getOrNull(), getOrNull()) }
    viewModel { ChatViewModel(it.get(), getOrNull(), getOrNull(), get(), get(BACKGROUND), openChat = get()) }
    viewModel { PushViewModel(get(), get()) }
    viewModel { SosViewModel(get(), getOrNull(), get(), get(), get(), get(), get()) }
    viewModel { OfflineMapsViewModel(get(), get()) }
    viewModel { ProfileViewModel(get(), get(), picture = get(), squads = getOrNull()) }
}

/** Without a server there are none, but an SOS that is saved on this phone still rings. */
private fun Module.notifications() {
    single { OpenChat() }
    single {
        PushAddress(
            getOrNull<SupabaseTransport>(), get(), getOrNull(), get(), get<AppVisibility>().isVisible, get(), get(IO),
        )
    }
    single {
        val recorder = get<TrekRecorder>()
        val isOpen = isAppOpen(get<AppVisibility>().isVisible, recorder.isRecording, recorder.isFollowingSos)
        SosAlarm(get<SosCenter>().ringing, isOpen, get(), get(), get(), get())
    }
    single {
        Notices(
            get(), getOrNull(), get<TrekDatabase>().chatDao(), get(), get(), get<AppVisibility>().isVisible, get(),
            get(), get(),
        )
    }
    single {
        val recorder = get<TrekRecorder>()
        val isOpen = isAppOpen(get<AppVisibility>().isVisible, recorder.isRecording, recorder.isFollowingSos)
        PushSignals(get(), getOrNull(), get(), get(), get(), isOpen, get<AppVisibility>().isVisible, get())
    }
}
