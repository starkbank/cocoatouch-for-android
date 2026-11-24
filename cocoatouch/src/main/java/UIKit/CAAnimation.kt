package UIKit

import Foundation.*


// An explicit layer animation (layer.add(_:forKey:)). The layer keeps a copy, as Core Animation does.
open class CAAnimation {

    var duration: CFTimeInterval = 0.0
    var beginTime: CFTimeInterval = 0.0
    var repeatCount: Float = 0f
    var autoreverses: Boolean = false
    var speed: Float = 1f
    var timingFunction: CAMediaTimingFunction? = null
    var isRemovedOnCompletion: Boolean = true
    var fillMode: CAMediaTimingFillMode = CAMediaTimingFillMode.removed

    // Core Animation's 0 means a quarter of a second.
    internal val effectiveDuration: Double
        get() {
            return if (duration > 0) duration else 0.25
        }

    internal val totalDuration: Double
        get() {
            val cycle = effectiveDuration * (if (autoreverses) 2 else 1)
            if (repeatCount.isInfinite()) {
                return Double.POSITIVE_INFINITY
            }
            return cycle * maxOf(repeatCount.toDouble(), 1.0) / maxOf(speed.toDouble(), 0.0001)
        }

    internal fun isFinished(elapsed: Double): Boolean {
        return elapsed >= totalDuration
    }

    // The progress (0...1, eased) within the current cycle, or null before it starts.
    internal fun progress(elapsed: Double): Double? {
        if (elapsed < 0) {
            // A backwards fill holds the first value until the animation starts.
            if (fillMode == CAMediaTimingFillMode.backwards || fillMode == CAMediaTimingFillMode.both) {
                return ease(0.0)
            }
            return null
        }
        val time = elapsed * speed
        val total = totalDuration * speed
        if (time >= total) {
            if (!isRemovedOnCompletion || fillMode == CAMediaTimingFillMode.forwards || fillMode == CAMediaTimingFillMode.both) {
                return ease(if (autoreverses) 0.0 else 1.0)
            }
            return null
        }
        val single = effectiveDuration
        val cycle = if (autoreverses) single * 2 else single
        val inCycle = time % cycle
        val raw = if (inCycle <= single) inCycle / single else 2 - inCycle / single
        return ease(raw)
    }

    private fun ease(raw: Double): Double {
        return timingFunction?.solve(raw) ?: raw
    }

    internal open fun copyAnimation(): CAAnimation {
        val copy = CAAnimation()
        copyTiming(to = copy)
        return copy
    }

    internal fun copyTiming(to: CAAnimation) {
        to.duration = duration
        to.beginTime = beginTime
        to.repeatCount = repeatCount
        to.autoreverses = autoreverses
        to.speed = speed
        to.timingFunction = timingFunction
        to.isRemovedOnCompletion = isRemovedOnCompletion
        to.fillMode = fillMode
    }
}


open class CAPropertyAnimation(var keyPath: String?) : CAAnimation() {

    // The animated number at elapsed seconds since it was added, or null when it does not apply.
    internal open fun value(elapsed: Double): Double? {
        return null
    }
}


enum class CAMediaTimingFillMode(val rawValue: String) {
    removed("removed"),
    forwards("forwards"),
    backwards("backwards"),
    both("both")
}
