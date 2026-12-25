package com.example.game

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.asin
import kotlin.math.atan2

data class OrientationAngles(
    val azimuthDeg: Float = 0f,     // -180..180, turning phone RIGHT increases azimuth
    val elevationDeg: Float = 16f,  // -80..80, tilting rear camera UP toward sky increases elevation
    val hasLiveSensor: Boolean = false,
    val sensorLabel: String = "Initializing",
)

/**
 * Tracks rear-camera world orientation using ROTATION_VECTOR (with GAME_ROTATION_VECTOR and
 * ACCEL+MAG fallbacks) via direct 3D camera-optical-axis projection (-Z in device space).
 * Immune to gimbal lock and stays aligned in portrait and landscape without fragile axis swaps.
 */
class OrientationSensorTracker(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val displayManager = context.getSystemService(DisplayManager::class.java)

    private val rotationSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    private val accelSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val rotationMatrix = FloatArray(9)
    private val accelReading = FloatArray(3)
    private val magnetReading = FloatArray(3)
    private var hasAccel = false
    private var hasMagnet = false
    private var isInitialized = false
    private var smoothedAz = 0f
    private var smoothedEl = 16f
    private var yawOffsetDeg = 0f
    private var rawLastAz = 0f
    private var usingManualFallback = false

    private val _orientation = MutableStateFlow(
        OrientationAngles(
            hasLiveSensor = hasHardwareSensor(),
            sensorLabel = sensorName(),
        ),
    )
    val orientation: StateFlow<OrientationAngles> = _orientation.asStateFlow()

    fun hasHardwareSensor(): Boolean =
        rotationSensor != null || (accelSensor != null && magnetSensor != null)

    private fun sensorName(): String = when {
        rotationSensor?.type == Sensor.TYPE_ROTATION_VECTOR -> "Rotation Vector"
        rotationSensor?.type == Sensor.TYPE_GAME_ROTATION_VECTOR -> "Gyro Vector"
        accelSensor != null && magnetSensor != null -> "Compass + Accel"
        else -> "Touch-Drag Aim"
    }

    fun start() {
        usingManualFallback = false
        when {
            rotationSensor != null -> {
                sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
            }
            accelSensor != null && magnetSensor != null -> {
                sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_GAME)
                sensorManager.registerListener(this, magnetSensor, SensorManager.SENSOR_DELAY_GAME)
            }
            else -> {
                usingManualFallback = true
                _orientation.value = _orientation.value.copy(
                    hasLiveSensor = false,
                    sensorLabel = "Touch-Drag Aim",
                )
            }
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    /**
     * Aligns the current camera forward direction with azimuth = 0° so players can quickly
     * face forward without rotating around the room.
     */
    fun recenterYaw() {
        if (!usingManualFallback) {
            yawOffsetDeg = rawLastAz
            smoothedAz = 0f
            _orientation.value = _orientation.value.copy(azimuthDeg = 0f)
        } else {
            smoothedAz = 0f
            smoothedEl = 16f
            _orientation.value = _orientation.value.copy(azimuthDeg = 0f, elevationDeg = 16f)
        }
    }

    /**
     * Manual pan fallback for devices without rotation/gyro hardware (or fine adjustments).
     */
    fun applyManualPan(deltaAzDeg: Float, deltaElDeg: Float) {
        smoothedAz = AirProjectionMath.wrapAngle180(smoothedAz + deltaAzDeg)
        smoothedEl = (smoothedEl + deltaElDeg).coerceIn(-65f, 75f)
        _orientation.value = _orientation.value.copy(
            azimuthDeg = smoothedAz,
            elevationDeg = smoothedEl,
        )
    }

    /**
     * Reads display rotation cleanly via DisplayManager across API 24–37+.
     */
    fun currentDisplayRotation(): Int =
        displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                emitFromRotationMatrix(rotationMatrix)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                System.arraycopy(event.values, 0, accelReading, 0, 3)
                hasAccel = true
                if (hasMagnet && SensorManager.getRotationMatrix(rotationMatrix, null, accelReading, magnetReading)) {
                    emitFromRotationMatrix(rotationMatrix)
                }
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, magnetReading, 0, 3)
                hasMagnet = true
                if (hasAccel && SensorManager.getRotationMatrix(rotationMatrix, null, accelReading, magnetReading)) {
                    emitFromRotationMatrix(rotationMatrix)
                }
            }
        }
    }

    private fun emitFromRotationMatrix(r: FloatArray) {
        // Rear camera optical axis is (0, 0, -1) in device coordinates.
        // World ENU vector = R * (0, 0, -1) = (-R[2], -R[5], -R[8]).
        val lookEast = -r[2]
        val lookNorth = -r[5]
        val lookUp = (-r[8]).coerceIn(-1f, 1f)

        val rawAz = Math.toDegrees(atan2(lookEast.toDouble(), lookNorth.toDouble())).toFloat()
        val rawEl = Math.toDegrees(asin(lookUp.toDouble())).toFloat().coerceIn(-75f, 75f)
        rawLastAz = rawAz

        if (!isInitialized) {
            isInitialized = true
            // Auto-zero yaw on first reading so Wave 1 always spawns right in front of the player!
            yawOffsetDeg = rawAz
            smoothedAz = 0f
            smoothedEl = rawEl
        } else {
            val targetAz = AirProjectionMath.wrapAngle180(rawAz - yawOffsetDeg)
            val alpha = 0.28f
            smoothedAz = AirProjectionMath.smoothAngle(smoothedAz, targetAz, alpha)
            smoothedEl += (rawEl - smoothedEl) * alpha
        }

        _orientation.value = OrientationAngles(
            azimuthDeg = smoothedAz,
            elevationDeg = smoothedEl,
            hasLiveSensor = true,
            sensorLabel = sensorName(),
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
