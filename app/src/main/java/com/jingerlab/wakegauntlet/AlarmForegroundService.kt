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
    SNOOZING,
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
        const val ACTION_SNOOZE = "SNOOZE"
        const val ACTION_SILENCE_FOR_GAUNTLET = "SILENCE_FOR_GAUNTLET"
        const val ACTION_FAIL_AND_RESET = "FAIL_AND_RESET"
        const val ACTION_DISMISS_COMPLETE = "DISMISS_COMPLETE"

        const val MAX_SNOOZES = 2
        const val SNOOZE_DURATION_MS = 4 * 60 * 1000L // 4 minutes
        const val BASE_QUIZ_QUESTIONS = 10
        const val SNOOZE_QUESTION_PENALTY = 3

        val currentStage = MutableStateFlow(GauntletStage.IDLE)
        val penaltyBeepActive = MutableStateFlow(false)
        val resetCount = MutableStateFlow(0)
        val isTestMode = MutableStateFlow(false)
        val snoozesUsed = MutableStateFlow(0)
        val snoozeEndsAtMillis = MutableStateFlow(0L)
        val isAudioRinging = MutableStateFlow(false)
    }

    private var player: ExoPlayer? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watchdogJob: Job? = null
    private var volumeLockJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    private fun isActivelyEngagedInGauntlet(): Boolean {
        return when (currentStage.value) {
            GauntletStage.STAGE_2_ROOM_LIGHT,
            GauntletStage.STAGE_3A_FACE_GAZE,
            GauntletStage.STAGE_3B_HEAD_EXERCISES,
            GauntletStage.STAGE_4_PUZZLE_OR_MAZE,
            GauntletStage.STAGE_5_COGNITIVE_SPRINT -> true
            else -> false
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_ALARM -> {
                // If user is already awake & actively progressing through Stages 2-5,
                // absorb the backup alarm silently without wiping their progress.
                if (isActivelyEngagedInGauntlet()) {
                    return START_STICKY
                }

                // Otherwise (IDLE, COMPLETED, SNOOZING, or stuck/failed in STAGE_1),
                // promote this incoming alarm to primary and reset cleanly.
                watchdogJob?.cancel()
                isTestMode.value = false
                resetCount.value = 0
                snoozesUsed.value = 0
                snoozeEndsAtMillis.value = 0L
                penaltyBeepActive.value = false
                currentStage.value = GauntletStage.STAGE_1_FINGER_BALL
                startForegroundWithFullScreen()
                playAlarmAudio(isPenalty = false)
                launchActivity()
            }
            ACTION_START_TEST -> {
                watchdogJob?.cancel()
                isTestMode.value = true
                resetCount.value = 0
                snoozesUsed.value = 0
                snoozeEndsAtMillis.value = 0L
                penaltyBeepActive.value = false
                currentStage.value = GauntletStage.STAGE_1_FINGER_BALL
                startForegroundWithFullScreen()
                playAlarmAudio(isPenalty = false)
                launchActivity()
            }
            ACTION_EXIT_TEST -> {
                if (isTestMode.value) {
                    stopAllTimersAndAudio()
                    isTestMode.value = false
                    snoozesUsed.value = 0
                    penaltyBeepActive.value = false
                    currentStage.value = GauntletStage.IDLE
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            ACTION_SNOOZE -> {
                if (snoozesUsed.value < MAX_SNOOZES && currentStage.value == GauntletStage.STAGE_1_FINGER_BALL) {
                    snoozesUsed.value += 1
                    stopAudioPlayback()
                    penaltyBeepActive.value = false
                    val wakeAt = System.currentTimeMillis() + SNOOZE_DURATION_MS
                    snoozeEndsAtMillis.value = wakeAt
                    currentStage.value = GauntletStage.SNOOZING

                    watchdogJob?.cancel()
                    watchdogJob = serviceScope.launch {
                        delay(SNOOZE_DURATION_MS)
                        if (currentStage.value == GauntletStage.SNOOZING) {
                            snoozeEndsAtMillis.value = 0L
                            currentStage.value = GauntletStage.STAGE_1_FINGER_BALL
                            playAlarmAudio(isPenalty = false)
                            launchActivity()
                        }
                    }
                }
            }
            ACTION_SILENCE_FOR_GAUNTLET -> {
                stopAudioPlayback()
                penaltyBeepActive.value = false
                currentStage.value = GauntletStage.STAGE_2_ROOM_LIGHT
                armRandomWatchdog()
            }
            ACTION_FAIL_AND_RESET -> {
                resetCount.value += 1
                stopAudioPlayback()
                currentStage.value = GauntletStage.STAGE_1_FINGER_BALL
                scheduleRandomPenaltyBeep()
            }
            ACTION_DISMISS_COMPLETE -> {
                stopAllTimersAndAudio()
                isTestMode.value = false
                snoozesUsed.value = 0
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
            delay(480_000L) // 8-minute overall ceiling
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

    private fun enforceMaxAlarmVolume() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        if (audioManager.getStreamVolume(AudioManager.STREAM_ALARM) < maxVol) {
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)
        }
    }

    private fun playAlarmAudio(isPenalty: Boolean) {
        enforceMaxAlarmVolume()
        isAudioRinging.value = true

        volumeLockJob?.cancel()
        volumeLockJob = serviceScope.launch {
            while (isAudioRinging.value) {
                enforceMaxAlarmVolume()
                delay(500L)
            }
        }

        player?.release()
        player = ExoPlayer.Builder(this).build().apply {
            val attrs = androidx.media3.common.AudioAttributes.Builder()
                .setUsage(androidx.media3.common.C.USAGE_ALARM)
                .setContentType(androidx.media3.common.C.CONTENT_TYPE_MUSIC)
                .build()
            setAudioAttributes(attrs, false)

            val cachedSong = File(filesDir, "tonight_alarm.mp3")
            val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

            val mediaUri: Uri = if (!isPenalty && cachedSong.exists() && cachedSong.length() > 100_000L) {
                Uri.fromFile(cachedSong)
            } else {
                defaultUri
            }

            setMediaItem(MediaItem.fromUri(mediaUri))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            play()
        }
    }

    private fun stopAudioPlayback() {
        isAudioRinging.value = false
        volumeLockJob?.cancel()
        player?.pause()
    }

    private fun stopAllTimersAndAudio() {
        watchdogJob?.cancel()
        isAudioRinging.value = false
        volumeLockJob?.cancel()
        player?.stop()
        player?.release()
        player = null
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
        stopAllTimersAndAudio()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
