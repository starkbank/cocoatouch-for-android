package UIKit.android

import UIKit.UIViewController


// UIKit holds a presentation or a dismissal asked for while the controllers it involves are in
// the middle of another one, and carries it out when that one is over. Each held request runs
// again when a transition ends, and is held again if it still cannot go.
internal object TransitionQueue {

    private class Held(
        val controller: UIViewController,
        val block: () -> Unit
    )

    private val held = ArrayList<Held>()
    private var running = 0

    val isRunning: Boolean
        get() {
            return running > 0
        }

    fun begin() {
        running += 1
    }

    fun end() {
        running = maxOf(running - 1, 0)
        val ready = held.toList()
        held.clear()
        for (request in ready) {
            request.block()
        }
    }

    fun hold(controller: UIViewController, block: () -> Unit) {
        held.add(Held(controller, block))
    }

    fun isPending(controller: UIViewController): Boolean {
        return held.any { it.controller === controller }
    }
}
