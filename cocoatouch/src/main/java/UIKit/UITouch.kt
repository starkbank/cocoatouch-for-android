package UIKit

import Foundation.*


// One finger on the screen. Its place is kept in the coordinates of the hierarchy's root view,
// so location(in:) answers in any view's coordinates while views move under it.
class UITouch internal constructor(
    internal val root: UIView,
    view: UIView?,
    location: CGPoint,
    timestamp: TimeInterval
) {

    var view: UIView? = view
        internal set

    val window: UIWindow?
        get() {
            return root as? UIWindow
        }

    var phase: Phase = Phase.began
        internal set

    var timestamp: TimeInterval = timestamp
        internal set

    var tapCount: Int = 1
        internal set

    internal var rootLocation: CGPoint = location
    internal var previousRootLocation: CGPoint = location
    internal val startRootLocation: CGPoint = location

    // In the view's coordinates; a null view means the window's (the root view's).
    fun location(`in`: UIView?): CGPoint {
        val view = `in` ?: return rootLocation.copy()
        return view.convert(rootLocation, from = root)
    }

    fun previousLocation(`in`: UIView?): CGPoint {
        val view = `in` ?: return previousRootLocation.copy()
        return view.convert(previousRootLocation, from = root)
    }

    internal fun move(to: CGPoint, at: TimeInterval) {
        previousRootLocation = rootLocation
        rootLocation = to
        timestamp = at
    }

    enum class Phase {
        began,
        moved,
        stationary,
        ended,
        cancelled
    }
}
