package com.the1ux.wallzy.engine.scene

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.view.Surface

/** Feeds gravity into a [TiltFilter]. Costs nothing unless started. */
class TiltSensor(
    context: Context,
    private val filter: TiltFilter,
    private val handler: Handler,
    private val rotation: () -> Int,
    private val onChange: () -> Unit,
) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var running = false
    private var lastTimestamp = 0L

    fun start() {
        if (running || sensor == null) return
        lastTimestamp = 0L
        running = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME, handler)
    }

    fun stop() {
        if (!running) return
        manager.unregisterListener(this)
        running = false
        filter.recenter()
        onChange()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!running) return // An event already queued when the listener was removed.
        val dt = if (lastTimestamp == 0L) 0f else (event.timestamp - lastTimestamp) / 1e9f
        lastTimestamp = event.timestamp
        val x = event.values[0] / SensorManager.GRAVITY_EARTH
        val y = event.values[1] / SensorManager.GRAVITY_EARTH
        when (rotation()) {
            Surface.ROTATION_90 -> filter.onGravity(-y, x, dt)
            Surface.ROTATION_180 -> filter.onGravity(-x, -y, dt)
            Surface.ROTATION_270 -> filter.onGravity(y, -x, dt)
            else -> filter.onGravity(x, y, dt)
        }
        if (!filter.isSettled) onChange()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
