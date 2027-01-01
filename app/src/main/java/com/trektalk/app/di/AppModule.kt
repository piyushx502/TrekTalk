package com.trektalk.app.di

import com.trektalk.app.map.PhoneOfflineMaps
import com.trektalk.app.phone.*
import com.trektalk.app.push.*
import com.trektalk.app.sos.PhoneTextSender
import com.trektalk.app.tracking.TrackingServiceControl
import com.trektalk.app.tutorial.TutorialStart
import com.trektalk.app.voice.*
import com.trektalk.app.widget.TrekWidgets
import com.trektalk.design.components.SteadyPlace
import com.trektalk.shared.data.chat.*
import com.trektalk.shared.data.maps.OfflineMaps
import com.trektalk.shared.data.phone.*
import com.trektalk.shared.data.push.*
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.squad.SquadStore
import com.trektalk.shared.data.voice.*
import com.trektalk.shared.di.BACKGROUND
import com.trektalk.shared.di.IO
import com.trektalk.shared.storage.TrekDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module

/** What only the phone can do. */
val appModule: Module = module {
    single<Microphone> { PhoneMicrophone(androidContext()) }
    single<Loudspeaker> { PhoneLoudspeaker(androidContext()) }
    single<Loudness> { PhoneLoudness() }
    single<PhoneStatus> { AndroidPhoneStatus(androidContext()) }
    single<Motion> { PhoneMotion(androidContext()) }
    single<SteadyPlace> { PhoneSteadyPlace(get()) }
    single<TextSender> { PhoneTextSender(androidContext()) }
    single<TrackingControl> { TrackingServiceControl(androidContext()) }
    single { TrekWidgets(androidContext(), get(), get()) }
    single { PhoneNoticeBoard(androidContext()) } bind NoticeBoard::class
    single { PhoneSiren(androidContext(), get()) } bind Siren::class
    single<PushPhone> { GooglePushPhone(androidContext(), get()) }
    single { PhotoWarningState(get<PhoneNoticeBoard>()::isPhotosOn) }
    single<PhotoAlarm> { PhonePhotoAlarm(androidContext()) }
    single {
        PhotoWarnings(
            get<Chats>().expiringPhotos, getOrNull<SquadRepository>()?.summaries ?: flowOf(emptyList()),
            get<AppVisibility>().isVisible, get(), get(), get(), get(), get(),
        )
    }
    single<PhoneNetwork> { AndroidPhoneNetwork(androidContext()) }
    single<PhotoAlbums> { PhonePhotoAlbums(androidContext(), get(IO)) }
    single<PlaceFinder> { PhonePlaceFinder(androidContext(), get(BACKGROUND)) }
    single { PhoneOfflineMaps(androidContext()) } bind OfflineMaps::class
    single {
        TutorialStart(
            settings = get(),
            hasTrek = {
                val dao = get<TrekDao>()
                dao.findUnfinished() != null || dao.observeFinished().first().isNotEmpty()
            },
            hasSquad = { get<SquadStore>().knownRooms.isNotEmpty() },
            hasName = { get<SquadStore>().name.isNotBlank() },
            hasContact = { get<SquadStore>().emergencyContacts.isNotEmpty() },
            io = get(IO),
        )
    }
    // The microphone is used only while the app is on screen.
    single {
        VisibleActivities(
            onLeave = { isRebuilt ->
                get<Voice>().stopTalking()
                // Turning the phone does not end a voice message that is being recorded.
                if (!isRebuilt) get<ChatVoice>().stop()
            },
        )
    } bind AppVisibility::class
}
