package com.jingerlab.wakegauntlet

import android.app.*
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import kotlin.random.Random

enum class GauntletStage {
    IDLE,
    STAGE_1_FINGER_BALL,
    STAGE_2_ROOM_LIGHT,
    STAGE_3A_FACE_GAZE,
    STAGE_3B_HEAD_EXERCISES,
    STAGE_4_PUZZLE_OR_MAZE,
    STAGE_5_COGNITIVE_SPRINT,
    COMPLETED
}

class AlarmForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "wake_gauntlet_channel"
        const val ACTION_START_ALARM = "START_ALARM"
        const val ACTION_START_TEST = "START_TEST"
        const val ACTION_EXIT_TEST = "EXIT_TEST"
        const val ACTION_SILENCE_FOR_GAUNTLET = "SILENCE_FOR_GAUNTLET"
        const val ACTION_FAIL_AND_RESET = "FAIL_AND_RESET"
        const val ACTION_DISMISS_COMPLETE = "DISMISS_COMPLETE"

        val currentStage = MutableStateFlow(GauntletStage.IDLE)
        val penaltyBeepActive = MutableStateFlow(false)
        val resetCount = MutableStateFlow(0)
        val isTestMode = MutableStateFlow(false)
    }

    private var player: ExoPlayer? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watchdogJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_ALARM -> {
                isTestMode.value = false
                resetCount.value = 0
                penaltyBeepActive.value = false
                currentStage.value = GauntletStage.STAGE_1_FINGER_BALL
                startForegroundWithFullScreen()
                playAlarmAudio(isPenalty = false)
                launchActivity()
            }
            ACTION_START_TEST -> {
                isTestMode.value = true
                resetCount.value = 0
                penaltyBeepActive.value = false
                currentStage.value = GauntletStage.STAGE_1_FINGER_BALL
                startForegroundWithFullScreen()
                playAlarmAudio(isPenalty = false)
                launchActivity()
            }
            ACTION_EXIT_TEST -> {
                if (isTestMode.value) {
                    watchdogJob?.cancel()
                    player?.stop()
                    player?.release()
                    player = null
                    isTestMode.value = false
                    penaltyBeepActive.value = false
                    currentStage.value = GauntletStage.IDLE
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            ACTION_SILENCE_FOR_GAUNTLET -> {
                player?.pause()
                penaltyBeepActive.value = false
                currentStage.value = GauntletStage.STAGE_2_ROOM_LIGHT
                armRandomWatchdog()
            }
            ACTION_FAIL_AND_RESET -> {
                resetCount.value += 1
                player?.pause()
                currentStage.value = GauntletStage.STAGE_1_FINGER_BALL
                scheduleRandomPenaltyBeep()
            }
            ACTION_DISMISS_COMPLETE -> {
                watchdogJob?.cancel()
                player?.stop()
                player?.release()
                player = null
                isTestMode.value = false
                currentStage.value = GauntletStage.COMPLETED
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun armRandomWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = serviceScope.launch {
            delay(420_000L)
            if (currentStage.value != GauntletStage.COMPLETED && currentStage.value != GauntletStage.IDLE) {
                resetCount.value += 1
                currentStage.value = GauntletStage.STAGE_1_FINGER_BALL
                scheduleRandomPenaltyBeep()
            }
        }
    }

    private fun scheduleRandomPenaltyBeep() {
        watchdogJob?.cancel()
        watchdogJob = serviceScope.launch {
            val randomDelayMs = Random.nextLong(15_000L, 135_000L)
            delay(randomDelayMs)
            if (currentStage.value != GauntletStage.COMPLETED && currentStage.value != GauntletStage.IDLE) {
                penaltyBeepActive.value = true
                playAlarmAudio(isPenalty = true)
                launchActivity()
            }
        }
    }

    private fun playAlarmAudio(isPenalty: Boolean) {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)

        player?.release()
        player = ExoPlayer.Builder(this).build().apply {
            val attrs = androidx.media3.common.AudioAttributes.Builder()
                .setUsage(androidx.media3.common.C.USAGE_ALARM)
                .setContentType(androidx.media3.common.C.CONTENT_TYPE_MUSIC)
                .build()
            setAudioAttributes(attrs, false)

            val cachedSong = File(filesDir, "tonight_alarm.mp3")
            val mediaUri: Uri = if (!isPenalty && cachedSong.exists() && cachedSong.length() > 100_000L) {
                Uri.fromFile(cachedSong)
            } else {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            }

            setMediaItem(MediaItem.fromUri(mediaUri))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            play()
        }
    }

    private fun startForegroundWithFullScreen() {
        val fullScreenIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this, 0, fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(if (isTestMode.value) "WakeGauntlet (Test Mode)" else "WakeGauntlet Active")
            .setContentText("Complete all checks to dismiss alarm.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setOngoing(true)
            .build()

        startForeground(1001, notification)
    }

    private fun launchActivity() {
        val i = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(i)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID, "Alarm Gauntlet", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            setSound(null, null)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onDestroy() {
        watchdogJob?.cancel()
        player?.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
