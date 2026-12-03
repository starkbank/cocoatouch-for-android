package UIKit.android

import Foundation.*
import UIKit.UIControl
import UIKit.UIEvent
import UIKit.UIGestureRecognizer
import UIKit.UITapGestureRecognizer
import UIKit.UITouch
import UIKit.UIView
import android.view.MotionEvent


// One touch sequence (first finger down to last up) on a root widget, dispatched as UIKit does: the
// first touch goes to the view hitTest finds and to the gesture recognizers of that view and the
// views above it. Recognizers see each phase first; one that recognizes fails the others it cannot
// run with and, with cancelsTouchesInView, cancels the view's touch. Every finger is followed: a
// later one goes to the recognizers already tracking whose view it lands in (a pinch, a two finger
// pan), not to a view, as a view's isMultipleTouchEnabled is false by default.
internal class TouchSession(private val rootWidget: UIViewWidget) {

    private val root = rootWidget.owner
    // The first finger's touch, the hit view's.
    private var touch: UITouch? = null
    private var isTouchOver = false
    // Every finger down, by Android pointer id, in the order they landed.
    private val fingers = LinkedHashMap<Int, UITouch>()
    private var event: UIEvent? = null
    private var hitView: UIView? = null
    private val recognizers = ArrayList<UIGestureRecognizer>()
    private var viewTouchCancelled = false
    private var forwardsToNative = false

    var isOver = false
        private set

    fun handle(motion: MotionEvent) {
        when (motion.actionMasked) {
            MotionEvent.ACTION_DOWN -> begin(motion)
            MotionEvent.ACTION_POINTER_DOWN -> addFinger(motion)
            MotionEvent.ACTION_MOVE -> move(motion)
            MotionEvent.ACTION_POINTER_UP -> liftFinger(motion)
            MotionEvent.ACTION_UP -> end(motion)
            MotionEvent.ACTION_CANCEL -> cancel(motion)
            else -> forwardToNative(motion)
        }
    }

    fun cancel(motion: MotionEvent) {
        val event = event ?: return finish()
        val down = fingers.values.toList()
        for (finger in down) {
            finger.phase = UITouch.Phase.cancelled
        }
        for (recognizer in active()) {
            val own = down.filter { recognizer.touches.contains(it) }.toSet()
            if (own.isNotEmpty()) {
                recognizer.touchesCancelled(own, with = event)
            }
        }
        val touch = touch
        if (touch != null && !viewTouchCancelled && !isTouchOver) {
            touch.phase = UITouch.Phase.cancelled
            hitView?.touchesCancelled(setOf(touch), with = event)
        }
        forwardToNative(motion, action = MotionEvent.ACTION_CANCEL)
        finish()
    }

    // Whether recognizer may leave .possible (UIGestureRecognizer.mayBegin).
    fun mayBegin(recognizer: UIGestureRecognizer): Boolean {
        if (!recognizer.isEnabled) {
            return false
        }
        if (recognizer.delegate?.gestureRecognizerShouldBegin(recognizer) == false) {
            return false
        }
        if (recognizer.view?.gestureRecognizerShouldBegin(recognizer) == false) {
            return false
        }
        if (recognizer is UITapGestureRecognizer && isTapOnControl(recognizer)) {
            return false
        }
        for (other in recognizers) {
            if (other === recognizer || !other.isRunning()) {
                continue
            }
            if (!simultaneous(recognizer, other)) {
                return false
            }
        }
        return true
    }

    fun didRecognize(recognizer: UIGestureRecognizer) {
        for (other in recognizers) {
            if (other !== recognizer && other.state == UIGestureRecognizer.State.possible && !simultaneous(recognizer, other)) {
                other.state = UIGestureRecognizer.State.failed
            }
        }
        if (!recognizer.cancelsTouchesInView || viewTouchCancelled) {
            return
        }
        viewTouchCancelled = true
        val touch = touch ?: return
        if (isTouchOver) {
            return
        }
        hitView?.touchesCancelled(setOf(touch), with = event)
        cancelNative()
    }

    // The native view had the touch's start: it must hear that the touch is gone, or it keeps waiting
    // for its end (an EditText's long press then fires and shows its selection handle).
    private fun cancelNative() {
        if (!forwardsToNative) {
            return
        }
        val now = android.os.SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        forwardToNative(cancel, action = MotionEvent.ACTION_CANCEL)
        cancel.recycle()
        forwardsToNative = false
    }

    fun disable(recognizer: UIGestureRecognizer) {
        if (recognizer.state == UIGestureRecognizer.State.began || recognizer.state == UIGestureRecognizer.State.changed) {
            recognizer.moveTo(UIGestureRecognizer.State.cancelled)
            return
        }
        recognizer.state = UIGestureRecognizer.State.failed
    }

    private fun begin(motion: MotionEvent) {
        val point = rootWidget.pointFromPixels(motion.x, motion.y)
        val time = seconds(motion)
        val hit = root.hitTest(point, with = null)
        val touch = UITouch(root, hit, point, time)
        val touches = setOf(touch)
        val event = UIEvent(touches, time)
        this.touch = touch
        this.event = event
        this.hitView = hit
        fingers[motion.getPointerId(0)] = touch
        if (hit == null) {
            return
        }
        collectRecognizers(hit, touch)
        for (recognizer in recognizers.toList()) {
            recognizer.session = this
            recognizer.add(touch)
            recognizer.touchesBegan(touches, with = event)
        }
        forwardsToNative = hit.widget.nativeView != null && hit.widget.forwardsTouchesToNativeView
        hit.touchesBegan(touches, with = event)
        forwardToNative(motion)
    }

    // Another finger: to the recognizers still tracking whose view it landed in.
    private fun addFinger(motion: MotionEvent) {
        val event = event ?: return
        val index = motion.actionIndex
        val point = rootWidget.pointFromPixels(motion.getX(index), motion.getY(index))
        val time = seconds(motion)
        val hit = root.hitTest(point, with = null)
        val added = UITouch(root, hit, point, time)
        fingers[motion.getPointerId(index)] = added
        event.allTouches = fingers.values.toSet()
        event.timestamp = time
        val touches = setOf(added)
        for (recognizer in active()) {
            val view = recognizer.view ?: continue
            if (hit == null || !hit.isDescendant(of = view)) {
                continue
            }
            recognizer.add(added)
            recognizer.touchesBegan(touches, with = event)
        }
        forwardToNative(motion)
    }

    private fun move(motion: MotionEvent) {
        val event = event ?: return
        val time = seconds(motion)
        for ((id, finger) in fingers) {
            val index = motion.findPointerIndex(id)
            if (index < 0) {
                continue
            }
            finger.move(to = rootWidget.pointFromPixels(motion.getX(index), motion.getY(index)), at = time)
            finger.phase = UITouch.Phase.moved
        }
        event.timestamp = time
        val down = fingers.values.toList()
        for (recognizer in active()) {
            val own = down.filter { recognizer.touches.contains(it) }.toSet()
            if (own.isNotEmpty()) {
                recognizer.touchesMoved(own, with = event)
            }
        }
        val touch = touch
        if (touch != null && !viewTouchCancelled && !isTouchOver) {
            hitView?.touchesMoved(setOf(touch), with = event)
        }
        forwardToNative(motion)
    }

    private fun liftFinger(motion: MotionEvent) {
        lift(motion, motion.actionIndex)
        forwardToNative(motion)
    }

    private fun end(motion: MotionEvent) {
        if (event == null) {
            return finish()
        }
        lift(motion, motion.actionIndex)
        forwardToNative(motion)
        finish()
    }

    // A finger up: it ends for the recognizers that had it and, the first one, for the hit view.
    private fun lift(motion: MotionEvent, index: Int) {
        val event = event ?: return
        val lifted = fingers.remove(motion.getPointerId(index)) ?: return
        val time = seconds(motion)
        lifted.move(to = rootWidget.pointFromPixels(motion.getX(index), motion.getY(index)), at = time)
        lifted.phase = UITouch.Phase.ended
        event.timestamp = time
        val touches = setOf(lifted)
        for (recognizer in active()) {
            if (recognizer.touches.contains(lifted)) {
                recognizer.touchesEnded(touches, with = event)
            }
        }
        for (recognizer in recognizers) {
            recognizer.remove(lifted)
        }
        if (lifted === touch && !isTouchOver) {
            isTouchOver = true
            if (!viewTouchCancelled) {
                hitView?.touchesEnded(touches, with = event)
            }
        }
    }

    private fun finish() {
        for (recognizer in recognizers) {
            for (finger in fingers.values) {
                recognizer.remove(finger)
            }
            touch?.let { recognizer.remove(it) }
            recognizer.resetForNextTouch()
        }
        recognizers.clear()
        fingers.clear()
        isOver = true
    }

    private fun collectRecognizers(hit: UIView, touch: UITouch) {
        var view: UIView? = hit
        while (view != null) {
            for (recognizer in view.gestureRecognizerList) {
                if (!recognizer.isEnabled) {
                    continue
                }
                if (recognizer.delegate?.gestureRecognizer(recognizer, shouldReceive = touch) == false) {
                    continue
                }
                recognizers.add(recognizer)
            }
            view = view.superview
        }
    }

    private fun active(): List<UIGestureRecognizer> {
        return recognizers.filter {
            it.state == UIGestureRecognizer.State.possible ||
                it.state == UIGestureRecognizer.State.began ||
                it.state == UIGestureRecognizer.State.changed
        }
    }

    private fun simultaneous(first: UIGestureRecognizer, second: UIGestureRecognizer): Boolean {
        if (first.delegate?.gestureRecognizer(first, shouldRecognizeSimultaneouslyWith = second) == true) {
            return true
        }
        return second.delegate?.gestureRecognizer(second, shouldRecognizeSimultaneouslyWith = first) == true
    }

    // UIKit gives a tap on an enabled control to the control, not to a tap recognizer above it.
    private fun isTapOnControl(recognizer: UIGestureRecognizer): Boolean {
        var view = hitView
        while (view != null && view !== recognizer.view) {
            if (view is UIControl && view.isEnabled) {
                return true
            }
            view = view.superview
        }
        return false
    }

    private fun UIGestureRecognizer.isRunning(): Boolean {
        return state == UIGestureRecognizer.State.began ||
            state == UIGestureRecognizer.State.changed ||
            state == UIGestureRecognizer.State.ended
    }

    // The same motion, in the pixels of the hit view's native view.
    private fun forwardToNative(motion: MotionEvent, action: Int? = null) {
        if (!forwardsToNative) {
            return
        }
        val hit = hitView ?: return
        val native = hit.widget.nativeView ?: return
        val local = hit.convert(rootWidget.pointFromPixels(motion.x, motion.y), from = root)
        val pixels = hit.widget.pixelsFromPoint(local)
        val copy = MotionEvent.obtain(motion)
        copy.setLocation(pixels[0], pixels[1])
        if (action != null) {
            copy.action = action
        }
        native.dispatchTouchEvent(copy)
        copy.recycle()
    }

    private fun seconds(motion: MotionEvent): Double {
        return motion.eventTime / 1000.0
    }
}
