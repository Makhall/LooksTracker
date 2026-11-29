package com.looks.app.location

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * Owns the 30-second alarm stream, vibration, alarm-volume raise/restore and
 * the partial wake lock for a ring.
 */
class RingPlayback(private val context: Context) {
    private var player: MediaPlayer? = null
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var previousAlarmVolume: Int? = null
    private var started = false

    fun start() {
        if (started) return
        started = true
        acquireWakeLock()
        startVibration()
        raiseAlarmVolume()
        startAudio()
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        runCatching { ringtone?.stop() }
        ringtone = null
        runCatching { vibrator?.cancel() }
        vibrator = null
        restoreAlarmVolume()
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun acquireWakeLock() {
        runCatching {
            val power = context.getSystemService(PowerManager::class.java) ?: return
            wakeLock = power.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "Looks:Ring",
            ).apply {
                setReferenceCounted(false)
                acquire(35_000L)
            }
        }
    }

    private fun startVibration() {
        runCatching {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
            val pattern = longArrayOf(0L, 700L, 400L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        }
    }

    private fun raiseAlarmVolume() {
        runCatching {
            val audio = context.getSystemService(AudioManager::class.java) ?: return
            val current = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            previousAlarmVolume = current
            if (current == 0) {
                val target = (audio.getStreamMaxVolume(AudioManager.STREAM_ALARM) / 2)
                    .coerceAtLeast(1)
                audio.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
            }
        }.onFailure {
            Log.w("LooksRing", "Could not raise alarm volume: ${it.message}")
        }
    }

    private fun restoreAlarmVolume() {
        val previous = previousAlarmVolume ?: return
        previousAlarmVolume = null
        runCatching {
            val audio = context.getSystemService(AudioManager::class.java) ?: return
            audio.setStreamVolume(AudioManager.STREAM_ALARM, previous, 0)
        }
    }

    private fun startAudio() {
        val uri = RingNotifications.alarmSoundUri()
        runCatching {
            player = MediaPlayer().apply {
                setAudioAttributes(RingNotifications.alarmAttributes())
                setDataSource(context, uri)
                isLooping = true
                prepare()
                start()
            }
        }.onFailure { error ->
            Log.w("LooksRing", "MediaPlayer failed, trying Ringtone: ${error.message}")
            runCatching {
                ringtone = RingtoneManager.getRingtone(context, uri).apply {
                    audioAttributes = RingNotifications.alarmAttributes()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        isLooping = true
                    }
                    play()
                }
            }
        }
    }
}
