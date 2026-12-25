package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.TacticalCrimson
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

enum class AirTargetType(
    val displayName: String,
    val maxHp: Int,
    val baseSpeedDegPerSec: Float,
    val scoreValue: Int,
    val angularRadiusDeg: Float,
    val minElevDeg: Float,
    val maxElevDeg: Float,
    val accentColor: Color,
    val isHeavy: Boolean,
) {
    DRONE(
        displayName = "SCOUT DRONE",
        maxHp = 60,
        baseSpeedDegPerSec = 10f,
        scoreValue = 120,
        angularRadiusDeg = 8.0f,
        minElevDeg = 0f,
        maxElevDeg = 34f,
        accentColor = OpticalCyan,
        isHeavy = false,
    ),
    INTERCEPTOR(
        displayName = "PULSE SWARM",
        maxHp = 40,
        baseSpeedDegPerSec = 15f,
        scoreValue = 160,
        angularRadiusDeg = 6.8f,
        minElevDeg = 4f,
        maxElevDeg = 40f,
        accentColor = AmberWarning,
        isHeavy = false,
    ),
    FIGHTER(
        displayName = "STRIKE JET",
        maxHp = 90,
        baseSpeedDegPerSec = 22f,
        scoreValue = 220,
        angularRadiusDeg = 8.8f,
        minElevDeg = 10f,
        maxElevDeg = 46f,
        accentColor = TacticalCrimson,
        isHeavy = false,
    ),
    BOMBER(
        displayName = "IRON CRUISER",
        maxHp = 180,
        baseSpeedDegPerSec = 6.5f,
        scoreValue = 380,
        angularRadiusDeg = 12.0f,
        minElevDeg = 12f,
        maxElevDeg = 38f,
        accentColor = Color(0xFFFF7043),
        isHeavy = true,
    ),
}

data class AirTarget(
    val id: Long,
    val type: AirTargetType,
    val azimuthDeg: Float,
    val elevationDeg: Float,
    val yawSpeedDeg: Float,
    val bobPhase: Float,
    val bobAmpDeg: Float,
    val hp: Int,
    val maxHp: Int,
    val hitFlashUntilMs: Long = 0L,
    val distanceM: Int,
    val headingRight: Boolean,
) {
    val hpFraction: Float get() = if (maxHp <= 0) 0f else (hp.toFloat() / maxHp.toFloat()).coerceIn(0f, 1f)
}

data class AirExplosion(
    val id: Long,
    val azimuthDeg: Float,
    val elevationDeg: Float,
    val createdAtMs: Long,
    val lifetimeMs: Long = 850L,
    val color: Color,
    val scorePopup: String,
    val radiusScale: Float = 1f,
)

data class AirScreenPoint(
    val screenX: Float,       // normalized 0..1 (may extend outside)
    val screenY: Float,       // normalized 0..1 (may extend outside)
    val deltaAzDeg: Float,
    val deltaElDeg: Float,
    val angularDistDeg: Float,
    val inFront: Boolean,
    val isOnScreen: Boolean,
    val edgeAngleRad: Float,
)

data class AirProjectedTarget(
    val target: AirTarget,
    val point: AirScreenPoint,
    val isReticleLocked: Boolean,
)

object AirProjectionMath {

    fun wrapAngle180(deg: Float): Float {
        var a = deg % 360f
        if (a > 180f) a -= 360f
        if (a < -180f) a += 360f
        return a
    }

    fun smoothAngle(current: Float, target: Float, alpha: Float): Float {
        val diff = wrapAngle180(target - current)
        return wrapAngle180(current + diff * alpha.coerceIn(0f, 1f))
    }

    fun project(
        targetAzDeg: Float,
        targetElDeg: Float,
        camAzDeg: Float,
        camElDeg: Float,
        fovHDeg: Float,
        fovVDeg: Float,
        marginNorm: Float = 0.04f,
    ): AirScreenPoint {
        val dAz = wrapAngle180(targetAzDeg - camAzDeg)
        val dEl = targetElDeg - camElDeg
        val angDist = sqrt(dAz * dAz + dEl * dEl)
        val inFront = abs(dAz) < 82f && abs(dEl) < 78f

        val halfTanH = tan(Math.toRadians((fovHDeg * 0.5f).toDouble())).toFloat().coerceAtLeast(0.15f)
        val halfTanV = tan(Math.toRadians((fovVDeg * 0.5f).toDouble())).toFloat().coerceAtLeast(0.15f)

        val sx: Float
        val sy: Float
        if (inFront) {
            sx = 0.5f + (tan(Math.toRadians(dAz.toDouble())).toFloat() / halfTanH) * 0.5f
            sy = 0.5f - (tan(Math.toRadians(dEl.toDouble())).toFloat() / halfTanV) * 0.5f
        } else {
            // Project behind-camera directions onto outer perimeter in the shortest turn direction
            sx = if (dAz >= 0f) 1.5f else -0.5f
            sy = 0.5f - (dEl / 90f).coerceIn(-0.45f, 0.45f)
        }

        val isOnScreen = inFront &&
            sx in marginNorm..(1f - marginNorm) &&
            sy in marginNorm..(1f - marginNorm)

        val edgeAngleRad = atan2(
            (if (inFront) sy - 0.5f else -dEl / 90f).toDouble(),
            (if (inFront) sx - 0.5f else dAz / 90f).toDouble(),
        ).toFloat()

        return AirScreenPoint(
            screenX = sx,
            screenY = sy,
            deltaAzDeg = dAz,
            deltaElDeg = dEl,
            angularDistDeg = angDist,
            inFront = inFront,
            isOnScreen = isOnScreen,
            edgeAngleRad = edgeAngleRad,
        )
    }

    /**
     * Horizontal / vertical field-of-view scaled by zoom level and screen aspect ratio.
     */
    fun computeFov(aspectWidthOverHeight: Float, zoomLevel: Float): Pair<Float, Float> {
        val zoom = zoomLevel.coerceIn(1f, 4f)
        val baseV = if (aspectWidthOverHeight >= 1f) 44f else 62f
        val fovV = (baseV / zoom).coerceIn(14f, 68f)
        val halfTanV = tan(Math.toRadians((fovV * 0.5f).toDouble()))
        val fovH = Math.toDegrees(2.0 * atan2(halfTanV * aspectWidthOverHeight.coerceAtLeast(0.4f), 1.0))
            .toFloat()
            .coerceIn(18f, 92f)
        return fovH to fovV
    }
}

object AirWaveSpawner {

    fun spawnWave(
        waveNumber: Int,
        baseAzimuthDeg: Float,
        nextId: () -> Long,
    ): List<AirTarget> {
        val wave = waveNumber.coerceAtLeast(1)
        val total = (3 + wave).coerceAtMost(9)
        val hpMultiplier = 1f + ((wave - 1).coerceAtLeast(0) * 0.12f).coerceAtMost(1.0f)
        val speedMultiplier = 1f + ((wave - 1).coerceAtLeast(0) * 0.10f).coerceAtMost(0.95f)

        val list = ArrayList<AirTarget>(total)
        for (i in 0 until total) {
            val type = pickTypeForWave(wave, i)
            val spreadDeg = if (i == 0) {
                // Always place one target near the player's forward horizon for instant action
                Random.nextFloat() * 32f - 16f
            } else {
                val baseSlot = -150f + (300f * i / (total - 1).coerceAtLeast(1))
                baseSlot + (Random.nextFloat() * 28f - 14f)
            }
            val az = AirProjectionMath.wrapAngle180(baseAzimuthDeg + spreadDeg)
            val el = type.minElevDeg + Random.nextFloat() * (type.maxElevDeg - type.minElevDeg)
            val headingRight = Random.nextBoolean()
            val speed = type.baseSpeedDegPerSec * speedMultiplier * (0.85f + Random.nextFloat() * 0.35f)
            val scaledHp = (type.maxHp * hpMultiplier).toInt().coerceAtLeast(type.maxHp)
            val distanceM = when (type) {
                AirTargetType.INTERCEPTOR -> Random.nextInt(18, 32)
                AirTargetType.DRONE -> Random.nextInt(24, 48)
                AirTargetType.FIGHTER -> Random.nextInt(45, 85)
                AirTargetType.BOMBER -> Random.nextInt(60, 105)
            }
            list.add(
                AirTarget(
                    id = nextId(),
                    type = type,
                    azimuthDeg = az,
                    elevationDeg = el,
                    yawSpeedDeg = if (headingRight) speed else -speed,
                    bobPhase = Random.nextFloat() * 6.28f,
                    bobAmpDeg = when (type) {
                        AirTargetType.INTERCEPTOR -> 3.6f
                        AirTargetType.DRONE -> 2.4f
                        AirTargetType.FIGHTER -> 1.8f
                        AirTargetType.BOMBER -> 0.8f
                    },
                    hp = scaledHp,
                    maxHp = scaledHp,
                    distanceM = distanceM,
                    headingRight = headingRight,
                ),
            )
        }
        return list
    }

    private fun pickTypeForWave(wave: Int, index: Int): AirTargetType = when {
        wave == 1 -> if (index % 3 == 2) AirTargetType.FIGHTER else AirTargetType.DRONE
        wave == 2 -> when (index % 4) {
            0 -> AirTargetType.DRONE
            1 -> AirTargetType.INTERCEPTOR
            2 -> AirTargetType.FIGHTER
            else -> AirTargetType.DRONE
        }
        wave == 3 -> when (index % 5) {
            0 -> AirTargetType.DRONE
            1 -> AirTargetType.FIGHTER
            2 -> AirTargetType.INTERCEPTOR
            3 -> AirTargetType.BOMBER
            else -> AirTargetType.FIGHTER
        }
        else -> when (index % 5) {
            0 -> AirTargetType.FIGHTER
            1 -> AirTargetType.INTERCEPTOR
            2 -> AirTargetType.BOMBER
            3 -> AirTargetType.FIGHTER
            else -> AirTargetType.DRONE
        }
    }
}
