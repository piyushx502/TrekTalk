package com.trektalk.app.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import com.trektalk.shared.domain.message.OpusPacket
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** Gives packets of speech until [record]'s condition says stop. Throws if the microphone is not available. */
interface Microphone {
    fun record(keepGoing: () -> Boolean): Flow<OpusPacket>
}

interface Loudspeaker {
    /** Suspends while playing. Returns false if nothing may be played now, such as during a phone call. */
    suspend fun play(packets: List<OpusPacket>): Boolean

    /** Plays what is left, then lets music continue. Always call it after a talk. */
    suspend fun finish()
}

private fun AudioManager.isInCall() = mode != AudioManager.MODE_NORMAL && mode != AudioManager.MODE_RINGTONE

class PhoneMicrophone(context: Context) : Microphone {
    private val audio = context.getSystemService(AudioManager::class.java)

    @SuppressLint("MissingPermission") // The button asks for it first.
    override fun record(keepGoing: () -> Boolean): Flow<OpusPacket> = flow {
        val format = AudioFormat.Builder().setSampleRate(RECORD_RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        val smallest = AudioRecord.getMinBufferSize(RECORD_RATE, format.channelMask, format.encoding)
        val recorder = AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.MIC).setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(smallest, RECORD_PACKET_BYTES * 10)).build()
        val effects = listOfNotNull(
            if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(recorder.audioSessionId) else null,
            if (AutomaticGainControl.isAvailable()) AutomaticGainControl.create(recorder.audioSessionId) else null,
        )
        try {
            OpusEncoder().use { encoder ->
                effects.forEach { it.enabled = true }
                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw IOException("Microphone in use")
                val sound = ByteArray(RECORD_PACKET_BYTES)
                while (keepGoing() && !audio.isInCall()) {
                    currentCoroutineContext().ensureActive()
                    var filled = 0
                    while (filled < sound.size) {
                        val count = recorder.read(sound, filled, sound.size - filled)
                        if (count <= 0) throw IOException("Microphone stopped")
                        filled += count
                    }
                    encoder.encode(sound).forEach { emit(it) }
                }
                encoder.finish().forEach { emit(it) }
            }
        } finally {
            effects.forEach { it.release() }
            recorder.release()
        }
    }.flowOn(Dispatchers.IO).buffer(Channel.UNLIMITED)
}

/** Lowers music while a talk plays. */
class PhoneLoudspeaker(context: Context) : Loudspeaker {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes).build()

    private class Playing(val decoder: OpusDecoder, val track: AudioTrack) {
        var written = 0
    }

    private var playing: Playing? = null

    override suspend fun play(packets: List<OpusPacket>): Boolean = withContext(Dispatchers.IO) {
        if (audio.isInCall()) return@withContext false
        val playing = playing ?: start() ?: return@withContext false
        for (packet in packets) for (sound in playing.decoder.decode(packet)) playing.write(sound)
        true
    }

    private fun start(): Playing? {
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return null
        val format = AudioFormat.Builder().setSampleRate(PLAY_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        val smallest = AudioTrack.getMinBufferSize(PLAY_RATE, format.channelMask, format.encoding)
        // A short buffer, because a track starts only once its buffer is full.
        val track = AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(smallest, PLAY_RATE * 2 / 5)).build()
        val decoder = try {
            OpusDecoder()
        } catch (e: Exception) {
            track.release()
            audio.abandonAudioFocusRequest(focus)
            throw e
        }
        track.play()
        return Playing(decoder, track).also { playing = it }
    }

    private fun Playing.write(sound: ByteArray) {
        val count = track.write(sound, 0, sound.size)
        if (count < 0) throw IOException("The loudspeaker stopped")
        written += count / 2
    }

    override suspend fun finish() = withContext(Dispatchers.IO) {
        val last = playing ?: return@withContext
        playing = null
        try {
            for (sound in last.decoder.finish()) last.write(sound)
            last.track.stop()
            // stop() still plays what is in the buffer, but release() would cut it off.
            var checks = 0
            while (last.track.playbackHeadPosition < last.written && checks++ < 50) delay(20)
        } finally {
            last.decoder.close()
            last.track.release()
            audio.abandonAudioFocusRequest(focus)
        }
    }
}
