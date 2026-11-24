package UIKit

import Foundation.*
import UIKit.android.TouchSession
import UIKit.android.makePoint


// The base of the gesture recognizers. The root widget's touch session feeds it the touches that
// start on its view or below; each state change it makes sends its actions, as on iOS.
open class UIGestureRecognizer : NSObject {

    private class Target(val target: Any, val action: Selector)

    private val targets = ArrayList<Target>()
    internal val touches = LinkedHashSet<UITouch>()
    internal var session: TouchSession? = null

    constructor(target: Any?, action: Selector?) : super() {
        if (target != null && action != null) {
            targets.add(Target(target, action))
        }
    }

    constructor() : this(target = null, action = null)

    var view: UIView? = null
        internal set

    open var delegate: UIGestureRecognizerDelegate? = null

    open var isEnabled: Boolean = true
        set(value) {
            field = value
            if (!value) {
                session?.disable(this)
            }
        }

    var state: State = State.possible
        internal set

    open var cancelsTouchesInView: Boolean = true
    open var delaysTouchesBegan: Boolean = false
    open var delaysTouchesEnded: Boolean = true
    open var name: String? = null

    open fun addTarget(target: Any, action: Selector) {
        targets.add(Target(target, action))
    }

    open fun removeTarget(target: Any?, action: Selector?) {
        targets.removeAll { (target == null || it.target === target) && (action == null || it.action == action) }
    }

    open val numberOfTouches: Int
        get() {
            return touches.size
        }

    // The centroid of the touches, in the view's coordinates.
    open fun location(`in`: UIView?): CGPoint {
        if (touches.isEmpty()) {
            return lastLocation(`in`)
        }
        val points = touches.map { it.location(`in` = `in`) }
        return makePoint(points.sumOf { it.x } / points.size, points.sumOf { it.y } / points.size)
    }

    open fun location(ofTouch: Int, `in`: UIView?): CGPoint {
        return touches.elementAt(ofTouch).location(`in` = `in`)
    }

    // Where the last touch was once it ended (location(in:) stays valid in the .ended action).
    private var lastTouch: UITouch? = null

    private fun lastLocation(view: UIView?): CGPoint {
        return lastTouch?.location(`in` = view) ?: makePoint(0.0, 0.0)
    }

    open fun reset() {}

    open fun touchesBegan(touches: Set<UITouch>, with: UIEvent) {}

    open fun touchesMoved(touches: Set<UITouch>, with: UIEvent) {}

    open fun touchesEnded(touches: Set<UITouch>, with: UIEvent) {}

    open fun touchesCancelled(touches: Set<UITouch>, with: UIEvent) {}

    open fun require(toFail: UIGestureRecognizer) {}

    //
    // For the recognizers of this module
    //
    // Asks the delegate, the view and the other recognizers of the touch whether this one may begin.
    internal fun mayBegin(): Boolean {
        val session = session ?: return isEnabled
        return session.mayBegin(this)
    }

    internal fun moveTo(state: State) {
        this.state = state
        when (state) {
            State.began, State.changed, State.ended, State.cancelled -> sendActions()
            else -> {}
        }
        if (state == State.began || state == State.ended) {
            session?.didRecognize(this)
        }
    }

    internal fun sendActions() {
        for (target in targets.toList()) {
            target.action.send(to = target.target, argument = this)
        }
    }

    // TalkBack's activation of an element that only a tap recognizer makes tappable.
    internal fun fireAsActivation() {
        state = State.ended
        sendActions()
        state = State.possible
        reset()
    }

    internal fun add(touch: UITouch) {
        touches.add(touch)
        lastTouch = touch
    }

    internal fun remove(touch: UITouch) {
        touches.remove(touch)
    }

    internal fun resetForNextTouch() {
        state = State.possible
        touches.clear()
        session = null
        reset()
    }

    enum class State {
        possible,
        began,
        changed,
        ended,
        cancelled,
        failed;

        companion object {
            val recognized: State
                get() = ended
        }
    }
}
