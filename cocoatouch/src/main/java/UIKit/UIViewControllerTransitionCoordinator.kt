package UIKit

import Foundation.*


// What a controller's transitionCoordinator gives while an animated presentation, dismissal, push
// or pop runs: blocks run along with it and when it ends.
class UIViewControllerTransitionCoordinator internal constructor(
    val isAnimated: Boolean,
    val transitionDuration: TimeInterval
) {

    var isInteractive: Boolean = false
        internal set

    var isCancelled: Boolean = false
        internal set

    private val alongside = ArrayList<(UIViewControllerTransitionCoordinator) -> Unit>()
    private val completions = ArrayList<(UIViewControllerTransitionCoordinator) -> Unit>()
    private var isFinished = false

    // `animate(alongsideTransition:completion:)`: the first block runs inside the transition's
    // animation, the second when it ends. Returns false once the transition is over.
    fun animate(
        alongsideTransition: ((UIViewControllerTransitionCoordinator) -> Unit)?,
        completion: ((UIViewControllerTransitionCoordinator) -> Unit)? = null
    ): Boolean {
        if (isFinished) {
            return false
        }
        alongsideTransition?.let { alongside.add(it) }
        completion?.let { completions.add(it) }
        return true
    }

    internal fun runAlongside() {
        val blocks = alongside.toList()
        alongside.clear()
        blocks.forEach { it(this) }
    }

    internal fun finish(cancelled: Boolean) {
        isCancelled = cancelled
        isFinished = true
        val blocks = completions.toList()
        completions.clear()
        blocks.forEach { it(this) }
    }
}
