package UIKit

import Foundation.*
import UIKit.android.AnimationClock
import UIKit.android.TransitionQueue
import UIKit.android.UIActivity as AndroidActivity
import java.util.concurrent.ConcurrentHashMap


// A plain object in the app's one Activity (ARCHITECTURE.md, contract 8). Its view is loaded on
// first use: the xib named after the class (or its superclasses), with this controller as File's
// Owner, or a plain view. Appearance, containment and presentation follow UIKit's order:
//
// - begin/endAppearanceTransition drive viewWillAppear/viewDidAppear/viewWillDisappear/
//   viewDidDisappear and are forwarded to the children whose views are in this view.
// - A child added while its parent is on screen appears at didMove(toParent:), and disappears at
//   removeFromParent() when its view has left.
// - present/dismiss change presentedViewController and presentingViewController at once; with a
//   window and `animated`, the views slide or fade and transitionCoordinator is set until the end.
//   As UIKit, a presentation is refused (logged, nothing happens) when the presenting context
//   already presents something, is being dismissed or has its view in no window.
open class UIViewController : UIResponder, UIViewControllerProtocol {

    constructor() : this(nibName = null, bundle = null)

    constructor(nibName: String?, bundle: Bundle?) : super() {
        nibNameStorage = nibName
        nibBundleStorage = bundle
    }

    private val nibNameStorage: String?
    private val nibBundleStorage: Bundle?

    open val nibBundle: Bundle?
        get() {
            return nibBundleStorage
        }

    // The xib this controller loads: the one it was given, or the one found for its class.
    open val nibName: String?
        get() {
            return nibNameStorage ?: UIViewController.nibName(forClass = javaClass)
        }

    //
    // The view
    //
    private var viewStorage: UIView? = null
    private var isLoadingView = false

    override val viewController: UIViewController
        get() {
            return this
        }

    override var view: UIView
        get() {
            loadViewIfNeeded()
            return viewStorage ?: throw IllegalStateException("${javaClass.name}.loadView() did not set view")
        }
        set(value) {
            install(value)
        }

    override val viewIfLoaded: UIView?
        get() {
            return viewStorage
        }

    override val isViewLoaded: Boolean
        get() {
            return viewStorage != null
        }

    // Loads the xib (contract 7) or makes a plain view the size of the screen.
    open fun loadView() {
        val name = nibName
        if (name == null) {
            val plain = UIView(frame = UIScreen.main.bounds)
            plain.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
            view = plain
            return
        }
        UINib(nibName = name, bundle = nibBundle).instantiate(withOwner = this, options = null)
        if (viewStorage == null) {
            throw IllegalStateException("${javaClass.name} loaded the \"${name}\" nib but the view outlet was not set")
        }
    }

    override fun loadViewIfNeeded() {
        if (viewStorage != null || isLoadingView) {
            return
        }
        isLoadingView = true
        try {
            loadView()
        } finally {
            isLoadingView = false
        }
        if (viewStorage == null) {
            return
        }
        viewDidLoad()
    }

    open fun viewDidLoad() {}

    open fun viewWillAppear(animated: Boolean) {}

    open fun viewDidAppear(animated: Boolean) {}

    open fun viewWillDisappear(animated: Boolean) {}

    open fun viewDidDisappear(animated: Boolean) {}

    // Called by the layout pass of the view (contract 5), around its layoutSubviews.
    open fun viewWillLayoutSubviews() {}

    open fun viewDidLayoutSubviews() {}

    // Ties a view to this controller: its next responder and its layout callbacks.
    private fun install(newView: UIView) {
        val old = viewStorage
        if (old === newView) {
            return
        }
        if (old != null && old.owningController === this) {
            old.owningController = null
            old.willLayoutSubviews = null
            old.didLayoutSubviews = null
        }
        viewStorage = newView
        newView.owningController = this
        newView.willLayoutSubviews = { viewWillLayoutSubviews() }
        newView.didLayoutSubviews = { viewDidLayoutSubviews() }
    }

    //
    // Appearance
    //
    internal var appearState = AppearState.disappeared
    private var appearanceAnimated = false

    // Explicit calls follow UIKit: an appearance is begun unless one is under way (a controller already
    // on show is told viewWillAppear again, as a container that shows it again tells it), a
    // disappearance unless one is under way. The view is loaded first. This module's own transitions
    // go through beginAppearing, which leaves what is on show alone.
    open fun beginAppearanceTransition(isAppearing: Boolean, animated: Boolean) {
        // What is on show changes: Android's Back may have another route.
        AndroidActivity.current?.setNeedsBackUpdate()
        if (isAppearing) {
            if (appearState == AppearState.appearing) {
                return
            }
            loadViewIfNeeded()
            appearState = AppearState.appearing
            appearanceAnimated = animated
            viewWillAppear(animated)
            for (child in childrenInView()) {
                child.beginAppearanceTransition(true, animated = animated)
            }
            return
        }
        if (appearState == AppearState.disappearing) {
            return
        }
        val shown = appearState == AppearState.appeared || appearState == AppearState.appearing
        appearState = AppearState.disappearing
        appearanceAnimated = animated
        viewWillDisappear(animated)
        for (child in childList.toList()) {
            if (child.isAppearedOrAppearing || (!shown && child.viewIfLoaded?.isDescendant(of = viewStorage ?: continue) == true)) {
                child.beginAppearanceTransition(false, animated = animated)
            }
        }
    }

    open fun endAppearanceTransition() {
        AndroidActivity.current?.setNeedsBackUpdate()
        val animated = appearanceAnimated
        if (appearState == AppearState.appearing) {
            appearState = AppearState.appeared
            viewDidAppear(animated)
            for (child in childList.toList()) {
                if (child.appearState == AppearState.appearing) {
                    child.endAppearanceTransition()
                }
            }
            return
        }
        if (appearState == AppearState.disappearing) {
            appearState = AppearState.disappeared
            viewDidDisappear(animated)
            for (child in childList.toList()) {
                if (child.appearState == AppearState.disappearing) {
                    child.endAppearanceTransition()
                }
            }
        }
    }

    // Used by the transitions of this module: only what is off screen appears, and only what is on
    // screen disappears.
    internal fun beginAppearing(animated: Boolean) {
        if (appearState == AppearState.appeared || appearState == AppearState.appearing) {
            return
        }
        beginAppearanceTransition(true, animated = animated)
    }

    internal fun beginDisappearing(animated: Boolean) {
        if (!isAppearedOrAppearing) {
            return
        }
        beginAppearanceTransition(false, animated = animated)
    }

    internal val isAppearedOrAppearing: Boolean
        get() {
            return appearState == AppearState.appeared || appearState == AppearState.appearing
        }

    // From the Activity: the system's font size or display size changed. The views this controller
    // and its children keep off a window are measured again too; a window's own are told by it.
    internal fun textMetricsDidChange() {
        val view = viewStorage
        if (view != null && view.superview == null && view !is UIWindow) {
            view.textMetricsDidChange()
        }
        for (child in childList.toList()) {
            child.textMetricsDidChange()
        }
    }

    // Children whose views are in this controller's view: those take part in its appearance.
    private fun childrenInView(): List<UIViewController> {
        val own = viewStorage ?: return listOf()
        return childList.filter { it.viewIfLoaded?.isDescendant(of = own) == true }
    }

    //
    // Containment
    //
    internal var parentStorage: UIViewController? = null
    internal val childList = ArrayList<UIViewController>()
    private var isMovingToParentStorage = false
    private var isMovingFromParentStorage = false

    override val parent: UIViewController?
        get() {
            return parentStorage
        }

    override val children: List<UIViewController>
        get() {
            return childList.toList()
        }

    override val isMovingToParent: Boolean
        get() {
            return isMovingToParentStorage
        }

    override val isMovingFromParent: Boolean
        get() {
            return isMovingFromParentStorage
        }

    // As UIKit, adding calls willMove(toParent: self) on the child; the caller adds its view and
    // calls didMove(toParent:).
    open fun addChild(childController: UIViewController) {
        if (childController === this || childController.parentStorage === this) {
            return
        }
        childController.parentStorage?.let { childController.removeFromParent() }
        childController.isMovingToParentStorage = true
        childController.willMove(toParent = this)
        childList.add(childController)
        childController.parentStorage = this
    }

    // As UIKit, removing calls didMove(toParent: nil) on the child; the caller called willMove(toParent:
    // nil) and removed its view.
    open fun removeFromParent() {
        val parent = parentStorage ?: return
        parent.childList.remove(this)
        parentStorage = null
        isMovingToParentStorage = false
        isMovingFromParentStorage = true
        didMove(toParent = null)
        val parentView = parent.viewIfLoaded
        val isStillShown = parentView != null && viewIfLoaded?.isDescendant(of = parentView) == true
        if (isAppearedOrAppearing && !isStillShown) {
            beginAppearanceTransition(false, animated = false)
            endAppearanceTransition()
        }
        isMovingFromParentStorage = false
        scheduleDeinitCheck()
    }

    open fun willMove(toParent: UIViewController?) {
        if (toParent == null && parentStorage != null) {
            isMovingFromParentStorage = true
        }
    }

    // A child whose view went into a parent that is on screen appears now.
    open fun didMove(toParent: UIViewController?) {
        if (toParent == null) {
            return
        }
        isMovingToParentStorage = false
        if (toParent !== parentStorage || !toParent.isAppearedOrAppearing || isAppearedOrAppearing) {
            return
        }
        val parentView = toParent.viewIfLoaded ?: return
        if (viewIfLoaded?.isDescendant(of = parentView) != true) {
            return
        }
        isMovingToParentStorage = true
        beginAppearanceTransition(true, animated = false)
        if (toParent.appearState == AppearState.appeared) {
            endAppearanceTransition()
        }
        isMovingToParentStorage = false
    }

    //
    // The view entering or leaving the window
    //
    // UIKit forwards appearance to a child whose view enters or leaves the window (addSubview,
    // removeFromSuperview) while its parent is on screen. A container that runs its own transitions
    // (a navigation controller) sends them itself.
    private var isWindowAppearancePending = false

    internal open val managesChildAppearance: Boolean
        get() {
            return false
        }

    internal fun viewWillMove(toWindow: UIWindow?) {
        val parent = parentStorage ?: return
        if (parent.managesChildAppearance) {
            return
        }
        if (toWindow == null) {
            if (!isAppearedOrAppearing) {
                return
            }
            beginAppearanceTransition(false, animated = false)
            isWindowAppearancePending = true
            return
        }
        if (isAppearedOrAppearing || !parent.isAppearedOrAppearing) {
            return
        }
        beginAppearanceTransition(true, animated = false)
        // Under a parent still appearing, the parent's endAppearanceTransition ends this one too.
        isWindowAppearancePending = parent.appearState == AppearState.appeared
    }

    internal fun viewDidMoveToWindow() {
        if (!isWindowAppearancePending) {
            return
        }
        isWindowAppearancePending = false
        endAppearanceTransition()
    }

    internal fun setMoving(toParent: Boolean, fromParent: Boolean) {
        isMovingToParentStorage = toParent
        isMovingFromParentStorage = fromParent
    }

    override val navigationController: UINavigationController?
        get() {
            var current = parentStorage
            while (current != null) {
                if (current is UINavigationController) {
                    return current
                }
                current = current.parentStorage
            }
            return null
        }

    //
    // Presentation
    //
    // What this controller presented (set on the presenting context: the topmost ancestor), what
    // presented it, and the controller that carries out its presentation.
    internal var presentedStorage: UIViewController? = null
    internal var presentingStorage: UIViewController? = null
    internal var presentationStorage: UIPresentationController? = null
    internal var isBeingPresentedStorage = false
    internal var isBeingDismissedStorage = false
    internal var transitionCoordinatorStorage: UIViewControllerTransitionCoordinator? = null
    // The window whose root this is, when it is one.
    internal var rootOfWindow: UIWindow? = null

    override var modalPresentationStyle: UIModalPresentationStyle = UIModalPresentationStyle.automatic
        set(value) {
            field = value
            val current = presentationStorage ?: return
            if (presentingStorage == null && current.style != value.resolved) {
                presentationStorage = null
            }
        }

    override var modalTransitionStyle: UIModalTransitionStyle = UIModalTransitionStyle.coverVertical

    // While true, a swipe down, a tap outside or the system back does not close the sheet: its
    // delegate hears presentationControllerDidAttemptToDismiss instead.
    override var isModalInPresentation: Boolean = false

    // This controller's or its ancestors' presentation, as UIKit answers for a child.
    override val presentedViewController: UIViewController?
        get() {
            return presentedStorage ?: parentStorage?.presentedViewController
        }

    // No parent, no presenter, and its view in no window: what UIKit holds it by is gone.
    internal override val mayBeReleased: Boolean
        get() {
            return parentStorage == null && presentingViewController == null && viewStorage?.window == null
        }

    override val presentingViewController: UIViewController?
        get() {
            return presentingStorage ?: parentStorage?.presentingViewController
        }

    override val isBeingPresented: Boolean
        get() {
            return isBeingPresentedStorage
        }

    override val isBeingDismissed: Boolean
        get() {
            return isBeingDismissedStorage
        }

    override val transitionCoordinator: UIViewControllerTransitionCoordinator?
        get() {
            return transitionCoordinatorStorage ?: parentStorage?.transitionCoordinator
        }

    // Made on first use for the style in effect, as UIKit does, so a sheet's detents can be set
    // before it is presented.
    override val presentationController: UIPresentationController?
        get() {
            val existing = presentationStorage
            if (existing != null) {
                return existing
            }
            val made = UIPresentationController.make(presentedViewController = this, presenting = null)
            presentationStorage = made
            return made
        }

    override val sheetPresentationController: UISheetPresentationController?
        get() {
            return presentationController as? UISheetPresentationController
        }

    open val popoverPresentationController: UIPopoverPresentationController?
        get() {
            if (modalPresentationStyle != UIModalPresentationStyle.popover && this !is UIActivityViewController) {
                return null
            }
            return popover ?: UIPopoverPresentationController(presentedViewController = this, presenting = null).also { popover = it }
        }

    private var popover: UIPopoverPresentationController? = null

    override fun present(viewControllerToPresent: UIViewController, animated: Boolean, completion: (() -> Unit)?) {
        UIPresentationController.present(viewControllerToPresent, from = this, animated = animated, completion = completion)
    }

    // Dismisses what this controller (or an ancestor) presented, with everything above it; with
    // nothing presented, the presentation this controller is part of.
    override fun dismiss(animated: Boolean, completion: (() -> Unit)?) {
        UIPresentationController.dismiss(from = this, animated = animated, completion = completion)
    }

    // The ancestor (or self) that is the root of a window or was presented: where presentations
    // from this controller are made.
    internal val presentationContext: UIViewController
        get() {
            var current = this
            while (true) {
                if (current.presentingStorage != null || current.rootOfWindow != null) {
                    return current
                }
                current = current.parentStorage ?: return current
            }
        }

    //
    // Status bar and traits
    //
    open val preferredStatusBarStyle: UIStatusBarStyle
        get() {
            return UIStatusBarStyle.default
        }

    open val childForStatusBarStyle: UIViewController?
        get() {
            return null
        }

    override fun setNeedsStatusBarAppearanceUpdate() {
        UIKit.android.UIActivity.current?.statusBarAppearanceDidChange()
    }

    // UITraitChangeObservable: action is sent to this controller when one of traits changes. The one
    // such trait that changes while the app runs is UITraitSceneCaptureState (UIScreen.isCaptured,
    // announced as capturedDidChangeNotification).
    fun registerForTraitChanges(traits: List<kotlin.reflect.KClass<out UITraitDefinition>>, action: Selector): UITraitChangeRegistration {
        if (traits.contains(UITraitSceneCaptureState::class)) {
            NotificationCenter.default.addObserver(this, selector = action, name = UIScreen.capturedDidChangeNotification, `object` = null)
            captureStateActions.add(action)
        }
        return UITraitChangeRegistration()
    }

    // What this controller says a trait is, whatever the screen says. updateTraitsIfNeeded() sends the
    // actions registered for a trait whose override changed since the last time.
    val traitOverrides = UITraitOverrides()
    private val captureStateActions = ArrayList<Selector>()
    private var sentCaptureState = UISceneCaptureState.unspecified

    fun updateTraitsIfNeeded() {
        val state = traitOverrides.sceneCaptureState
        if (state == sentCaptureState) {
            return
        }
        sentCaptureState = state
        for (action in captureStateActions.toList()) {
            action.send(to = this, argument = this)
        }
    }

    override val traitCollection: UITraitCollection
        get() {
            return viewStorage?.traitCollection ?: UITraitCollection.current
        }

    //
    // Responder chain
    //
    // A presented controller passes to whoever presented it; any other to its view's superview (the
    // window for a window's root).
    override val next: UIResponder?
        get() {
            val presenting = presentingStorage
            if (presenting != null) {
                return presenting
            }
            return viewStorage?.superview ?: rootOfWindow
        }

    //
    // Release
    //
    private var isDeinited = false
    private var isDeinitCheckPending = false

    // Swift's deinit: called once, when the controller has left the screen for good (dismissed,
    // popped, removed from its parent, replaced as a window's root) and is not back by the time the
    // transition that took it away is over.
    override fun deinit() {}

    internal val isKeptOnScreen: Boolean
        get() {
            return parentStorage != null || presentingStorage != null || rootOfWindow != null || TransitionQueue.isPending(this)
        }

    internal fun scheduleDeinitCheck() {
        if (isDeinited || isDeinitCheckPending) {
            return
        }
        isDeinitCheckPending = true
        AnimationClock.post {
            isDeinitCheckPending = false
            if (!isKeptOnScreen) {
                release()
            }
        }
    }

    // A controller UIKit never let go of (made and dropped without being shown) is released by
    // whoever held it last, which only the collector sees: its deinit comes when the JVM finds it
    // unreachable, on the main queue, once. (Object.finalize: Kotlin declares it without override.)
    protected fun finalize() {
        if (isDeinited) {
            return
        }
        DispatchQueue.main.async { release() }
    }

    // The controllers it held go with it.
    private fun release() {
        if (isDeinited) {
            return
        }
        isDeinited = true
        deinit()
        for (child in childList.toList()) {
            child.release()
        }
        presentedStorage?.release()
    }

    internal enum class AppearState {
        disappeared,
        appearing,
        appeared,
        disappearing
    }

    companion object {

        private val nibNames = ConcurrentHashMap<Class<*>, String>()
        private const val noNib = ""

        // UIKit's search: for each class from this one up to UIViewController, "<Name minus
        // Controller>" then "<Name>".
        internal fun nibName(forClass: Class<*>): String? {
            val cached = nibNames[forClass]
            if (cached != null) {
                return cached.ifEmpty { null }
            }
            val found = findNib(forClass)
            nibNames[forClass] = found ?: noNib
            return found
        }

        private fun findNib(type: Class<*>): String? {
            var current: Class<*>? = type
            while (current != null && current != UIViewController::class.java) {
                val name = current.simpleName
                if (name.isNotEmpty()) {
                    if (name.endsWith("Controller")) {
                        val short = name.removeSuffix("Controller")
                        if (Bundle.main.path(forResource = short, ofType = "xib") != null) {
                            return short
                        }
                    }
                    if (Bundle.main.path(forResource = name, ofType = "xib") != null) {
                        return name
                    }
                }
                current = current.superclass
            }
            return null
        }
    }
}


// `automatic` is a page sheet on a phone; the other styles stand for themselves.
internal val UIModalPresentationStyle.resolved: UIModalPresentationStyle
    get() {
        if (this == UIModalPresentationStyle.automatic) {
            return UIModalPresentationStyle.pageSheet
        }
        return this
    }
