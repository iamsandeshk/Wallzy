package com.the1ux.wallzy.engine.scene

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.tanh

/**
 * Turns gravity readings into a smooth tilt in -1..1 on each axis.
 *
 * The resting pose is whatever way the phone is being held: a slow baseline follows it, so the
 * scene drifts back to centre instead of staying off to one side.
 */
class TiltFilter {
    var x = 0f
        private set
    var y = 0f
        private set

    private var baseX = Float.NaN
    private var baseY = Float.NaN
    private var targetX = 0f
    private var targetY = 0f

    /** True once further frames would not visibly move anything. */
    val isSettled: Boolean
        get() = abs(targetX - x) < SETTLED && abs(targetY - y) < SETTLED

    /** [gx], [gy]: gravity along the screen's axes, as a fraction of 1 g. */
    fun onGravity(gx: Float, gy: Float, dtSeconds: Float) {
        if (baseX.isNaN()) {
            baseX = gx
            baseY = gy
        }
        val follow = ease(dtSeconds, BASELINE_TAU)
        baseX += (gx - baseX) * follow
        baseY += (gy - baseY) * follow
        targetX = tanh((gx - baseX) / RANGE)
        targetY = tanh((gy - baseY) / RANGE)
    }

    fun onFrame(dtSeconds: Float) {
        val k = ease(dtSeconds, SMOOTHING_TAU)
        x += (targetX - x) * k
        y += (targetY - y) * k
        if (isSettled) {
            x = targetX
            y = targetY
        }
    }

    /** Eases back to centre, for example when tilt is switched off. */
    fun recenter() {
        baseX = Float.NaN
        baseY = Float.NaN
        targetX = 0f
        targetY = 0f
    }

    private fun ease(dt: Float, tau: Float) = 1f - exp(-dt.coerceIn(0f, 0.25f) / tau)

    private companion object {
        const val BASELINE_TAU = 5f
        const val SMOOTHING_TAU = 0.09f
        const val RANGE = 0.34f
        const val SETTLED = 0.002f
    }
}
