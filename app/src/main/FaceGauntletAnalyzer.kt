package com.jingerlab.wakegauntlet

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions

data class FaceTelemetry(
    val faceDetected: Boolean = false,
    val eyesOpen: Boolean = false,
    val yawY: Float = 0f,
    val pitchX: Float = 0f,
    val rollZ: Float = 0f,
    val frameLuma: Double = 0.0
)

class FaceGauntletAnalyzer(
    private val onTelemetry: (FaceTelemetry) -> Unit
) : ImageAnalysis.Analyzer {

    private val options = FaceDetectorOptions.Builder()
        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
        .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
        .enableTracking()
        .build()

    private val detector = FaceDetection.getClient(options)

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        // Compute average Y-plane brightness (0..255) across the frame
        val yBuffer = mediaImage.planes[0].buffer
        val data = ByteArray(yBuffer.remaining())
        yBuffer.get(data)
        var sum = 0L
        for (b in data) {
            sum += (b.toInt() and 0xFF)
        }
        val avgLuma = if (data.isNotEmpty()) sum.toDouble() / data.size else 0.0

        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        detector.process(inputImage)
            .addOnSuccessListener { faces ->
                val face = faces.firstOrNull()
                if (face != null) {
                    val leftOpen = (face.leftEyeOpenProbability ?: 0f) > 0.72f
                    val rightOpen = (face.rightEyeOpenProbability ?: 0f) > 0.72f
                    onTelemetry(
                        FaceTelemetry(
                            faceDetected = true,
                            eyesOpen = leftOpen && rightOpen,
                            yawY = face.headEulerAngleY,
                            pitchX = face.headEulerAngleX,
                            rollZ = face.headEulerAngleZ,
                            frameLuma = avgLuma
                        )
                    )
                } else {
                    onTelemetry(FaceTelemetry(faceDetected = false, frameLuma = avgLuma))
                }
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }
}
