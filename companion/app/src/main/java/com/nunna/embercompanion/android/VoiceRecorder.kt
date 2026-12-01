package com.nunna.embercompanion.android

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import com.nunna.embercompanion.link.ClipBuffer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class RecState { IDLE, RECORDING, PAUSED }

/**
 * Tap-to-record microphone (replaces hold-to-speak): RECORD, PAUSE / RESUME, PLAY (listen back), then SEND ([finish]) or [discard].
 * Audio from every recording stretch goes into ONE [ClipBuffer] (up to 10 minutes), so a pause never splits the clip.
 * The caller must hold the RECORD_AUDIO permission.
 */
class VoiceRecorder {
    private val buf = ClipBuffer()
    private var rec: AudioRecord? = null
    private var thread: Thread? = null
    @Volatile private var gate = false            // true = the thread may read the microphone

    private val _state = MutableStateFlow(RecState.IDLE)
    val state: StateFlow<RecState> = _state.asStateFlow()
    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()
    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing.asStateFlow()
    private val _limitHit = MutableStateFlow(false)
    val limitHit: StateFlow<Boolean> = _limitHit.asStateFlow()
    private var track: AudioTrack? = null

    /** RECORD: begins a fresh clip. Returns false when the microphone could not be opened. */
    @Synchronized @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (_state.value != RecState.IDLE) return true
        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 16000))
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return false }
        buf.clear(); _elapsedMs.value = 0; _limitHit.value = false
        rec = r; gate = true
        r.startRecording()
        thread = Thread {
            val b = ByteArray(4096)
            while (rec === r) {
                if (!gate) { try { Thread.sleep(20) } catch (_: InterruptedException) { } ; continue }
                val n = r.read(b, 0, b.size)
                if (n > 0) {
                    val ok = buf.append(b, n)
                    _elapsedMs.value = buf.elapsedMs
                    if (!ok) { gate = false; _limitHit.value = true; _state.value = RecState.PAUSED }   // 10 min cap: stop here, the user can still send
                }
            }
        }.also { it.isDaemon = true; it.start() }
        _state.value = RecState.RECORDING
        return true
    }

    /** PAUSE: the microphone is released; what was said so far stays in the clip. */
    @Synchronized fun pause() {
        if (_state.value != RecState.RECORDING) return
        gate = false
        runCatching { rec?.stop() }
        _state.value = RecState.PAUSED
    }

    /** RESUME: keeps adding to the same clip. */
    @Synchronized fun resume() {
        if (_state.value != RecState.PAUSED || buf.isFull) return
        stopPlayback()
        runCatching { rec?.startRecording() }
        gate = true
        _state.value = RecState.RECORDING
    }

    /** PLAY: listen to everything recorded so far (pauses first when still recording). */
    @Synchronized fun play() {
        if (buf.isEmpty) return
        if (_state.value == RecState.RECORDING) pause()
        stopPlayback()
        val pcm = buf.pcm()
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        t.write(pcm, 0, pcm.size)
        track = t
        _playing.value = true
        t.play()
        Thread {
            while (track === t && t.playbackHeadPosition < pcm.size) { try { Thread.sleep(100) } catch (_: InterruptedException) { break } }
            synchronized(this) { if (track === t) stopPlayback() }
        }.also { it.isDaemon = true; it.start() }
    }

    @Synchronized fun stopPlayback() {
        track?.let { runCatching { it.stop() }; it.release() }
        track = null
        _playing.value = false
    }

    private fun shutdown() {
        stopPlayback()
        gate = false
        val r = rec
        rec = null                                    // ends the reader thread
        thread?.join(500); thread = null
        r?.let { runCatching { it.stop() }; it.release() }
        _state.value = RecState.IDLE
    }

    /** SEND: ends the recording and returns the whole clip as 16 kHz float audio (empty when nothing was recorded). */
    @Synchronized fun finish(): FloatArray {
        shutdown()
        val f = buf.floats()
        buf.clear(); _elapsedMs.value = 0
        return f
    }

    /** DISCARD: throws the clip away. */
    @Synchronized fun discard() {
        shutdown()
        buf.clear(); _elapsedMs.value = 0; _limitHit.value = false
    }
}
