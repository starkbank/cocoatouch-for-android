package UIKit

import Foundation.*
import UIKit.android.makePoint
import kotlin.math.hypot


// Begins once a finger has moved a few points (and the delegate agrees), then reports every move.
open class UIPanGestureRecognizer : UIGestureRecognizer {

    constructor(target: Any?, action: Selector?) : super(target, action)

    constructor() : super()

    open var minimumNumberOfTouches: Int = 1
    open var maximumNumberOfTouches: Int = Int.MAX_VALUE

    private var baseline: CGPoint? = null
    private var baselineTranslation: CGPoint = makePoint(0.0, 0.0)
    private var baselineView: UIView? = null
    private val samples = ArrayList<Sample>()

    private class Sample(val point: CGPoint, val time: Double)

    // How far the finger went since the touch began (or since setTranslation), in the view's axes.
    open fun translation(`in`: UIView?): CGPoint {
        val touch = touches.firstOrNull() ?: lastTouch ?: return baselineTranslation.copy()
        val start = baseline ?: touch.startRootLocation
        val now = touch.location(`in` = `in`)
        val from = convert(start, touch, `in`)
        val base = if (baselineView === `in` || baseline == null) baselineTranslation else makePoint(0.0, 0.0)
        return makePoint(base.x + now.x - from.x, base.y + now.y - from.y)
    }

    open fun setTranslation(translation: CGPoint, `in`: UIView?) {
        val touch = touches.firstOrNull() ?: lastTouch
        baseline = touch?.rootLocation?.copy()
        baselineTranslation = translation.copy()
        baselineView = `in`
    }

    // Points per second over the last tenth of a second, in the view's axes.
    open fun velocity(`in`: UIView?): CGPoint {
        val touch = touches.firstOrNull() ?: lastTouch ?: return makePoint(0.0, 0.0)
        if (samples.size < 2) {
            return makePoint(0.0, 0.0)
        }
        val last = samples.last()
        val first = samples.firstOrNull { last.time - it.time <= 0.1 } ?: samples.first()
        val elapsed = last.time - first.time
        if (elapsed <= 0) {
            return makePoint(0.0, 0.0)
        }
        val from = convert(first.point, touch, `in`)
        val to = convert(last.point, touch, `in`)
        return makePoint((to.x - from.x) / elapsed, (to.y - from.y) / elapsed)
    }

    override fun touchesBegan(touches: Set<UITouch>, with: UIEvent) {
        if (numberOfTouches > maximumNumberOfTouches) {
            return
        }
        for (touch in touches) {
            record(touch)
        }
    }

    override fun touchesMoved(touches: Set<UITouch>, with: UIEvent) {
        // The finger the translation follows: the first of those down, when it moved.
        val tracked = this.touches.firstOrNull()
        val touch = (if (tracked != null && touches.contains(tracked)) tracked else null) ?: return
        record(touch)
        if (state == State.possible) {
            val start = touch.startRootLocation
            if (hypot(touch.rootLocation.x - start.x, touch.rootLocation.y - start.y) < hysteresis) {
                return
            }
            if (numberOfTouches < minimumNumberOfTouches || !mayBegin()) {
                state = State.failed
                return
            }
            moveTo(State.began)
            return
        }
        if (state == State.began || state == State.changed) {
            moveTo(State.changed)
        }
    }

    override fun touchesEnded(touches: Set<UITouch>, with: UIEvent) {
        // One of several fingers lifted: the pan goes on with the others, from where it was.
        if (this.touches.size > touches.size) {
            carryOver(lifted = touches)
            return
        }
        touches.firstOrNull()?.let { record(it) }
        if (state == State.began || state == State.changed) {
            moveTo(State.ended)
            return
        }
        state = State.failed
    }

    override fun touchesCancelled(touches: Set<UITouch>, with: UIEvent) {
        if (state == State.began || state == State.changed) {
            moveTo(State.cancelled)
            return
        }
        state = State.failed
    }

    override fun reset() {
        super.reset()
        baseline = null
        baselineTranslation = makePoint(0.0, 0.0)
        baselineView = null
        samples.clear()
    }

    // The translation follows the next finger without a jump: its baseline moves by the distance
    // between the finger that lifted and the one that takes over.
    private fun carryOver(lifted: Set<UITouch>) {
        val tracked = this.touches.firstOrNull() ?: return
        if (!lifted.contains(tracked)) {
            return
        }
        val next = this.touches.firstOrNull { !lifted.contains(it) } ?: return
        val start = baseline ?: tracked.startRootLocation
        baseline = makePoint(start.x + next.rootLocation.x - tracked.rootLocation.x, start.y + next.rootLocation.y - tracked.rootLocation.y)
        this.touches.removeAll(lifted)
        samples.clear()
        record(next)
    }

    private val lastTouch: UITouch?
        get() {
            return lastTouchForTranslation
        }

    private fun record(touch: UITouch) {
        lastTouchForTranslation = touch
        samples.add(Sample(touch.rootLocation.copy(), touch.timestamp))
        if (samples.size > 20) {
            samples.removeAt(0)
        }
    }

    private var lastTouchForTranslation: UITouch? = null

    private fun convert(rootPoint: CGPoint, touch: UITouch, view: UIView?): CGPoint {
        if (view == null) {
            return rootPoint
        }
        return view.convert(rootPoint, from = touch.root)
    }

    private companion object {
        const val hysteresis = 10.0
    }
}
