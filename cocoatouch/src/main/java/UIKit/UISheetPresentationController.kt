package UIKit

import Foundation.*
import UIKit.android.makePoint
import UIKit.android.makeRect
import java.util.UUID
import kotlin.math.max
import kotlin.math.min


// A page sheet as an iPhone draws it: it rises from the bottom over a dimmed screen, with rounded
// top corners, as tall as its detent. At the large detent the screen behind is pushed back
// (smaller, rounded, over black). A drag down on it (a scroll view at its top lets the drag
// through), a tap on the dimmed screen or the system back closes it, unless isModalInPresentation.
// While the keyboard is up, a sheet shorter than the large detent grows by the keyboard's height.
class UISheetPresentationController internal constructor(
    presentedViewController: UIViewController,
    presenting: UIViewController?
) : UIPresentationController(presentedViewController, presenting), UIGestureRecognizerDelegate {

    var detents: List<Detent> = listOf(Detent.large())
        set(value) {
            field = value.toList()
            invalidateDetents()
        }

    // Null shows the smallest detent.
    var selectedDetentIdentifier: Detent.Identifier? = null
        set(value) {
            field = value
            invalidateDetents()
        }

    // Null is the system's radius.
    var preferredCornerRadius: CGFloat? = null
        set(value) {
            field = value
            sheetView?.layer?.cornerRadius = cornerRadius
        }

    // The detents are asked again for their heights; inside an animation (the keyboard's) the sheet
    // moves with it.
    fun invalidateDetents() {
        if (containerView == null || presentingStorage == null || isDragging) {
            return
        }
        layoutPresentedView()
        applyPresenterState(isShown = !presentedViewController.isBeingDismissedStorage)
    }

    class Detent private constructor(
        val identifier: Identifier,
        internal val resolve: (ResolutionContext) -> CGFloat?
    ) {

        override fun equals(other: Any?): Boolean {
            return other is Detent && other.identifier == identifier
        }

        override fun hashCode(): Int {
            return identifier.hashCode()
        }

        data class Identifier(val rawValue: String) {

            companion object {
                val medium = Identifier("com.apple.UIKit.medium")
                val large = Identifier("com.apple.UIKit.large")
            }
        }

        // What a custom detent's resolver is given.
        interface ResolutionContext {

            val containerTraitCollection: UITraitCollection

            val maximumDetentValue: CGFloat
        }

        companion object {

            fun medium(): Detent {
                return Detent(Identifier.medium) { it.maximumDetentValue / 2 }
            }

            fun large(): Detent {
                return Detent(Identifier.large) { it.maximumDetentValue }
            }

            // `.custom { context in ... }`: a detent with no identifier gets one of its own.
            fun custom(identifier: Identifier? = null, resolver: (ResolutionContext) -> CGFloat?): Detent {
                return Detent(identifier ?: Identifier("custom." + UUID.randomUUID().toString()), resolver)
            }
        }
    }

    //
    // Geometry
    //
    private var dimmingView: UIView? = null
    private var sheetView: UIView? = null
    private var isDragging = false
    private var dragScrollView: UIScrollView? = null
    private var pullStart: CGFloat? = null
    private var pushedPresenter: UIView? = null
    private var pushedCornerRadius: CGFloat = 0.0
    private var pushedClipsToBounds = false
    private var windowBackground: UIColor? = null
    private var keyboardHeight: CGFloat = 0.0

    private val cornerRadius: CGFloat
        get() {
            return preferredCornerRadius ?: 10.0
        }

    private val safeAreaInsets: UIEdgeInsets
        get() {
            return containerView?.window?.safeAreaInsets ?: UIEdgeInsets.zero
        }

    private val containerSize: CGSize
        get() {
            return containerView?.bounds?.size ?: UIScreen.main.bounds.size
        }

    // The large detent leaves the status bar and 10 points of the screen behind in view. As on iOS,
    // a detent's height leaves out the bottom safe area: the sheet is that much taller, to the bottom
    // of the screen, so its content ends above the home indicator.
    private val maximumDetentValue: CGFloat
        get() {
            return max(containerSize.height - safeAreaInsets.top - 10.0 - safeAreaInsets.bottom, 0.0)
        }

    private val detentHeight: CGFloat
        get() {
            val maximum = maximumDetentValue
            val context = object : Detent.ResolutionContext {

                override val containerTraitCollection: UITraitCollection
                    get() {
                        return containerView?.traitCollection ?: UITraitCollection.current
                    }

                override val maximumDetentValue: CGFloat
                    get() {
                        return maximum
                    }
            }
            val heights = detents.map { (it.resolve(context) ?: maximum).coerceIn(0.0, maximum) }
            if (heights.isEmpty()) {
                return maximum
            }
            val selected = detents.indexOfFirst { it.identifier == selectedDetentIdentifier }
            if (selected >= 0) {
                return heights[selected]
            }
            return heights.minOrNull() ?: maximum
        }

    private val sheetHeight: CGFloat
        get() {
            val height = detentHeight
            val maximum = maximumDetentValue
            val bottom = safeAreaInsets.bottom
            if (keyboardHeight <= 0 || height >= maximum) {
                return height + bottom
            }
            return min(height + max(keyboardHeight - bottom, 0.0), maximum) + bottom
        }

    internal val isPushingBackPresenter: Boolean
        get() {
            return style == UIModalPresentationStyle.pageSheet && detentHeight >= maximumDetentValue - 0.5
        }

    override val frameOfPresentedViewInContainerView: CGRect
        get() {
            val size = containerSize
            val height = sheetHeight
            return makeRect(0.0, size.height - height, size.width, height)
        }

    override val presentedView: UIView?
        get() {
            return sheetView ?: super.presentedView
        }

    override val dimsPresenter: Boolean
        get() {
            return true
        }

    override fun installChrome(container: UIView) {
        val dimming = UIView(frame = container.bounds)
        dimming.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
        dimming.backgroundColor = UIColor.black
        dimming.alpha = 0.0
        dimming.addGestureRecognizer(UITapGestureRecognizer(target = this, action = Selector("dimmingTapped")))
        container.addSubview(dimming)
        dimmingView = dimming
        val sheet = UIView(frame = frameOfPresentedViewInContainerView)
        sheet.clipsToBounds = true
        sheet.layer.cornerRadius = cornerRadius
        sheet.layer.maskedCorners = CACornerMask(CACornerMask.layerMinXMinYCorner, CACornerMask.layerMaxXMinYCorner)
        container.addSubview(sheet)
        sheetView = sheet
        val pan = UIPanGestureRecognizer(target = this, action = Selector("sheetPanned:"))
        pan.delegate = this
        sheet.addGestureRecognizer(pan)
    }

    // The presented controller's view fills the sheet's rounded box.
    override fun hostForPresentedView(container: UIView): UIView {
        return sheetView ?: container
    }

    override fun layoutPresentedView() {
        val sheet = sheetView ?: return super.layoutPresentedView()
        val frame = frameOfPresentedViewInContainerView
        sheet.bounds = makeRect(0.0, 0.0, frame.size.width, frame.size.height)
        sheet.center = makePoint(frame.midX, frame.midY)
        val content = presentedViewController.viewIfLoaded ?: return
        content.frame = sheet.bounds
        content.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
    }

    override fun applyHiddenState() {
        val sheet = sheetView ?: return super.applyHiddenState()
        sheet.transform = CGAffineTransform(translationX = 0.0, y = containerSize.height - sheet.frame.minY)
        dimmingView?.alpha = 0.0
        applyPresenterState(isShown = false)
    }

    override fun applyShownState() {
        val sheet = sheetView ?: return super.applyShownState()
        sheet.transform = CGAffineTransform.identity
        dimmingView?.alpha = dimmedAlpha
        applyPresenterState(isShown = true)
    }

    private val dimmedAlpha: CGFloat
        get() {
            return if (isPushingBackPresenter) 0.2 else 0.35
        }

    // The screen behind, pushed back at the large detent: a little smaller, rounded, over black.
    private fun applyPresenterState(isShown: Boolean) {
        val presenting = presentingStorage ?: return
        val host = hostView(of = presenting) ?: return
        val window = containerView?.window ?: return
        if (!isShown || !isPushingBackPresenter) {
            if (pushedPresenter === host) {
                host.transform = CGAffineTransform.identity
                host.layer.cornerRadius = pushedCornerRadius
            }
            return
        }
        if (pushedPresenter !== host) {
            pushedPresenter = host
            pushedCornerRadius = host.layer.cornerRadius
            pushedClipsToBounds = host.clipsToBounds
            windowBackground = window.backgroundColor
        }
        window.backgroundColor = UIColor.black
        host.clipsToBounds = true
        host.layer.cornerRadius = 10.0
        val size = containerSize
        val scale = if (size.width > 0) (size.width - 32.0) / size.width else 1.0
        val top = safeAreaInsets.top
        host.transform = CGAffineTransform(scaleX = scale, y = scale).concatenating(CGAffineTransform(translationX = 0.0, y = top - size.height * (1 - scale) / 2))
    }

    override fun dismissalTransitionDidEnd(completed: Boolean) {
        super.dismissalTransitionDidEnd(completed)
        val host = pushedPresenter ?: return
        pushedPresenter = null
        host.transform = CGAffineTransform.identity
        host.layer.cornerRadius = pushedCornerRadius
        host.clipsToBounds = pushedClipsToBounds
        val window = host.window ?: presentingStorage?.viewIfLoaded?.window ?: return
        window.backgroundColor = windowBackground
    }

    override fun keyboardDidChange(height: CGFloat) {
        keyboardHeight = height
        invalidateDetents()
    }

    //
    // The person closing it
    //
    @Suppress("unused")
    private fun dimmingTapped() {
        dismissByPerson()
    }

    @Suppress("unused")
    private fun sheetPanned(pan: UIPanGestureRecognizer) {
        val sheet = sheetView ?: return
        val container = containerView ?: return
        when (pan.state) {
            UIGestureRecognizer.State.began -> {
                isDragging = true
                pullStart = null
                dragScrollView = scrollView(at = pan.location(`in` = sheet), `in` = sheet)
                moveWithDrag(pan.translation(`in` = container).y)
            }
            UIGestureRecognizer.State.changed -> moveWithDrag(pan.translation(`in` = container).y)
            UIGestureRecognizer.State.ended, UIGestureRecognizer.State.cancelled -> {
                val offset = sheet.transform.ty
                val velocity = pan.velocity(`in` = container).y
                isDragging = false
                dragScrollView = null
                val wantsToClose = pan.state == UIGestureRecognizer.State.ended && offset > 0 && (offset > sheet.bounds.size.height * 0.3 || velocity > 800)
                // A sheet that may not go is told it was tried (dismissByPerson does it for a full drag).
                if (wantsToClose && dismissByPerson()) {
                    return
                }
                if (!wantsToClose && offset > 0 && isHeldByModal()) {
                    delegate?.presentationControllerDidAttemptToDismiss(this)
                }
                UIView.animate(
                    withDuration = 0.35,
                    delay = 0.0,
                    usingSpringWithDamping = 1.0,
                    initialSpringVelocity = 0.0,
                    options = UIView.AnimationOptions(UIView.AnimationOptions.allowUserInteraction, UIView.AnimationOptions.beginFromCurrentState),
                    animations = {
                        sheet.transform = CGAffineTransform.identity
                        dimmingView?.alpha = dimmedAlpha
                    }
                )
            }
            else -> {}
        }
    }

    // The sheet follows a drag down once the scroll view under the finger (if any) is at its top; a
    // sheet that may not close follows a quarter of it.
    private fun moveWithDrag(translation: CGFloat) {
        val sheet = sheetView ?: return
        val scroll = dragScrollView
        if (scroll != null && !isAtTop(scroll)) {
            pullStart = null
            return
        }
        val start = pullStart ?: translation
        pullStart = start
        val pulled = translation - start
        if (pulled <= 0) {
            sheet.transform = CGAffineTransform.identity
            // Back above where the pull began, the list scrolls again; at the start (0) the pull goes on.
            if (pulled < 0 && scroll != null) {
                pullStart = null
            }
            return
        }
        if (scroll != null) {
            scroll.contentOffset = CGPoint(x = scroll.contentOffset.x, y = -scroll.adjustedContentInset.top)
        }
        val offset = if (isHeldByModal()) pulled / 4 else pulled
        sheet.transform = CGAffineTransform(translationX = 0.0, y = offset)
        val height = max(sheet.bounds.size.height, 1.0)
        dimmingView?.alpha = dimmedAlpha * (1 - min(offset / height, 1.0))
    }

    private fun isHeldByModal(): Boolean {
        val controller = presentedViewController
        if (controller.isModalInPresentation) {
            return true
        }
        return controller.childList.any { it.isModalInPresentation && it.viewIfLoaded?.window != null }
    }

    private fun isAtTop(scroll: UIScrollView): Boolean {
        return scroll.contentOffset.y <= -scroll.adjustedContentInset.top + 0.5
    }

    // The innermost vertical scroll view under a point of the sheet.
    private fun scrollView(at: CGPoint, `in`: UIView): UIScrollView? {
        var current = `in`.hitTest(at, with = null)
        while (current != null && current !== `in`) {
            val scroll = current as? UIScrollView
            if (scroll != null && scroll.contentSize.height > scroll.bounds.size.height) {
                return scroll
            }
            current = current.superview
        }
        return null
    }

    // A scroll view's own pan runs together with the sheet's drag.
    override fun gestureRecognizer(gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith: UIGestureRecognizer): Boolean {
        val scroll = shouldRecognizeSimultaneouslyWith.view as? UIScrollView ?: return false
        return shouldRecognizeSimultaneouslyWith === scroll.panGestureRecognizer
    }

    // Only a drag that is more down than sideways moves the sheet.
    override fun gestureRecognizerShouldBegin(gestureRecognizer: UIGestureRecognizer): Boolean {
        val pan = gestureRecognizer as? UIPanGestureRecognizer ?: return true
        val velocity = pan.velocity(`in` = containerView)
        return velocity.y > 0 && velocity.y >= kotlin.math.abs(velocity.x)
    }
}
