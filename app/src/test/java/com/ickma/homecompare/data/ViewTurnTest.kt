package com.ickma.homecompare.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewTurnTest {
    private val ms = 1_000_000L
    private val sec = 1_000_000_000L
    private val turnNs = 800 * ms

    @Test
    fun startsStillAtZero() {
        val turn = ViewTurn()
        assertEquals(0f, turn.yawAt(5 * sec), 0f)
        assertFalse(turn.isMoving(0))
        assertFalse(turn.isLooking)
    }

    @Test
    fun turnStartsAndEndsAtTheRightYaw() {
        val turn = ViewTurn()
        turn.turnBy(45f, 10 * sec, turnNs)
        assertEquals(0f, turn.yawAt(10 * sec), 1e-4f)
        assertEquals(22.5f, turn.yawAt(10 * sec + 400 * ms), 1e-3f)
        assertEquals(45f, turn.yawAt(10 * sec + turnNs), 1e-4f)
        assertEquals(45f, turn.yawAt(99 * sec), 1e-4f)
        assertTrue(turn.isMoving(10 * sec + 799 * ms))
        assertFalse(turn.isMoving(10 * sec + turnNs))
    }

    @Test
    fun turnIsEasedAndNeverGoesBack() {
        val turn = ViewTurn()
        turn.turnBy(45f, 0, turnNs)
        var last = 0f
        var largestStep = 0f
        val steps = ArrayList<Float>()
        for (frame in 1..72) { // 72 frames of 11.1 ms = 0.8 s
            val yaw = turn.yawAt(frame * turnNs / 72)
            assertTrue("frame $frame went back", yaw >= last)
            steps += yaw - last
            largestStep = maxOf(largestStep, yaw - last)
            last = yaw
        }
        assertEquals(45f, last, 1e-3f)
        // Slow start and slow end: the first and last steps are much smaller than the middle steps.
        assertTrue(steps.first() < largestStep / 5)
        assertTrue(steps.last() < largestStep / 5)
        // No jump: the largest step is the peak speed of the ease (pi / 2 times the mean speed).
        assertTrue(largestStep < 45f / 72 * 1.6f)
    }

    @Test
    fun aFrameBeforeTheStartTimeDoesNotMoveTheView() {
        // The display frame time can be a little earlier than the time of the tap.
        val turn = ViewTurn()
        turn.turnBy(45f, 10 * sec, turnNs)
        assertEquals(0f, turn.yawAt(10 * sec - 8 * ms), 0f)
        turn.startLook(20 * sec, 12f)
        assertEquals(45f, turn.yawAt(20 * sec - 8 * ms), 1e-4f)
    }

    @Test
    fun secondTapDuringATurnAddsOneStepAndMoreTime() {
        val turn = ViewTurn()
        turn.turnBy(45f, 0, turnNs)
        val mid = turn.yawAt(400 * ms)
        turn.turnBy(45f, 400 * ms, turnNs)
        // No jump at the second tap, and the end is 2 steps from the start.
        assertEquals(mid, turn.yawAt(400 * ms), 1e-4f)
        // 67.5 degrees are left = 1.5 steps = 1.2 s. The turn is not faster than one step.
        assertTrue(turn.isMoving(400 * ms + 1199 * ms))
        assertEquals(90f, turn.yawAt(400 * ms + 1200 * ms), 1e-3f)
        assertFalse(turn.isMoving(400 * ms + 1200 * ms))
    }

    @Test
    fun quickTapsNeverTurnFasterThanOneStep() {
        // Peak speed of one eased step: 45 degrees * (pi / 2) / 0.8 s = 88 degrees per second.
        val peakOfOneStep = 45.0 * Math.PI / 2 / 0.8
        val turn = ViewTurn()
        var now = 0L
        repeat(3) {
            turn.turnBy(45f, now, turnNs)
            now += 100 * ms
        }
        var last = turn.yawAt(now)
        var unwrapped = 0f
        var peak = 0.0
        for (frame in 1..400) {
            val yaw = turn.yawAt(now + frame * 10 * ms)
            val step = Direction.normalizeYaw(yaw - last)
            unwrapped += step
            peak = maxOf(peak, step / 0.010)
            last = yaw
        }
        assertEquals(135f, turn.yawAt(now + 10 * sec), 1e-3f)
        assertTrue("peak $peak", peak <= peakOfOneStep * 1.02)
    }

    @Test
    fun manyTapsQueueAtMostAHalfTurn() {
        val turn = ViewTurn()
        repeat(10) { turn.turnBy(45f, 0, turnNs) }
        // 4 steps of 45 degrees, in 4 times the step time.
        assertEquals(180f, turn.yawAt(4 * turnNs), 1e-3f)
        assertTrue(turn.isMoving(4 * turnNs - ms))
    }

    @Test
    fun aTapBackTakesAtLeastHalfTheStepTime() {
        val turn = ViewTurn()
        turn.turnBy(45f, 0, turnNs)
        turn.turnBy(-45f, 10 * ms, turnNs) // almost no distance to go back
        assertTrue(turn.isMoving(10 * ms + 399 * ms))
        assertEquals(0f, turn.yawAt(10 * ms + 400 * ms), 1e-3f)
    }

    @Test
    fun oppositeTapDuringATurnGoesBackToTheStart() {
        val turn = ViewTurn()
        turn.turnBy(45f, 0, turnNs)
        turn.turnBy(-45f, 400 * ms, turnNs)
        // 22.5 degrees back = half a step = 0.4 s.
        assertEquals(0f, turn.yawAt(400 * ms + 400 * ms), 1e-3f)
    }

    @Test
    fun lookTurnsAtAConstantSpeed() {
        val turn = ViewTurn()
        turn.startLook(0, 12f)
        assertTrue(turn.isLooking)
        assertTrue(turn.isMoving(100 * sec))
        assertEquals(12f, turn.yawAt(1 * sec), 1e-4f)
        assertEquals(120f, turn.yawAt(10 * sec), 1e-3f)
        // Equal time steps give equal yaw steps (30 frames per second).
        val step = turn.yawAt(34 * ms) - turn.yawAt(0)
        for (frame in 1..100) {
            val a = turn.yawAt(frame * 100L * ms / 3)
            val b = turn.yawAt((frame + 1) * 100L * ms / 3)
            assertEquals(0.4f, Direction.normalizeYaw(b - a), 2e-3f)
        }
        assertEquals(0.408f, step, 1e-3f)
    }

    @Test
    fun lookWrapsAt180WithNoJumpInTheView() {
        val turn = ViewTurn()
        turn.startLook(0, 30f)
        assertEquals(180f, turn.yawAt(6 * sec), 1e-3f)
        assertEquals(-177f, turn.yawAt(6 * sec + 100 * ms), 1e-3f)
        // After many turns the yaw is still in range and correct. 100 turns = 1200 s.
        assertEquals(30f, turn.yawAt(1201 * sec), 1e-3f)
        // After 10 hours the step of one frame is still exact (no float stutter).
        val late = 36_000 * sec
        assertEquals(0.3f, Direction.normalizeYaw(turn.yawAt(late + 10 * ms) - turn.yawAt(late)), 1e-3f)
    }

    @Test
    fun stopKeepsTheViewWhereItIs() {
        val turn = ViewTurn()
        turn.startLook(0, 12f)
        turn.stop(5 * sec)
        assertFalse(turn.isLooking)
        assertFalse(turn.isMoving(5 * sec))
        assertEquals(60f, turn.yawAt(5 * sec), 1e-3f)
        assertEquals(60f, turn.yawAt(50 * sec), 1e-3f)
    }

    @Test
    fun turnDuringLookStopsTheLookAndTurnsFromThere() {
        val turn = ViewTurn()
        turn.startLook(0, 12f)
        turn.turnBy(-45f, 5 * sec, turnNs)
        assertFalse(turn.isLooking)
        assertEquals(60f, turn.yawAt(5 * sec), 1e-3f)
        assertEquals(15f, turn.yawAt(5 * sec + turnNs), 1e-3f)
    }

    @Test
    fun newLookSpeedGoesOnFromTheSameYaw() {
        val turn = ViewTurn()
        turn.startLook(0, 12f)
        turn.startLook(5 * sec, 30f)
        assertEquals(60f, turn.yawAt(5 * sec), 1e-3f)
        assertEquals(90f, turn.yawAt(6 * sec), 1e-3f)
    }

    @Test
    fun turnAcross180TakesTheShortWay() {
        val turn = ViewTurn()
        repeat(4) { turn.turnBy(45f, it * sec, turnNs) } // now at 180
        assertEquals(180f, turn.yawAt(10 * sec), 1e-3f)
        turn.turnBy(45f, 10 * sec, turnNs)
        // In the middle of the turn the yaw is 22.5 degrees past 180 (= -157.5), not near 0.
        assertEquals(-157.5f, turn.yawAt(10 * sec + 400 * ms), 1e-2f)
        assertEquals(-135f, turn.yawAt(11 * sec), 1e-3f)
    }

    @Test
    fun settleChangesNoYaw() {
        val turn = ViewTurn()
        turn.turnBy(45f, 0, turnNs)
        turn.settle(400 * ms) // too early: no effect
        assertTrue(turn.isMoving(500 * ms))
        turn.settle(2 * sec)
        assertEquals(45f, turn.yawAt(2 * sec), 1e-4f)
        assertFalse(turn.isMoving(2 * sec))
    }

    @Test
    fun resetGoesToTheMainView() {
        val turn = ViewTurn()
        turn.startLook(0, 12f)
        turn.reset()
        assertEquals(0f, turn.yawAt(9 * sec), 0f)
        assertFalse(turn.isLooking)
    }

    @Test
    fun zeroLengthTurnIsAtOnce() {
        val turn = ViewTurn()
        turn.turnBy(45f, 0, 0)
        assertEquals(45f, turn.yawAt(0), 1e-4f)
        assertFalse(turn.isMoving(0))
    }

    @Test
    fun easeEnds() {
        assertEquals(0.0, ViewTurn.ease(0.0), 1e-9)
        assertEquals(0.5, ViewTurn.ease(0.5), 1e-9)
        assertEquals(1.0, ViewTurn.ease(1.0), 1e-9)
        assertEquals(0.0, ViewTurn.ease(-3.0), 1e-9)
        assertEquals(1.0, ViewTurn.ease(7.0), 1e-9)
    }
}
