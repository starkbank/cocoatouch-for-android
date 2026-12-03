package UIKit.android

import Foundation.*
import UIKit.UIEvent
import UIKit.UIGestureRecognizer
import UIKit.UIPanGestureRecognizer
import UIKit.UIScrollView
import UIKit.UITouch
import kotlin.math.hypot


// UIScrollView's own pan (UIKit's private UIScrollViewPanGestureRecognizer): besides panning it
// tells the scroll view when a finger lands, which stops a deceleration at once and starts
// tracking, and when the last one lifts.
internal class ScrollPanGestureRecognizer(private val scrollView: UIScrollView) :
    UIPanGestureRecognizer(target = scrollView, action = Selector("handlePan")) {

    override fun touchesBegan(touches: Set<UITouch>, with: UIEvent) {
        super.touchesBegan(touches, with = with)
        scrollView.fingerDown()
    }

    override fun touchesEnded(touches: Set<UITouch>, with: UIEvent) {
        super.touchesEnded(touches, with = with)
        scrollView.fingerUp()
    }

    override fun touchesCancelled(touches: Set<UITouch>, with: UIEvent) {
        super.touchesCancelled(touches, with = with)
        scrollView.fingerUp()
    }
}


// UIScrollView's pinch (only while a delegate gives a view for zooming): scale is the distance
// between the two fingers over the distance when they landed.
internal class ScrollPinchGestureRecognizer(scrollView: UIScrollView) :
    UIGestureRecognizer(target = scrollView, action = Selector("handlePinch")) {

    var scale: CGFloat = 1.0
        private set

    private var startDistance = 0.0

    override fun touchesBegan(touches: Set<UITouch>, with: UIEvent) {
        if (this.touches.size == 2) {
            startDistance = spread()
        }
    }

    override fun touchesMoved(touches: Set<UITouch>, with: UIEvent) {
        if (this.touches.size < 2 || startDistance <= 0.0) {
            return
        }
        val distance = spread()
        if (state == State.possible) {
            if (kotlin.math.abs(distance - startDistance) < hysteresis) {
                return
            }
            if (!mayBegin()) {
                state = State.failed
                return
            }
            // The scale counts from where it began, so the content does not jump by the hysteresis.
            startDistance = distance
            scale = 1.0
            moveTo(State.began)
            return
        }
        if (state == State.began || state == State.changed) {
            scale = distance / startDistance
            moveTo(State.changed)
        }
    }

    override fun touchesEnded(touches: Set<UITouch>, with: UIEvent) {
        finish(State.ended)
    }

    override fun touchesCancelled(touches: Set<UITouch>, with: UIEvent) {
        finish(State.cancelled)
    }

    override fun reset() {
        super.reset()
        scale = 1.0
        startDistance = 0.0
    }

    private fun finish(ending: State) {
        if (state == State.began || state == State.changed) {
            moveTo(ending)
            return
        }
        if (state == State.possible) {
            state = State.failed
        }
    }

    private fun spread(): Double {
        val points = touches.take(2).map { it.location(`in` = null) }
        return hypot(points[0].x - points[1].x, points[0].y - points[1].y)
    }

    private companion object {
        const val hysteresis = 8.0
    }
}
