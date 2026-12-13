package com.example.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.PowerManager
import com.example.model.ThermalStateLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.atan2

class SensorOrientationManager(context: Context) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager

    private val rotationSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val _horizonRollDegrees = MutableStateFlow(0f)
    val horizonRollDegrees: StateFlow<Float> = _horizonRollDegrees.asStateFlow()

    private val _azimuthDegrees = MutableStateFlow(0f)
    val azimuthDegrees: StateFlow<Float> = _azimuthDegrees.asStateFlow()

    private val _thermalState = MutableStateFlow(ThermalStateLevel.NORMAL)
    val thermalState: StateFlow<ThermalStateLevel> = _thermalState.asStateFlow()

    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private var smoothedRoll = 0f
    private var hasSmoothedRoll = false
    private var started = false

    private var thermalListener: Any? = null

    fun start() {
        if (started) return
        started = true
        val activeSensor = rotationSensor ?: accelSensor
        if (activeSensor != null) {
            sensorManager.registerListener(this, activeSensor, SensorManager.SENSOR_DELAY_UI)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListener == null) {
            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                _thermalState.value = when {
                    status >= PowerManager.THERMAL_STATUS_SEVERE -> ThermalStateLevel.HOT
                    status >= PowerManager.THERMAL_STATUS_MODERATE -> ThermalStateLevel.WARMING
                    else -> ThermalStateLevel.NORMAL
                }
            }
            runCatching {
                powerManager.addThermalStatusListener(listener)
                thermalListener = listener
            }
        }
    }

    fun stop() {
        if (!started) return
        started = false
        sensorManager.unregisterListener(this)
        hasSmoothedRoll = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val listener = thermalListener as? PowerManager.OnThermalStatusChangedListener
            if (listener != null) {
                runCatching { powerManager.removeThermalStatusListener(listener) }
                thermalListener = null
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                val azimuth = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
                val roll = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()
                _horizonRollDegrees.value = smoothRoll(roll)
                _azimuthDegrees.value = azimuth
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                val roll = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat()
                _horizonRollDegrees.value = smoothRoll(roll)
            }
        }
    }

    private fun smoothRoll(targetDegrees: Float): Float {
        val target = normalizeDegrees(targetDegrees)
        if (!hasSmoothedRoll) {
            smoothedRoll = target
            hasSmoothedRoll = true
        } else {
            // Interpolate along the shortest arc so crossing +180/-180 degrees
            // does not make the level indicator jump through the whole circle.
            val delta = normalizeDegrees(target - smoothedRoll)
            smoothedRoll = normalizeDegrees(smoothedRoll + delta * 0.2f)
        }
        return smoothedRoll
    }

    private fun normalizeDegrees(value: Float): Float {
        var result = value % 360f
        if (result > 180f) result -= 360f
        if (result < -180f) result += 360f
        return result
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
