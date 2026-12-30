package UIKit.android

import UIKit.UINavigationController
import UIKit.UISheetPresentationController
import UIKit.UIView
import UIKit.UIViewController
import UIKit.UIWindow


// What Android's Back acts on now. The route is what is on show: a navigation with something under
// its top, a presentation, or the root. The permission is the app's: the policy of the controllers
// on show (UIBackPolicy), then what would let a swipe go on iOS. A route that is not allowed is
// held: it never falls through to what is behind it (the sheet a navigation is in, the task).
internal sealed class BackRoute {

    // isForced: the policy asked for the pop, whatever the swipe back says.
    class Pop(val navigation: UINavigationController, val isForced: Boolean) : BackRoute()

    class Dismiss(val presentation: UISheetPresentationController) : BackRoute()

    class Perform(val action: () -> Unit) : BackRoute()

    object Hold : BackRoute()

    // Nothing of the app's: Android sends the task to the background.
    object ToSystem : BackRoute()

    companion object {

        fun resolve(window: UIWindow?): BackRoute {
            val top = window?.shownControllers()?.lastOrNull() ?: return ToSystem
            if (top.isBeingPresented || top.isBeingDismissed) {
                return Hold
            }
            val shown = ArrayList<UIViewController>()
            collect(top, into = shown)
            val navigation = shown.firstNotNullOfOrNull { controller -> (controller as? UINavigationController)?.takeIf { it.hasPrevious } }
            for (controller in shown) {
                val policy = (controller as? UIBackPolicyProvider)?.backPolicy() ?: continue
                when (policy) {
                    is UIBackPolicy.automatic -> continue
                    is UIBackPolicy.perform -> return Perform(policy.action)
                    is UIBackPolicy.hold -> return Hold
                    is UIBackPolicy.system -> return ToSystem
                    is UIBackPolicy.pop -> return if (navigation == null) Hold else Pop(navigation, isForced = true)
                }
            }
            if (navigation != null) {
                return if (navigation.allowsPopByPerson) Pop(navigation, isForced = false) else Hold
            }
            if (top.presentingViewController == null) {
                return ToSystem
            }
            // A full screen presentation: iOS has no gesture to close it, so only a policy does.
            val sheet = top.presentationController as? UISheetPresentationController ?: return Hold
            return Dismiss(sheet)
        }

        // The controllers on show in controller, innermost first: of a navigation only its top, of
        // any other the children whose views are in its own, the last added first.
        private fun collect(controller: UIViewController, into: ArrayList<UIViewController>) {
            val view = controller.viewIfLoaded ?: return
            val navigation = controller as? UINavigationController
            val children = if (navigation == null) controller.childList.reversed() else listOfNotNull(navigation.topViewController)
            for (child in children) {
                val childView = child.viewIfLoaded ?: continue
                if (childView.window == null || !isShown(childView, inside = view)) {
                    continue
                }
                collect(child, into = into)
            }
            into.add(controller)
        }

        // Whether view is under ancestor with nothing hidden on the way up: of a container that
        // keeps the view of every tab and hides all but one, only that one is on show.
        private fun isShown(view: UIView, inside: UIView): Boolean {
            var current: UIView? = view
            while (current != null && current !== inside) {
                if (current.isHidden) {
                    return false
                }
                current = current.superview
            }
            return current === inside
        }
    }
}
