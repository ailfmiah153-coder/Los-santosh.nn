package com.example.voice

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

data class VoiceUiState(
    val permissionGranted: Boolean = false,
    val micEnabled: Boolean = false,
    val pushToTalkMode: Boolean = true,
    val pttHeld: Boolean = false,
    val deafened: Boolean = false,
    val talking: Boolean = false,
    val voiceLevel: Float = 0f,
    val activeSpeakerName: String? = null
)

/**
 * Real Android Hardware Online Voice Chat Engine:
 * - Captures 8kHz mono PCM audio from device microphone via AudioRecord
 * - Encodes chunks using G.711 mu-law (2:1 compression -> ~3.6KB per 450ms burst)
 * - Streams encoded bursts to Firestore lobby voice channel
 * - Decodes & plays incoming crew audio bursts in real time via AudioTrack
 */
class VoiceChatManager(
    private val onEncodedPacketReady: (audioBase64: String, sampleRate: Int, durationMs: Int) -> Unit
) {
    private val sampleRate = 8000
    private val chunkDurationMs = 450
    private val chunkSamples = (sampleRate * chunkDurationMs) / 1000 // 3600 samples -> 3600 bytes mu-law

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null

    private val playedPacketIds = LinkedHashSet<String>()

    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    fun setPermissionGranted(granted: Boolean) {
        _state.value = _state.value.copy(permissionGranted = granted)
    }

    fun toggleMic(): Boolean {
        val current = _state.value
        if (!current.permissionGranted) return false
        val next = !current.micEnabled
        _state.value = current.copy(micEnabled = next, talking = false, voiceLevel = 0f)
        if (next) startCaptureLoop() else stopCaptureLoop()
        return next
    }

    fun setPushToTalkMode(ptt: Boolean) {
        _state.value = _state.value.copy(pushToTalkMode = ptt, pttHeld = false)
    }

    fun setPushToTalkHeld(held: Boolean) {
        val cur = _state.value
        if (!cur.permissionGranted) return
        _state.value = cur.copy(
            pttHeld = held,
            micEnabled = if (held) true else cur.micEnabled,
            talking = held
        )
        if (held && captureJob == null) {
            startCaptureLoop()
        }
    }

    fun toggleDeafen() {
        _state.value = _state.value.copy(deafened = !_state.value.deafened)
    }

    @SuppressLint("MissingPermission")
    private fun startCaptureLoop() {
        if (captureJob?.isActive == true) return
        captureJob = scope.launch {
            try {
                val minBuf = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(chunkSamples * 2)

                val recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    Log.w(TAG, "AudioRecord failed to initialize on this device")
                    recorder.release()
                    return@launch
                }
                audioRecord = recorder
                recorder.startRecording()

                val pcmBuffer = ShortArray(chunkSamples)
                val mulawBytes = ByteArray(chunkSamples)

                while (isActive && (_state.value.micEnabled || _state.value.pttHeld)) {
                    val read = recorder.read(pcmBuffer, 0, pcmBuffer.size)
                    if (read <= 0) continue

                    // Compute normalized RMS voice level
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = pcmBuffer[i].toDouble() / 32768.0
                        sumSq += s * s
                    }
                    val rms = sqrt(sumSq / read).toFloat()
                    val level = (rms * 5.2f).coerceIn(0f, 1f)

                    val cur = _state.value
                    val shouldTransmit = if (cur.pushToTalkMode) cur.pttHeld else (level > 0.09f)
                    _state.value = cur.copy(
                        talking = shouldTransmit,
                        voiceLevel = if (shouldTransmit) level.coerceAtLeast(0.18f) else level * 0.25f
                    )

                    if (shouldTransmit) {
                        for (i in 0 until read) {
                            mulawBytes[i] = linearToMuLaw(pcmBuffer[i])
                        }
                        val base64 = Base64.encodeToString(mulawBytes, 0, read, Base64.NO_WRAP)
                        val dur = (read * 1000) / sampleRate
                        onEncodedPacketReady(base64, sampleRate, dur.coerceIn(100, 1500))
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Voice capture loop stopped: ${e.message}")
            } finally {
                releaseRecorder()
                _state.value = _state.value.copy(talking = false, voiceLevel = 0f)
            }
        }
    }

    private fun stopCaptureLoop() {
        captureJob?.cancel()
        captureJob = null
        releaseRecorder()
    }

    private fun releaseRecorder() {
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
    }

    fun playIncomingPacket(packetId: String, senderName: String, audioBase64: String, pktSampleRate: Int) {
        if (_state.value.deafened) return
        synchronized(playedPacketIds) {
            if (!playedPacketIds.add(packetId)) return
            if (playedPacketIds.size > 80) {
                val first = playedPacketIds.firstOrNull()
                if (first != null) playedPacketIds.remove(first)
            }
        }

        scope.launch {
            try {
                val mulaw = Base64.decode(audioBase64, Base64.DEFAULT)
                if (mulaw.isEmpty()) return@launch
                val pcm = ShortArray(mulaw.size) { idx -> muLawToLinear(mulaw[idx]) }

                val track = ensureAudioTrack(pktSampleRate.coerceIn(4000, 16000)) ?: return@launch
                _state.value = _state.value.copy(activeSpeakerName = senderName)
                track.write(pcm, 0, pcm.size)
            } catch (e: Exception) {
                Log.w(TAG, "Voice playback failed: ${e.message}")
            }
        }
    }

    private fun ensureAudioTrack(rate: Int): AudioTrack? {
        val existing = audioTrack
        if (existing != null && existing.state == AudioTrack.STATE_INITIALIZED) {
            if (existing.playState != AudioTrack.PLAYSTATE_PLAYING) existing.play()
            return existing
        }
        val minBuf = AudioTrack.getMinBufferSize(
            rate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chunkSamples * 2)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            return null
        }
        track.play()
        audioTrack = track
        return track
    }

    fun release() {
        stopCaptureLoop()
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null
        scope.cancel()
    }

    // Standard ITU-T G.711 mu-law codec (16-bit PCM <-> 8-bit mu-law)
    private fun linearToMuLaw(sample: Short): Byte {
        val bias = 0x84
        val clip = 32635
        var s = sample.toInt()
        val sign = if (s < 0) 0x80 else 0
        if (s < 0) s = -s
        if (s > clip) s = clip
        s += bias
        var exponent = 7
        var expMask = 0x4000
        while ((s and expMask) == 0 && exponent > 0) {
            exponent--
            expMask = expMask shr 1
        }
        val mantissa = (s shr (exponent + 3)) and 0x0F
        return (sign or (exponent shl 4) or mantissa).inv().toByte()
    }

    private fun muLawToLinear(uVal: Byte): Short {
        val u = uVal.toInt().inv() and 0xFF
        val sign = u and 0x80
        val exponent = (u shr 4) and 0x07
        val mantissa = u and 0x0F
        var sample = ((mantissa shl 3) + 0x84) shl exponent
        sample -= 0x84
        return (if (sign != 0) -sample else sample).coerceIn(-32768, 32767).toShort()
    }

    companion object {
        private const val TAG = "VoiceChatManager"
    }
}
