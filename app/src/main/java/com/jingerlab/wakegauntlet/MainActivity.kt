package com.jingerlab.wakegauntlet

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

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

                DisposableEffect(stage) {
                    if (stage != GauntletStage.IDLE && stage != GauntletStage.COMPLETED) {
                        lightMonitor?.start()
                        val lp = window.attributes
                        lp.screenBrightness = 1.0f
                        window.attributes = lp
                    } else {
                        lightMonitor?.stop()
                    }
                    onDispose { lightMonitor?.stop() }
                }

                BackHandler(enabled = stage != GauntletStage.IDLE && stage != GauntletStage.COMPLETED) {}

                if (stage != GauntletStage.IDLE && stage != GauntletStage.COMPLETED) {
                    FrontCameraBinder { telemetry = it }
                }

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
                    GauntletStage.STAGE_1_FINGER_BALL -> {
                        Stage1FingerBallScreen(
                            isPenaltyBeep = penaltyBeep,
                            resetCount = resetCount,
                            onCompleted = { sendServiceAction(AlarmForegroundService.ACTION_SILENCE_FOR_GAUNTLET) }
                        )
                    }
                    GauntletStage.STAGE_2_ROOM_LIGHT -> {
                        Stage2RoomLightScreen(
                            lux = lux,
                            frameLuma = telemetry.frameLuma,
                            onLightVerified = { AlarmForegroundService.currentStage.value = GauntletStage.STAGE_3A_FACE_GAZE },
                            onFailReset = { sendServiceAction(AlarmForegroundService.ACTION_FAIL_AND_RESET) }
                        )
                    }
                    GauntletStage.STAGE_3A_FACE_GAZE -> {
                        Stage3AFaceGazeScreen(
                            telemetry = telemetry,
                            onPassed = { AlarmForegroundService.currentStage.value = GauntletStage.STAGE_3B_HEAD_EXERCISES },
                            onFailReset = { sendServiceAction(AlarmForegroundService.ACTION_FAIL_AND_RESET) }
                        )
                    }
                    GauntletStage.STAGE_3B_HEAD_EXERCISES -> {
                        Stage3BHeadExercisesScreen(
                            telemetry = telemetry,
                            onPassed = { AlarmForegroundService.currentStage.value = GauntletStage.STAGE_4_PUZZLE_OR_MAZE },
                            onFailReset = { sendServiceAction(AlarmForegroundService.ACTION_FAIL_AND_RESET) }
                        )
                    }
                    GauntletStage.STAGE_4_PUZZLE_OR_MAZE -> {
                        Stage4PuzzleOrMazeScreen(
                            telemetry = telemetry,
                            lux = lux,
                            onPassed = { AlarmForegroundService.currentStage.value = GauntletStage.STAGE_5_COGNITIVE_SPRINT },
                            onFailReset = { sendServiceAction(AlarmForegroundService.ACTION_FAIL_AND_RESET) }
                        )
                    }
                    GauntletStage.STAGE_5_COGNITIVE_SPRINT -> {
                        Stage5CognitiveSprintScreen(
                            telemetry = telemetry,
                            lux = lux,
                            onSprintComplete = { sendServiceAction(AlarmForegroundService.ACTION_DISMISS_COMPLETE) },
                            onFailReset = { sendServiceAction(AlarmForegroundService.ACTION_FAIL_AND_RESET) }
                        )
                    }
                }
            }
        }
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
    var alarmHour by remember { mutableIntStateOf(prefs.getInt("alarm_hour", 6)) }
    var alarmMinute by remember { mutableIntStateOf(prefs.getInt("alarm_min", 30)) }

    var cachedTitle by remember { mutableStateOf(prefs.getString("cached_track_title", "None yet") ?: "None yet") }
    var cachedSize by remember { mutableStateOf(prefs.getString("cached_track_size", "") ?: "") }
    var cachedTime by remember { mutableLongStateOf(prefs.getLong("cached_track_time", 0L)) }

    var isDownloading by remember { mutableStateOf(false) }
    var downloadPhaseText by remember { mutableStateOf("Idle") }
    var statusBanner by remember { mutableStateOf(if (lastCompleted) "Gauntlet cleared! Have a sharp day." else "Ready") }

    val hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    // Live WorkManager observer loop so download state & completion show immediately
    LaunchedEffect(Unit) {
        val wm = WorkManager.getInstance(context)
        while (true) {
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
                        downloadPhaseText = latest.progress.getString("status") ?: "Downloading random track..."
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

    val fileExists = remember(cachedTime, isDownloading) {
        val f = File(context.filesDir, "tonight_alarm.mp3")
        f.exists() && f.length() > 100_000L
    }

    val formattedTime = remember(cachedTime) {
        if (cachedTime > 0L) {
            SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(cachedTime))
        } else {
            "Never"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("WAKE GAUNTLET", color = Color(0xFF00E5FF), fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(statusBanner, color = Color(0xFF00E676), fontSize = 14.sp)
        Spacer(Modifier.height(20.dp))

        Text("%02d:%02d".format(alarmHour, alarmMinute), color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))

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

        Button(
            onClick = {
                TimePickerDialog(context, { _, h, m ->
                    alarmHour = h
                    alarmMinute = m
                    prefs.edit().putInt("alarm_hour", h).putInt("alarm_min", m).apply()
                    scheduleExactAlarmAndEveningPrefetch(context, h, m)
                    statusBanner = "Alarm set for %02d:%02d + evening pre-fetch scheduled".format(h, m)
                }, alarmHour, alarmMinute, true).show()
            },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text("Set Alarm Time & Evening Pre-Fetch")
        }

        Spacer(Modifier.height(14.dp))

        OutlinedButton(
            onClick = {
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
            Text(if (isDownloading) "Downloading Track..." else "Fetch Tonight's Random Track Now")
        }

        Spacer(Modifier.height(14.dp))

        // Live Track Cache Status Card
        Surface(
            color = Color(0xFF151920),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = when {
                            isDownloading -> "STATUS: DOWNLOADING"
                            fileExists -> "STATUS: READY FOR MORNING"
                            else -> "STATUS: NO TRACK CACHED (USING DEFAULT ALARM)"
                        },
                        color = when {
                            isDownloading -> Color(0xFFFFAB40)
                            fileExists -> Color(0xFF00E676)
                            else -> Color(0xFFFF5252)
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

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
                    Text("Track: $cachedTitle", color = Color.White, fontSize = 13.sp, maxLines = 2)
                    if (fileExists) {
                        Text("Size: $cachedSize  •  Fetched: $formattedTime", color = Color.Gray, fontSize = 12.sp)
                    } else if (downloadPhaseText.startsWith("Download failed")) {
                        Text(downloadPhaseText, color = Color(0xFFFF5252), fontSize = 12.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        TextButton(onClick = {
            if (!hasCamera) {
                onRequestPermissions()
            } else {
                val i = Intent(context, AlarmForegroundService::class.java).apply {
                    action = AlarmForegroundService.ACTION_START_ALARM
                }
                ContextCompat.startForegroundService(context, i)
            }
        }) {
            Text("Test Full Gauntlet Now", color = Color(0xFFFF9800))
        }
    }
}

fun scheduleExactAlarmAndEveningPrefetch(context: Context, hour: Int, minute: Int) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        return
    }

    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        if (timeInMillis <= System.currentTimeMillis()) {
            add(Calendar.DAY_OF_YEAR, 1)
        }
    }

    val intent = Intent(context, AlarmReceiver::class.java)
    val pi = PendingIntent.getBroadcast(
        context, 2001, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(cal.timeInMillis, pi), pi)

    val prefetchDelay = (cal.timeInMillis - System.currentTimeMillis() - TimeUnit.HOURS.toMillis(7))
        .coerceAtLeast(5_000L)

    val prefetchRequest = OneTimeWorkRequestBuilder<EveningTrackWorker>()
        .addTag("evening_track_download")
        .setInitialDelay(prefetchDelay, TimeUnit.MILLISECONDS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()

    WorkManager.getInstance(context).enqueueUniqueWork(
        "evening_track_prefetch",
        ExistingWorkPolicy.REPLACE,
        prefetchRequest
    )
}
