package com.ickma.homecompare.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * The temporary view yaw in a 360 room, in degrees. It is added to the saved room yaw
 * ([Room.yawOffsetDeg]) and is never saved. Positive yaw shows the part of the room to the right.
 *
 * The yaw is a function of time, so a skipped frame never changes the speed:
 * - [turnBy]: an eased turn (slow start, slow end) to a new yaw.
 * - [startLook]: a turn at a constant speed until [stop].
 *
 * No Android code, so unit tests run on the JVM. Times are in nanoseconds from any fixed origin
 * (on the device: the frame time of Compose, which is System.nanoTime).
 */
class ViewTurn {
    private sealed interface Motion

    private data class Still(val yawDeg: Float) : Motion

    private data class Turning(val fromDeg: Float, val toDeg: Float, val startNs: Long, val durationNs: Long) : Motion

    private data class Looking(val fromDeg: Float, val startNs: Long, val degPerSec: Float) : Motion

    private var motion: Motion = Still(0f)

    /** True while "Look around" turns the view. */
    val isLooking: Boolean
        get() = motion is Looking

    /** Yaw at the time [nowNs], in the range (-180, 180]. */
    fun yawAt(nowNs: Long): Float = Direction.normalizeYaw(rawYawAt(nowNs))

    /** Yaw without the range limit, so that a turn across 180 degrees stays smooth. */
    private fun rawYawAt(nowNs: Long): Float =
        when (val m = motion) {
            is Still -> m.yawDeg
            is Turning -> {
                val t = if (m.durationNs <= 0L) 1.0 else ((nowNs - m.startNs).toDouble() / m.durationNs).coerceIn(0.0, 1.0)
                m.fromDeg + ((m.toDeg - m.fromDeg) * ease(t)).toFloat()
            }
            is Looking -> {
                // Wrap as a Double first, so the yaw stays exact after hours of turning.
                val sec = ((nowNs - m.startNs).coerceAtLeast(0L)) / 1e9
                ((m.fromDeg + m.degPerSec * sec) % 360.0).toFloat()
            }
        }

    /** True while the yaw changes with time. When false, the yaw stays the same until the next command. */
    fun isMoving(nowNs: Long): Boolean =
        when (val m = motion) {
            is Still -> false
            is Turning -> nowNs < m.startNs + m.durationNs
            is Looking -> true
        }

    /**
     * Starts an eased turn by [deltaDeg] from where the view is now. [stepDurationNs] is the time
     * for one full step. A second tap during a turn adds to the end yaw of the first turn, so 2
     * quick taps turn by 2 steps. The time grows with the distance that is left (comfort: quick
     * taps do not make the turn faster), up to [MAX_QUEUED_STEPS] steps. Stops "Look around".
     */
    fun turnBy(deltaDeg: Float, nowNs: Long, stepDurationNs: Long) {
        val m = motion
        val from = rawYawAt(nowNs)
        val end = if (m is Turning && nowNs < m.startNs + m.durationNs) m.toDeg else from
        val limit = abs(deltaDeg) * MAX_QUEUED_STEPS
        val distance = (end + deltaDeg - from).coerceIn(-limit, limit)
        val steps = if (deltaDeg == 0f) 0.0 else (abs(distance) / abs(deltaDeg)).toDouble()
        val durationNs = (stepDurationNs.coerceAtLeast(0L) * steps.coerceAtLeast(MIN_TURN_STEPS)).toLong()
        motion = Turning(from, from + distance, nowNs, durationNs)
        // Keep numbers small: the start and end move by the same full turns.
        rebase()
    }

    /** Starts (or restarts at a new speed) a constant turn from where the view is now. */
    fun startLook(nowNs: Long, degPerSec: Float) {
        motion = Looking(Direction.normalizeYaw(rawYawAt(nowNs)), nowNs, degPerSec)
    }

    /** Stops any motion. The view stays where it is now. */
    fun stop(nowNs: Long) {
        motion = Still(yawAt(nowNs))
    }

    /** Back to the main view of the room (yaw 0), with no motion. */
    fun reset() {
        motion = Still(0f)
    }

    /** Changes a finished turn to a still view. Call it now and then; it changes no yaw. */
    fun settle(nowNs: Long) {
        val m = motion
        if (m is Turning && nowNs >= m.startNs + m.durationNs) motion = Still(Direction.normalizeYaw(m.toDeg))
    }

    private fun rebase() {
        val m = motion as? Turning ?: return
        val shift = m.fromDeg - Direction.normalizeYaw(m.fromDeg)
        if (shift != 0f) motion = m.copy(fromDeg = m.fromDeg - shift, toDeg = m.toDeg - shift)
    }

    companion object {
        /** Quick taps queue at most this many steps (4 x 45 = a half turn). */
        const val MAX_QUEUED_STEPS = 4

        /** A short turn (a tap back during a turn) still takes this part of the step time. */
        const val MIN_TURN_STEPS = 0.5

        /** Ease in and out: 0 at t = 0, 1 at t = 1, slow at both ends. */
        fun ease(t: Double): Double {
            val c = t.coerceIn(0.0, 1.0)
            return (1.0 - cos(PI * c)) / 2.0
        }
    }
}
