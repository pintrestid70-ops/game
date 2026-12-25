package com.example.game

import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.data.model.AvatarConfig
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlin.math.abs

enum class FaceScanStep(val index: Int, val label: String) {
    FRONT(0, "FRONT"),
    LEFT(1, "LEFT"),
    RIGHT(2, "RIGHT"),
    DONE(3, "DONE"),
}

data class FaceScanUiState(
    val step: FaceScanStep = FaceScanStep.FRONT,
    val faceDetected: Boolean = false,
    val holdProgress: Float = 0f,
    val yawAngle: Float = 0f,
    val hintMatchesTarget: Boolean = false,
    val generatedAvatar: AvatarConfig? = null,
)

/**
 * Strictly on-device ML Kit Face Detection analyzer for the guided 3-angle avatar scan.
 * Processes frames purely in memory, discards every frame immediately, and outputs only
 * coarse stylized cartoon preset choices — never face images or biometric measurements.
 */
class FaceScanAnalyzer(
    private val onStateChanged: (FaceScanUiState) -> Unit,
    private val onError: (String?) -> Unit = {},
) : ImageAnalysis.Analyzer {

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
            .setMinFaceSize(0.20f)
            .build(),
    )

    @Volatile
    private var currentStep: FaceScanStep = FaceScanStep.FRONT
    private var holdStartMs: Long = 0L
    private var firstSideSign: Int = 0 // adapts cleanly to camera mirroring across devices
    private var lastErrorReported: String? = null

    // Transient in-memory coarse buckets only; cleared immediately when scan resets/completes
    private var sampledAspectSum = 0f
    private var sampledAspectCount = 0
    private var sampledEyeOpenSum = 0f
    private var sampledSmileSum = 0f
    private var sampledClassCount = 0

    fun reset() {
        currentStep = FaceScanStep.FRONT
        holdStartMs = 0L
        firstSideSign = 0
        sampledAspectSum = 0f
        sampledAspectCount = 0
        sampledEyeOpenSum = 0f
        sampledSmileSum = 0f
        sampledClassCount = 0
        onStateChanged(FaceScanUiState())
    }

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (currentStep == FaceScanStep.DONE) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        detector.process(inputImage)
            .addOnSuccessListener { faces ->
                if (lastErrorReported != null) {
                    lastErrorReported = null
                    onError(null)
                }
                val primary = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                handleDetection(primary)
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "ML Kit face scan error", e)
                val msg = e.localizedMessage ?: "Face detector encountered an error."
                if (msg != lastErrorReported) {
                    lastErrorReported = msg
                    onError(msg)
                }
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    private fun handleDetection(face: Face?) {
        if (currentStep == FaceScanStep.DONE) return
        val now = System.currentTimeMillis()
        if (face == null) {
            holdStartMs = 0L
            onStateChanged(
                FaceScanUiState(
                    step = currentStep,
                    faceDetected = false,
                    holdProgress = 0f,
                    yawAngle = 0f,
                    hintMatchesTarget = false,
                ),
            )
            return
        }

        val yaw = face.headEulerAngleY
        val pitch = face.headEulerAngleX
        val matches = when (currentStep) {
            FaceScanStep.FRONT -> abs(yaw) <= 13f && abs(pitch) <= 16f
            FaceScanStep.LEFT -> abs(yaw) >= 18f
            FaceScanStep.RIGHT -> {
                if (firstSideSign == 0) abs(yaw) >= 18f
                else (yaw * -firstSideSign) >= 18f
            }
            FaceScanStep.DONE -> false
        }

        if (matches) {
            if (holdStartMs == 0L) holdStartMs = now
            // Capture coarse discrete ratios strictly in memory to map into cartoon styles
            val box = face.boundingBox
            if (box.height() > 0) {
                sampledAspectSum += box.width().toFloat() / box.height().toFloat()
                sampledAspectCount++
            }
            val leftEye = face.leftEyeOpenProbability
            val rightEye = face.rightEyeOpenProbability
            val smile = face.smilingProbability
            if (leftEye != null && rightEye != null) {
                sampledEyeOpenSum += (leftEye + rightEye) / 2f
                sampledSmileSum += smile ?: 0.3f
                sampledClassCount++
            }

            val progress = ((now - holdStartMs).toFloat() / HOLD_REQUIRED_MS.toFloat()).coerceIn(0f, 1f)
            if (progress >= 1f) {
                holdStartMs = 0L
                val nextStep = when (currentStep) {
                    FaceScanStep.FRONT -> FaceScanStep.LEFT
                    FaceScanStep.LEFT -> {
                        firstSideSign = if (yaw >= 0f) 1 else -1
                        FaceScanStep.RIGHT
                    }
                    FaceScanStep.RIGHT -> FaceScanStep.DONE
                    FaceScanStep.DONE -> FaceScanStep.DONE
                }
                currentStep = nextStep
                if (nextStep == FaceScanStep.DONE) {
                    val generated = buildAvatarPresetAndClearBuckets()
                    onStateChanged(
                        FaceScanUiState(
                            step = FaceScanStep.DONE,
                            faceDetected = true,
                            holdProgress = 1f,
                            yawAngle = yaw,
                            hintMatchesTarget = true,
                            generatedAvatar = generated,
                        ),
                    )
                } else {
                    onStateChanged(
                        FaceScanUiState(
                            step = nextStep,
                            faceDetected = true,
                            holdProgress = 0f,
                            yawAngle = yaw,
                            hintMatchesTarget = false,
                        ),
                    )
                }
            } else {
                onStateChanged(
                    FaceScanUiState(
                        step = currentStep,
                        faceDetected = true,
                        holdProgress = progress,
                        yawAngle = yaw,
                        hintMatchesTarget = true,
                    ),
                )
            }
        } else {
            holdStartMs = 0L
            onStateChanged(
                FaceScanUiState(
                    step = currentStep,
                    faceDetected = true,
                    holdProgress = 0f,
                    yawAngle = yaw,
                    hintMatchesTarget = false,
                ),
            )
        }
    }

    /**
     * Converts coarse in-memory geometric buckets into stylized cartoon preset IDs,
     * then immediately zeros out the buckets so no measurements persist.
     */
    private fun buildAvatarPresetAndClearBuckets(): AvatarConfig {
        val avgAspect = if (sampledAspectCount > 0) sampledAspectSum / sampledAspectCount else 0.85f
        val avgEyeOpen = if (sampledClassCount > 0) sampledEyeOpenSum / sampledClassCount else 0.78f
        val avgSmile = if (sampledClassCount > 0) sampledSmileSum / sampledClassCount else 0.35f

        // Clear transient buckets immediately
        sampledAspectSum = 0f
        sampledAspectCount = 0
        sampledEyeOpenSum = 0f
        sampledSmileSum = 0f
        sampledClassCount = 0
        firstSideSign = 0

        val faceShape = when {
            avgAspect >= 0.96f -> "round"
            avgAspect >= 0.89f -> "square"
            avgAspect >= 0.82f -> "oval"
            avgAspect >= 0.76f -> "heart"
            else -> "diamond"
        }

        val eyeStyle = when {
            avgEyeOpen >= 0.90f -> "wide"
            avgSmile >= 0.65f -> "calm"
            avgEyeOpen >= 0.72f -> "focused"
            else -> "sharp"
        }

        val starterGlasses = if (avgSmile >= 0.55f) "visor" else "none"
        val starterHair = when (faceShape) {
            "round" -> "spiky"
            "square" -> "buzz"
            "heart" -> "parted"
            "diamond" -> "mohawk"
            else -> "parted"
        }

        return AvatarConfig(
            configured = true,
            faceShape = faceShape,
            skinTone = "warm", // user picks skin tone directly in studio so lighting cannot bias it
            hairStyle = starterHair,
            hairColor = "espresso",
            eyeStyle = eyeStyle,
            eyeColor = "dark",
            glasses = starterGlasses,
            beard = "none",
            outfit = "recon",
            outfitColor = "cyan",
        )
    }

    fun close() {
        try {
            detector.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing face detector", e)
        }
    }

    private companion object {
        const val TAG = "FaceScanAnalyzer"
        const val HOLD_REQUIRED_MS = 550L
    }
}
