package UIKit

import Foundation.*
import UIKit.android.TransitionQueue
import UIKit.android.UIActivity as AndroidActivity
import android.util.Log


// Carries out one presentation: the container view over the window (UIKit's transition view), the
// presented view in it, the presenting view taken off a window it covers, and the animations in
// and out. This base class does the full screen styles (cover vertical or cross dissolve);
// UISheetPresentationController does the sheets.
open class UIPresentationController internal constructor(
    presentedViewController: UIViewController,
    presenting: UIViewController?
) : NSObject() {

    val presentedViewController: UIViewController = presentedViewController

    internal var presentingStorage: UIViewController? = presenting

    // Who presented: the topmost ancestor of the controller `present` was called on. Null until
    // the presentation is made.
    val presentingViewController: UIViewController?
        get() {
            return presentingStorage
        }

    var delegate: UIAdaptivePresentationControllerDelegate? = null

    // UIKit's transition view: it fills the window, above what was there.
    var containerView: UIView? = null
        internal set

    open val presentedView: UIView?
        get() {
            return presentedViewController.viewIfLoaded
        }

    open val presentationStyle: UIModalPresentationStyle
        get() {
            return style
        }

    internal open val style: UIModalPresentationStyle
        get() {
            return presentedViewController.modalPresentationStyle.resolved
        }

    // A full screen presentation takes the presenting view off the window once it is covered.
    internal open val coversPresenter: Boolean
        get() {
            return style == UIModalPresentationStyle.fullScreen
        }

    // A presentation that dims the screen behind (a sheet) dims its tint too, as UIKit does: the
    // controls behind turn grey (tintAdjustmentMode .dimmed) until it goes.
    internal open val dimsPresenter: Boolean
        get() {
            return false
        }

    private var dimmedHost: UIView? = null

    private fun dimPresenter() {
        val presenting = presentingStorage ?: return
        if (!dimsPresenter) {
            return
        }
        val host = hostView(of = presenting) ?: return
        dimmedHost = host
        host.tintAdjustmentMode = UIView.TintAdjustmentMode.dimmed
    }

    private fun undimPresenter() {
        val host = dimmedHost ?: return
        dimmedHost = null
        host.tintAdjustmentMode = UIView.TintAdjustmentMode.automatic
    }

    //
    // Accessibility: what is behind a presentation is not there for TalkBack, as behind UIKit's
    // modal view; its focus goes into what was presented, and back to where it was afterwards.
    //
    private var coveredHost: UIView? = null
    private var focusBefore: UIView? = null

    private fun coverPresenter() {
        val host = hostView(of = presentingStorage ?: return) ?: return
        if (UIAccessibility.isVoiceOverRunning) {
            focusBefore = UIAccessibility.focusedElement(host)
        }
        coveredHost = host
        host.isCoveredByPresentation = true
    }

    private fun uncoverPresenter() {
        val host = coveredHost ?: return
        coveredHost = null
        host.isCoveredByPresentation = false
    }

    private fun returnFocus() {
        val view = focusBefore ?: return
        focusBefore = null
        if (view.window != null) {
            view.widget.takeAccessibilityFocus()
        }
    }

    open val frameOfPresentedViewInContainerView: CGRect
        get() {
            return containerView?.bounds ?: presentedViewController.view.bounds
        }

    internal open val presentationDuration: TimeInterval
        get() {
            if (presentedViewController.modalTransitionStyle == UIModalTransitionStyle.crossDissolve) {
                return 0.35
            }
            return 0.5
        }

    open fun presentationTransitionWillBegin() {}

    open fun presentationTransitionDidEnd(completed: Boolean) {}

    open fun dismissalTransitionWillBegin() {}

    open fun dismissalTransitionDidEnd(completed: Boolean) {}

    open fun containerViewWillLayoutSubviews() {}

    open fun containerViewDidLayoutSubviews() {}

    //
    // States the animations go between
    //
    // Before the presentation: where the presented view comes from.
    internal open fun applyHiddenState() {
        val view = presentedView ?: return
        if (presentedViewController.modalTransitionStyle == UIModalTransitionStyle.crossDissolve) {
            view.alpha = 0.0
            return
        }
        view.transform = CGAffineTransform(translationX = 0.0, y = containerView?.bounds?.size?.height ?: view.bounds.size.height)
    }

    internal open fun applyShownState() {
        val view = presentedView ?: return
        view.alpha = 1.0
        view.transform = CGAffineTransform.identity
    }

    // Places the presented view where it belongs now (the container changed size, a sheet's detents
    // changed, the keyboard moved).
    // Bounds and center, so a transform under way (an animation, a drag) is kept.
    internal open fun layoutPresentedView() {
        val view = presentedView ?: return
        val frame = frameOfPresentedViewInContainerView
        view.bounds = CGRect(origin = view.bounds.origin, size = frame.size)
        view.center = CGPoint(x = frame.midX, y = frame.midY)
    }

    // The keyboard's height over the bottom of the window (0 when it is down).
    internal open fun keyboardDidChange(height: CGFloat) {}

    //
    // The container and the presenting view
    //
    private var presenterHostView: UIView? = null
    private var presenterHostSuperview: UIView? = null

    private fun installContainer(window: UIWindow?) {
        val presented = presentedViewController.view
        val bounds = window?.bounds ?: presentingStorage?.viewIfLoaded?.bounds ?: UIScreen.main.bounds
        val container = UIView(frame = bounds)
        container.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
        containerView = container
        window?.addSubview(container)
        installChrome(container)
        hostForPresentedView(container).addSubview(presented)
        layoutPresentedView()
        // The presented view follows the container: a full screen one by its mask, a sheet by
        // layoutPresentedView when the window resizes.
        if (style == UIModalPresentationStyle.fullScreen || style == UIModalPresentationStyle.overFullScreen) {
            presented.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
        }
    }

    // The sheet's dimming view, box and gestures.
    internal open fun installChrome(container: UIView) {}

    internal open fun hostForPresentedView(container: UIView): UIView {
        return container
    }

    // The view that shows the presenting context on the window: a root's view or the container of a
    // presentation.
    internal fun hostView(of: UIViewController): UIView? {
        if (of.rootOfWindow != null) {
            return of.viewIfLoaded
        }
        return of.presentationStorage?.containerView
    }

    private fun takePresenterOffWindow() {
        val presenting = presentingStorage ?: return
        val host = hostView(of = presenting) ?: return
        val superview = host.superview ?: return
        presenterHostView = host
        presenterHostSuperview = superview
        host.removeFromSuperview()
    }

    private fun putPresenterBack() {
        val host = presenterHostView ?: return
        val superview = presenterHostSuperview ?: return
        presenterHostView = null
        presenterHostSuperview = null
        if (host.superview != null) {
            return
        }
        val container = containerView
        if (container != null && container.superview === superview) {
            superview.insertSubview(host, belowSubview = container)
            return
        }
        superview.insertSubview(host, at = 0)
    }

    // A window the presentation can be seen in, or null when it happens off screen.
    private fun visibleWindow(): UIWindow? {
        val window = presentingStorage?.viewIfLoaded?.window ?: return null
        if (window.isHidden) {
            return null
        }
        return window
    }

    //
    // Presenting
    //
    private fun performPresentation(animated: Boolean, completion: (() -> Unit)?) {
        val presented = presentedViewController
        val presenting = presentingStorage ?: return
        val window = visibleWindow()
        val isAnimated = animated && window != null && UIView.areAnimationsEnabled
        TransitionQueue.begin()
        presented.isBeingPresentedStorage = true
        presented.loadViewIfNeeded()
        val coordinator = if (isAnimated) UIViewControllerTransitionCoordinator(isAnimated = true, transitionDuration = presentationDuration) else null
        presented.transitionCoordinatorStorage = coordinator
        presenting.transitionCoordinatorStorage = coordinator
        installContainer(window ?: presenting.viewIfLoaded?.window)
        dimPresenter()
        coverPresenter()
        presentationTransitionWillBegin()
        // UIKit's modal order: A.viewWillDisappear, B.viewWillAppear, B.viewDidAppear, A.viewDidDisappear.
        if (coversPresenter) {
            presenting.beginDisappearing(animated = isAnimated)
        }
        presented.beginAppearing(animated = isAnimated)
        val finish = {
            presented.isBeingPresentedStorage = false
            presented.transitionCoordinatorStorage = null
            if (presenting.transitionCoordinatorStorage === coordinator) {
                presenting.transitionCoordinatorStorage = null
            }
            presentationTransitionDidEnd(true)
            coordinator?.finish(cancelled = false)
            // Before viewDidAppear, where the screen may move the focus to an element of its choice.
            UIAccessibility.post(notification = UIAccessibility.Notification.screenChanged, argument = presentedView)
            if (presented.appearState == UIViewController.AppearState.appearing) {
                presented.endAppearanceTransition()
            }
            if (coversPresenter && presented.presentingStorage === presenting) {
                if (presenting.appearState == UIViewController.AppearState.disappearing) {
                    presenting.endAppearanceTransition()
                }
                takePresenterOffWindow()
            }
            completion?.invoke()
            AndroidActivity.current?.presentationsDidChange()
            TransitionQueue.end()
        }
        if (!isAnimated) {
            applyShownState()
            finish()
            return
        }
        UIView.performWithoutAnimation {
            applyHiddenState()
        }
        animate(duration = presentationDuration, animations = {
            applyShownState()
            coordinator?.runAlongside()
        }, completion = finish)
    }

    //
    // Dismissing
    //
    private fun performDismissal(animated: Boolean, completion: (() -> Unit)?, afterwards: (() -> Unit)? = null) {
        val presented = presentedViewController
        val presenting = presentingStorage ?: return
        val window = visibleWindow()
        val isAnimated = animated && window != null && UIView.areAnimationsEnabled
        TransitionQueue.begin()
        // What was presented over this presentation goes first, at once.
        val above = presented.presentedStorage
        if (above != null) {
            above.presentationStorage?.removeAtOnce()
        }
        presented.isBeingDismissedStorage = true
        val coordinator = if (isAnimated) UIViewControllerTransitionCoordinator(isAnimated = true, transitionDuration = presentationDuration) else null
        presented.transitionCoordinatorStorage = coordinator
        presenting.transitionCoordinatorStorage = coordinator
        presented.beginDisappearing(animated = isAnimated)
        if (coversPresenter) {
            putPresenterBack()
            presenting.beginAppearing(animated = isAnimated)
        }
        undimPresenter()
        uncoverPresenter()
        dismissalTransitionWillBegin()
        val finish = {
            containerView?.removeFromSuperview()
            presented.viewIfLoaded?.removeFromSuperview()
            presented.transitionCoordinatorStorage = null
            if (presenting.transitionCoordinatorStorage === coordinator) {
                presenting.transitionCoordinatorStorage = null
            }
            if (presenting.presentedStorage === presented) {
                presenting.presentedStorage = null
            }
            presented.presentingStorage = null
            UIView.performWithoutAnimation {
                presented.viewIfLoaded?.transform = CGAffineTransform.identity
                presented.viewIfLoaded?.alpha = 1.0
            }
            // Before the presenter's viewDidAppear, where it may move the focus to an element of its choice.
            returnFocus()
            // UIKit's modal order: the presenter's viewDidAppear, then the presented's viewDidDisappear.
            if (coversPresenter && presenting.appearState == UIViewController.AppearState.appearing) {
                presenting.endAppearanceTransition()
            }
            if (presented.appearState == UIViewController.AppearState.disappearing) {
                presented.endAppearanceTransition()
            }
            // UIKit still answers isBeingDismissed inside viewDidDisappear.
            presented.isBeingDismissedStorage = false
            dismissalTransitionDidEnd(true)
            containerView = null
            coordinator?.finish(cancelled = false)
            completion?.invoke()
            afterwards?.invoke()
            presented.scheduleDeinitCheck()
            AndroidActivity.current?.presentationsDidChange()
            TransitionQueue.end()
        }
        if (!isAnimated) {
            finish()
            return
        }
        animate(duration = presentationDuration, animations = {
            applyHiddenState()
            coordinator?.runAlongside()
        }, completion = finish)
    }

    // A presentation under the one being dismissed takes what is above it along, with no animation
    // and no transition of its own.
    private fun removeAtOnce() {
        val presented = presentedViewController
        val presenting = presentingStorage ?: return
        presented.presentedStorage?.presentationStorage?.removeAtOnce()
        presented.beginDisappearing(animated = false)
        if (presented.appearState == UIViewController.AppearState.disappearing) {
            presented.endAppearanceTransition()
        }
        if (coversPresenter) {
            putPresenterBack()
        }
        undimPresenter()
        uncoverPresenter()
        focusBefore = null
        dismissalTransitionWillBegin()
        containerView?.removeFromSuperview()
        presented.viewIfLoaded?.removeFromSuperview()
        if (presenting.presentedStorage === presented) {
            presenting.presentedStorage = null
        }
        presented.presentingStorage = null
        dismissalTransitionDidEnd(true)
        containerView = null
        presented.scheduleDeinitCheck()
    }

    // The animation of the transitions: an iOS sheet's spring, or the cross dissolve's ease.
    internal fun animate(duration: TimeInterval, animations: () -> Unit, completion: () -> Unit) {
        if (presentedViewController.modalTransitionStyle == UIModalTransitionStyle.crossDissolve && this !is UISheetPresentationController) {
            UIView.animate(withDuration = duration, delay = 0.0, options = UIView.AnimationOptions.curveEaseInOut, animations = animations, completion = { _ -> completion() })
            return
        }
        UIView.animate(
            withDuration = duration,
            delay = 0.0,
            usingSpringWithDamping = 1.0,
            initialSpringVelocity = 0.0,
            options = UIView.AnimationOptions(UIView.AnimationOptions.allowUserInteraction, UIView.AnimationOptions.beginFromCurrentState),
            animations = animations,
            completion = { _ -> completion() }
        )
    }

    //
    // Dismissed by the person: a swipe down, a tap outside, the system back
    //
    // Asks the presented controller (and the controllers on show in it) whether it may go, then
    // asks the delegate. Returns whether it went.
    internal fun dismissByPerson(): Boolean {
        val presented = presentedViewController
        if (presented.presentingStorage == null || presented.isBeingDismissedStorage || presented.isBeingPresentedStorage) {
            return false
        }
        if (isHeld(presented)) {
            delegate?.presentationControllerDidAttemptToDismiss(this)
            return false
        }
        if (delegate?.presentationControllerShouldDismiss(this) == false) {
            return false
        }
        delegate?.presentationControllerWillDismiss(this)
        performDismissal(animated = true, completion = null, afterwards = {
            delegate?.presentationControllerDidDismiss(this)
        })
        return true
    }

    // Whether isModalInPresentation holds the sheet: on the presented controller or on a controller
    // on show inside it (the top of a navigation it holds).
    private fun isHeld(controller: UIViewController): Boolean {
        if (controller.isModalInPresentation) {
            return true
        }
        val view = controller.viewIfLoaded ?: return false
        return controller.childList.any { it.viewIfLoaded?.isDescendant(of = view) == true && isHeld(it) }
    }

    companion object {

        private const val logTag = "UIKit"

        internal fun make(presentedViewController: UIViewController, presenting: UIViewController?): UIPresentationController {
            val style = presentedViewController.modalPresentationStyle.resolved
            if (style == UIModalPresentationStyle.pageSheet || style == UIModalPresentationStyle.formSheet) {
                return UISheetPresentationController(presentedViewController = presentedViewController, presenting = presenting)
            }
            return UIPresentationController(presentedViewController = presentedViewController, presenting = presenting)
        }

        internal fun present(presented: UIViewController, from: UIViewController, animated: Boolean, completion: (() -> Unit)?) {
            val context = from.presentationContext
            if (presented === context || presented.presentingStorage != null || presented.parentStorage != null || presented.rootOfWindow != null) {
                Log.w(logTag, "Application tried to present ${presented.javaClass.simpleName}, which is already on screen")
                return
            }
            // As UIKit, a presentation is refused now: nothing happens and the completion is not called.
            // Taken, presentedViewController and presentingViewController are set at once, and only the
            // transition may wait for one under way; but from a context still being presented, UIKit
            // holds it back whole until that context is up (nothing is set meanwhile, so a dismissal
            // finds nothing to dismiss), and then takes or refuses it.
            val current = context.presentedStorage
            if (current != null) {
                Log.w(logTag, "Attempt to present ${presented.javaClass.simpleName} on ${context.javaClass.simpleName}, which is already presenting ${current.javaClass.simpleName}")
                return
            }
            if (context.isBeingDismissedStorage) {
                Log.w(logTag, "Attempt to present ${presented.javaClass.simpleName} on ${context.javaClass.simpleName}, which is being dismissed")
                return
            }
            if (context.viewIfLoaded?.window == null) {
                Log.w(logTag, "Attempt to present ${presented.javaClass.simpleName} on ${context.javaClass.simpleName} whose view is not in the window hierarchy")
                return
            }
            if (context.isBeingPresentedStorage) {
                TransitionQueue.hold(presented) { present(presented, from = from, animated = animated, completion = completion) }
                return
            }
            val existing = presented.presentationStorage
            val controller = if (existing != null && existing.style == presented.modalPresentationStyle.resolved) existing else make(presented, presenting = context)
            controller.presentingStorage = context
            presented.presentationStorage = controller
            presented.presentingStorage = context
            context.presentedStorage = presented
            controller.performPresentation(animated = animated, completion = completion)
        }

        internal fun dismiss(from: UIViewController, animated: Boolean, completion: (() -> Unit)?) {
            // With nothing presented and nothing to dismiss, UIKit runs the completion at once.
            val target = from.presentedViewController ?: presentedAncestor(of = from)
            if (target == null) {
                completion?.invoke()
                return
            }
            if (target.isBeingDismissedStorage) {
                return
            }
            val context = target.presentingStorage ?: return
            if (target.isBeingPresentedStorage || isInTransition(context)) {
                TransitionQueue.hold(target) { dismiss(from = from, animated = animated, completion = completion) }
                return
            }
            val controller = target.presentationStorage ?: return
            controller.performDismissal(animated = animated, completion = completion)
        }

        private fun presentedAncestor(of: UIViewController): UIViewController? {
            var current: UIViewController? = of
            while (current != null) {
                if (current.presentingStorage != null) {
                    return current
                }
                current = current.parentStorage
            }
            return null
        }

        private fun isInTransition(controller: UIViewController): Boolean {
            if (controller.isBeingPresentedStorage || controller.isBeingDismissedStorage) {
                return true
            }
            val presented = controller.presentedStorage ?: return false
            return presented.isBeingPresentedStorage || presented.isBeingDismissedStorage
        }
    }
}
