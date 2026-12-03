package UIKit.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs


class ScrollMotionTest {

    @Test
    fun decayTravelsWhatIosNormalRateGives() {
        val motion = DecayMotion(0.0, 100.0, 1000.0, ScrollPhysics.normalRate)
        // v0 / (1000 * -ln(0.998)) = 1000 * 0.49950...
        assertEquals(599.5, motion.target, 0.1)
        assertTrue(motion.isFinished(10.0))
        assertEquals(motion.target, motion.position(10.0), 0.11)
        assertEquals(100.0, motion.position(0.0), 1e-9)
        assertEquals(1000.0, motion.velocity(0.0), 1e-9)
    }

    @Test
    fun decayIsMonotonicAndSlowsDown() {
        val motion = DecayMotion(0.0, 0.0, -2000.0, ScrollPhysics.fastRate)
        var previous = 0.0
        var previousSpeed = Double.MAX_VALUE
        for (step in 1..50) {
            val now = step * 0.01
            val position = motion.position(now)
            val speed = abs(motion.velocity(now))
            assertTrue(position <= previous)
            assertTrue(speed <= previousSpeed)
            previous = position
            previousSpeed = speed
        }
    }

    @Test
    fun springSettlesOnItsTargetFromAnOvershoot() {
        val motion = SpringMotion(0.0, -70.0, -56.0, 0.0)
        assertEquals(-70.0, motion.position(0.0), 1e-9)
        assertFalse(motion.isFinished(0.05))
        assertTrue(motion.isFinished(2.0))
        assertEquals(-56.0, motion.position(2.0), 0.1)
    }

    @Test
    fun timedMotionEasesBetweenItsEnds() {
        val motion = TimedMotion(1.0, 0.0, 300.0, 0.3)
        assertEquals(0.0, motion.position(1.0), 1e-9)
        assertEquals(150.0, motion.position(1.15), 1e-6)
        assertEquals(300.0, motion.position(1.3), 1e-9)
        assertTrue(motion.isFinished(1.3))
    }

    @Test
    fun rubberBandStaysUnderTheDimensionAndInverts() {
        val shown = ScrollPhysics.rubberBand(10_000.0, 600.0)
        assertTrue(shown < 600.0)
        assertEquals(-ScrollPhysics.rubberBand(80.0, 600.0), ScrollPhysics.rubberBand(-80.0, 600.0), 1e-9)
        val distance = 120.0
        assertEquals(distance, ScrollPhysics.inverseRubberBand(ScrollPhysics.rubberBand(distance, 600.0), 600.0), 1e-6)
    }
}
