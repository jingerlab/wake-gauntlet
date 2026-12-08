package com.jingerlab.wakegauntlet

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

data class AlarmItem(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean
)

object AlarmStorage {
    private const val PREFS_NAME = "wake_prefs"
    private const val KEY_ALARMS = "alarms_json"

    fun loadAlarms(context: Context): List<AlarmItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ALARMS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                AlarmItem(
                    id = obj.getInt("id"),
                    hour = obj.getInt("hour"),
                    minute = obj.getInt("minute"),
                    enabled = obj.getBoolean("enabled")
                )
            }
                .distinctBy { it.hour to it.minute }
                .sortedWith(compareBy({ it.hour }, { it.minute }))
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveAlarms(context: Context, alarms: List<AlarmItem>) {
        val deduped = alarms
            .distinctBy { it.hour to it.minute }
            .sortedWith(compareBy({ it.hour }, { it.minute }))
        val arr = JSONArray()
        deduped.forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("hour", a.hour)
                    put("minute", a.minute)
                    put("enabled", a.enabled)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ALARMS, arr.toString())
            .apply()
    }

    fun nextTriggerMillis(hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }

    fun syncAllAlarms(context: Context, alarms: List<AlarmItem>) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            return
        }

        var earliestEnabledMillis: Long? = null

        for (alarm in alarms) {
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                putExtra("alarm_id", alarm.id)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                alarm.id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (alarm.enabled) {
                val triggerAt = nextTriggerMillis(alarm.hour, alarm.minute)
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, pi), pi)
                if (earliestEnabledMillis == null || triggerAt < earliestEnabledMillis) {
                    earliestEnabledMillis = triggerAt
                }
            } else {
                alarmManager.cancel(pi)
            }
        }

        val wm = WorkManager.getInstance(context)
        if (earliestEnabledMillis != null) {
            val prefetchDelay = (earliestEnabledMillis - System.currentTimeMillis() - TimeUnit.HOURS.toMillis(7))
                .coerceAtLeast(5_000L)

            val prefetchRequest = OneTimeWorkRequestBuilder<EveningTrackWorker>()
                .addTag("evening_track_download")
                .setInitialDelay(prefetchDelay, TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()

            wm.enqueueUniqueWork(
                "evening_track_prefetch",
                ExistingWorkPolicy.REPLACE,
                prefetchRequest
            )
        } else {
            wm.cancelUniqueWork("evening_track_prefetch")
        }
    }
}

class MainActivity : ComponentActivity() {

    private var lightMonitor: RoomLightMonitor? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installCrashHandler()
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        lightMonitor = RoomLightMonitor(this)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val stage by AlarmForegroundService.currentStage.collectAsState()
                val penaltyBeep by AlarmForegroundService.penaltyBeepActive.collectAsState()
                val resetCount by AlarmForegroundService.resetCount.collectAsState()
                val isTestMode by AlarmForegroundService.isTestMode.collectAsState()
                val snoozesUsed by AlarmForegroundService.snoozesUsed.collectAsState()
                val snoozeEndsAt by AlarmForegroundService.snoozeEndsAtMillis.collectAsState()
                val lux by (lightMonitor?.currentLux ?: kotlinx.coroutines.flow.MutableStateFlow(0f)).collectAsState()
                var telemetry by remember { mutableStateOf(FaceTelemetry()) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) {}

                LaunchedEffect(Unit) {
                    delay(600L)
                    val perms = mutableListOf<String>()
                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                        perms.add(Manifest.permission.CAMERA)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        perms.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    if (perms.isNotEmpty()) {
                        permissionLauncher.launch(perms.toTypedArray())
                    }
                }

                val isActiveGauntlet = stage != GauntletStage.IDLE &&
                    stage != GauntletStage.COMPLETED &&
                    stage != GauntletStage.SNOOZING

                DisposableEffect(isActiveGauntlet) {
                    if (isActiveGauntlet) {
                        lightMonitor?.start()
                        val lp = window.attributes
                        lp.screenBrightness = 1.0f
                        window.attributes = lp
                    } else {
                        lightMonitor?.stop()
                    }
                    onDispose { lightMonitor?.stop() }
                }

                BackHandler(enabled = stage != GauntletStage.IDLE && stage != GauntletStage.COMPLETED) {
                    if (isTestMode) {
                        sendServiceAction(AlarmForegroundService.ACTION_EXIT_TEST)
                    }
                }

                if (isActiveGauntlet) {
                    FrontCameraBinder { telemetry = it }
                }

                val onExitTestCallback: (() -> Unit)? = if (isTestMode) {
                    { sendServiceAction(AlarmForegroundService.ACTION_EXIT_TEST) }
                } else null

                val requiredQuestions = AlarmForegroundService.BASE_QUIZ_QUESTIONS +
                    (snoozesUsed * AlarmForegroundService.SNOOZE_QUESTION_PENALTY)

                when (stage) {
                    GauntletStage.IDLE, GauntletStage.COMPLETED -> {
                        HomeDashboardScreen(
                            lastCompleted = stage == GauntletStage.COMPLETED,
                            onRequestPermissions = {
                                val perms = buildList {
                                    add(Manifest.permission.CAMERA)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        add(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                permissionLauncher.launch(perms.toTypedArray())
                            }
                        )
                    }
                    GauntletStage.SNOOZING -> {
                        SnoozingScreen(
                            snoozeEndsAtMillis = snoozeEndsAt,
                            snoozesUsed = snoozesUsed,
                            maxSnoozes = AlarmForegroundService.MAX_SNOOZES,
                            nextQuizCount = requiredQuestions,
                            onExitTest = onExitTestCallback
                        )
                    }
                    GauntletStage.STAGE_1_FINGER_BALL -> {
                        Stage1FingerBallScreen(
                            isPenaltyBeep = penaltyBeep,
                            resetCount = resetCount,
                            snoozesRemaining = (AlarmForegroundService.MAX_SNOOZES - snoozesUsed).coerceAtLeast(0),
                            snoozePenaltyQs = AlarmForegroundService.SNOOZE_QUESTION_PENALTY,
                            onSnooze = { sendServiceAction(AlarmForegroundService.ACTION_SNOOZE) },
                            onExitTest = onExitTestCallback,
                            onCompleted = { sendServiceAction(AlarmForegroundService.ACTION_SILENCE_FOR_GAUNTLET) }
                        )
                    }
                    GauntletStage.STAGE_2_ROOM_LIGHT -> {
                        Stage2RoomLightScreen(
                            lux = lux,
                            frameLuma = telemetry.frameLuma,
                            onExitTest = onExitTestCallback,
                            onLightVerified = { AlarmForegroundService.currentStage.value = GauntletStage.STAGE_3A_FACE_GAZE },
                            onFailReset = { sendServiceAction(AlarmForegroundService.ACTION_FAIL_AND_RESET) }
                        )
                    }
                    GauntletStage.STAGE_3A_FACE_GAZE -> {
                        Stage3AFaceGazeScreen(
                            telemetry = telemetry,
                            onExitTest = onExitTestCallback,
                            onPassed = { AlarmForegroundService.currentStage.value = GauntletStage.STAGE_3B_HEAD_EXERCISES },
                            onFailReset = { sendServiceAction(AlarmForegroundService.ACTION_FAIL_AND_RESET) }
                        )
                    }
                    GauntletStage.STAGE_3B_HEAD_EXERCISES -> {
                        Stage3BHeadExercisesScreen(
                            telemetry = telemetry,
                            onExitTest = onExitTestCallback,
                            onPassed = { AlarmForegroundService.currentStage.value = GauntletStage.STAGE_4_PUZZLE_OR_MAZE },
                            onFailReset = { sendServiceAction(AlarmForegroundService.ACTION_FAIL_AND_RESET) }
                        )
                    }
                    GauntletStage.STAGE_4_PUZZLE_OR_MAZE -> {
                        Stage4PuzzleOrMazeScreen(
                            telemetry = telemetry,
                            lux = lux,
                            onExitTest = onExitTestCallback,
                            onPassed = { AlarmForegroundService.currentStage.value = GauntletStage.STAGE_5_COGNITIVE_SPRINT },
                            onFailReset = { sendServiceAction(AlarmForegroundService.ACTION_FAIL_AND_RESET) }
                        )
                    }
                    GauntletStage.STAGE_5_COGNITIVE_SPRINT -> {
                        Stage5CognitiveSprintScreen(
                            telemetry = telemetry,
                            lux = lux,
                            targetQuestions = requiredQuestions,
                            onExitTest = onExitTestCallback,
                            onSprintComplete = { sendServiceAction(AlarmForegroundService.ACTION_DISMISS_COMPLETE) },
                            onFailReset = { sendServiceAction(AlarmForegroundService.ACTION_FAIL_AND_RESET) }
                        )
                    }
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (AlarmForegroundService.isAudioRinging.value) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_MUTE -> {
                    val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                    audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun installCrashHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val intent = Intent(this, CrashActivity::class.java).apply {
                    putExtra("stacktrace", sw.toString())
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                startActivity(intent)
                exitProcess(1)
            } catch (_: Exception) {
                defaultHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    private fun sendServiceAction(actionName: String) {
        val intent = Intent(this, AlarmForegroundService::class.java).apply {
            action = actionName
        }
        ContextCompat.startForegroundService(this, intent)
    }
}

class CrashActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val trace = intent.getStringExtra("stacktrace") ?: "Unknown error"
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text("APP CRASH LOG", color = Color(0xFFFF5252), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    Text(trace, color = Color.White, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun HomeDashboardScreen(
    lastCompleted: Boolean,
    onRequestPermissions: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("wake_prefs", Context.MODE_PRIVATE) }

    var alarms by remember { mutableStateOf(AlarmStorage.loadAlarms(context)) }
    var cachedTitle by remember { mutableStateOf(prefs.getString("cached_track_title", "None yet") ?: "None yet") }
    var cachedSize by remember { mutableStateOf(prefs.getString("cached_track_size", "") ?: "") }
    var cachedTime by remember { mutableLongStateOf(prefs.getLong("cached_track_time", 0L)) }

    var isDownloading by remember { mutableStateOf(false) }
    var downloadPhaseText by remember { mutableStateOf("Idle") }
    var isPreviewPlaying by remember { mutableStateOf(false) }

    val previewPlayer = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                    isPreviewPlaying = false
                }
            }
        }
        previewPlayer.addListener(listener)
        onDispose {
            previewPlayer.removeListener(listener)
            previewPlayer.release()
        }
    }

    fun stopPreview() {
        if (previewPlayer.isPlaying) {
            previewPlayer.stop()
        }
        isPreviewPlaying = false
    }

    val statusBanner = if (lastCompleted) "Gauntlet cleared! Have a sharp day." else "Active Alarms: ${alarms.count { it.enabled }}"
    val hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    LaunchedEffect(Unit) {
        val wm = WorkManager.getInstance(context)
        while (true) {
            alarms = AlarmStorage.loadAlarms(context)
            val infos = withContext(Dispatchers.IO) {
                wm.getWorkInfosByTag("evening_track_download").get()
            }
            val latest = infos.lastOrNull()
            if (latest != null) {
                when (latest.state) {
                    WorkInfo.State.ENQUEUED -> {
                        isDownloading = true
                        downloadPhaseText = "Queued (waiting for network)..."
                    }
                    WorkInfo.State.RUNNING -> {
                        isDownloading = true
                        downloadPhaseText = latest.progress.getString("status") ?: "Downloading random song..."
                    }
                    WorkInfo.State.SUCCEEDED -> {
                        isDownloading = false
                        downloadPhaseText = "Download complete!"
                        cachedTitle = prefs.getString("cached_track_title", "Ready") ?: "Ready"
                        cachedSize = prefs.getString("cached_track_size", "") ?: ""
                        cachedTime = prefs.getLong("cached_track_time", 0L)
                    }
                    WorkInfo.State.FAILED -> {
                        isDownloading = false
                        val err = latest.outputData.getString("error") ?: "Failed"
                        downloadPhaseText = "Download failed: $err"
                    }
                    else -> {
                        isDownloading = false
                    }
                }
            }
            delay(800L)
        }
    }

    val cachedFile = remember(cachedTime, isDownloading) {
        File(context.filesDir, "tonight_alarm.mp3")
    }
    val fileExists = cachedFile.exists() && cachedFile.length() > 100_000L

    val formattedTime = remember(cachedTime) {
        if (cachedTime > 0L) {
            SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(cachedTime))
        } else {
            "Never"
        }
    }

    fun updateAlarms(updated: List<AlarmItem>) {
        val cleaned = updated
            .distinctBy { it.hour to it.minute }
            .sortedWith(compareBy({ it.hour }, { it.minute }))
        alarms = cleaned
        AlarmStorage.saveAlarms(context, cleaned)
        AlarmStorage.syncAllAlarms(context, cleaned)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(12.dp))
        Text("WAKE GAUNTLET", color = Color(0xFF00E5FF), fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(statusBanner, color = Color(0xFF00E676), fontSize = 14.sp)
        Spacer(Modifier.height(18.dp))

        if (!hasCamera) {
            Button(
                onClick = onRequestPermissions,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252)),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("Grant Camera & Notification Permissions", color = Color.White)
            }
            Spacer(Modifier.height(12.dp))
        }

        // Prevents duplicate HH:MM alarms: re-enables existing time if already present
        Button(
            onClick = {
                val now = Calendar.getInstance()
                TimePickerDialog(context, { _, h, m ->
                    val existing = alarms.find { it.hour == h && it.minute == m }
                    if (existing != null) {
                        updateAlarms(alarms.map {
                            if (it.id == existing.id) it.copy(enabled = true) else it
                        })
                    } else {
                        val newId = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
                        updateAlarms(alarms + AlarmItem(id = newId, hour = h, minute = m, enabled = true))
                    }
                }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true).show()
            },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text("+ Add New Alarm", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(14.dp))

        if (alarms.isEmpty()) {
            Surface(
                color = Color(0xFF151920),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No alarms set yet. Tap '+ Add New Alarm' above.",
                    color = Color.Gray,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(18.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                alarms.forEach { alarm ->
                    Surface(
                        color = Color(0xFF151920),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "%02d:%02d".format(alarm.hour, alarm.minute),
                                    color = if (alarm.enabled) Color.White else Color.Gray,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (alarm.enabled) "Scheduled" else "Off",
                                    color = if (alarm.enabled) Color(0xFF00E676) else Color.Gray,
                                    fontSize = 12.sp
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = alarm.enabled,
                                    onCheckedChange = { checked ->
                                        updateAlarms(alarms.map {
                                            if (it.id == alarm.id) it.copy(enabled = checked) else it
                                        })
                                    }
                                )
                                Spacer(Modifier.width(8.dp))
                                TextButton(
                                    onClick = {
                                        val intent = Intent(context, AlarmReceiver::class.java).apply {
                                            putExtra("alarm_id", alarm.id)
                                        }
                                        val pi = PendingIntent.getBroadcast(
                                            context, alarm.id, intent,
                                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                                        )
                                        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi)
                                        updateAlarms(alarms.filterNot { it.id == alarm.id })
                                    },
                                    contentPadding = PaddingValues(4.dp)
                                ) {
                                    Text("✕", color = Color(0xFFFF5252), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        OutlinedButton(
            onClick = {
                stopPreview()
                val req = OneTimeWorkRequestBuilder<EveningTrackWorker>()
                    .addTag("evening_track_download")
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    "manual_track_download",
                    ExistingWorkPolicy.REPLACE,
                    req
                )
            },
            enabled = !isDownloading,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text(if (isDownloading) "Downloading Music Track..." else "Fetch New Random Song Now")
        }

        Spacer(Modifier.height(12.dp))

        Surface(
            color = Color(0xFF151920),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    text = when {
                        isDownloading -> "STATUS: DOWNLOADING SONG"
                        fileExists -> "STATUS: SONG READY FOR MORNING"
                        else -> "STATUS: NO SONG CACHED (USING DEFAULT ALARM)"
                    },
                    color = when {
                        isDownloading -> Color(0xFFFFAB40)
                        fileExists -> Color(0xFF00E676)
                        else -> Color(0xFFFF5252)
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                if (isDownloading) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = Color(0xFFFFAB40)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(downloadPhaseText, color = Color.LightGray, fontSize = 12.sp)
                } else {
                    Spacer(Modifier.height(6.dp))
                    Text("Song: $cachedTitle", color = Color.White, fontSize = 13.sp, maxLines = 2)
                    if (fileExists) {
                        Text("Size: $cachedSize  •  Fetched: $formattedTime", color = Color.Gray, fontSize = 12.sp)
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                if (isPreviewPlaying) {
                                    stopPreview()
                                } else {
                                    previewPlayer.stop()
                                    previewPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(cachedFile)))
                                    previewPlayer.prepare()
                                    previewPlayer.play()
                                    isPreviewPlaying = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPreviewPlaying) Color(0xFFFF5252) else Color(0xFF00B0FF)
                            ),
                            modifier = Modifier.fillMaxWidth().height(42.dp)
                        ) {
                            Text(
                                text = if (isPreviewPlaying) "■ Stop Song Preview" else "▶ Play & Check Cached Song",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else if (downloadPhaseText.startsWith("Download failed")) {
                        Text(downloadPhaseText, color = Color(0xFFFF5252), fontSize = 12.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        TextButton(onClick = {
            stopPreview()
            if (!hasCamera) {
                onRequestPermissions()
            } else {
                val i = Intent(context, AlarmForegroundService::class.java).apply {
                    action = AlarmForegroundService.ACTION_START_TEST
                }
                ContextCompat.startForegroundService(context, i)
            }
        }) {
            Text("Test Full Gauntlet Now (With Exit Option)", color = Color(0xFFFF9800))
        }
    }
}
