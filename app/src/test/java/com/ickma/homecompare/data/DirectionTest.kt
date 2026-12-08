package com.ickma.homecompare.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DirectionTest {
    @Test
    fun forwardRightUp() {
        assertEquals(Direction.YawPitch(0f, 0f), Direction.fromVector(0f, 0f, -1f))
        assertEquals(90f, Direction.fromVector(1f, 0f, 0f)!!.yawDeg, 1e-4f)
        assertEquals(-90f, Direction.fromVector(-1f, 0f, 0f)!!.yawDeg, 1e-4f)
        assertEquals(90f, Direction.fromVector(0f, 5f, 0f)!!.pitchDeg, 1e-4f)
        assertNull(Direction.fromVector(0f, 0f, 0f))
    }

    @Test
    fun vectorRoundTrip() {
        listOf(0f to 0f, 45f to 10f, -120f to -30f, 179f to 60f).forEach { (yaw, pitch) ->
            val v = Direction.toVector(yaw, pitch, 2.5f)
            val back = Direction.fromVector(v.x, v.y, v.z)!!
            assertEquals(yaw, back.yawDeg, 1e-3f)
            assertEquals(pitch, back.pitchDeg, 1e-3f)
        }
    }

    @Test
    fun normalizeYaw() {
        assertEquals(0f, Direction.normalizeYaw(360f), 0f)
        assertEquals(180f, Direction.normalizeYaw(-180f), 0f)
        assertEquals(-170f, Direction.normalizeYaw(190f), 0f)
        assertEquals(10f, Direction.normalizeYaw(-710f), 0f)
        assertEquals(30f, Direction.worldToRoomYaw(-30f, 60f), 0f)
    }
}
