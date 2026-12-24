package com.trektalk.app.di

import com.trektalk.app.map.PhoneOfflineMaps
import com.trektalk.app.phone.AndroidPhoneStatus
import com.trektalk.app.phone.VisibleActivities
import com.trektalk.app.push.GooglePushPhone
import com.trektalk.app.push.PhoneNoticeBoard
import com.trektalk.app.push.PhoneSiren
import com.trektalk.app.sos.PhoneTextSender
import com.trektalk.app.tracking.TrackingServiceControl
import com.trektalk.app.voice.PhoneLoudness
import com.trektalk.app.voice.PhoneLoudspeaker
import com.trektalk.app.voice.PhoneMicrophone
import com.trektalk.shared.data.chat.ChatVoice
import com.trektalk.shared.data.maps.OfflineMaps
import com.trektalk.shared.data.phone.AppVisibility
import com.trektalk.shared.data.phone.PhoneStatus
import com.trektalk.shared.data.phone.TextSender
import com.trektalk.shared.data.phone.TrackingControl
import com.trektalk.shared.data.push.NoticeBoard
import com.trektalk.shared.data.push.PushPhone
import com.trektalk.shared.data.push.Siren
import com.trektalk.shared.data.voice.Loudness
import com.trektalk.shared.data.voice.Loudspeaker
import com.trektalk.shared.data.voice.Microphone
import com.trektalk.shared.data.voice.Voice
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
    single<TextSender> { PhoneTextSender(androidContext()) }
    single<TrackingControl> { TrackingServiceControl(androidContext()) }
    single { PhoneNoticeBoard(androidContext()) } bind NoticeBoard::class
    single { PhoneSiren(androidContext(), get()) } bind Siren::class
    single<PushPhone> { GooglePushPhone(androidContext(), get()) }
    single { PhoneOfflineMaps(androidContext()) } bind OfflineMaps::class
    // The microphone is used only while the app is on screen.
    single {
        VisibleActivities(
            onLeave = {
                get<Voice>().stopTalking()
                get<ChatVoice>().stop()
            },
        )
    } bind AppVisibility::class
}
