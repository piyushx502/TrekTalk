package com.trektalk.shared.presentation.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.voice.Voice
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.domain.voice.Speaker
import com.trektalk.shared.domain.voice.TalkId
import com.trektalk.shared.domain.voice.TalkStatus
import com.trektalk.shared.presentation.asState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class VoiceState(
    /** Null while this phone is not recording. */
    val secondsLeft: Int? = null,
    /** What became of this phone's last talk. */
    val status: TalkStatus? = null,
    val speaker: Speaker? = null,
    /** Somebody else is talking, so this phone should not. */
    val isBusy: Boolean = false,
    /** The missed talk that is being played. */
    val playing: TalkId? = null,
) {
    val isTalking: Boolean get() = secondsLeft != null
    val isChannelTaken: Boolean get() = isBusy || playing != null
}

sealed interface VoiceEffect {
    data object MicrophoneFailed : VoiceEffect
}

class VoiceViewModel(private val voice: Voice) : ViewModel() {
    private val mutableEffects = Channel<VoiceEffect>(Channel.BUFFERED)
    val effects: Flow<VoiceEffect> = mutableEffects.receiveAsFlow()

    val state: StateFlow<VoiceState> =
        combine(voice.secondsLeft, voice.status, voice.speaker, voice.busy, voice.playing, ::VoiceState)
            .asState(this, VoiceState(status = voice.status.value), SharingStarted.Eagerly)

    init {
        viewModelScope.launch {
            voice.microphoneFailed.collect { failed ->
                if (failed) {
                    mutableEffects.send(VoiceEffect.MicrophoneFailed)
                    voice.microphoneFailureSeen()
                }
            }
        }
    }

    /** Needs the microphone permission. */
    fun startTalking() = voice.startTalking()
    fun stopTalking() = voice.stopTalking()
    fun playOrStop(talk: MissedTalk) = voice.playOrStop(talk)
}
