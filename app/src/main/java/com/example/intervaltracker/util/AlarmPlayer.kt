package com.example.intervaltracker.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.intervaltracker.data.PreferencesManager

object AlarmPlayer {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activePlayer: MediaPlayer? = null

    fun playAlert(context: Context) {
        val appCtx = context.applicationContext
        val prefs = PreferencesManager(appCtx)
        val audioManager = appCtx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val alarmVol = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)

        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // 1. Vibration with USAGE_ALARM so background vibration is not suppressed
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appCtx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 300, 180, 300, 180, 450)
            val effect = VibrationEffect.createWaveform(pattern, -1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                vibrator.vibrate(effect, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_ALARM))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, alarmAttrs)
            }
        }

        // 2. Multi-level audio fallback via USAGE_ALARM
        val candidateUris = listOfNotNull(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        ).distinct()

        var playedMethod: String? = null
        stopCurrent()

        for ((idx, uri) in candidateUris.withIndex()) {
            val ok = runCatching {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(alarmAttrs)
                    setDataSource(appCtx, uri)
                    isLooping = false
                    prepare()
                    setOnCompletionListener { player ->
                        runCatching { player.release() }
                        if (activePlayer === player) activePlayer = null
                    }
                    start()
                }
                activePlayer = mp
                // Cap playback at 4 seconds so alarm tone never loops indefinitely
                mainHandler.postDelayed({ stopCurrent() }, 4_000L)
                true
            }.getOrDefault(false)

            if (ok) {
                playedMethod = "MediaPlayer(#${idx + 1})"
                break
            }
        }

        if (playedMethod == null) {
            val fallbackOk = runCatching {
                val uri = candidateUris.firstOrNull() ?: return@runCatching false
                val ringtone = RingtoneManager.getRingtone(appCtx, uri) ?: return@runCatching false
                ringtone.audioAttributes = alarmAttrs
                ringtone.play()
                mainHandler.postDelayed({ runCatching { ringtone.stop() } }, 4_000L)
                true
            }.getOrDefault(false)
            playedMethod = if (fallbackOk) "Ringtone兜底" else "播放失败"
        }

        prefs.log("响铃与振动完成：$playedMethod | 闹钟音量 $alarmVol/$maxVol")
    }

    private fun stopCurrent() {
        runCatching {
            activePlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        activePlayer = null
    }
}
