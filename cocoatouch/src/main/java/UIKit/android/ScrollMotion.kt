package UIKit.android

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow


// How a scroll view moves on one axis by itself (after the finger left, or by code), in points and
// seconds. iOS's curves are written out instead of using Android's OverScroller: its spline fling
// and edge glow look and stop differently, and a decay that turns into a spring at the edge is what
// pull-to-refresh and bouncing lists expect.
internal abstract class AxisMotion(val start: Double) {

    abstract fun position(now: Double): Double

    abstract fun velocity(now: Double): Double

    abstract fun isFinished(now: Double): Boolean

    // Where it comes to rest.
    abstract val target: Double
}


// UIScrollView's deceleration: the velocity is multiplied by `rate` every millisecond (0.998 for
// .normal, 0.99 for .fast), so it travels v0 / (1000 * -ln(rate)) points in all.
internal class DecayMotion(
    start: Double,
    private val from: Double,
    private val initialVelocity: Double,
    private val rate: Double
) : AxisMotion(start) {

    private val coefficient = 1000.0 * ln(rate)

    private val duration: Double = run {
        // Until the distance left is under a tenth of a point.
        val remaining = abs(initialVelocity / coefficient)
        if (remaining < 0.1) 0.0 else ln(0.1 / remaining) / coefficient
    }

    override val target: Double
        get() {
            return from - initialVelocity / coefficient
        }

    override fun position(now: Double): Double {
        val t = min(max(now - start, 0.0), duration)
        return from + initialVelocity * (rate.pow(1000.0 * t) - 1.0) / coefficient
    }

    override fun velocity(now: Double): Double {
        val t = min(max(now - start, 0.0), duration)
        return initialVelocity * rate.pow(1000.0 * t)
    }

    override fun isFinished(now: Double): Boolean {
        return now - start >= duration
    }
}


// The bounce back to an edge (or a page): a critically damped spring, as UIScrollView's.
internal class SpringMotion(
    start: Double,
    private val from: Double,
    override val target: Double,
    private val initialVelocity: Double,
    private val omega: Double = 13.0
) : AxisMotion(start) {

    override fun position(now: Double): Double {
        val t = max(now - start, 0.0)
        val x0 = from - target
        return target + (x0 + (initialVelocity + omega * x0) * t) * exp(-omega * t)
    }

    override fun velocity(now: Double): Double {
        val t = max(now - start, 0.0)
        val x0 = from - target
        val b = initialVelocity + omega * x0
        return (b - omega * (x0 + b * t)) * exp(-omega * t)
    }

    override fun isFinished(now: Double): Boolean {
        return abs(position(now) - target) < 0.1 && abs(velocity(now)) < 1.0
    }
}


// setContentOffset(_:animated:) and scrollRectToVisible: an ease-in-out of a fixed duration.
internal class TimedMotion(
    start: Double,
    private val from: Double,
    override val target: Double,
    private val duration: Double = 0.3
) : AxisMotion(start) {

    override fun position(now: Double): Double {
        val progress = min(max((now - start) / duration, 0.0), 1.0)
        val eased = progress * progress * (3.0 - 2.0 * progress)
        return from + (target - from) * eased
    }

    override fun velocity(now: Double): Double {
        val progress = min(max((now - start) / duration, 0.0), 1.0)
        return (target - from) * 6.0 * progress * (1.0 - progress) / duration
    }

    override fun isFinished(now: Double): Boolean {
        return now - start >= duration
    }
}


internal object ScrollPhysics {

    // UIScrollView.DecelerationRate.normal / .fast.
    const val normalRate = 0.998
    const val fastRate = 0.99

    // How far content dragged `overshoot` past its edge shows, for a view `dimension` long: iOS's
    // rubber band, which never reaches the dimension however far the finger goes.
    fun rubberBand(overshoot: Double, dimension: Double): Double {
        if (dimension <= 0.0) {
            return 0.0
        }
        val sign = if (overshoot < 0) -1.0 else 1.0
        val distance = abs(overshoot)
        return sign * (1.0 - 1.0 / (distance * 0.55 / dimension + 1.0)) * dimension
    }

    // The inverse of rubberBand: the finger distance that shows `shown` past the edge.
    fun inverseRubberBand(shown: Double, dimension: Double): Double {
        if (dimension <= 0.0) {
            return 0.0
        }
        val sign = if (shown < 0) -1.0 else 1.0
        val ratio = min(abs(shown) / dimension, 0.999)
        return sign * (1.0 / (1.0 - ratio) - 1.0) * dimension / 0.55
    }
}
