package UIKit

import Foundation.*


// A space points and rects convert between: every view, and the screen. Swift's convert(_:to:)
// and convert(_:from:) differ only by label, which Kotlin cannot overload on: they are one function
// and the caller names the label Swift writes (`view.convert(rect, to = other)`, `from = space`);
// `to = null` is the window, as in Swift.
interface UICoordinateSpace {

    val bounds: CGRect

    fun convert(
        point: CGPoint,
        to: UICoordinateSpace? = UICoordinateSpaceUnspecified,
        from: UICoordinateSpace? = UICoordinateSpaceUnspecified
    ): CGPoint

    fun convert(
        rect: CGRect,
        to: UICoordinateSpace? = UICoordinateSpaceUnspecified,
        from: UICoordinateSpace? = UICoordinateSpaceUnspecified
    ): CGRect
}


// The default of the label not written.
internal object UICoordinateSpaceUnspecified : UICoordinateSpace {

    override val bounds: CGRect
        get() {
            return CGRect.zero
        }

    override fun convert(point: CGPoint, to: UICoordinateSpace?, from: UICoordinateSpace?): CGPoint {
        return point
    }

    override fun convert(rect: CGRect, to: UICoordinateSpace?, from: UICoordinateSpace?): CGRect {
        return rect
    }
}
