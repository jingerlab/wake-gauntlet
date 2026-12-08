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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
fun Stage1FingerBallScreen(
    isPenaltyBeep: Boolean,
    resetCount: Int,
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
        Spacer(Modifier.height(24.dp))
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
        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxSize()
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

/**
 * STAGE 3A: Separate Face & Gaze Lock with real-time visual crosshair feedback
 * using rememberUpdatedState so the loop always reads live camera telemetry.
 */
@Composable
fun Stage3AFaceGazeScreen(
    telemetry: FaceTelemetry,
    onPassed: () -> Unit,
    onFailReset: () -> Unit
) {
    val latestTelemetry by rememberUpdatedState(telemetry)
    var dotPhase by remember { mutableFloatStateOf(0f) }
    var holdTicks by remember { mutableIntStateOf(0) }
    var closedEyeStreak by remember { mutableIntStateOf(0) }
    var passedTriggered by remember { mutableStateOf(false) }
    val requiredTicks = 30 // 3.0 seconds on target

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
        Spacer(Modifier.height(16.dp))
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

enum class HeadExercise(val title: String, val hint: String) {
    LOOK_LEFT("Turn Head LEFT", "Turn toward your left shoulder until bar fills"),
    LOOK_RIGHT("Turn Head RIGHT", "Turn toward your right shoulder until bar fills"),
    TILT_UP("Look UP", "Lift chin upward until bar fills"),
    TILT_DOWN("Look DOWN", "Lower chin downward until bar fills")
}

/**
 * STAGE 3B: Separate Head Exercises with live angle meter & clear hold gauge.
 */
@Composable
fun Stage3BHeadExercisesScreen(
    telemetry: FaceTelemetry,
    onPassed: () -> Unit,
    onFailReset: () -> Unit
) {
    val latestTelemetry by rememberUpdatedState(telemetry)
    val exercises = remember { HeadExercise.entries.shuffled().take(2) }
    var stepIndex by remember { mutableIntStateOf(0) }
    var holdTicks by remember { mutableIntStateOf(0) }
    var closedEyeStreak by remember { mutableIntStateOf(0) }
    var passedTriggered by remember { mutableStateOf(false) }
    val requiredHoldTicks = 15

    fun computeAngleProgress(ex: HeadExercise, t: FaceTelemetry): Float = when (ex) {
        HeadExercise.LOOK_LEFT -> (t.yawY / 18f).coerceIn(0f, 1f)
        HeadExercise.LOOK_RIGHT -> (-t.yawY / 18f).coerceIn(0f, 1f)
        HeadExercise.TILT_UP -> (t.pitchX / 13f).coerceIn(0f, 1f)
        HeadExercise.TILT_DOWN -> (-t.pitchX / 11f).coerceIn(0f, 1f)
    }

    val currentEx = exercises[stepIndex]
    val angleProgress = computeAngleProgress(currentEx, telemetry)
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

            val activeEx = exercises[stepIndex]
            val liveReached = computeAngleProgress(activeEx, live) >= 1.0f

            if (liveReached) {
                holdTicks += 1
                if (holdTicks >= requiredHoldTicks) {
                    holdTicks = 0
                    if (stepIndex + 1 >= exercises.size) {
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101418))
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("STAGE 3B: HEAD EXERCISE ${stepIndex + 1} OF ${exercises.size}", color = Color(0xFF00E5FF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        Text(currentEx.title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(currentEx.hint, color = Color.LightGray, fontSize = 14.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))

        Text("1. Angle Reach: ${(angleProgress * 100).toInt()}%", color = if (thresholdReached) Color(0xFF00E676) else Color(0xFFFFAB40), fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { angleProgress },
            modifier = Modifier.fillMaxWidth().height(14.dp),
            color = if (thresholdReached) Color(0xFF00E676) else Color(0xFFFFAB40)
        )

        Spacer(Modifier.height(24.dp))
        val holdPct = (holdTicks.toFloat() / requiredHoldTicks).coerceIn(0f, 1f)
        Text("2. Hold Confirmation: ${(holdPct * 100).toInt()}%", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { holdPct },
            modifier = Modifier.fillMaxWidth().height(14.dp),
            color = Color(0xFF00E5FF)
        )

        Spacer(Modifier.height(28.dp))
        Text(
            text = "Face: ${if (telemetry.faceDetected) "OK" else "NOT FOUND"}  |  Eyes: ${if (telemetry.eyesOpen) "OPEN" else "CLOSED"}",
            color = if (telemetry.eyesOpen) Color(0xFF00E676) else Color(0xFFFF5252),
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * STAGE 4: 2-Minute Chess Tactics OR Maze Exit Challenge (50/50 random selection).
 */
@Composable
fun Stage4PuzzleOrMazeScreen(
    telemetry: FaceTelemetry,
    lux: Float,
    onPassed: () -> Unit,
    onFailReset: () -> Unit
) {
    val latestTelemetry by rememberUpdatedState(telemetry)
    val latestLux by rememberUpdatedState(lux)
    val useChess = remember { Random.nextBoolean() }
    var remainingSeconds by remember { mutableIntStateOf(120) }
    var lastActivityTimeMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var darkOrEyesClosedTicks by remember { mutableIntStateOf(0) }
    var completed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (remainingSeconds > 0 && !completed) {
            delay(1000L)
            remainingSeconds -= 1

            val live = liveTelemetryCheck(latestTelemetry, latestLux)
            val idleSec = (System.currentTimeMillis() - lastActivityTimeMs) / 1000L

            if (live) {
                darkOrEyesClosedTicks += 1
            } else {
                darkOrEyesClosedTicks = 0
            }

            if (idleSec > 25L || darkOrEyesClosedTicks > 8) {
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = if (useChess) "STAGE 4: 2-MIN CHESS" else "STAGE 4: MAZE ESCAPE",
                color = Color(0xFF00E5FF),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "%02d:%02d".format(remainingSeconds / 60, remainingSeconds % 60),
                color = Color(0xFF00E676),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (useChess) "Play actively (White). Win or lose—just keep thinking!" else "Reach the GREEN exit square to advance!",
            color = Color.LightGray,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(12.dp))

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

private fun liveTelemetryCheck(telemetry: FaceTelemetry, lux: Float): Boolean {
    val roomDark = lux < 110f && telemetry.frameLuma < 90.0
    val eyesClosed = !telemetry.faceDetected || !telemetry.eyesOpen
    return roomDark || eyesClosed
}

@Composable
fun InteractiveChessBoard(onUserAction: () -> Unit) {
    val presets = remember {
        listOf(
            listOf(
                "r.b.k..r",
                "ppqp.ppp",
                "..n..n..",
                "....p...",
                "..B.P...",
                "..N..N..",
                "PPP..PPP",
                "R..Q.RK."
            ),
            listOf(
                "r...k..r",
                "ppp..ppp",
                "..n.b...",
                "...qp...",
                "...P....",
                "..P..N..",
                "PP..QPPP",
                "R.B..RK."
            ),
            listOf(
                "....k...",
                "pp....pp",
                "..r.....",
                "....N...",
                "...P....",
                ".....P..",
                "PP....PP",
                "...R..K."
            )
        )
    }

    var presetIdx by remember { mutableIntStateOf(Random.nextInt(presets.size)) }
    var board by remember(presetIdx) {
        mutableStateOf(Array(8) { r -> presets[presetIdx][r].toCharArray() })
    }
    var selected by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var validTargets by remember { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    var statusText by remember { mutableStateOf("Your turn (White) — Tap a White piece") }
    var moveCounter by remember { mutableIntStateOf(0) }

    fun isWhite(c: Char) = c in 'A'..'Z'
    fun isBlack(c: Char) = c in 'a'..'z'

    fun computeMoves(b: Array<CharArray>, r: Int, c: Int): Set<Pair<Int, Int>> {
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
                    if (nr in 0..7 && nc in 0..7 && b[nr][nc] != '.' &&
                        ((white && isBlack(b[nr][nc])) || (!white && isWhite(b[nr][nc])))
                    ) {
                        moves.add(nr to nc)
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
            }
        }
        return moves
    }

    fun pieceSymbol(c: Char): String = when (c) {
        'K' -> "♔"; 'Q' -> "♕"; 'R' -> "♖"; 'B' -> "♗"; 'N' -> "♘"; 'P' -> "♙"
        'k' -> "♚"; 'q' -> "♛"; 'r' -> "♜"; 'b' -> "♝"; 'n' -> "♞"; 'p' -> "♟"
        else -> ""
    }

    LaunchedEffect(moveCounter) {
        if (moveCounter == 0) return@LaunchedEffect
        delay(350L)
        val blackMoves = mutableListOf<Triple<Pair<Int, Int>, Pair<Int, Int>, Boolean>>()
        for (r in 0..7) for (c in 0..7) {
            if (isBlack(board[r][c])) {
                for (dest in computeMoves(board, r, c)) {
                    val isCapture = isWhite(board[dest.first][dest.second])
                    blackMoves.add(Triple(r to c, dest, isCapture))
                }
            }
        }
        if (blackMoves.isEmpty()) {
            statusText = "Position finished! Loading fresh board..."
            delay(700L)
            presetIdx = (presetIdx + 1) % presets.size
            moveCounter = 0
        } else {
            val chosen = blackMoves.filter { it.third }.randomOrNull() ?: blackMoves.random()
            val nextBoard = Array(8) { r -> board[r].clone() }
            val captured = nextBoard[chosen.second.first][chosen.second.second]
            nextBoard[chosen.second.first][chosen.second.second] = nextBoard[chosen.first.first][chosen.first.second]
            nextBoard[chosen.first.first][chosen.first.second] = '.'
            board = nextBoard
            if (captured == 'K') {
                statusText = "King captured! Loading next puzzle..."
                delay(700L)
                presetIdx = (presetIdx + 1) % presets.size
                moveCounter = 0
            } else {
                statusText = "Your turn (White)"
            }
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(statusText, color = Color(0xFFFFAB40), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))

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
                        val bg = when {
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
                                .clickable {
                                    onUserAction()
                                    val clicked = r to c
                                    if (clicked in validTargets && selected != null) {
                                        val (sr, sc) = selected!!
                                        val nextBoard = Array(8) { row -> board[row].clone() }
                                        val captured = nextBoard[r][c]
                                        nextBoard[r][c] = nextBoard[sr][sc]
                                        nextBoard[sr][sc] = '.'
                                        board = nextBoard
                                        selected = null
                                        validTargets = emptySet()
                                        if (captured == 'k') {
                                            statusText = "Checkmate / King won! Loading next..."
                                            presetIdx = (presetIdx + 1) % presets.size
                                            moveCounter = 0
                                        } else {
                                            statusText = "Black thinking..."
                                            moveCounter += 1
                                        }
                                    } else if (isWhite(board[r][c])) {
                                        selected = clicked
                                        validTargets = computeMoves(board, r, c)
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
    val gridSize = 11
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
                color = Color(0xFF00E676),
                topLeft = Offset(goalPos.second * cellW + 4f, goalPos.first * cellH + 4f),
                size = Size(cellW - 8f, cellH - 8f)
            )
            drawCircle(
                color = Color(0xFF00E5FF),
                radius = cellW * 0.36f,
                center = Offset((playerPos.second + 0.5f) * cellW, (playerPos.first + 0.5f) * cellH)
            )
        }

        Spacer(Modifier.height(14.dp))
        Button(onClick = { tryMove(-1, 0) }, modifier = Modifier.size(64.dp), shape = CircleShape) {
            Text("▲", fontSize = 20.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Button(onClick = { tryMove(0, -1) }, modifier = Modifier.size(64.dp), shape = CircleShape) {
                Text("◀", fontSize = 20.sp)
            }
            Button(onClick = { tryMove(0, 1) }, modifier = Modifier.size(64.dp), shape = CircleShape) {
                Text("▶", fontSize = 20.sp)
            }
        }
        Button(onClick = { tryMove(1, 0) }, modifier = Modifier.size(64.dp), shape = CircleShape) {
            Text("▼", fontSize = 20.sp)
        }
    }
}

@Composable
fun Stage5CognitiveSprintScreen(
    telemetry: FaceTelemetry,
    lux: Float,
    onSprintComplete: () -> Unit,
    onFailReset: () -> Unit
) {
    val latestTelemetry by rememberUpdatedState(telemetry)
    val latestLux by rememberUpdatedState(lux)
    var remainingSeconds by remember { mutableIntStateOf(180) }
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

            if (liveTelemetryCheck(latestTelemetry, latestLux)) {
                darkOrEyesClosedTicks += 1
            } else {
                darkOrEyesClosedTicks = 0
            }

            if (idleSeconds > 22 || darkOrEyesClosedTicks > 6) {
                onFailReset()
                return@LaunchedEffect
            }
        }

        val accuracy = if (answeredCount > 0) correctCount.toFloat() / answeredCount else 0f
        if (answeredCount >= 8 && accuracy >= 0.75f) {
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
                Text(
                    text = "STAGE 5: %02d:%02d".format(mins, secs),
                    color = Color(0xFF00E5FF),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "ACC: $accPct% ($correctCount/$answeredCount)",
                    color = if (accPct >= 75) Color(0xFF00E676) else Color(0xFFFF5252),
                    fontSize = 18.sp
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Keep room light ON & eyes visible • Auto-resets if idle > 22s",
                color = Color.Gray,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(20.dp))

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
                        if (answeredCount >= 4 && (correctCount.toFloat() / answeredCount) < 0.60f) {
                            onFailReset()
                        } else {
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
