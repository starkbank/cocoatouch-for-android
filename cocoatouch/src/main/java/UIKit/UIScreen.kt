package UIKit

import Foundation.*
import UIKit.android.makeNotificationName
import UIKit.android.makeRect
import UIKit.android.postNotification


// The display. One point is one dp, so scale is the display density.
class UIScreen private constructor() {

    val scale: CGFloat
        get() {
            if (!AndroidRuntime.isConfigured) {
                return 1.0
            }
            return AndroidRuntime.context.resources.displayMetrics.density.toDouble()
        }

    val nativeScale: CGFloat
        get() {
            return scale
        }

    val bounds: CGRect
        get() {
            if (!AndroidRuntime.isConfigured) {
                return makeRect(0.0, 0.0, 390.0, 844.0)
            }
            val metrics = AndroidRuntime.context.resources.displayMetrics
            return makeRect(0.0, 0.0, metrics.widthPixels / scale, metrics.heightPixels / scale)
        }

    // Whether the screen is being recorded or mirrored. The Activity sets it (Android 15's screen
    // recording callback); a change is posted as capturedDidChangeNotification.
    var isCaptured: Boolean = false
        internal set(value) {
            if (value == field) {
                return
            }
            field = value
            postNotification(UIScreen.capturedDidChangeNotification, this)
        }

    // Screen coordinates: those of a window's root view placed at the screen's origin.
    val coordinateSpace: UICoordinateSpace = object : UICoordinateSpace {

        override val bounds: CGRect
            get() {
                return this@UIScreen.bounds
            }

        override fun convert(point: CGPoint, to: UICoordinateSpace?, from: UICoordinateSpace?): CGPoint {
            val source = from as? UIView
            if (source != null) {
                return source.toScreen(point)
            }
            val view = to as? UIView ?: return point
            return view.fromScreen(point)
        }

        override fun convert(rect: CGRect, to: UICoordinateSpace?, from: UICoordinateSpace?): CGRect {
            val source = from as? UIView
            if (source != null) {
                return source.convert(rect, to = this)
            }
            val view = to as? UIView ?: return rect
            return view.convert(rect, from = this)
        }
    }

    companion object {

        val main = UIScreen()

        val capturedDidChangeNotification = makeNotificationName("UIScreenCapturedDidChangeNotification")
    }
}
