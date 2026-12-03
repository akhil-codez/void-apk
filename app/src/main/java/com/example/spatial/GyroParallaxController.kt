package com.example.spatial

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.PI
import kotlin.math.atan2

/**
 * Smoothed, drift-corrected, bounded gyroscopic parallax controller using Android's rotation-vector sensor.
 */
class GyroParallaxController(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    private var hasBaseline = false
    private var basePitch = 0f
    private var baseRoll = 0f

    @Volatile
    var offsetX: Float = 0f
        private set

    @Volatile
    var offsetY: Float = 0f
        private set

    @Volatile
    var isEnabled: Boolean = true

    val hasSensor: Boolean
        get() = rotationSensor != null

    fun start() {
        if (!isEnabled || rotationSensor == null) return
        sensorManager?.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    fun recenter() {
        hasBaseline = false
        offsetX = 0f
        offsetY = 0f
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!isEnabled) {
            offsetX = 0f
            offsetY = 0f
            return
        }
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        SensorManager.getOrientation(rotationMatrix, orientationAngles)

        val pitch = orientationAngles[1]
        val roll = orientationAngles[2]

        if (!hasBaseline) {
            basePitch = pitch
            baseRoll = roll
            hasBaseline = true
        }

        // Gentle drift recentering toward current neutral hold posture
        basePitch += (pitch - basePitch) * 0.004f
        baseRoll += (roll - baseRoll) * 0.004f

        val maxTiltRad = (PI.toFloat() / 9f) // ~20 degrees max bounded tilt
        val targetX = ((roll - baseRoll) / maxTiltRad).coerceIn(-1f, 1f)
        val targetY = ((pitch - basePitch) / maxTiltRad).coerceIn(-1f, 1f)

        // Low-pass smoothing for fluid optical glass feel
        offsetX += (targetX - offsetX) * 0.14f
        offsetY += (targetY - offsetY) * 0.14f
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    @Suppress("unused")
    private fun wrapAngle(angle: Float): Float = atan2(kotlin.math.sin(angle), kotlin.math.cos(angle))
}
