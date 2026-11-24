package UIKit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test


class CAAnimationTest {

    // Before its beginTime an animation shows nothing, unless it fills backwards: then it holds the
    // first value, as a staggered dot waits at its start.
    @Test
    fun aBackwardsFillHoldsTheFirstValueBeforeTheStart() {
        val wave = CABasicAnimation(keyPath = "transform.translation.y")
        wave.fromValue = 4.0
        wave.toValue = -4.0
        wave.duration = 0.5
        assertNull(wave.value(elapsed = -0.1))
        wave.fillMode = CAMediaTimingFillMode.backwards
        assertEquals(4.0, wave.value(elapsed = -0.1)!!, 1e-9)
        assertEquals(0.0, wave.value(elapsed = 0.25)!!, 1e-9)
    }

    // Every layer runs at speed 1 with no offset: a layer's time is the media time.
    @Test
    fun aLayersTimeIsTheMediaTime() {
        assertEquals(12.5, CALayer().convertTime(12.5, from = null), 0.0)
    }
}
