package com.meeqat.app.platform.sensors

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CompassReading(
    val trueHeadingDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val rollDegrees: Float = 0f,
    val accuracy: Int = SensorManager.SENSOR_STATUS_UNRELIABLE,
    val sensorAvailable: Boolean = true,
) {
    val needsCalibration: Boolean
        get() = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE || accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
}

class CompassSensorManager(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val rotationMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private val lastAccel = FloatArray(3)
    private val lastMagnet = FloatArray(3)
    private var hasAccel = false
    private var hasMagnet = false
    private var declinationDegrees = 0f
    private var smoothedAzimuth = 0f
    private var initialized = false

    private val _reading = MutableStateFlow(
        CompassReading(sensorAvailable = rotationSensor != null || (accelSensor != null && magnetSensor != null)),
    )
    val reading: StateFlow<CompassReading> = _reading.asStateFlow()

    fun updateLocationForDeclination(latitude: Double, longitude: Double) {
        val field = GeomagneticField(
            latitude.toFloat(),
            longitude.toFloat(),
            0f,
            System.currentTimeMillis(),
        )
        declinationDegrees = field.declination
    }

    fun start() {
        val sm = sensorManager ?: return
        if (rotationSensor != null) {
            sm.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        } else if (accelSensor != null && magnetSensor != null) {
            sm.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI)
            sm.registerListener(this, magnetSensor, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientation)
                publishOrientation(event.accuracy)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                System.arraycopy(event.values, 0, lastAccel, 0, 3)
                hasAccel = true
                if (hasMagnet && SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, lastMagnet)) {
                    SensorManager.getOrientation(rotationMatrix, orientation)
                    publishOrientation(event.accuracy)
                }
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, lastMagnet, 0, 3)
                hasMagnet = true
                if (hasAccel && SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, lastMagnet)) {
                    SensorManager.getOrientation(rotationMatrix, orientation)
                    publishOrientation(event.accuracy)
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        _reading.value = _reading.value.copy(accuracy = accuracy)
    }

    private fun publishOrientation(accuracy: Int) {
        val rawDeg = ((Math.toDegrees(orientation[0].toDouble()).toFloat() + declinationDegrees) % 360f + 360f) % 360f
        smoothedAzimuth = if (!initialized) {
            initialized = true
            rawDeg
        } else {
            // Shortest-arc low-pass filter so compass needle never snaps wildly across 0°/360°
            var delta = (rawDeg - smoothedAzimuth + 540f) % 360f - 180f
            if (delta < -180f) delta += 360f
            ((smoothedAzimuth + 0.18f * delta) % 360f + 360f) % 360f
        }
        val pitch = Math.toDegrees(orientation[1].toDouble()).toFloat().coerceIn(-45f, 45f)
        val roll = Math.toDegrees(orientation[2].toDouble()).toFloat().coerceIn(-45f, 45f)
        _reading.value = CompassReading(
            trueHeadingDegrees = smoothedAzimuth,
            pitchDegrees = pitch,
            rollDegrees = roll,
            accuracy = accuracy,
            sensorAvailable = true,
        )
    }
}
