package com.jingerlab.wakegauntlet

import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun Stage1FingerBallScreen(
    isPenaltyBeep: Boolean,
    resetCount: Int,
    onCompleted: () -> Unit
) {
    var timeTick by remember { mutableFloatStateOf(0f) }
    var fingerPos by remember { mutableStateOf<Offset?>(null) }
    var trackedMs by remember { mutableLongStateOf(0L) }
    val targetDurationMs = 6000L

    LaunchedEffect(Unit) {
        while (true) {
            delay(16L)
            timeTick += 0.028f
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            text = if (isPenaltyBeep) "PENALTY BEEP! TRACE BALL TO SILENCE" else "STAGE 1: TRACE THE MOVING ORB",
            color = if (isPenaltyBeep) Color(0xFFFF4D4D) else Color(0xFF00E5FF),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        if (resetCount > 0) {
            Text(
                text = "Hard Resets Triggered: $resetCount",
                color = Color(0xFFFF9800),
                fontSize = 13.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { (trackedMs.toFloat() / targetDurationMs).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = Color(0xFF00E5FF)
        )
        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset -> fingerPos = offset },
                        onDrag = { change, _ ->
                            change.consume()
                            fingerPos = change.position
                        },
                        onDragEnd = { fingerPos = null }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f + cos(timeTick * 1.3f) * (size.width * 0.34f)
                val cy = size.height / 2f + sin(timeTick * 1.9f) * (size.height * 0.32f)
                val ballCenter = Offset(cx, cy)

                val touching = fingerPos?.let {
                    hypot(it.x - ballCenter.x, it.y - ballCenter.y) <= 135f
                } ?: false

                if (touching) {
                    trackedMs += 16L
                    if (trackedMs >= targetDurationMs) {
                        onCompleted()
                    }
                } else {
                    trackedMs = (trackedMs - 8L).coerceAtLeast(0L)
                }

                drawCircle(
                    color = if (touching) Color(0xFF00E676).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                    radius = 135f,
                    center = ballCenter
                )
                drawCircle(
                    color = if (touching) Color(0xFF00E676) else Color(0xFF00E5FF),
                    radius = 48f,
                    center = ballCenter
                )
            }
        }
    }
}

@Composable
fun Stage2RoomLightScreen(
    lux: Float,
    frameLuma: Double,
    onLightVerified: () -> Unit,
    onFailReset: () -> Unit
) {
    var secondsLeft by remember { mutableIntStateOf(35) }
    val lightIsOn = lux >= 140f || frameLuma >= 105.0

    LaunchedEffect(lightIsOn) {
        if (lightIsOn) {
            delay(1200L)
            onLightVerified()
        }
    }

    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft -= 1
        }
        onFailReset()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("STAGE 2: TURN ON YOUR ROOM LIGHT", color = Color.Black, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(
            "Ambient Lux: ${lux.toInt()} / 140 lx  |  Camera Luma: ${frameLuma.toInt()} / 105",
            color = Color.DarkGray,
            fontSize = 15.sp
        )
        Spacer(Modifier.height(20.dp))
        Text("Resetting to Stage 1 in ${secondsLeft}s if room remains dark.", color = Color(0xFFD32F2F), fontSize = 15.sp)
    }
}

enum class HeadExercise(val instruction: String) {
    LOOK_LEFT("Turn head LEFT (> 20°) & keep eyes open"),
    LOOK_RIGHT("Turn head RIGHT (< -20°) & keep eyes open"),
    TILT_UP("Tilt chin UP (> 14°) & keep eyes open"),
    TILT_DOWN("Nod chin DOWN (< -12°) & keep eyes open"),
    ROLL_SIDE("Tilt ear toward shoulder (|Roll| > 16°)")
}

@Composable
fun Stage3FaceAndHeadScreen(
    telemetry: FaceTelemetry,
    onStage3Passed: () -> Unit,
    onFailReset: () -> Unit
) {
    val exercises = remember { HeadExercise.entries.shuffled().take(3) }
    var stepIndex by remember { mutableIntStateOf(0) } // 0 = Eye-dot follow, 1..3 = Head exercises
    var holdTicks by remember { mutableIntStateOf(0) }
    var dotPhase by remember { mutableFloatStateOf(0f) }
    var closedEyeStreak by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(100L)
            dotPhase += 0.14f

            if (!telemetry.faceDetected || !telemetry.eyesOpen) {
                closedEyeStreak += 1
                if (closedEyeStreak >= 45) { // 4.5 seconds without open eyes = hard reset
                    onFailReset()
                }
                continue
            } else {
                closedEyeStreak = 0
            }

            if (stepIndex == 0) {
                // Follow moving gaze circle with subtle head/gaze alignment
                val targetYaw = cos(dotPhase) * 18f
                if (kotlin.math.abs(telemetry.yawY - targetYaw) < 16f) {
                    holdTicks += 1
                    if (holdTicks >= 45) { // ~4.5s tracking
                        stepIndex = 1
                        holdTicks = 0
                    }
                }
            } else {
                val ex = exercises[stepIndex - 1]
                val matched = when (ex) {
                    HeadExercise.LOOK_LEFT -> telemetry.yawY > 20f
                    HeadExercise.LOOK_RIGHT -> telemetry.yawY < -20f
                    HeadExercise.TILT_UP -> telemetry.pitchX > 14f
                    HeadExercise.TILT_DOWN -> telemetry.pitchX < -12f
                    HeadExercise.ROLL_SIDE -> kotlin.math.abs(telemetry.rollZ) > 16f
                }
                if (matched) {
                    holdTicks += 1
                    if (holdTicks >= 15) { // Hold 1.5s
                        holdTicks = 0
                        if (stepIndex >= exercises.size) {
                            onStage3Passed()
                        } else {
                            stepIndex += 1
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101418))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("STAGE 3: FACE, GAZE & HEAD EXERCISES", color = Color(0xFF00E5FF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (stepIndex == 0) "Follow the moving circle with your gaze & head (${(holdTicks * 100 / 45)}%)"
            else "Exercise $stepIndex/3: ${exercises[stepIndex - 1].instruction}",
            color = Color.White,
            fontSize = 16.sp
        )
        Spacer(Modifier.height(16.dp))

        Box(modifier = Modifier.fillMaxWidth().height(160.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val x = size.width / 2f + cos(dotPhase) * (size.width * 0.36f)
                val y = size.height / 2f + sin(dotPhase * 1.5f) * (size.height * 0.25f)
                drawCircle(Color(0xFF00E676), radius = 28f, center = Offset(x, y))
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = "Face: ${if (telemetry.faceDetected) "LOCKED" else "MISSING"} | Eyes: ${if (telemetry.eyesOpen) "OPEN" else "CLOSED"}",
            color = if (telemetry.eyesOpen) Color(0xFF00E676) else Color(0xFFFF5252),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun Stage4CognitiveSprintScreen(
    telemetry: FaceTelemetry,
    lux: Float,
    onSprintComplete: () -> Unit,
    onFailReset: () -> Unit
) {
    var remainingSeconds by remember { mutableIntStateOf(300) } // Full 5 minutes
    var currentQ by remember { mutableStateOf(GauntletQuestionBank.nextQuestion()) }
    var answeredCount by remember { mutableIntStateOf(0) }
    var correctCount by remember { mutableIntStateOf(0) }
    var idleSeconds by remember { mutableIntStateOf(0) }
    var darkOrEyesClosedTicks by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds -= 1
            idleSeconds += 1

            val roomDark = lux < 110f && telemetry.frameLuma < 90.0
            val eyesClosed = !telemetry.faceDetected || !telemetry.eyesOpen
            if (roomDark || eyesClosed) {
                darkOrEyesClosedTicks += 1
            } else {
                darkOrEyesClosedTicks = 0
            }

            // Hard reset if stalled > 22s on one question OR light turned off / eyes closed > 6s
            if (idleSeconds > 22 || darkOrEyesClosedTicks > 6) {
                onFailReset()
                return@LaunchedEffect
            }
        }

        val accuracy = if (answeredCount > 0) correctCount.toFloat() / answeredCount else 0f
        if (answeredCount >= 12 && accuracy >= 0.75f) {
            onSprintComplete()
        } else {
            onFailReset()
        }
    }

    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val accPct = if (answeredCount == 0) 100 else (correctCount * 100 / answeredCount)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1116))
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("TIME: %02d:%02d".format(mins, secs), color = Color(0xFF00E5FF), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("ACC: $accPct% ($correctCount/$answeredCount)", color = if (accPct >= 75) Color(0xFF00E676) else Color(0xFFFF5252), fontSize = 18.sp)
            }
            Spacer(Modifier.height(6.dp))
            Text("Keep room light ON & eyes visible • Auto-resets if idle > 22s", color = Color.Gray, fontSize = 12.sp)
            Spacer(Modifier.height(20.dp))

            Surface(
                color = Color(0xFF1A1F26),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(currentQ.category.uppercase(), color = Color(0xFFFFAB40), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(currentQ.prompt, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            currentQ.options.forEachIndexed { idx, option ->
                Button(
                    onClick = {
                        idleSeconds = 0
                        answeredCount += 1
                        if (idx == currentQ.correctIndex) {
                            correctCount += 1
                        }
                        // Immediate reset if accuracy collapses after 5+ questions
                        if (answeredCount >= 5 && (correctCount.toFloat() / answeredCount) < 0.60f) {
                            onFailReset()
                        } else {
                            currentQ = GauntletQuestionBank.nextQuestion()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF232A34))
                ) {
                    Text(option, color = Color.White, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
fun FrontCameraBinder(onTelemetry: (FaceTelemetry) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    AndroidView(
        modifier = Modifier.size(1.dp), // Runs live analysis seamlessly in background
        factory = { ctx ->
            PreviewView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(1, 1)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(surfaceProvider)
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also {
                            it.setAnalyzer(Executors.newSingleThreadExecutor(), FaceGauntletAnalyzer(onTelemetry))
                        }
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        preview,
                        analysis
                    )
                }, ContextCompat.getMainExecutor(ctx))
            }
        }
    )
}
