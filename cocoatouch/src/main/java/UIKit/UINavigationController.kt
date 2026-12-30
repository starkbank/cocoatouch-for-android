package UIKit

import Foundation.*
import UIKit.android.EdgePanGestureRecognizer
import UIKit.android.TransitionQueue
import UIKit.android.UIActivity as AndroidActivity


// A stack of controllers with only the top one's view on show. viewControllers changes at once;
// with its view on a visible window and `animated`, the new top slides in from the right over the
// old one, which moves a third of the way left (and back for a pop); transitionCoordinator is set
// until it ends. A push or pop while one slides still changes the stack at once, as UIKit's does:
// the sliding one ends where it was going, then the new one runs. A pan from the left edge (or Android's back gesture) pops interactively.
// The navigation bar is not drawn: the app hides it everywhere (setNavigationBarHidden).
open class UINavigationController : UIViewController {

    constructor() : super(nibName = null, bundle = null)

    constructor(nibName: String?, bundle: Bundle?) : super(nibName = nibName, bundle = bundle)

    constructor(rootViewController: UIViewController) : this() {
        pushViewController(rootViewController, animated = false)
    }

    private val stack = ArrayList<UIViewController>()
    private val edgePan = EdgePanGestureRecognizer(target = this, action = Selector("edgePanned:"))
    private val contentPan = UIPanGestureRecognizer(target = this, action = Selector("edgePanned:"))
    private val contentPanRule = ContentPanRule()
    private var interactive: InteractivePop? = null

    open var delegate: UINavigationControllerDelegate? = null

    open var viewControllers: List<UIViewController>
        get() {
            return stack.toList()
        }
        set(value) {
            setViewControllers(value, animated = false)
        }

    open val topViewController: UIViewController?
        get() {
            return stack.lastOrNull()
        }

    open val visibleViewController: UIViewController?
        get() {
            return presentedViewController ?: topViewController
        }

    open val interactivePopGestureRecognizer: UIGestureRecognizer?
        get() {
            return edgePan
        }

    // iOS 26's swipe back from anywhere in the content, rightwards.
    open val interactiveContentPopGestureRecognizer: UIGestureRecognizer?
        get() {
            return contentPan
        }

    open var isNavigationBarHidden: Boolean
        get() {
            return isBarHidden
        }
        set(value) {
            setNavigationBarHidden(value, animated = false)
        }

    private var isBarHidden = false

    open fun setNavigationBarHidden(hidden: Boolean, animated: Boolean) {
        isBarHidden = hidden
    }

    // No xib: a plain view the size of the screen, which shows the top controller's.
    override fun loadView() {
        val plain = UIView(frame = UIScreen.main.bounds)
        plain.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
        plain.clipsToBounds = true
        plain.addGestureRecognizer(edgePan)
        contentPan.delegate = contentPanRule
        plain.addGestureRecognizer(contentPan)
        view = plain
        topViewController?.let { place(it, in_ = plain) }
    }

    // The child that says how the status bar looks is the top one, unless a subclass says otherwise.
    override val childForStatusBarStyle: UIViewController?
        get() {
            return topViewController
        }

    //
    // Pushing and popping
    //
    open fun pushViewController(viewController: UIViewController, animated: Boolean) {
        if (stack.any { it === viewController }) {
            return
        }
        if (interactive != null) {
            TransitionQueue.hold(viewController) { pushViewController(viewController, animated = animated) }
            return
        }
        completeRunningTransition()
        val from = topViewController
        addChild(viewController)
        stack.add(viewController)
        transition(from = from, to = viewController, isPush = true, removed = listOf(), animated = animated)
    }

    open fun popViewController(animated: Boolean): UIViewController? {
        if (stack.size < 2 || interactive != null) {
            return null
        }
        completeRunningTransition()
        val from = stack.removeAt(stack.size - 1)
        transition(from = from, to = topViewController, isPush = false, removed = listOf(from), animated = animated)
        return from
    }

    open fun popToRootViewController(animated: Boolean): List<UIViewController>? {
        val root = stack.firstOrNull() ?: return null
        return popToViewController(root, animated = animated)
    }

    open fun popToViewController(viewController: UIViewController, animated: Boolean): List<UIViewController>? {
        val index = stack.indexOfFirst { it === viewController }
        if (index < 0 || index == stack.size - 1 || interactive != null) {
            return null
        }
        completeRunningTransition()
        val removed = stack.subList(index + 1, stack.size).toList()
        val from = stack.last()
        while (stack.size > index + 1) {
            stack.removeAt(stack.size - 1)
        }
        transition(from = from, to = viewController, isPush = false, removed = removed, animated = animated)
        return removed
    }

    // A new top that was not in the stack comes in as a push, one that was as a pop.
    open fun setViewControllers(viewControllers: List<UIViewController>, animated: Boolean) {
        if (interactive != null) {
            val copy = viewControllers.toList()
            TransitionQueue.hold(this) { setViewControllers(copy, animated = animated) }
            return
        }
        completeRunningTransition()
        val from = topViewController
        val wasInStack = viewControllers.lastOrNull()?.let { new -> stack.any { it === new } } ?: false
        val removed = stack.filter { old -> viewControllers.none { it === old } }
        for (controller in viewControllers) {
            if (controller.parentStorage !== this) {
                addChild(controller)
            }
        }
        stack.clear()
        stack.addAll(viewControllers)
        // Children keep the stack's order, with what leaves after it until the transition ends.
        childList.sortBy { child -> stack.indexOfFirst { it === child }.let { if (it < 0) Int.MAX_VALUE else it } }
        transition(from = from, to = topViewController, isPush = !wasInStack, removed = removed, animated = animated)
    }

    // Its children appear and disappear through its transitions, not as their views move.
    override val managesChildAppearance: Boolean
        get() {
            return true
        }

    private val isTransitioning: Boolean
        get() {
            return transitionCoordinatorStorage != null || interactive != null
        }

    // The animated transition under way, ended at once: its views where it was taking them.
    private var endRunningTransition: (() -> Unit)? = null

    private fun completeRunningTransition() {
        endRunningTransition?.invoke()
    }

    //
    // The transition
    //
    private fun transition(from: UIViewController?, to: UIViewController?, isPush: Boolean, removed: List<UIViewController>, animated: Boolean) {
        val container = viewIfLoaded
        for (controller in removed) {
            controller.willMove(toParent = null)
        }
        if (from === to || container == null) {
            finishRemoval(removed)
            if (isPush && to != null) {
                to.didMove(toParent = this)
            }
            for (controller in stack) {
                controller.setMoving(toParent = false, fromParent = false)
            }
            // No screen appears or disappears, but what is under the top may have changed.
            AndroidActivity.current?.setNeedsBackUpdate()
            return
        }
        val window = container.window
        val isAnimated = animated && from != null && to != null && window != null && !window.isHidden && UIView.areAnimationsEnabled
        val isShown = isAppearedOrAppearing
        TransitionQueue.begin()
        val coordinator = if (isAnimated) UIViewControllerTransitionCoordinator(isAnimated = true, transitionDuration = duration) else null
        transitionCoordinatorStorage = coordinator
        if (to != null) {
            to.setMoving(toParent = isPush, fromParent = false)
            place(to, in_ = container, below = if (isPush) null else from)
        }
        // UIKit's order: the top that leaves hears viewWillDisappear before the new one's viewWillAppear.
        if (isShown) {
            from?.beginDisappearing(animated = isAnimated)
            to?.beginAppearing(animated = isAnimated)
        }
        val width = container.bounds.size.width
        var isFinished = false
        val finish = finish@{
            if (isFinished) {
                return@finish
            }
            isFinished = true
            endRunningTransition = null
            from?.viewIfLoaded?.let {
                it.transform = CGAffineTransform.identity
                if (it.superview === container) it.removeFromSuperview()
            }
            to?.viewIfLoaded?.transform = CGAffineTransform.identity
            transitionCoordinatorStorage = null
            if (from != null && from.appearState == UIViewController.AppearState.disappearing) {
                from.endAppearanceTransition()
            }
            if (to != null && to.appearState == UIViewController.AppearState.appearing) {
                to.endAppearanceTransition()
            }
            finishRemoval(removed)
            if (isPush && to != null) {
                to.didMove(toParent = this)
            }
            from?.setMoving(toParent = false, fromParent = false)
            to?.setMoving(toParent = false, fromParent = false)
            coordinator?.finish(cancelled = false)
            AndroidActivity.current?.presentationsDidChange()
            TransitionQueue.end()
        }
        if (!isAnimated || from == null || to == null) {
            finish()
            return
        }
        val fromView = from.view
        val toView = to.view
        endRunningTransition = {
            fromView.layer.removeAllAnimations()
            toView.layer.removeAllAnimations()
            finish()
        }
        UIView.performWithoutAnimation {
            toView.transform = CGAffineTransform(translationX = if (isPush) width else -width * parallax, y = 0.0)
        }
        UIView.animate(withDuration = duration, delay = 0.0, options = UIView.AnimationOptions.curveEaseInOut, animations = {
            toView.transform = CGAffineTransform.identity
            fromView.transform = CGAffineTransform(translationX = if (isPush) -width * parallax else width, y = 0.0)
            coordinator?.runAlongside()
        }, completion = { _ -> finish() })
    }

    // What left the stack leaves the children; it is released unless it comes back.
    private fun finishRemoval(removed: List<UIViewController>) {
        for (controller in removed) {
            if (stack.any { it === controller } || controller.parentStorage !== this) {
                continue
            }
            controller.removeFromParent()
        }
    }

    private fun place(controller: UIViewController, in_: UIView, below: UIViewController? = null) {
        val child = controller.view
        child.transform = CGAffineTransform.identity
        child.frame = in_.bounds
        child.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
        val under = below?.viewIfLoaded
        if (under != null && under.superview === in_) {
            in_.insertSubview(child, belowSubview = under)
            return
        }
        in_.addSubview(child)
    }

    //
    // Interactive pop: the edge pan, or Android's predictive back
    //
    private class InteractivePop(
        val from: UIViewController,
        val to: UIViewController,
        val coordinator: UIViewControllerTransitionCoordinator
    )

    // Something under the top to go back to.
    internal val hasPrevious: Boolean
        get() {
            return stack.size >= 2
        }

    // Whether the person may go back now: a swipe back enabled, and allowed by its delegate.
    // Android's Back asks the same, so a screen that turns the swipe off during a write is not left
    // by Back either.
    internal val allowsPopByPerson: Boolean
        get() {
            if (contentPan.isEnabled) {
                return true
            }
            if (!edgePan.isEnabled) {
                return false
            }
            return edgePan.delegate?.gestureRecognizerShouldBegin(edgePan) ?: true
        }

    // Whether an interactive pop can start now: something to go back to and nothing moving.
    private val canBeginPop: Boolean
        get() {
            return hasPrevious && !isTransitioning && isAppearedOrAppearing
        }

    // The content pan starts only for a drag rightwards, more sideways than down, that no sideways
    // scroll view under the finger can take (one scrolled away from its start keeps it).
    private inner class ContentPanRule : UIGestureRecognizerDelegate {

        override fun gestureRecognizerShouldBegin(gestureRecognizer: UIGestureRecognizer): Boolean {
            val container = viewIfLoaded ?: return false
            if (stack.size < 2 || isTransitioning) {
                return false
            }
            val velocity = contentPan.velocity(`in` = container)
            if (velocity.x <= 0 || velocity.x < kotlin.math.abs(velocity.y)) {
                return false
            }
            var current = container.hitTest(contentPan.location(`in` = container), with = null)
            while (current != null && current !== container) {
                val scroll = current as? UIScrollView
                if (scroll != null && scroll.contentSize.width > scroll.bounds.size.width && scroll.contentOffset.x > -scroll.adjustedContentInset.left + 0.5) {
                    return false
                }
                current = current.superview
            }
            return true
        }
    }

    // isForced: asked for by a UIBackPolicy.pop, whatever the swipe back says.
    internal fun beginInteractivePop(isForced: Boolean = false): Boolean {
        if (!canBeginPop || !(isForced || allowsPopByPerson)) {
            return false
        }
        val container = viewIfLoaded ?: return false
        val from = stack[stack.size - 1]
        val to = stack[stack.size - 2]
        TransitionQueue.begin()
        val coordinator = UIViewControllerTransitionCoordinator(isAnimated = true, transitionDuration = duration)
        coordinator.isInteractive = true
        transitionCoordinatorStorage = coordinator
        interactive = InteractivePop(from, to, coordinator)
        from.setMoving(toParent = false, fromParent = true)
        place(to, in_ = container, below = from)
        to.beginAppearing(animated = true)
        from.beginDisappearing(animated = true)
        updateInteractivePop(0.0)
        return true
    }

    internal fun updateInteractivePop(progress: CGFloat) {
        val pop = interactive ?: return
        val width = viewIfLoaded?.bounds?.size?.width ?: return
        val clamped = progress.coerceIn(0.0, 1.0)
        UIView.performWithoutAnimation {
            pop.from.viewIfLoaded?.transform = CGAffineTransform(translationX = width * clamped, y = 0.0)
            pop.to.viewIfLoaded?.transform = CGAffineTransform(translationX = -width * parallax * (1 - clamped), y = 0.0)
        }
    }

    // Completes the pop, or puts everything back where it was.
    internal fun endInteractivePop(completes: Boolean) {
        val pop = interactive ?: return
        val width = viewIfLoaded?.bounds?.size?.width ?: 0.0
        UIView.animate(withDuration = duration * 0.6, delay = 0.0, options = UIView.AnimationOptions.curveEaseOut, animations = {
            pop.from.viewIfLoaded?.transform = if (completes) CGAffineTransform(translationX = width, y = 0.0) else CGAffineTransform.identity
            pop.to.viewIfLoaded?.transform = if (completes) CGAffineTransform.identity else CGAffineTransform(translationX = -width * parallax, y = 0.0)
        }, completion = { _ ->
            interactive = null
            transitionCoordinatorStorage = null
            if (completes) {
                finishInteractivePop(pop)
            } else {
                cancelInteractivePop(pop)
            }
            pop.coordinator.finish(cancelled = !completes)
            AndroidActivity.current?.presentationsDidChange()
            TransitionQueue.end()
        })
    }

    private fun finishInteractivePop(pop: InteractivePop) {
        stack.remove(pop.from)
        pop.from.willMove(toParent = null)
        pop.from.viewIfLoaded?.let {
            it.transform = CGAffineTransform.identity
            it.removeFromSuperview()
        }
        pop.from.endAppearanceTransition()
        pop.to.endAppearanceTransition()
        finishRemoval(listOf(pop.from))
        pop.from.setMoving(toParent = false, fromParent = false)
    }

    // UIKit's cancelled pop: the one that was leaving appears again, the other disappears again.
    private fun cancelInteractivePop(pop: InteractivePop) {
        pop.from.setMoving(toParent = false, fromParent = false)
        pop.to.viewIfLoaded?.let {
            it.transform = CGAffineTransform.identity
            it.removeFromSuperview()
        }
        pop.from.beginAppearanceTransition(true, animated = true)
        pop.from.endAppearanceTransition()
        pop.to.beginAppearanceTransition(false, animated = true)
        pop.to.endAppearanceTransition()
    }

    @Suppress("unused")
    private fun edgePanned(pan: UIPanGestureRecognizer) {
        val container = viewIfLoaded ?: return
        val width = maxOf(container.bounds.size.width, 1.0)
        when (pan.state) {
            UIGestureRecognizer.State.began -> {
                if (interactive == null) {
                    beginInteractivePop()
                }
            }
            UIGestureRecognizer.State.changed -> updateInteractivePop(pan.translation(`in` = container).x / width)
            UIGestureRecognizer.State.ended, UIGestureRecognizer.State.cancelled -> {
                val progress = pan.translation(`in` = container).x / width
                val velocity = pan.velocity(`in` = container).x
                val completes = pan.state == UIGestureRecognizer.State.ended && (velocity > 300 || (progress > 0.5 && velocity > -300))
                endInteractivePop(completes = completes)
            }
            else -> {}
        }
    }

    private companion object {
        const val duration: TimeInterval = 0.35
        const val parallax: CGFloat = 0.3
    }
}
