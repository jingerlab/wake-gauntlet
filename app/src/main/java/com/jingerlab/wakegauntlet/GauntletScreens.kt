package com.jingerlab.wakegauntlet

import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun TestModeExitHeader(onExitTest: (() -> Unit)?) {
    if (onExitTest != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TEST MODE",
                color = Color(0xFFFF9800),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Button(
                onClick = onExitTest,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("✕ Exit Test", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun SnoozingScreen(
    snoozeEndsAtMillis: Long,
    snoozesUsed: Int,
    maxSnoozes: Int,
    nextQuizCount: Int,
    onExitTest: (() -> Unit)? = null
) {
    var secondsLeft by remember { mutableIntStateOf(240) }

    LaunchedEffect(snoozeEndsAtMillis) {
        while (true) {
            val diff = ((snoozeEndsAtMillis - System.currentTimeMillis()) / 1000L).toInt()
            secondsLeft = diff.coerceAtLeast(0)
            delay(500L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TestModeExitHeader(onExitTest)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("SNOOZING", color = Color(0xFFFFAB40), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "%02d:%02d".format(secondsLeft / 60, secondsLeft % 60),
                color = Color.White,
                fontSize = 60.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Snoozes used: $snoozesUsed / $maxSnoozes",
                color = Color.LightGray,
                fontSize = 15.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Stage 5 Quiz requirement is now $nextQuizCount questions.",
                color = Color(0xFFFF5252),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun Stage1FingerBallScreen(
    isPenaltyBeep: Boolean,
    resetCount: Int,
    snoozesRemaining: Int = 0,
    snoozePenaltyQs: Int = 3,
    onSnooze: () -> Unit = {},
    onExitTest: (() -> Unit)? = null,
    onCompleted: () -> Unit
) {
    var timeTick by remember { mutableFloatStateOf(0f) }
    var fingerPos by remember { mutableStateOf<Offset?>(null) }
    var lastMoveTimeMs by remember { mutableLongStateOf(0L) }
    var trackedMs by remember { mutableLongStateOf(0L) }
    var completedTriggered by remember { mutableStateOf(false) }
    val targetDurationMs = 6000L

    fun curvePoint(t: Float, width: Float, height: Float): Offset {
        val cx = width / 2f + cos(t * 1.1f) * (width * 0.32f)
        val cy = height / 2f + sin(t * 1.6f) * (height * 0.30f)
        return Offset(cx, cy)
    }

    LaunchedEffect(Unit) {
        while (!completedTriggered) {
            delay(16L)
            timeTick += 0.015f
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TestModeExitHeader(onExitTest)
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (isPenaltyBeep) "PENALTY BEEP! TRACE TRAIL TO SILENCE" else "STAGE 1: TRACE THE ORB & TRAIL",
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
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
            color = Color(0xFF00E5FF)
        )
        Spacer(Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            fingerPos = offset
                            lastMoveTimeMs = System.currentTimeMillis()
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            fingerPos = change.position
                            if (hypot(dragAmount.x, dragAmount.y) > 1.2f) {
                                lastMoveTimeMs = System.currentTimeMillis()
                            }
                        },
                        onDragEnd = { fingerPos = null },
                        onDragCancel = { fingerPos = null }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trailSteps = 32
                val trailSpan = 0.95f
                val trailPoints = (0..trailSteps).map { idx ->
                    val fraction = idx.toFloat() / trailSteps
                    val sampleT = timeTick - trailSpan * (1f - fraction)
                    curvePoint(sampleT, size.width, size.height)
                }
                val ballCenter = trailPoints.last()

                val now = System.currentTimeMillis()
                val isActivelyMoving = (now - lastMoveTimeMs) <= 450L
                val onOrbOrTrail = fingerPos?.let { fp ->
                    val nearOrb = hypot(fp.x - ballCenter.x, fp.y - ballCenter.y) <= 210f
                    val nearTrail = trailPoints.any { pt ->
                        hypot(fp.x - pt.x, fp.y - pt.y) <= 165f
                    }
                    (nearOrb || nearTrail) && isActivelyMoving
                } ?: false

                if (onOrbOrTrail && !completedTriggered) {
                    trackedMs += 16L
                    if (trackedMs >= targetDurationMs) {
                        completedTriggered = true
                        onCompleted()
                    }
                } else if (!completedTriggered) {
                    trackedMs = (trackedMs - 6L).coerceAtLeast(0L)
                }

                val trailPath = Path().apply {
                    trailPoints.forEachIndexed { i, pt ->
                        if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                }

                drawPath(
                    path = trailPath,
                    color = (if (onOrbOrTrail) Color(0xFF00E676) else Color(0xFF00E5FF)).copy(alpha = 0.16f),
                    style = Stroke(width = 140f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = trailPath,
                    color = (if (onOrbOrTrail) Color(0xFF00E676) else Color(0xFF00E5FF)).copy(alpha = 0.65f),
                    style = Stroke(width = 26f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawCircle(
                    color = if (onOrbOrTrail) Color(0xFF00E676).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                    radius = 210f,
                    center = ballCenter
                )
                drawCircle(
                    color = if (onOrbOrTrail) Color(0xFF00E676) else Color(0xFF00E5FF),
                    radius = 52f,
                    center = ballCenter
                )
            }
        }

        if (snoozesRemaining > 0 && !isPenaltyBeep) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onSnooze,
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Text(
                    text = "Snooze 4 min (+$snoozePenaltyQs Quiz Qs) • $snoozesRemaining left",
                    color = Color(0xFFFFAB40),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun Stage2RoomLightScreen(
    lux: Float,
    frameLuma: Double,
    onExitTest: (() -> Unit)? = null,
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
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TestModeExitHeader(onExitTest)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "STAGE 2: TURN ON YOUR ROOM LIGHT",
                color = Color.Black,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Ambient Lux: ${lux.toInt()} / 140 lx  |  Camera Luma: ${frameLuma.toInt()} / 105",
                color = Color.DarkGray,
                fontSize = 15.sp
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = "Resetting to Stage 1 in ${secondsLeft}s if room remains dark.",
                color = Color(0xFFD32F2F),
                fontSize = 15.sp
            )
        }
    }
}

@Composable
fun Stage3AFaceGazeScreen(
    telemetry: FaceTelemetry,
    onExitTest: (() -> Unit)? = null,
    onPassed: () -> Unit,
    onFailReset: () -> Unit
) {
    val latestTelemetry by rememberUpdatedState(telemetry)
    var dotPhase by remember { mutableFloatStateOf(0f) }
    var holdTicks by remember { mutableIntStateOf(0) }
    var closedEyeStreak by remember { mutableIntStateOf(0) }
    var passedTriggered by remember { mutableStateOf(false) }
    val requiredTicks = 30

    val userNormX = (-telemetry.yawY / 20f).coerceIn(-1f, 1f)
    val userNormY = (-telemetry.pitchX / 16f).coerceIn(-1f, 1f)

    val targetNormX = cos(dotPhase) * 0.60f
    val targetNormY = sin(dotPhase * 0.8f) * 0.42f

    val isAligned = telemetry.faceDetected &&
        telemetry.eyesOpen &&
        hypot(userNormX - targetNormX, userNormY - targetNormY) < 0.48f

    LaunchedEffect(Unit) {
        while (!passedTriggered) {
            delay(100L)
            dotPhase += 0.07f

            val live = latestTelemetry
            if (!live.faceDetected || !live.eyesOpen) {
                closedEyeStreak += 1
                if (closedEyeStreak >= 65) {
                    onFailReset()
                }
                continue
            } else {
                closedEyeStreak = 0
            }

            val curUserX = (-live.yawY / 20f).coerceIn(-1f, 1f)
            val curUserY = (-live.pitchX / 16f).coerceIn(-1f, 1f)
            val curTargetX = cos(dotPhase) * 0.60f
            val curTargetY = sin(dotPhase * 0.8f) * 0.42f
            val currentlyAligned = hypot(curUserX - curTargetX, curUserY - curTargetY) < 0.48f

            if (currentlyAligned) {
                holdTicks += 1
                if (holdTicks >= requiredTicks) {
                    passedTriggered = true
                    onPassed()
                }
            } else {
                holdTicks = (holdTicks - 1).coerceAtLeast(0)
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
        TestModeExitHeader(onExitTest)
        Text("STAGE 3A: EYE-GAZE ALIGNMENT", color = Color(0xFF00E5FF), fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Steer the WHITE crosshair into the CYAN target ring with your head & eyes.",
            color = Color.LightGray,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { (holdTicks.toFloat() / requiredTicks).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = Color(0xFF00E676)
        )
        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF171D24), RoundedCornerShape(16.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val tx = size.width / 2f + targetNormX * (size.width * 0.38f)
                val ty = size.height / 2f + targetNormY * (size.height * 0.38f)
                val targetCenter = Offset(tx, ty)

                val ux = size.width / 2f + userNormX * (size.width * 0.38f)
                val uy = size.height / 2f + userNormY * (size.height * 0.38f)
                val userCenter = Offset(ux, uy)

                drawCircle(
                    color = if (isAligned) Color(0xFF00E676).copy(alpha = 0.25f) else Color(0xFF00E5FF).copy(alpha = 0.15f),
                    radius = 105f,
                    center = targetCenter
                )
                drawCircle(
                    color = if (isAligned) Color(0xFF00E676) else Color(0xFF00E5FF),
                    radius = 105f,
                    center = targetCenter,
                    style = Stroke(width = 6f)
                )

                if (telemetry.faceDetected) {
                    drawCircle(Color.White, radius = 20f, center = userCenter)
                    drawLine(Color.White, Offset(userCenter.x - 36f, userCenter.y), Offset(userCenter.x + 36f, userCenter.y), 4f)
                    drawLine(Color.White, Offset(userCenter.x, userCenter.y - 36f), Offset(userCenter.x, userCenter.y + 36f), 4f)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = when {
                !telemetry.faceDetected -> "STATUS: Position your face in front of camera"
                !telemetry.eyesOpen -> "STATUS: Open both eyes wide"
                isAligned -> "LOCKED ON! Hold steady (${(holdTicks * 100 / requiredTicks)}%)..."
                else -> "Move crosshair onto the target circle"
            },
            color = if (isAligned) Color(0xFF00E676) else Color(0xFFFFAB40),
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
        Spacer(Modifier.height(16.dp))
    }
}

enum class HeadPoseType(val arrow: String, val title: String, val hint: String) {
    LOOK_LEFT("◀", "Turn Head LEFT", "Rotate chin toward your left shoulder"),
    LOOK_RIGHT("▶", "Turn Head RIGHT", "Rotate chin toward your right shoulder"),
    TILT_UP("▲", "Look UP", "Lift chin upward toward ceiling"),
    TILT_DOWN("▼", "Look DOWN", "Lower chin downward toward chest"),
    ROLL_LEFT("↺", "Tilt Ear LEFT", "Tilt left ear toward left shoulder"),
    ROLL_RIGHT("↻", "Tilt Ear RIGHT", "Tilt right ear toward right shoulder")
}

data class PoseChallenge(
    val pose: HeadPoseType,
    val holdTicksRequired: Int
)

@Composable
fun Stage3BHeadExercisesScreen(
    telemetry: FaceTelemetry,
    onExitTest: (() -> Unit)? = null,
    onPassed: () -> Unit,
    onFailReset: () -> Unit
) {
    val latestTelemetry by rememberUpdatedState(telemetry)
    val challenges = remember {
        HeadPoseType.entries.shuffled().take(3).map { pose ->
            PoseChallenge(pose = pose, holdTicksRequired = Random.nextInt(14, 24))
        }
    }
    var stepIndex by remember { mutableIntStateOf(0) }
    var holdTicks by remember { mutableIntStateOf(0) }
    var closedEyeStreak by remember { mutableIntStateOf(0) }
    var passedTriggered by remember { mutableStateOf(false) }

    fun computeAngleProgress(pose: HeadPoseType, t: FaceTelemetry): Float = when (pose) {
        HeadPoseType.LOOK_LEFT -> (t.yawY / 17f).coerceIn(0f, 1f)
        HeadPoseType.LOOK_RIGHT -> (-t.yawY / 17f).coerceIn(0f, 1f)
        HeadPoseType.TILT_UP -> (t.pitchX / 12f).coerceIn(0f, 1f)
        HeadPoseType.TILT_DOWN -> (-t.pitchX / 10f).coerceIn(0f, 1f)
        HeadPoseType.ROLL_LEFT -> (-t.rollZ / 15f).coerceIn(0f, 1f)
        HeadPoseType.ROLL_RIGHT -> (t.rollZ / 15f).coerceIn(0f, 1f)
    }

    val currentChallenge = challenges[stepIndex]
    val angleProgress = computeAngleProgress(currentChallenge.pose, telemetry)
    val thresholdReached = telemetry.faceDetected && telemetry.eyesOpen && angleProgress >= 1.0f

    LaunchedEffect(Unit) {
        while (!passedTriggered) {
            delay(100L)
            val live = latestTelemetry
            if (!live.faceDetected || !live.eyesOpen) {
                closedEyeStreak += 1
                if (closedEyeStreak >= 65) {
                    onFailReset()
                }
                continue
            } else {
                closedEyeStreak = 0
            }

            val active = challenges[stepIndex]
            val liveReached = computeAngleProgress(active.pose, live) >= 1.0f

            if (liveReached) {
                holdTicks += 1
                if (holdTicks >= active.holdTicksRequired) {
                    holdTicks = 0
                    if (stepIndex + 1 >= challenges.size) {
                        passedTriggered = true
                        onPassed()
                    } else {
                        stepIndex += 1
                    }
                }
            } else {
                holdTicks = (holdTicks - 1).coerceAtLeast(0)
            }
        }
    }

    val holdPct = (holdTicks.toFloat() / currentChallenge.holdTicksRequired).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101418))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TestModeExitHeader(onExitTest)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "STAGE 3B: RANDOM POSE ${stepIndex + 1} OF ${challenges.size}",
                color = Color(0xFF00E5FF),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .size(96.dp)
                    .background(
                        if (thresholdReached) Color(0xFF00E676).copy(alpha = 0.2f) else Color(0xFF1E2630),
                        CircleShape
                    )
                    .border(3.dp, if (thresholdReached) Color(0xFF00E676) else Color(0xFF00E5FF), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(currentChallenge.pose.arrow, fontSize = 42.sp, color = Color.White)
            }

            Spacer(Modifier.height(16.dp))
            Text(currentChallenge.pose.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${currentChallenge.pose.hint} (Hold ${String.format("%.1f", currentChallenge.holdTicksRequired / 10.0)}s)",
                color = Color.LightGray,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))

            Text(
                text = "1. Angle Reach: ${(angleProgress * 100).toInt()}%",
                color = if (thresholdReached) Color(0xFF00E676) else Color(0xFFFFAB40),
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { angleProgress },
                modifier = Modifier.fillMaxWidth().height(14.dp),
                color = if (thresholdReached) Color(0xFF00E676) else Color(0xFFFFAB40)
            )

            Spacer(Modifier.height(20.dp))
            Text("2. Hold Timer: ${(holdPct * 100).toInt()}%", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { holdPct },
                modifier = Modifier.fillMaxWidth().height(14.dp),
                color = Color(0xFF00E5FF)
            )

            Spacer(Modifier.height(24.dp))
            Text(
                text = "Face: ${if (telemetry.faceDetected) "OK" else "NOT FOUND"}  |  Eyes: ${if (telemetry.eyesOpen) "OPEN" else "CLOSED"}",
                color = if (telemetry.eyesOpen) Color(0xFF00E676) else Color(0xFFFF5252),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun Stage4PuzzleOrMazeScreen(
    telemetry: FaceTelemetry,
    lux: Float,
    onExitTest: (() -> Unit)? = null,
    onPassed: () -> Unit,
    onFailReset: () -> Unit
) {
    val context = LocalContext.current
    val latestTelemetry by rememberUpdatedState(telemetry)
    val latestLux by rememberUpdatedState(lux)

    var useChess by remember {
        val prefs = context.getSharedPreferences("wake_prefs", android.content.Context.MODE_PRIVATE)
        val lastWasChess = prefs.getBoolean("last_stage4_chess", false)
        val nextIsChess = !lastWasChess
        prefs.edit().putBoolean("last_stage4_chess", nextIsChess).apply()
        mutableStateOf(nextIsChess)
    }

    var remainingSeconds by remember { mutableIntStateOf(120) }
    var lastActivityTimeMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var darkStreak by remember { mutableIntStateOf(0) }
    var completed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (remainingSeconds > 0 && !completed) {
            delay(1000L)
            remainingSeconds -= 1

            val idleSec = (System.currentTimeMillis() - lastActivityTimeMs) / 1000L
            val roomDark = latestLux < 110f && latestTelemetry.frameLuma < 85.0
            if (roomDark) {
                darkStreak += 1
            } else {
                darkStreak = 0
            }

            if (idleSec > 35L || darkStreak > 8) {
                onFailReset()
                return@LaunchedEffect
            }
        }
        if (!completed) {
            completed = true
            onPassed()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1116))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TestModeExitHeader(onExitTest)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (useChess) "STAGE 4: 2-MIN CHESS" else "STAGE 4: 21×21 LABYRINTH",
                color = Color(0xFF00E5FF),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        lastActivityTimeMs = System.currentTimeMillis()
                        useChess = !useChess
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (useChess) "Switch to Maze" else "Switch to Chess",
                        color = Color(0xFFFFAB40),
                        fontSize = 12.sp
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "%02d:%02d".format(remainingSeconds / 60, remainingSeconds % 60),
                    color = Color(0xFF00E676),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (useChess) "Full rules active (promotion, castling, en passant, check)." else "Swipe on the board or use D-pad to reach the GREEN exit.",
            color = Color.LightGray,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(8.dp))

        if (useChess) {
            InteractiveChessBoard(
                onUserAction = { lastActivityTimeMs = System.currentTimeMillis() }
            )
        } else {
            InteractiveMazeGame(
                onUserAction = { lastActivityTimeMs = System.currentTimeMillis() },
                onMazeSolved = {
                    if (!completed) {
                        completed = true
                        onPassed()
                    }
                }
            )
        }
    }
}

@Composable
fun InteractiveChessBoard(onUserAction: () -> Unit) {
    val presets = remember {
        listOf(
            listOf(
                "r3k2r",
                "pppq1ppp",
                "2npbn2",
                "4p3",
                "2B1P3",
                "2NP1N2",
                "PPP2PPP",
                "R3K2R"
            ),
            listOf(
                "4k3",
                "1P3pp1",
                "........",
                "4N3",
                "........",
                "5P2",
                "P5PP",
                "R3K2R"
            ),
            listOf(
                "r1bqk2r",
                "pppp1ppp",
                "2n2n2",
                "4p3",
                "2B1P3",
                "5N2",
                "PPPP1PPP",
                "RNBQK2R"
            )
        )
    }

    fun expandFenRow(rowStr: String): CharArray {
        val out = CharArray(8) { '.' }
        var idx = 0
        for (ch in rowStr) {
            if (ch.isDigit()) {
                idx += ch.digitToInt()
            } else if (idx < 8) {
                out[idx++] = ch
            }
        }
        return out
    }

    var presetIdx by remember { mutableIntStateOf(Random.nextInt(presets.size)) }
    var board by remember(presetIdx) {
        mutableStateOf(Array(8) { r -> expandFenRow(presets[presetIdx][r]) })
    }
    var selected by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var validTargets by remember { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    var statusText by remember { mutableStateOf("Your turn (White) — Tap a piece") }
    var moveCounter by remember { mutableIntStateOf(0) }

    var enPassantTarget by remember(presetIdx) { mutableStateOf<Pair<Int, Int>?>(null) }
    var whiteKingMoved by remember(presetIdx) { mutableStateOf(false) }
    var blackKingMoved by remember(presetIdx) { mutableStateOf(false) }
    var whiteRookAMoved by remember(presetIdx) { mutableStateOf(false) }
    var whiteRookHMoved by remember(presetIdx) { mutableStateOf(false) }
    var blackRookAMoved by remember(presetIdx) { mutableStateOf(false) }
    var blackRookHMoved by remember(presetIdx) { mutableStateOf(false) }
    var pendingPromotionSq by remember(presetIdx) { mutableStateOf<Pair<Int, Int>?>(null) }

    fun isWhite(c: Char) = c in 'A'..'Z'
    fun isBlack(c: Char) = c in 'a'..'z'
    fun cloneBoard(b: Array<CharArray>) = Array(8) { r -> b[r].clone() }

    fun pseudoMoves(
        b: Array<CharArray>,
        r: Int,
        c: Int,
        epTarget: Pair<Int, Int>?,
        includeCastling: Boolean
    ): Set<Pair<Int, Int>> {
        val piece = b[r][c]
        if (piece == '.') return emptySet()
        val white = isWhite(piece)
        val moves = mutableSetOf<Pair<Int, Int>>()

        fun canLand(nr: Int, nc: Int): Boolean {
            if (nr !in 0..7 || nc !in 0..7) return false
            val target = b[nr][nc]
            return target == '.' || (white && isBlack(target)) || (!white && isWhite(target))
        }

        fun slide(dirs: List<Pair<Int, Int>>) {
            for ((dr, dc) in dirs) {
                var nr = r + dr
                var nc = c + dc
                while (nr in 0..7 && nc in 0..7) {
                    val t = b[nr][nc]
                    if (t == '.') {
                        moves.add(nr to nc)
                    } else {
                        if ((white && isBlack(t)) || (!white && isWhite(t))) moves.add(nr to nc)
                        break
                    }
                    nr += dr
                    nc += dc
                }
            }
        }

        when (piece.uppercaseChar()) {
            'P' -> {
                val dir = if (white) -1 else 1
                val startRow = if (white) 6 else 1
                if (r + dir in 0..7 && b[r + dir][c] == '.') {
                    moves.add((r + dir) to c)
                    if (r == startRow && b[r + 2 * dir][c] == '.') {
                        moves.add((r + 2 * dir) to c)
                    }
                }
                for (dc in listOf(-1, 1)) {
                    val nr = r + dir
                    val nc = c + dc
                    if (nr in 0..7 && nc in 0..7) {
                        val target = b[nr][nc]
                        if (target != '.' && ((white && isBlack(target)) || (!white && isWhite(target)))) {
                            moves.add(nr to nc)
                        }
                        if (epTarget == (nr to nc)) {
                            moves.add(nr to nc)
                        }
                    }
                }
            }
            'N' -> {
                val jumps = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
                for ((dr, dc) in jumps) if (canLand(r + dr, c + dc)) moves.add((r + dr) to (c + dc))
            }
            'B' -> slide(listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1))
            'R' -> slide(listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1))
            'Q' -> slide(listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1, -1 to 0, 1 to 0, 0 to -1, 0 to 1))
            'K' -> {
                for (dr in -1..1) for (dc in -1..1) {
                    if ((dr != 0 || dc != 0) && canLand(r + dr, c + dc)) moves.add((r + dr) to (c + dc))
                }
                if (includeCastling) {
                    if (white && r == 7 && c == 4 && !whiteKingMoved) {
                        if (!whiteRookHMoved && b[7][7] == 'R' && b[7][5] == '.' && b[7][6] == '.') {
                            moves.add(7 to 6)
                        }
                        if (!whiteRookAMoved && b[7][0] == 'R' && b[7][1] == '.' && b[7][2] == '.' && b[7][3] == '.') {
                            moves.add(7 to 2)
                        }
                    } else if (!white && r == 0 && c == 4 && !blackKingMoved) {
                        if (!blackRookHMoved && b[0][7] == 'r' && b[0][5] == '.' && b[0][6] == '.') {
                            moves.add(0 to 6)
                        }
                        if (!blackRookAMoved && b[0][0] == 'r' && b[0][1] == '.' && b[0][2] == '.' && b[0][3] == '.') {
                            moves.add(0 to 2)
                        }
                    }
                }
            }
        }
        return moves
    }

    fun isSquareAttacked(b: Array<CharArray>, sqR: Int, sqC: Int, byWhite: Boolean): Boolean {
        for (r in 0..7) for (c in 0..7) {
            val p = b[r][c]
            if (p != '.' && isWhite(p) == byWhite) {
                if ((sqR to sqC) in pseudoMoves(b, r, c, null, includeCastling = false)) {
                    return true
                }
            }
        }
        return false
    }

    fun isKingInCheck(b: Array<CharArray>, whiteKing: Boolean): Boolean {
        val targetKing = if (whiteKing) 'K' else 'k'
        for (r in 0..7) for (c in 0..7) {
            if (b[r][c] == targetKing) {
                return isSquareAttacked(b, r, c, byWhite = !whiteKing)
            }
        }
        return false
    }

    fun simulateMove(
        b: Array<CharArray>,
        from: Pair<Int, Int>,
        to: Pair<Int, Int>,
        epTarget: Pair<Int, Int>?
    ): Array<CharArray> {
        val next = cloneBoard(b)
        val (sr, sc) = from
        val (dr, dc) = to
        val piece = next[sr][sc]

        if (piece.uppercaseChar() == 'P' && to == epTarget && sc != dc && next[dr][dc] == '.') {
            next[sr][dc] = '.'
        }

        if (piece.uppercaseChar() == 'K' && abs(dc - sc) == 2) {
            if (dc == 6) {
                next[sr][5] = next[sr][7]
                next[sr][7] = '.'
            } else if (dc == 2) {
                next[sr][3] = next[sr][0]
                next[sr][0] = '.'
            }
        }

        next[dr][dc] = piece
        next[sr][sc] = '.'

        if (piece == 'p' && dr == 7) {
            next[dr][dc] = 'q'
        }
        return next
    }

    fun legalMovesFor(b: Array<CharArray>, r: Int, c: Int): Set<Pair<Int, Int>> {
        val piece = b[r][c]
        if (piece == '.') return emptySet()
        val white = isWhite(piece)
        val candidates = pseudoMoves(b, r, c, enPassantTarget, includeCastling = true)
        return candidates.filter { dest ->
            if (piece.uppercaseChar() == 'K' && abs(dest.second - c) == 2) {
                if (isKingInCheck(b, white)) return@filter false
                val transitCol = (c + dest.second) / 2
                if (isSquareAttacked(b, r, transitCol, byWhite = !white)) return@filter false
            }
            val simulated = simulateMove(b, r to c, dest, enPassantTarget)
            !isKingInCheck(simulated, white)
        }.toSet()
    }

    fun hasAnyLegalMoves(b: Array<CharArray>, forWhite: Boolean): Boolean {
        for (r in 0..7) for (c in 0..7) {
            val p = b[r][c]
            if (p != '.' && isWhite(p) == forWhite && legalMovesFor(b, r, c).isNotEmpty()) {
                return true
            }
        }
        return false
    }

    fun pieceSymbol(c: Char): String = when (c) {
        'K' -> "♔"; 'Q' -> "♕"; 'R' -> "♖"; 'B' -> "♗"; 'N' -> "♘"; 'P' -> "♙"
        'k' -> "♚"; 'q' -> "♛"; 'r' -> "♜"; 'b' -> "♝"; 'n' -> "♞"; 'p' -> "♟"
        else -> ""
    }

    LaunchedEffect(moveCounter) {
        if (moveCounter == 0) return@LaunchedEffect
        delay(350L)

        val allBlackLegal = mutableListOf<Triple<Pair<Int, Int>, Pair<Int, Int>, Boolean>>()
        for (r in 0..7) for (c in 0..7) {
            if (isBlack(board[r][c])) {
                for (dest in legalMovesFor(board, r, c)) {
                    val isCap = isWhite(board[dest.first][dest.second])
                    allBlackLegal.add(Triple(r to c, dest, isCap))
                }
            }
        }

        if (allBlackLegal.isEmpty()) {
            statusText = if (isKingInCheck(board, false)) "Checkmate! Loading fresh board..." else "Stalemate! Loading fresh board..."
            delay(900L)
            presetIdx = (presetIdx + 1) % presets.size
            moveCounter = 0
            return@LaunchedEffect
        }

        val chosen = allBlackLegal.filter { it.third }.randomOrNull() ?: allBlackLegal.random()
        val (from, to, _) = chosen
        val movedPiece = board[from.first][from.second]

        if (movedPiece == 'k') blackKingMoved = true
        if (from == (0 to 0)) blackRookAMoved = true
        if (from == (0 to 7)) blackRookHMoved = true

        val nextEp = if (movedPiece == 'p' && to.first - from.first == 2) {
            (from.first + 1) to from.second
        } else null

        val nextBoard = simulateMove(board, from, to, enPassantTarget)
        enPassantTarget = nextEp
        board = nextBoard

        val whiteInCheck = isKingInCheck(nextBoard, true)
        val whiteCanMove = hasAnyLegalMoves(nextBoard, true)
        if (!whiteCanMove) {
            statusText = if (whiteInCheck) "Checkmate! Loading next puzzle..." else "Stalemate! Loading next puzzle..."
            delay(900L)
            presetIdx = (presetIdx + 1) % presets.size
            moveCounter = 0
        } else {
            statusText = if (whiteInCheck) "CHECK! Protect your King (White)" else "Your turn (White)"
        }
    }

    val whiteKingChecked = remember(board) { isKingInCheck(board, true) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = statusText,
            color = if (whiteKingChecked) Color(0xFFFF5252) else Color(0xFFFFAB40),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(8.dp))

        pendingPromotionSq?.let { (pr, pc) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1F2937), RoundedCornerShape(8.dp))
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Promote to:", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                listOf('Q' to "♕", 'R' to "♖", 'B' to "♗", 'N' to "♘").forEach { (code, sym) ->
                    Button(
                        onClick = {
                            onUserAction()
                            val promotedBoard = cloneBoard(board)
                            promotedBoard[pr][pc] = code
                            board = promotedBoard
                            pendingPromotionSq = null
                            statusText = "Promoted! Black thinking..."
                            moveCounter += 1
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(sym, fontSize = 20.sp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .border(2.dp, Color(0xFF00E5FF))
        ) {
            for (r in 0..7) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    for (c in 0..7) {
                        val isLightSq = (r + c) % 2 == 0
                        val isSel = selected == (r to c)
                        val isTarget = (r to c) in validTargets
                        val isCheckedKingSq = whiteKingChecked && board[r][c] == 'K'
                        val bg = when {
                            isCheckedKingSq -> Color(0xFFD50000)
                            isSel -> Color(0xFF00B0FF)
                            isTarget -> Color(0xFF00C853)
                            isLightSq -> Color(0xFFD7CCC8)
                            else -> Color(0xFF5D4037)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(bg)
                                .clickable(enabled = pendingPromotionSq == null) {
                                    onUserAction()
                                    val clicked = r to c
                                    if (clicked in validTargets && selected != null) {
                                        val (sr, sc) = selected!!
                                        val movedPiece = board[sr][sc]

                                        if (movedPiece == 'K') whiteKingMoved = true
                                        if ((sr to sc) == (7 to 0)) whiteRookAMoved = true
                                        if ((sr to sc) == (7 to 7)) whiteRookHMoved = true

                                        val nextEp = if (movedPiece == 'P' && sr - r == 2) {
                                            (sr - 1) to sc
                                        } else null

                                        val nextBoard = simulateMove(board, sr to sc, clicked, enPassantTarget)
                                        enPassantTarget = nextEp
                                        board = nextBoard
                                        selected = null
                                        validTargets = emptySet()

                                        if (movedPiece == 'P' && r == 0) {
                                            pendingPromotionSq = r to c
                                            statusText = "Choose promotion piece above!"
                                        } else {
                                            statusText = "Black thinking..."
                                            moveCounter += 1
                                        }
                                    } else if (isWhite(board[r][c])) {
                                        selected = clicked
                                        validTargets = legalMovesFor(board, r, c)
                                    } else {
                                        selected = null
                                        validTargets = emptySet()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val p = board[r][c]
                            if (p != '.') {
                                Text(
                                    text = pieceSymbol(p),
                                    fontSize = 26.sp,
                                    color = if (isWhite(p)) Color.White else Color.Black
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveMazeGame(
    onUserAction: () -> Unit,
    onMazeSolved: () -> Unit
) {
    val gridSize = 21
    val maze = remember {
        val grid = Array(gridSize) { BooleanArray(gridSize) { true } }
        fun carve(r: Int, c: Int) {
            grid[r][c] = false
            val dirs = listOf(-2 to 0, 2 to 0, 0 to -2, 0 to 2).shuffled()
            for ((dr, dc) in dirs) {
                val nr = r + dr
                val nc = c + dc
                if (nr in 1 until gridSize - 1 && nc in 1 until gridSize - 1 && grid[nr][nc]) {
                    grid[r + dr / 2][c + dc / 2] = false
                    carve(nr, nc)
                }
            }
        }
        carve(1, 1)
        grid
    }

    var playerPos by remember { mutableStateOf(1 to 1) }
    val goalPos = (gridSize - 2) to (gridSize - 2)
    var dragAccumX by remember { mutableFloatStateOf(0f) }
    var dragAccumY by remember { mutableFloatStateOf(0f) }

    fun tryMove(dr: Int, dc: Int) {
        onUserAction()
        val nr = playerPos.first + dr
        val nc = playerPos.second + dc
        if (nr in 0 until gridSize && nc in 0 until gridSize && !maze[nr][nc]) {
            playerPos = nr to nc
            if (playerPos == goalPos) {
                onMazeSolved()
            }
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(Color(0xFF1A1F26))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            dragAccumX = 0f
                            dragAccumY = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragAccumX += dragAmount.x
                            dragAccumY += dragAmount.y
                            val threshold = 28f
                            if (abs(dragAccumX) > threshold || abs(dragAccumY) > threshold) {
                                if (abs(dragAccumX) > abs(dragAccumY)) {
                                    tryMove(0, if (dragAccumX > 0) 1 else -1)
                                } else {
                                    tryMove(if (dragAccumY > 0) 1 else -1, 0)
                                }
                                dragAccumX = 0f
                                dragAccumY = 0f
                            }
                        }
                    )
                }
        ) {
            val cellW = size.width / gridSize
            val cellH = size.height / gridSize
            for (r in 0 until gridSize) {
                for (c in 0 until gridSize) {
                    if (maze[r][c]) {
                        drawRect(
                            color = Color(0xFF37474F),
                            topLeft = Offset(c * cellW, r * cellH),
                            size = Size(cellW + 1f, cellH + 1f)
                        )
                    }
                }
            }
            drawRect(
                color = Color(0xFF00E5FF).copy(alpha = 0.25f),
                topLeft = Offset(1 * cellW + 2f, 1 * cellH + 2f),
                size = Size(cellW - 4f, cellH - 4f)
            )
            drawRect(
                color = Color(0xFF00E676),
                topLeft = Offset(goalPos.second * cellW + 2f, goalPos.first * cellH + 2f),
                size = Size(cellW - 4f, cellH - 4f)
            )
            drawCircle(
                color = Color(0xFF00E5FF),
                radius = cellW * 0.40f,
                center = Offset((playerPos.second + 0.5f) * cellW, (playerPos.first + 0.5f) * cellH)
            )
        }

        Spacer(Modifier.height(10.dp))
        Button(onClick = { tryMove(-1, 0) }, modifier = Modifier.size(56.dp), shape = CircleShape) {
            Text("▲", fontSize = 18.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Button(onClick = { tryMove(0, -1) }, modifier = Modifier.size(56.dp), shape = CircleShape) {
                Text("◀", fontSize = 18.sp)
            }
            Button(onClick = { tryMove(0, 1) }, modifier = Modifier.size(56.dp), shape = CircleShape) {
                Text("▶", fontSize = 18.sp)
            }
        }
        Button(onClick = { tryMove(1, 0) }, modifier = Modifier.size(56.dp), shape = CircleShape) {
            Text("▼", fontSize = 18.sp)
        }
    }
}

@Composable
fun Stage5CognitiveSprintScreen(
    telemetry: FaceTelemetry,
    lux: Float,
    targetQuestions: Int = 10,
    onExitTest: (() -> Unit)? = null,
    onSprintComplete: () -> Unit,
    onFailReset: () -> Unit
) {
    val latestTelemetry by rememberUpdatedState(telemetry)
    val latestLux by rememberUpdatedState(lux)

    var currentQ by remember { mutableStateOf(GauntletQuestionBank.nextQuestion()) }
    var showHint by remember { mutableStateOf(false) }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }

    var answeredCount by remember { mutableIntStateOf(0) }
    var correctCount by remember { mutableIntStateOf(0) }
    var idleSeconds by remember { mutableIntStateOf(0) }
    var roomDarkSeconds by remember { mutableIntStateOf(0) }
    var noFaceSeconds by remember { mutableIntStateOf(0) }

    val minPassScore = ((targetQuestions * 0.6).toInt()).coerceAtLeast(6)

    LaunchedEffect(targetQuestions) {
        while (answeredCount < targetQuestions) {
            delay(1000L)
            idleSeconds += 1

            val roomDark = latestLux < 100f && latestTelemetry.frameLuma < 80.0
            if (roomDark) {
                roomDarkSeconds += 1
            } else {
                roomDarkSeconds = 0
            }

            if (!latestTelemetry.faceDetected) {
                noFaceSeconds += 1
            } else {
                noFaceSeconds = 0
            }

            if (idleSeconds > 75 || roomDarkSeconds > 8 || noFaceSeconds > 18) {
                onFailReset()
                return@LaunchedEffect
            }
        }
    }

    val accPct = if (answeredCount == 0) 100 else (correctCount * 100 / answeredCount)
    val showWarning = roomDarkSeconds >= 3 || noFaceSeconds >= 8

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1116))
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            TestModeExitHeader(onExitTest)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "QUESTION ${answeredCount + 1} / $targetQuestions",
                    color = Color(0xFF00E5FF),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "SCORE: $correctCount / $answeredCount ($accPct%)",
                    color = if (accPct >= 60) Color(0xFF00E676) else Color(0xFFFF5252),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (answeredCount.toFloat() / targetQuestions).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = Color(0xFF00E676)
            )
            Spacer(Modifier.height(6.dp))

            if (showWarning) {
                Text(
                    text = if (roomDarkSeconds >= 3) {
                        "WARNING: Room light too dark! Turn light back on (${8 - roomDarkSeconds}s)"
                    } else {
                        "WARNING: Keep your face visible to camera (${18 - noFaceSeconds}s)"
                    },
                    color = Color(0xFFFF5252),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Text(
                    text = "Take your time • Use Hint if stuck • Need $minPassScore/$targetQuestions to pass",
                    color = Color.Gray,
                    fontSize = 12.sp
                )
            }

            feedbackBanner?.let { msg ->
                Spacer(Modifier.height(10.dp))
                Text(
                    text = msg,
                    color = if (msg.startsWith("Correct")) Color(0xFF00E676) else Color(0xFFFFAB40),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(16.dp))

            Surface(
                color = Color(0xFF1A1F26),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = currentQ.category.uppercase(),
                        color = Color(0xFFFFAB40),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = currentQ.prompt,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            if (!showHint) {
                OutlinedButton(
                    onClick = {
                        idleSeconds = 0
                        showHint = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Need a Hint?", color = Color(0xFF00E5FF))
                }
            } else {
                Surface(
                    color = Color(0xFF132A33),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("HINT", color = Color(0xFF00E5FF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(currentQ.hint, color = Color(0xFFE0F7FA), fontSize = 14.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            currentQ.options.forEachIndexed { idx, option ->
                Button(
                    onClick = {
                        idleSeconds = 0
                        val wasCorrect = (idx == currentQ.correctIndex)
                        answeredCount += 1
                        if (wasCorrect) {
                            correctCount += 1
                            feedbackBanner = "Correct! ($correctCount/$answeredCount)"
                        } else {
                            feedbackBanner = "Incorrect — answer was: ${currentQ.options[currentQ.correctIndex]}"
                        }

                        if (answeredCount >= targetQuestions) {
                            if (correctCount >= minPassScore) {
                                onSprintComplete()
                            } else {
                                onFailReset()
                            }
                        } else {
                            showHint = false
                            currentQ = GauntletQuestionBank.nextQuestion()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp),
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
    val lifecycleOwner = LocalLifecycleOwner.current

    AndroidView(
        modifier = Modifier.size(1.dp),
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
                            it.setAnalyzer(
                                Executors.newSingleThreadExecutor(),
                                FaceGauntletAnalyzer(onTelemetry)
                            )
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
