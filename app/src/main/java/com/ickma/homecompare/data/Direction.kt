package com.ickma.homecompare.data

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Directions in a 360 room. Yaw 0 is straight ahead (-Z), positive yaw is to the right (+X),
 * positive pitch is up (+Y). All angles are in degrees. No Android code, so unit tests run on the JVM.
 */
object Direction {
    data class Vec(val x: Float, val y: Float, val z: Float)

    data class YawPitch(val yawDeg: Float, val pitchDeg: Float)

    /** Yaw and pitch of a direction vector. Null for a zero vector. */
    fun fromVector(x: Float, y: Float, z: Float): YawPitch? {
        val len = sqrt(x * x + y * y + z * z)
        if (len < 1e-6f || len.isNaN()) return null
        val yaw = Math.toDegrees(atan2(x.toDouble(), (-z).toDouble())).toFloat()
        val pitch = Math.toDegrees(asin((y / len).toDouble().coerceIn(-1.0, 1.0))).toFloat()
        return YawPitch(yaw, pitch)
    }

    /** Point at [distance] meters in the direction of yaw and pitch. */
    fun toVector(yawDeg: Float, pitchDeg: Float, distance: Float): Vec {
        val yaw = Math.toRadians(yawDeg.toDouble())
        val pitch = Math.toRadians(pitchDeg.toDouble())
        return Vec(
            (sin(yaw) * cos(pitch) * distance).toFloat(),
            (sin(pitch) * distance).toFloat(),
            (-cos(yaw) * cos(pitch) * distance).toFloat(),
        )
    }

    /**
     * A positive rotation about +Y (right-handed) turns the view to the left. So a direction with
     * world yaw W is at yaw W + offset inside a sphere that is turned by [sphereYawDeg].
     */
    fun worldToRoomYaw(worldYawDeg: Float, sphereYawDeg: Float): Float = normalizeYaw(worldYawDeg + sphereYawDeg)

    /** Maps any angle to the range (-180, 180]. */
    fun normalizeYaw(deg: Float): Float {
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d <= -180f) d += 360f
        return d
    }
}
