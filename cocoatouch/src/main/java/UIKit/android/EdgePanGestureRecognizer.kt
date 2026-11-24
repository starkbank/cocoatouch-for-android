package UIKit.android

import Foundation.*
import UIKit.UIEvent
import UIKit.UIPanGestureRecognizer
import UIKit.UITouch


// UIScreenEdgePanGestureRecognizer for the left edge, as a navigation's interactive pop uses it: a
// pan that starts within a few points of the window's left edge. It is what
// interactivePopGestureRecognizer returns, so the app can set its delegate and isEnabled.
internal class EdgePanGestureRecognizer(target: Any?, action: Selector?) : UIPanGestureRecognizer(target, action) {

    override fun touchesBegan(touches: Set<UITouch>, with: UIEvent) {
        val touch = touches.firstOrNull()
        if (touch != null && touch.location(`in` = null).x > edgeWidth) {
            state = State.failed
            return
        }
        super.touchesBegan(touches, with)
    }

    private companion object {
        const val edgeWidth = 24.0
    }
}
