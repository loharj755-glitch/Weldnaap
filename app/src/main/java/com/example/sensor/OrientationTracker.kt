package com.example.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.tan

data class OrientationState(
    val hasSensor: Boolean = false,
    val elevationDeg: Double = 0.0,
    val azimuthDeg: Double = 0.0,
    val rollDeg: Double = 0.0,
    val sensorName: String = "Unavailable"
)

object LaserMeasureMath {
    private const val MAX_ANGLE_DEG = 72.0

    fun shortestAngleDiffDeg(startDeg: Double, endDeg: Double): Double {
        var diff = endDeg - startDeg
        while (diff > 180.0) diff -= 360.0
        while (diff < -180.0) diff += 360.0
        return diff
    }

    /**
     * Distance (cm) to wall/gate base when aiming at the floor contact point.
     * Requires negative elevation angle (camera tilted downward).
     */
    fun estimateFloorDistanceCm(cameraHeightCm: Double, elevationDeg: Double): Double? {
        if (elevationDeg >= -3.0 || elevationDeg <= -82.0) return null
        val depressionRad = Math.toRadians(-elevationDeg)
        val dist = cameraHeightCm / tan(depressionRad)
        return if (dist.isFinite()) dist.coerceIn(30.0, 1500.0) else null
    }

    /**
     * Vertical height in millimeters measured by tilting rear camera from startElevationDeg to currentElevationDeg
     * while standing at distanceCm from the target plane.
     */
    fun calculateHeightMm(
        distanceCm: Double,
        startElevationDeg: Double,
        endElevationDeg: Double
    ): Double {
        val aRad = Math.toRadians(startElevationDeg.coerceIn(-MAX_ANGLE_DEG, MAX_ANGLE_DEG))
        val bRad = Math.toRadians(endElevationDeg.coerceIn(-MAX_ANGLE_DEG, MAX_ANGLE_DEG))
        val mm = distanceCm * 10.0 * abs(tan(bRad) - tan(aRad))
        return if (mm.isFinite()) mm.coerceIn(0.0, 500000.0) else 0.0
    }

    /**
     * Horizontal width in millimeters measured by panning rear camera from startAzimuthDeg to currentAzimuthDeg
     * across a flat surface at perpendicular distanceCm.
     */
    fun calculateWidthMm(
        distanceCm: Double,
        startAzimuthDeg: Double,
        endAzimuthDeg: Double
    ): Double {
        val deltaDeg = abs(shortestAngleDiffDeg(startAzimuthDeg, endAzimuthDeg))
            .coerceAtMost(MAX_ANGLE_DEG * 1.9)
        val halfRad = Math.toRadians(deltaDeg / 2.0)
        val mm = distanceCm * 10.0 * 2.0 * tan(halfRad)
        return if (mm.isFinite()) mm.coerceIn(0.0, 500000.0) else 0.0
    }
}

@Composable
fun rememberOrientationState(): State<OrientationState> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(OrientationState()) }

    DisposableEffect(context) {
        val appContext = context.applicationContext
        val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val displayManager = appContext.getSystemService(DisplayManager::class.java)

        val rotationVector = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnet = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        val rawR = FloatArray(9)
        val remappedR = FloatArray(9)
        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        var hasGravity = false
        var hasMagnet = false

        var smoothedElev = 0.0
        var smoothedAz = 0.0
        var smoothedRoll = 0.0
        var initialized = false

        fun updateFromMatrix(inputR: FloatArray, name: String) {
            val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
                ?: Surface.ROTATION_0
            val (axisX, axisY) = when (rotation) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            SensorManager.remapCoordinateSystem(inputR, axisX, axisY, remappedR)

            // Rear camera optical axis is device (0, 0, -1).
            // In world ENU coordinates: w = R * (0, 0, -1) = (-R[2], -R[5], -R[8]).
            val wx = (-remappedR[2]).toDouble()
            val wy = (-remappedR[5]).toDouble()
            val wz = (-remappedR[8]).toDouble().coerceIn(-1.0, 1.0)

            val rawElev = Math.toDegrees(asin(wz))
            val rawAz = Math.toDegrees(atan2(wx, wy))
            // Lateral roll using device X axis world Z component: R[6]
            val rawRoll = Math.toDegrees(asin(remappedR[6].toDouble().coerceIn(-1.0, 1.0)))

            if (!initialized) {
                smoothedElev = rawElev
                smoothedAz = rawAz
                smoothedRoll = rawRoll
                initialized = true
            } else {
                val alpha = 0.22
                smoothedElev += alpha * (rawElev - smoothedElev)
                val dAz = LaserMeasureMath.shortestAngleDiffDeg(smoothedAz, rawAz)
                smoothedAz += alpha * dAz
                while (smoothedAz > 180.0) smoothedAz -= 360.0
                while (smoothedAz < -180.0) smoothedAz += 360.0
                smoothedRoll += alpha * (rawRoll - smoothedRoll)
            }

            state.value = OrientationState(
                hasSensor = true,
                elevationDeg = smoothedElev,
                azimuthDeg = smoothedAz,
                rollDeg = smoothedRoll,
                sensorName = name
            )
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR,
                    Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rawR, event.values)
                        updateFromMatrix(rawR, event.sensor.name)
                    }

                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, gravity, 0, 3)
                        hasGravity = true
                        if (hasMagnet && SensorManager.getRotationMatrix(rawR, null, gravity, geomagnetic)) {
                            updateFromMatrix(rawR, "Accel+Mag")
                        }
                    }

                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                        hasMagnet = true
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (rotationVector != null) {
            sensorManager.registerListener(listener, rotationVector, SensorManager.SENSOR_DELAY_GAME)
        } else if (accel != null && magnet != null) {
            sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
            sensorManager.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_GAME)
        } else {
            state.value = OrientationState(hasSensor = false, sensorName = "No orientation sensor")
        }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    return state
}
