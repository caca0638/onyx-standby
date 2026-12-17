package com.standby.amoled.system

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

@Immutable
enum class PomodoroSoundStyle(val id: String) {
    ZEN_BELL("zen"),
    SOFT_CHIME("chime"),
    SYSTEM("system");

    companion object {
        fun fromId(id: String?): PomodoroSoundStyle =
            entries.firstOrNull { it.id == id } ?: ZEN_BELL
    }
}

/**
 * Lightweight, zero-asset Pomodoro completion audio & vibration engine.
 * Synthesizes gentle harmonic chimes on [Dispatchers.Default] via [AudioTrack]
 * with transient ducking audio focus so active music is never stopped abruptly.
 */
class PomodoroAlertPlayer(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val activeLock = Any()
    private var activeJob: Job? = null
    private var activeTrack: AudioTrack? = null
    private var activeRingtone: Ringtone? = null

    fun playPhaseComplete(
        completedPhase: PomodoroPhase,
        soundEnabled: Boolean,
        soundStyle: PomodoroSoundStyle,
        vibrationEnabled: Boolean
    ) {
        if (isTotalSilenceDnd()) return

        if (vibrationEnabled) {
            vibrate(completedPhase)
        }

        if (!soundEnabled) return

        val attrs = resolvePlaybackAttributes() ?: return
        stopActivePlayback()

        synchronized(activeLock) {
            activeJob = scope.launch {
                val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(false)
                    .build()
                val focusGranted = audioManager?.let {
                    runCatching {
                        it.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                    }.getOrDefault(false)
                } == true

                try {
                    when (soundStyle) {
                        PomodoroSoundStyle.SYSTEM -> playSystemChime(attrs)
                        PomodoroSoundStyle.ZEN_BELL,
                        PomodoroSoundStyle.SOFT_CHIME -> playSynthesizedChime(soundStyle, completedPhase, attrs)
                    }
                } catch (_: CancellationException) {
                    // Normal cancellation when overlapping or released
                } catch (_: Throwable) {
                    // Graceful no-op on restricted audio hardware
                } finally {
                    stopActiveResources()
                    if (focusGranted) {
                        runCatching { audioManager.abandonAudioFocusRequest(focusRequest) }
                    }
                }
            }
        }
    }

    fun playPreview(soundStyle: PomodoroSoundStyle) {
        playPhaseComplete(
            completedPhase = PomodoroPhase.FOCUS,
            soundEnabled = true,
            soundStyle = soundStyle,
            vibrationEnabled = false
        )
    }

    fun release() {
        stopActivePlayback()
        scope.cancel()
    }

    private fun stopActivePlayback() {
        synchronized(activeLock) {
            activeJob?.cancel()
            activeJob = null
        }
        stopActiveResources()
    }

    private fun stopActiveResources() {
        val trackToStop: AudioTrack?
        val ringtoneToStop: Ringtone?
        synchronized(activeLock) {
            trackToStop = activeTrack
            activeTrack = null
            ringtoneToStop = activeRingtone
            activeRingtone = null
        }
        runCatching {
            trackToStop?.pause()
            trackToStop?.flush()
            trackToStop?.stop()
        }
        runCatching { trackToStop?.release() }
        runCatching { ringtoneToStop?.stop() }
    }

    private suspend fun playSynthesizedChime(
        style: PomodoroSoundStyle,
        completedPhase: PomodoroPhase,
        attrs: AudioAttributes
    ) {
        val pcm = generateChimeSamples(style, completedPhase, SAMPLE_RATE)
        if (pcm.isEmpty()) return

        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()

        synchronized(activeLock) {
            activeTrack = track
        }

        val written = track.write(pcm, 0, pcm.size)
        if (written <= 0) return

        track.play()
        val durationMs = (pcm.size * 1000L) / SAMPLE_RATE
        delay(durationMs + 120L)
    }

    private suspend fun playSystemChime(attrs: AudioAttributes) {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: return
        val ringtone = RingtoneManager.getRingtone(appContext, uri) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { ringtone.audioAttributes = attrs }
        }
        synchronized(activeLock) {
            activeRingtone = ringtone
        }
        ringtone.play()
        delay(SYSTEM_RING_TIMEOUT_MS)
    }

    private fun resolvePlaybackAttributes(): AudioAttributes? {
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return buildAudioAttributes(AudioAttributes.USAGE_ALARM)
        val alarmVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_ALARM) }.getOrDefault(1)
        val mediaVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1)
        val usage = when {
            alarmVol > 0 -> AudioAttributes.USAGE_ALARM
            mediaVol > 0 -> AudioAttributes.USAGE_MEDIA
            else -> return null
        }
        return buildAudioAttributes(usage)
    }

    private fun buildAudioAttributes(usage: Int): AudioAttributes {
        return AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }

    private fun isTotalSilenceDnd(): Boolean {
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        return nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE
    }

    private fun vibrate(completedPhase: PomodoroPhase) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator?.hasVibrator() != true) return

        val (timings, amplitudes) = if (completedPhase == PomodoroPhase.FOCUS) {
            longArrayOf(0L, 140L, 110L, 220L) to intArrayOf(0, 180, 0, 220)
        } else {
            longArrayOf(0L, 100L, 90L, 100L) to intArrayOf(0, 170, 0, 170)
        }

        runCatching {
            val effect = if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, buildAudioAttributes(AudioAttributes.USAGE_ALARM))
            }
        }
    }

    companion object {
        const val SAMPLE_RATE = 24_000
        private const val SYSTEM_RING_TIMEOUT_MS = 2_500L
        private const val MAX_OUTPUT_GAIN = 0.52

        private data class ChimeNote(
            val freqHz: Double,
            val startSec: Double,
            val decayRate: Double,
            val attackSec: Double
        )

        /**
         * Pure PCM chime synthesizer (16-bit mono) used by [AudioTrack] and verified in JVM unit tests.
         */
        fun generateChimeSamples(
            style: PomodoroSoundStyle,
            completedPhase: PomodoroPhase,
            sampleRate: Int = SAMPLE_RATE
        ): ShortArray {
            if (style == PomodoroSoundStyle.SYSTEM || sampleRate <= 0) {
                return ShortArray(0)
            }

            val (notes, totalDurationSec) = when (style) {
                PomodoroSoundStyle.ZEN_BELL -> if (completedPhase == PomodoroPhase.FOCUS) {
                    listOf(
                        ChimeNote(freqHz = 523.25, startSec = 0.00, decayRate = 4.2, attackSec = 0.012),
                        ChimeNote(freqHz = 659.25, startSec = 0.24, decayRate = 4.2, attackSec = 0.012),
                        ChimeNote(freqHz = 783.99, startSec = 0.48, decayRate = 4.0, attackSec = 0.012)
                    ) to 1.55
                } else {
                    listOf(
                        ChimeNote(freqHz = 783.99, startSec = 0.00, decayRate = 5.0, attackSec = 0.012),
                        ChimeNote(freqHz = 1046.50, startSec = 0.22, decayRate = 4.8, attackSec = 0.012)
                    ) to 1.20
                }

                PomodoroSoundStyle.SOFT_CHIME -> if (completedPhase == PomodoroPhase.FOCUS) {
                    listOf(
                        ChimeNote(freqHz = 587.33, startSec = 0.00, decayRate = 6.5, attackSec = 0.008),
                        ChimeNote(freqHz = 880.00, startSec = 0.18, decayRate = 6.2, attackSec = 0.008)
                    ) to 0.95
                } else {
                    listOf(
                        ChimeNote(freqHz = 659.25, startSec = 0.00, decayRate = 6.5, attackSec = 0.008),
                        ChimeNote(freqHz = 987.77, startSec = 0.16, decayRate = 6.2, attackSec = 0.008)
                    ) to 0.90
                }

                PomodoroSoundStyle.SYSTEM -> emptyList<ChimeNote>() to 0.0
            }

            val totalSamples = (totalDurationSec * sampleRate).roundToInt().coerceAtLeast(1)
            val buffer = DoubleArray(totalSamples)

            for (note in notes) {
                val startIdx = (note.startSec * sampleRate).roundToInt().coerceAtLeast(0)
                for (i in startIdx until totalSamples) {
                    val t = (i - startIdx).toDouble() / sampleRate.toDouble()
                    val attack = if (note.attackSec > 0.0 && t < note.attackSec) {
                        t / note.attackSec
                    } else {
                        1.0
                    }
                    val envelope = attack * exp(-note.decayRate * t)
                    if (t > note.attackSec && envelope < 0.0005) break
                    val basePhase = 2.0 * PI * note.freqHz * t
                    val wave = 0.68 * sin(basePhase) +
                        0.22 * sin(2.0 * basePhase) +
                        0.10 * sin(3.0 * basePhase)
                    buffer[i] += wave * envelope
                }
            }

            return ShortArray(totalSamples) { i ->
                val normalized = (buffer[i] * MAX_OUTPUT_GAIN).coerceIn(-0.88, 0.88)
                (normalized * Short.MAX_VALUE).roundToInt().toShort()
            }
        }
    }
}
