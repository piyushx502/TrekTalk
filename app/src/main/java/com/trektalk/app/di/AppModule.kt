package com.trektalk.app.di

import com.trektalk.app.map.PhoneOfflineMaps
import com.trektalk.app.phone.AndroidPhoneNetwork
import com.trektalk.app.phone.AndroidPhoneStatus
import com.trektalk.app.phone.PhoneMotion
import com.trektalk.app.phone.PhonePhotoAlbums
import com.trektalk.app.phone.PhonePlaceFinder
import com.trektalk.app.phone.PhoneSteadyPlace
import com.trektalk.app.phone.VisibleActivities
import com.trektalk.app.push.GooglePushPhone
import com.trektalk.app.push.PhoneNoticeBoard
import com.trektalk.app.push.PhonePhotoAlarm
import com.trektalk.app.push.PhoneSiren
import com.trektalk.app.sos.PhoneTextSender
import com.trektalk.app.tracking.TrackingServiceControl
import com.trektalk.app.voice.PhoneLoudness
import com.trektalk.app.voice.PhoneLoudspeaker
import com.trektalk.app.voice.PhoneMicrophone
import com.trektalk.app.widget.TrekWidgets
import com.trektalk.design.components.SteadyPlace
import com.trektalk.shared.data.chat.ChatVoice
import com.trektalk.shared.data.chat.Chats
import com.trektalk.shared.data.chat.PhoneNetwork
import com.trektalk.shared.data.chat.PhotoAlbums
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.data.maps.OfflineMaps
import com.trektalk.shared.data.phone.AppVisibility
import com.trektalk.shared.data.phone.Motion
import com.trektalk.shared.data.phone.PhoneStatus
import com.trektalk.shared.data.phone.TextSender
import com.trektalk.shared.data.phone.TrackingControl
import com.trektalk.shared.data.push.NoticeBoard
import com.trektalk.shared.data.push.PhotoAlarm
import com.trektalk.shared.data.push.PhotoWarningState
import com.trektalk.shared.data.push.PhotoWarnings
import com.trektalk.shared.data.push.PushPhone
import com.trektalk.shared.data.push.Siren
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.voice.Loudness
import com.trektalk.shared.data.voice.Loudspeaker
import com.trektalk.shared.data.voice.Microphone
import com.trektalk.shared.data.voice.Voice
import com.trektalk.shared.di.BACKGROUND
import com.trektalk.shared.di.IO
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
