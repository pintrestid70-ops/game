package com.example.game

import android.graphics.PointF
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.data.model.HitZone
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import kotlin.math.hypot

/**
 * Normalized (0..1) pose skeleton snapshot so UI overlay and hit-zone particle anchoring
 * stay smooth and independent of camera resolution or orientation.
 */
data class DetectedPoseTarget(
    val landmarks: Map<Int, PointF>,
    val headCenter: PointF?,
    val headRadius: Float,
    val torsoCenter: PointF?,
    val boundingLeft: Float,
    val boundingTop: Float,
    val boundingRight: Float,
    val boundingBottom: Float,
    val sourceWidth: Float,
    val sourceHeight: Float,
    val timestampMs: Long,
) {
    /**
     * Evaluate whether normalized crosshair point (cx, cy) hits this detected body.
     * Returns HitZone (HEAD 2x, TORSO 1x, LIMB 0.7x) and the exact anchor landmark ID
     * so splash particles follow the moving body point!
     */
    fun hitTest(cx: Float, cy: Float, spreadNorm: Float): HitEvaluation? {
        val tolerance = spreadNorm.coerceIn(0.015f, 0.085f)

        // 1. Head check (2.0x damage)
        headCenter?.let { hc ->
            val r = (headRadius * 1.15f).coerceAtLeast(0.045f) + tolerance * 0.55f
            if (hypot(cx - hc.x, cy - hc.y) <= r) {
                return HitEvaluation(
                    zone = HitZone.HEAD,
                    anchorLandmarkId = PoseLandmark.NOSE,
                    hitX = cx,
                    hitY = cy,
                    anchorX = hc.x,
                    anchorY = hc.y,
                )
            }
        }

        // 2. Torso quad check (1.0x damage)
        val ls = landmarks[PoseLandmark.LEFT_SHOULDER]
        val rs = landmarks[PoseLandmark.RIGHT_SHOULDER]
        val lh = landmarks[PoseLandmark.LEFT_HIP]
        val rh = landmarks[PoseLandmark.RIGHT_HIP]
        if (ls != null && rs != null && lh != null && rh != null) {
            val minX = minOf(ls.x, rs.x, lh.x, rh.x) - tolerance * 0.65f
            val maxX = maxOf(ls.x, rs.x, lh.x, rh.x) + tolerance * 0.65f
            val minY = minOf(ls.y, rs.y) - tolerance * 0.35f
            val maxY = maxOf(lh.y, rh.y) + tolerance * 0.35f
            if (cx in minX..maxX && cy in minY..maxY) {
                val tx = (ls.x + rs.x + lh.x + rh.x) / 4f
                val ty = (ls.y + rs.y + lh.y + rh.y) / 4f
                return HitEvaluation(
                    zone = HitZone.TORSO,
                    anchorLandmarkId = -1, // torso centroid anchor
                    hitX = cx,
                    hitY = cy,
                    anchorX = tx,
                    anchorY = ty,
                )
            }
        }

        // 3. Arms & legs segment distance check (0.7x damage)
        val limbPairs = listOf(
            PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_ELBOW,
            PoseLandmark.LEFT_ELBOW to PoseLandmark.LEFT_WRIST,
            PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_ELBOW,
            PoseLandmark.RIGHT_ELBOW to PoseLandmark.RIGHT_WRIST,
            PoseLandmark.LEFT_HIP to PoseLandmark.LEFT_KNEE,
            PoseLandmark.LEFT_KNEE to PoseLandmark.LEFT_ANKLE,
            PoseLandmark.RIGHT_HIP to PoseLandmark.RIGHT_KNEE,
            PoseLandmark.RIGHT_KNEE to PoseLandmark.RIGHT_ANKLE,
        )
        val limbThickness = 0.048f + tolerance * 0.6f
        for ((aId, bId) in limbPairs) {
            val a = landmarks[aId] ?: continue
            val b = landmarks[bId] ?: continue
            val dist = pointToSegmentDistance(cx, cy, a.x, a.y, b.x, b.y)
            if (dist <= limbThickness) {
                val anchorId = if (hypot(cx - a.x, cy - a.y) < hypot(cx - b.x, cy - b.y)) aId else bId
                val anchor = landmarks[anchorId] ?: a
                return HitEvaluation(
                    zone = HitZone.LIMB,
                    anchorLandmarkId = anchorId,
                    hitX = cx,
                    hitY = cy,
                    anchorX = anchor.x,
                    anchorY = anchor.y,
                )
            }
        }
        return null
    }

    fun resolveAnchor(anchorLandmarkId: Int): PointF? {
        if (anchorLandmarkId == -1) return torsoCenter
        return landmarks[anchorLandmarkId] ?: torsoCenter ?: headCenter
    }

    private fun pointToSegmentDistance(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val abx = bx - ax
        val aby = by - ay
        val lenSq = abx * abx + aby * aby
        if (lenSq <= 0.000001f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
        return hypot(px - (ax + t * abx), py - (ay + t * aby))
    }
}

data class HitEvaluation(
    val zone: HitZone,
    val anchorLandmarkId: Int,
    val hitX: Float,
    val hitY: Float,
    val anchorX: Float,
    val anchorY: Float,
)

/**
 * Off-main-thread ML Kit Pose Detection analyzer optimized for 30+ FPS on mid-range devices.
 */
class PoseHitDetector(
    private val onPoseUpdated: (DetectedPoseTarget?) -> Unit,
    private val onFpsMeasured: (Int) -> Unit,
    private val onError: (String?) -> Unit = {},
) : ImageAnalysis.Analyzer {

    private val detector = PoseDetection.getClient(
        PoseDetectorOptions.Builder()
            .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
            .build(),
    )

    private var lastFrameEmitNs = 0L
    private var frameCount = 0
    private var fpsWindowStartMs = System.currentTimeMillis()
    @Volatile
    private var isProcessing = false

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (isProcessing) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        isProcessing = true
        val rotation = imageProxy.imageInfo.rotationDegrees
        val isRotated = rotation == 90 || rotation == 270
        val imgW = (if (isRotated) imageProxy.height else imageProxy.width).toFloat().coerceAtLeast(1f)
        val imgH = (if (isRotated) imageProxy.width else imageProxy.height).toFloat().coerceAtLeast(1f)

        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
        detector.process(inputImage)
            .addOnSuccessListener { pose ->
                val target = extractTarget(pose, imgW, imgH)
                onError(null)
                onPoseUpdated(target)
                tickFps()
            }
            .addOnFailureListener { err ->
                Log.w(TAG, "ML Kit pose detection failed", err)
                onError(err.localizedMessage ?: "Pose detection error")
                onPoseUpdated(null)
            }
            .addOnCompleteListener {
                isProcessing = false
                imageProxy.close()
            }
    }

    private fun tickFps() {
        frameCount++
        val now = System.currentTimeMillis()
        val elapsed = now - fpsWindowStartMs
        if (elapsed >= 1000L) {
            val fps = ((frameCount * 1000L) / elapsed).toInt().coerceIn(1, 120)
            onFpsMeasured(fps)
            frameCount = 0
            fpsWindowStartMs = now
        }
        lastFrameEmitNs = System.nanoTime()
    }

    private fun extractTarget(pose: Pose, width: Float, height: Float): DetectedPoseTarget? {
        val all = pose.allPoseLandmarks
        if (all.isEmpty()) return null

        val map = mutableMapOf<Int, PointF>()
        var minX = 1f
        var maxX = 0f
        var minY = 1f
        var maxY = 0f

        for (lm in all) {
            if (lm.inFrameLikelihood < 0.45f) continue
            val nx = (lm.position.x / width).coerceIn(0f, 1f)
            val ny = (lm.position.y / height).coerceIn(0f, 1f)
            map[lm.landmarkType] = PointF(nx, ny)
            if (nx < minX) minX = nx
            if (nx > maxX) maxX = nx
            if (ny < minY) minY = ny
            if (ny > maxY) maxY = ny
        }
        if (map.size < 4) return null

        val nose = map[PoseLandmark.NOSE]
        val leftEar = map[PoseLandmark.LEFT_EAR]
        val rightEar = map[PoseLandmark.RIGHT_EAR]
        val headRadius = if (leftEar != null && rightEar != null) {
            (hypot(leftEar.x - rightEar.x, leftEar.y - rightEar.y) * 0.65f).coerceIn(0.035f, 0.14f)
        } else {
            0.055f
        }

        val ls = map[PoseLandmark.LEFT_SHOULDER]
        val rs = map[PoseLandmark.RIGHT_SHOULDER]
        val lh = map[PoseLandmark.LEFT_HIP]
        val rh = map[PoseLandmark.RIGHT_HIP]
        val torsoCenter = if (ls != null && rs != null && lh != null && rh != null) {
            PointF((ls.x + rs.x + lh.x + rh.x) / 4f, (ls.y + rs.y + lh.y + rh.y) / 4f)
        } else if (ls != null && rs != null) {
            PointF((ls.x + rs.x) / 2f, ((ls.y + rs.y) / 2f) + 0.12f)
        } else {
            null
        }

        return DetectedPoseTarget(
            landmarks = map,
            headCenter = nose,
            headRadius = headRadius,
            torsoCenter = torsoCenter,
            boundingLeft = minX,
            boundingTop = minY,
            boundingRight = maxX,
            boundingBottom = maxY,
            sourceWidth = width,
            sourceHeight = height,
            timestampMs = System.currentTimeMillis(),
        )
    }

    fun close() {
        try {
            detector.close()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to close pose detector cleanly", e)
        }
    }

    companion object {
        private const val TAG = "PoseHitDetector"
        val SKELETON_CONNECTIONS = listOf(
            PoseLandmark.LEFT_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
            PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_ELBOW,
            PoseLandmark.LEFT_ELBOW to PoseLandmark.LEFT_WRIST,
            PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_ELBOW,
            PoseLandmark.RIGHT_ELBOW to PoseLandmark.RIGHT_WRIST,
            PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_HIP,
            PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_HIP,
            PoseLandmark.LEFT_HIP to PoseLandmark.RIGHT_HIP,
            PoseLandmark.LEFT_HIP to PoseLandmark.LEFT_KNEE,
            PoseLandmark.LEFT_KNEE to PoseLandmark.LEFT_ANKLE,
            PoseLandmark.RIGHT_HIP to PoseLandmark.RIGHT_KNEE,
            PoseLandmark.RIGHT_KNEE to PoseLandmark.RIGHT_ANKLE,
        )
    }
}

/**
 * Maps normalized image coordinates (0..1, post-rotation) to/from a view using
 * PreviewView.ScaleType.FILL_CENTER so overlays and crosshair hit tests stay aligned
 * in both portrait and landscape aspect ratios.
 */
object PoseCoordinateMapper {
    fun imageToView(
        nx: Float,
        ny: Float,
        imgW: Float,
        imgH: Float,
        viewW: Float,
        viewH: Float,
    ): PointF {
        if (imgW <= 0f || imgH <= 0f || viewW <= 0f || viewH <= 0f) {
            return PointF(nx * viewW, ny * viewH)
        }
        val scale = maxOf(viewW / imgW, viewH / imgH)
        val scaledW = imgW * scale
        val scaledH = imgH * scale
        val offsetX = (viewW - scaledW) / 2f
        val offsetY = (viewH - scaledH) / 2f
        return PointF(
            nx * scaledW + offsetX,
            ny * scaledH + offsetY,
        )
    }

    fun viewToImage(
        vx: Float,
        vy: Float,
        imgW: Float,
        imgH: Float,
        viewW: Float,
        viewH: Float,
    ): PointF {
        if (imgW <= 0f || imgH <= 0f || viewW <= 0f || viewH <= 0f) {
            return PointF(
                (vx / viewW.coerceAtLeast(1f)).coerceIn(0f, 1f),
                (vy / viewH.coerceAtLeast(1f)).coerceIn(0f, 1f),
            )
        }
        val scale = maxOf(viewW / imgW, viewH / imgH)
        val scaledW = imgW * scale
        val scaledH = imgH * scale
        val offsetX = (viewW - scaledW) / 2f
        val offsetY = (viewH - scaledH) / 2f
        return PointF(
            ((vx - offsetX) / scaledW).coerceIn(0f, 1f),
            ((vy - offsetY) / scaledH).coerceIn(0f, 1f),
        )
    }
}
