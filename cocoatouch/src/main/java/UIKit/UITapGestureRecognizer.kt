package UIKit

import Foundation.*
import kotlin.math.hypot


// Recognized when a finger goes down and up without moving more than a few points.
open class UITapGestureRecognizer : UIGestureRecognizer {

    constructor(target: Any?, action: Selector?) : super(target, action)

    constructor() : super()

    open var numberOfTapsRequired: Int = 1
    open var numberOfTouchesRequired: Int = 1

    override fun touchesBegan(touches: Set<UITouch>, with: UIEvent) {
        if (numberOfTouches > numberOfTouchesRequired) {
            state = State.failed
        }
    }

    override fun touchesMoved(touches: Set<UITouch>, with: UIEvent) {
        for (touch in touches) {
            val start = touch.startRootLocation
            if (hypot(touch.rootLocation.x - start.x, touch.rootLocation.y - start.y) > allowableMovement) {
                state = State.failed
                return
            }
        }
    }

    override fun touchesEnded(touches: Set<UITouch>, with: UIEvent) {
        if (state != State.possible) {
            return
        }
        if (!mayBegin()) {
            state = State.failed
            return
        }
        moveTo(State.ended)
    }

    override fun touchesCancelled(touches: Set<UITouch>, with: UIEvent) {
        state = State.failed
    }

    private companion object {
        const val allowableMovement = 10.0
    }
}
