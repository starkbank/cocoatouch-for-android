package UIKit.android

import UIKit.CALayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test


// The time of a UIView.animate change: started at 10 with a delay of 1 and a duration of 2, on a
// linear curve, so the progress read is the share of the way gone.
class UIViewAnimationTest {

    private fun animation(repeats: Boolean, autoreverses: Boolean, duration: Double = 2.0): UIViewAnimation.PropertyAnimation {
        val timing = UIViewAnimation.Timing(duration, 1.0, { it }, repeats, autoreverses)
        return UIViewAnimation.PropertyAnimation(CALayer(), UIViewAnimation.opacity, doubleArrayOf(1.0), 10.0, timing, UIViewAnimation.Group(null))
    }

    @Test
    fun aPlainAnimationGoesThereOnceAndEnds() {
        val plain = animation(repeats = false, autoreverses = false)
        assertEquals(0.0, plain.progress(10.5), 1e-9)
        assertEquals(0.25, plain.progress(11.5), 1e-9)
        assertFalse(plain.isDone(12.9))
        assertTrue(plain.isDone(13.0))
        assertEquals(1.0, plain.progress(20.0), 1e-9)
    }

    // `autoreverse` alone: there, back, and then the model value at once, as on iOS.
    @Test
    fun anAutoreversingAnimationComesBackAndEnds() {
        val back = animation(repeats = false, autoreverses = true)
        assertEquals(0.75, back.progress(12.5), 1e-9)
        assertEquals(0.75, back.progress(13.5), 1e-9)
        assertEquals(0.25, back.progress(14.5), 1e-9)
        assertFalse(back.isDone(14.9))
        assertTrue(back.isDone(15.0))
        assertEquals(1.0, back.progress(15.0), 1e-9)
    }

    @Test
    fun aRepeatingAnimationStartsAgainAndNeverEndsByItself() {
        val again = animation(repeats = true, autoreverses = false)
        assertEquals(0.25, again.progress(11.5), 1e-9)
        assertEquals(0.25, again.progress(13.5), 1e-9)
        assertEquals(0.25, again.progress(2011.5), 1e-6)
        assertFalse(again.isDone(1e9))
    }

    @Test
    fun aRepeatingAutoreversingAnimationGoesThereAndBackForever() {
        val bobbing = animation(repeats = true, autoreverses = true)
        assertEquals(0.75, bobbing.progress(12.5), 1e-9)
        assertEquals(0.75, bobbing.progress(13.5), 1e-9)
        assertEquals(0.25, bobbing.progress(14.5), 1e-9)
        assertEquals(0.75, bobbing.progress(16.5), 1e-9)
        assertFalse(bobbing.isDone(1e9))
    }

    @Test
    fun anAnimationWithNoDurationEndsAtOnceEvenWhenItRepeats() {
        val none = animation(repeats = true, autoreverses = true, duration = 0.0)
        assertTrue(none.isDone(11.0))
        assertEquals(1.0, none.progress(11.5), 1e-9)
    }
}
