package UIKit

import Foundation.*
import UIKit.android.AnimationClock


// Calls selector on target at every frame from add(to:forMode:) until invalidate(). Like iOS's,
// it keeps its target alive while it runs.
class CADisplayLink(target: Any, selector: Selector) {

    private var target: Any? = target
    private val selector = selector

    var isPaused: Boolean = false

    var timestamp: CFTimeInterval = 0.0
        private set

    var targetTimestamp: CFTimeInterval = 0.0
        private set

    var duration: CFTimeInterval = 1.0 / 60
        private set

    private val client = object : AnimationClock.Client {
        override fun tick(now: Double): Boolean {
            val target = target ?: return false
            if (timestamp > 0) {
                duration = now - timestamp
            }
            timestamp = now
            targetTimestamp = now + duration
            if (!isPaused) {
                selector.send(to = target, argument = this@CADisplayLink)
            }
            return this@CADisplayLink.target != null
        }
    }

    // There is one run loop (the main looper), so the run loop and the mode only say "now".
    fun add(to: RunLoop, forMode: RunLoop.Mode) {
        AnimationClock.add(client)
    }

    fun remove(from: RunLoop, forMode: RunLoop.Mode) {
        AnimationClock.remove(client)
    }

    fun invalidate() {
        target = null
        AnimationClock.remove(client)
    }
}

