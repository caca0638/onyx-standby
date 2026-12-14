package com.standby.amoled.classic.system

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
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.standby.amoled.classic.core.PomodoroPhase
import com.standby.amoled.classic.core.PomodoroSoundStyle
import com.standby.amoled.classic.core.PomodoroState
import java.util.concurrent.Executors

/**
 * Zero-asset Pomodoro audio & vibration engine compatible with Android 4.4–7.1 (API 19+).
 */
class ClassicPomodoroAudio(context: Context) {

    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val lock = Any()

    @Volatile
    private var playbackGeneration: Int = 0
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

        val streamType = resolveStreamType() ?: return
        val gen: Int
        synchronized(lock) {
            playbackGeneration++
            gen = playbackGeneration
        }
        stopActiveResources()

        executor.execute {
            if (playbackGeneration != gen) return@execute
            val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            var focusTokenApi26: Any? = null
            var focusGranted = false

            if (audioManager != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val res = Api26AudioHelper.requestFocus(audioManager, streamType)
                    focusTokenApi26 = res
                    focusGranted = res != null
                } else {
                    @Suppress("DEPRECATION")
                    focusGranted = runCatching {
                        audioManager.requestAudioFocus(
                            null,
                            streamType,
                            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                        ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                    }.getOrDefault(false)
                }
            }

            try {
                when (soundStyle) {
                    PomodoroSoundStyle.SYSTEM -> playSystemChime(streamType, gen)
                    PomodoroSoundStyle.ZEN_BELL,
                    PomodoroSoundStyle.SOFT_CHIME -> playSynthesizedChime(soundStyle, completedPhase, streamType, gen)
                }
            } catch (_: Throwable) {
                // Graceful fallback on restricted devices
            } finally {
                stopActiveResources()
                if (focusGranted && audioManager != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusTokenApi26 != null) {
                        Api26AudioHelper.abandonFocus(audioManager, focusTokenApi26)
                    } else {
                        @Suppress("DEPRECATION")
                        runCatching { audioManager.abandonAudioFocus(null) }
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
        synchronized(lock) {
            playbackGeneration++
        }
        stopActiveResources()
        executor.shutdownNow()
    }

    private fun stopActiveResources() {
        val track: AudioTrack?
        val ringtone: Ringtone?
        synchronized(lock) {
            track = activeTrack
            activeTrack = null
            ringtone = activeRingtone
            activeRingtone = null
        }
        runCatching {
            track?.pause()
            track?.flush()
            track?.stop()
        }
        runCatching { track?.release() }
        runCatching { ringtone?.stop() }
    }

    private fun playSynthesizedChime(
        style: PomodoroSoundStyle,
        completedPhase: PomodoroPhase,
        streamType: Int,
        gen: Int
    ) {
        val pcm = PomodoroState.generateChimeSamples(style, completedPhase, PomodoroState.SAMPLE_RATE)
        if (pcm.isEmpty() || playbackGeneration != gen) return

        val bufferBytes = pcm.size * 2
        val track = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Api23AudioHelper.createStaticTrack(streamType, PomodoroState.SAMPLE_RATE, bufferBytes)
        } else {
            @Suppress("DEPRECATION")
            AudioTrack(
                streamType,
                PomodoroState.SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferBytes,
                AudioTrack.MODE_STATIC
            )
        }

        synchronized(lock) {
            if (playbackGeneration != gen) {
                runCatching { track.release() }
                return
            }
            activeTrack = track
        }

        val written = track.write(pcm, 0, pcm.size)
        if (written <= 0 || playbackGeneration != gen) return

        track.play()
        val durationMs = (pcm.size * 1000L) / PomodoroState.SAMPLE_RATE + 120L
        sleepChecked(durationMs, gen)
    }

    private fun playSystemChime(streamType: Int, gen: Int) {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: return
        val ringtone = RingtoneManager.getRingtone(appContext, uri) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Api28AudioHelper.setAttributes(ringtone, streamType)
        } else {
            @Suppress("DEPRECATION")
            runCatching { ringtone.streamType = streamType }
        }
        synchronized(lock) {
            if (playbackGeneration != gen) return
            activeRingtone = ringtone
        }
        ringtone.play()
        sleepChecked(2_500L, gen)
    }

    private fun sleepChecked(totalMs: Long, gen: Int) {
        var remaining = totalMs
        while (remaining > 0L && playbackGeneration == gen) {
            val step = minOf(remaining, 100L)
            try {
                Thread.sleep(step)
            } catch (_: InterruptedException) {
                return
            }
            remaining -= step
        }
    }

    private fun resolveStreamType(): Int? {
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return AudioManager.STREAM_ALARM
        val alarmVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_ALARM) }.getOrDefault(1)
        val mediaVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1)
        return when {
            alarmVol > 0 -> AudioManager.STREAM_ALARM
            mediaVol > 0 -> AudioManager.STREAM_MUSIC
            else -> null
        }
    }

    private fun isTotalSilenceDnd(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        return Api23AudioHelper.isTotalSilenceDnd(appContext)
    }

    private fun vibrate(completedPhase: PomodoroPhase) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Api31VibratorHelper.defaultVibrator(appContext)
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator?.hasVibrator() != true) return

        val timings = if (completedPhase == PomodoroPhase.FOCUS) {
            longArrayOf(0L, 140L, 110L, 220L)
        } else {
            longArrayOf(0L, 100L, 90L, 100L)
        }
        val amplitudes = if (completedPhase == PomodoroPhase.FOCUS) {
            intArrayOf(0, 180, 0, 220)
        } else {
            intArrayOf(0, 170, 0, 170)
        }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Api26AudioHelper.vibrateWaveform(vibrator, timings, amplitudes)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, -1)
            }
        }
    }
}

@android.annotation.TargetApi(Build.VERSION_CODES.LOLLIPOP)
private object Api21AudioHelper {
    fun buildAttributes(streamType: Int): AudioAttributes {
        val usage = if (streamType == AudioManager.STREAM_ALARM) {
            AudioAttributes.USAGE_ALARM
        } else {
            AudioAttributes.USAGE_MEDIA
        }
        return AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }
}

@android.annotation.TargetApi(Build.VERSION_CODES.M)
private object Api23AudioHelper {
    fun createStaticTrack(streamType: Int, sampleRate: Int, bufferBytes: Int): AudioTrack {
        return AudioTrack.Builder()
            .setAudioAttributes(Api21AudioHelper.buildAttributes(streamType))
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(bufferBytes)
            .build()
    }

    fun isTotalSilenceDnd(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        return nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE
    }
}

@android.annotation.TargetApi(Build.VERSION_CODES.O)
private object Api26AudioHelper {
    fun requestFocus(audioManager: AudioManager, streamType: Int): Any? {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(Api21AudioHelper.buildAttributes(streamType))
            .setWillPauseWhenDucked(false)
            .build()
        val granted = runCatching {
            audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }.getOrDefault(false)
        return if (granted) req else null
    }

    fun abandonFocus(audioManager: AudioManager, token: Any) {
        val req = token as? AudioFocusRequest ?: return
        runCatching { audioManager.abandonAudioFocusRequest(req) }
    }

    fun vibrateWaveform(vibrator: Vibrator, timings: LongArray, amplitudes: IntArray) {
        val effect = if (vibrator.hasAmplitudeControl()) {
            VibrationEffect.createWaveform(timings, amplitudes, -1)
        } else {
            VibrationEffect.createWaveform(timings, -1)
        }
        vibrator.vibrate(effect)
    }
}

@android.annotation.TargetApi(Build.VERSION_CODES.P)
private object Api28AudioHelper {
    fun setAttributes(ringtone: Ringtone, streamType: Int) {
        runCatching { ringtone.audioAttributes = Api21AudioHelper.buildAttributes(streamType) }
    }
}

@android.annotation.TargetApi(Build.VERSION_CODES.S)
private object Api31VibratorHelper {
    fun defaultVibrator(context: Context): Vibrator? {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        return vm?.defaultVibrator
    }
}
