package UIKit

import Foundation.*
import UIKit.android.AnimationClock
import UIKit.android.AxisMotion
import UIKit.android.DecayMotion
import UIKit.android.ScrollPanGestureRecognizer
import UIKit.android.ScrollPhysics
import UIKit.android.ScrollPinchGestureRecognizer
import UIKit.android.SpringMotion
import UIKit.android.TimedMotion
import UIKit.android.boundPoint
import UIKit.android.boundSize
import UIKit.android.h
import UIKit.android.makePoint
import UIKit.android.makeRect
import UIKit.android.makeSize
import UIKit.android.makeTransform
import UIKit.android.w
import UIKit.android.x0
import UIKit.android.y0
import UIKit.autolayout.LayoutEngine
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt


// UIKit's scroll view on the UIViewWidget model: the content offset IS the bounds origin, so the
// subviews keep their frames in content coordinates and the widget draws them shifted by it. The
// pan (its own recognizer, fed by the touch session like any other) moves the origin with iOS's
// rubber band past the edges; on release the content decelerates as iOS's does and springs back
// at an edge. contentSize is set by code, or solved from constraints to contentLayoutGuide
// (LayoutEngine.contentSize) at each layout pass.
open class UIScrollView : UIView {

    constructor(frame: CGRect) : super(frame)

    constructor() : super()

    constructor(coder: NSCoder) : super(coder)

    open var delegate: UIScrollViewDelegate? = null

    val panGestureRecognizer: UIPanGestureRecognizer = ScrollPanGestureRecognizer(this)
    private val pinchRecognizer = ScrollPinchGestureRecognizer(this)

    private var contentSizeStorage: CGSize = makeSize(0.0, 0.0)
    private var contentInsetStorage: UIEdgeInsets = UIEdgeInsets.zero
    private var verticalIndicatorInsetsStorage: UIEdgeInsets = UIEdgeInsets.zero
    private var horizontalIndicatorInsetsStorage: UIEdgeInsets = UIEdgeInsets.zero
    // The safe area part of adjustedContentInset at the last layout, to follow it as iOS does.
    private var safeAdjustment: UIEdgeInsets = UIEdgeInsets.zero

    init {
        clipsToBounds = true
        addGestureRecognizer(panGestureRecognizer)
        pinchRecognizer.delegate = ZoomGestureDelegate(this)
        addGestureRecognizer(pinchRecognizer)
    }

    //
    // Offset and size
    //
    // Any change of the bounds origin is a scroll: key-value observers and the delegate hear of it
    // and the scroll view lays out again (a table makes the cells that came into view).
    override var bounds: CGRect
        get() {
            return super.bounds
        }
        set(value) {
            val old = layer.bounds
            if (old.x0 == value.x0 && old.y0 == value.y0) {
                super.bounds = value
                return
            }
            willChangeValue(forKey = "contentOffset")
            super.bounds = value
            didChangeValue(forKey = "contentOffset")
            didScroll()
        }

    open var contentOffset: CGPoint
        get() {
            return boundPoint(layer.bounds.origin) { contentOffset = it }
        }
        set(value) {
            moveContent(value.x, value.y)
        }

    open fun setContentOffset(contentOffset: CGPoint, animated: Boolean) {
        stopMotion()
        if (!animated) {
            moveContent(contentOffset.x, contentOffset.y)
            return
        }
        val now = AnimationClock.now()
        val offset = layer.bounds
        motionKind = MotionKind.animation
        motionX = TimedMotion(now, offset.x0, contentOffset.x)
        motionY = TimedMotion(now, offset.y0, contentOffset.y)
        startTicking()
    }

    open var contentSize: CGSize
        get() {
            return boundSize(contentSizeNow()) { contentSize = it }
        }
        set(value) {
            if (value == contentSizeStorage) {
                return
            }
            contentSizeStorage = value.copy()
            placeIndicators()
        }

    open var contentInset: UIEdgeInsets
        get() {
            return contentInsetStorage.bound { contentInset = it }
        }
        set(value) {
            if (value == contentInsetStorage) {
                return
            }
            val oldRange = offsetRange()
            contentInsetStorage = value.copy()
            insetsDidChange(oldRange)
        }

    // contentInset plus the part of the safe area contentInsetAdjustmentBehavior takes in.
    open val adjustedContentInset: UIEdgeInsets
        get() {
            val inset = contentInsetStorage
            val safe = currentSafeAdjustment()
            return UIEdgeInsets(
                top = inset.top + safe.top,
                left = inset.left + safe.left,
                bottom = inset.bottom + safe.bottom,
                right = inset.right + safe.right
            )
        }

    open var contentInsetAdjustmentBehavior: ContentInsetAdjustmentBehavior = ContentInsetAdjustmentBehavior.automatic
        set(value) {
            field = value
            setNeedsLayout()
        }

    open fun adjustedContentInsetDidChange() {}

    open var verticalScrollIndicatorInsets: UIEdgeInsets
        get() {
            return verticalIndicatorInsetsStorage.bound { verticalScrollIndicatorInsets = it }
        }
        set(value) {
            verticalIndicatorInsetsStorage = value.copy()
            placeIndicators()
        }

    open var horizontalScrollIndicatorInsets: UIEdgeInsets
        get() {
            return horizontalIndicatorInsetsStorage.bound { horizontalScrollIndicatorInsets = it }
        }
        set(value) {
            horizontalIndicatorInsetsStorage = value.copy()
            placeIndicators()
        }

    // Deprecated by Apple in favour of the two above: reads the vertical one, sets both.
    open var scrollIndicatorInsets: UIEdgeInsets
        get() {
            return verticalIndicatorInsetsStorage.bound { scrollIndicatorInsets = it }
        }
        set(value) {
            verticalIndicatorInsetsStorage = value.copy()
            horizontalIndicatorInsetsStorage = value.copy()
            placeIndicators()
        }

    open var automaticallyAdjustsScrollIndicatorInsets: Boolean = true

    //
    // Behaviour
    //
    open var isScrollEnabled: Boolean = true
        set(value) {
            field = value
            panGestureRecognizer.isEnabled = value
        }

    open var bounces: Boolean = true

    open var alwaysBounceVertical: Boolean = false

    open var alwaysBounceHorizontal: Boolean = false

    open var isPagingEnabled: Boolean = false

    open var isDirectionalLockEnabled: Boolean = false

    open var scrollsToTop: Boolean = true

    open var showsVerticalScrollIndicator: Boolean = true

    open var showsHorizontalScrollIndicator: Boolean = true

    open var keyboardDismissMode: KeyboardDismissMode = KeyboardDismissMode.none

    open var decelerationRate: DecelerationRate = DecelerationRate.normal

    // See shouldBeginPan.
    open var delaysContentTouches: Boolean = true

    open var canCancelContentTouches: Boolean = true

    // Apple's default: a control keeps a touch it has tracked for a while; any other view gives it up.
    open fun touchesShouldCancel(`in`: UIView): Boolean {
        return `in` !is UIControl
    }

    open fun touchesShouldBegin(touches: Set<UITouch>, with: UIEvent?, `in`: UIView): Boolean {
        return true
    }

    open var isTracking: Boolean = false
        protected set

    open var isDragging: Boolean = false
        protected set

    open var isDecelerating: Boolean = false
        protected set

    open var refreshControl: UIRefreshControl? = null
        set(value) {
            if (value === field) {
                return
            }
            field?.removeFromSuperview()
            field = value
            if (value != null) {
                alwaysBounceVertical = true
                insertSubview(value, at = 0)
            }
        }

    // Scrolls the least so that rect (in content coordinates) is in view, inside the insets.
    open fun scrollRectToVisible(rect: CGRect, animated: Boolean) {
        val bounds = layer.bounds
        val insets = adjustedContentInset
        val visibleWidth = bounds.w - insets.left - insets.right
        val visibleHeight = bounds.h - insets.top - insets.bottom
        val x = reveal(bounds.x0 + insets.left, visibleWidth, rect.x0, rect.w) - insets.left
        val y = reveal(bounds.y0 + insets.top, visibleHeight, rect.y0, rect.h) - insets.top
        val target = clampToRange(x, y)
        setContentOffset(makePoint(target[0], target[1]), animated = animated)
    }

    //
    // Zoom
    //
    open var minimumZoomScale: CGFloat = 1.0

    open var maximumZoomScale: CGFloat = 1.0

    open var bouncesZoom: Boolean = true

    open var isZooming: Boolean = false
        protected set

    private var zoomScaleStorage: CGFloat = 1.0

    open var zoomScale: CGFloat
        get() {
            return zoomScaleStorage
        }
        set(value) {
            setZoomScale(value, animated = false)
        }

    open fun setZoomScale(scale: CGFloat, animated: Boolean) {
        val target = min(max(scale, minimumZoomScale), maximumZoomScale)
        val bounds = layer.bounds
        val focus = makePoint(bounds.w / 2, bounds.h / 2)
        if (!animated) {
            applyZoom(target, focus)
            return
        }
        zoomMotion = TimedMotion(AnimationClock.now(), zoomScaleStorage, target, 0.25)
        zoomFocus = focus
        startTicking()
    }

    //
    // Layout
    //
    override fun layoutSubviews() {
        super.layoutSubviews()
        contentSizeNow()
        followSafeArea()
        placeIndicators()
    }

    //
    // For the scroll views of this module (table and collection views)
    //
    // The offsets the content can rest at, [minX, minY, maxX, maxY].
    internal fun offsetRange(): DoubleArray {
        val bounds = layer.bounds
        val insets = adjustedContentInset
        val size = contentSizeNow()
        val minX = -insets.left
        val minY = -insets.top
        return doubleArrayOf(minX, minY, max(minX, size.width + insets.right - bounds.w), max(minY, size.height + insets.bottom - bounds.h))
    }

    internal fun clampToRange(x: Double, y: Double): DoubleArray {
        val range = offsetRange()
        return doubleArrayOf(min(max(x, range[0]), range[2]), min(max(y, range[1]), range[3]))
    }

    // The offset moved by layout (rows above the visible ones changed height): a running drag or
    // motion carries on from the new place.
    internal fun shiftContent(dx: Double, dy: Double) {
        val bounds = layer.bounds
        dragX += dx
        dragY += dy
        moveContent(bounds.x0 + dx, bounds.y0 + dy)
        lastDragX = layer.bounds.x0
        lastDragY = layer.bounds.y0
        val now = AnimationClock.now()
        motionX = motionX?.let { shifted(it, dx, now) }
        motionY = motionY?.let { shifted(it, dy, now) }
    }

    //
    // Touches (from ScrollPanGestureRecognizer)
    //
    // Whether the finger now down landed on moving content: a tap that stops a scroll selects nothing.
    internal var touchStoppedMotion = false
        private set

    internal fun fingerDown() {
        isTracking = true
        touchStoppedMotion = motionKind != MotionKind.none
        if (motionKind != MotionKind.none) {
            // A finger on moving content stops it where it is, as on iOS.
            stopMotion()
        }
    }

    internal fun fingerUp() {
        if (panGestureRecognizer.numberOfTouches > 1) {
            return
        }
        isTracking = false
        if (!isDragging && motionKind == MotionKind.none) {
            bounceBackIfNeeded(0.0, 0.0)
        }
    }

    //
    // Panning
    //
    private var dragX = 0.0
    private var dragY = 0.0
    private var lastDragX = 0.0
    private var lastDragY = 0.0
    private var lastTranslation: CGPoint = makePoint(0.0, 0.0)

    override fun gestureRecognizerShouldBegin(gestureRecognizer: UIGestureRecognizer): Boolean {
        if (gestureRecognizer === panGestureRecognizer) {
            return shouldBeginPan()
        }
        if (gestureRecognizer === pinchRecognizer) {
            return canZoom()
        }
        return super.gestureRecognizerShouldBegin(gestureRecognizer)
    }

    // A pan along an axis this view cannot scroll is left to a scroll view or recognizer above (a
    // sideways strip inside a list, a list inside a sheet). A pan that begins takes the touch from
    // the view it started on (the touch session cancels it). The session hands touches to content
    // at once instead of after iOS's delaysContentTouches wait, during which a drag always wins, so
    // touchesShouldCancel(in:) is only asked when delaysContentTouches is off.
    private fun shouldBeginPan(): Boolean {
        if (!isScrollEnabled) {
            return false
        }
        val translation = panGestureRecognizer.translation(`in` = null)
        val isHorizontal = abs(translation.x) > abs(translation.y)
        if (isHorizontal && !canScrollHorizontally()) {
            return false
        }
        if (!isHorizontal && !canScrollVertically()) {
            return false
        }
        val touched = panGestureRecognizer.touches.firstOrNull()?.view ?: return true
        if (touched === this || !touched.isDescendant(of = this)) {
            return true
        }
        if (!canCancelContentTouches) {
            return false
        }
        return delaysContentTouches || touchesShouldCancel(`in` = touched)
    }

    @Suppress("unused")
    private fun handlePan(recognizer: UIPanGestureRecognizer) {
        when (recognizer.state) {
            UIGestureRecognizer.State.began -> beginDrag(recognizer)
            UIGestureRecognizer.State.changed -> drag(recognizer)
            UIGestureRecognizer.State.ended -> endDrag(recognizer.velocity(`in` = null))
            UIGestureRecognizer.State.cancelled -> endDrag(makePoint(0.0, 0.0))
            else -> {}
        }
    }

    private fun beginDrag(recognizer: UIPanGestureRecognizer) {
        stopMotion()
        val bounds = layer.bounds
        val range = offsetRange()
        // Content already past an edge (caught mid-bounce) continues from the finger distance
        // that shows it there.
        dragX = unbanded(bounds.x0, range[0], range[2], bounds.w)
        dragY = unbanded(bounds.y0, range[1], range[3], bounds.h)
        lastDragX = bounds.x0
        lastDragY = bounds.y0
        lastTranslation = recognizer.translation(`in` = null)
        isTracking = true
        isDragging = true
        if (keyboardDismissMode == KeyboardDismissMode.onDrag || keyboardDismissMode == KeyboardDismissMode.onDragWithAccessory) {
            rootView().endEditing(force = true)
        }
        delegate?.scrollViewWillBeginDragging(this)
    }

    private fun drag(recognizer: UIPanGestureRecognizer) {
        val translation = recognizer.translation(`in` = null)
        val dx = translation.x - lastTranslation.x
        val dy = translation.y - lastTranslation.y
        lastTranslation = translation
        val bounds = layer.bounds
        val range = offsetRange()
        // Someone else moved the content since the last move (code, a table's layout).
        if (bounds.x0 != lastDragX) {
            dragX = unbanded(bounds.x0, range[0], range[2], bounds.w)
        }
        if (bounds.y0 != lastDragY) {
            dragY = unbanded(bounds.y0, range[1], range[3], bounds.h)
        }
        if (canScrollHorizontally()) {
            dragX -= dx
        }
        if (canScrollVertically()) {
            dragY -= dy
        }
        moveContent(banded(dragX, range[0], range[2], bounds.w), banded(dragY, range[1], range[3], bounds.h))
        lastDragX = layer.bounds.x0
        lastDragY = layer.bounds.y0
        dismissKeyboardInteractively(recognizer)
    }

    private fun endDrag(fingerVelocity: CGPoint) {
        isTracking = false
        // The content moves against the finger.
        val vx = if (canScrollHorizontally()) -fingerVelocity.x else 0.0
        val vy = if (canScrollVertically()) -fingerVelocity.y else 0.0
        val willDecelerate = if (isPagingEnabled) startPaging(vx, vy) else startDeceleration(vx, vy)
        isDragging = false
        delegate?.scrollViewDidEndDragging(this, willDecelerate = willDecelerate)
        if (!willDecelerate) {
            return
        }
        isDecelerating = true
        delegate?.scrollViewWillBeginDecelerating(this)
    }

    // iOS's keyboardDismissMode .interactive lets the keyboard follow the finger down; Android's
    // IME cannot follow, so the keyboard goes when the finger drags into it.
    private fun dismissKeyboardInteractively(recognizer: UIPanGestureRecognizer) {
        if (keyboardDismissMode != KeyboardDismissMode.interactive && keyboardDismissMode != KeyboardDismissMode.interactiveWithAccessory) {
            return
        }
        val root = rootView()
        val keyboard = root.layoutItem.layoutState.keyboardFrame ?: return
        if (recognizer.location(`in` = null).y < keyboard.y0) {
            return
        }
        root.endEditing(force = true)
    }

    //
    // Zooming
    //
    private var zoomStartScale = 1.0
    private var zoomMotion: AxisMotion? = null
    private var zoomFocus: CGPoint = makePoint(0.0, 0.0)

    private fun canZoom(): Boolean {
        return maximumZoomScale > minimumZoomScale && delegate?.viewForZooming(`in` = this) != null
    }

    @Suppress("unused")
    private fun handlePinch(recognizer: ScrollPinchGestureRecognizer) {
        val bounds = layer.bounds
        val location = recognizer.location(`in` = this)
        val focus = makePoint(location.x - bounds.x0, location.y - bounds.y0)
        when (recognizer.state) {
            UIGestureRecognizer.State.began -> {
                stopMotion()
                zoomMotion = null
                zoomStartScale = zoomScaleStorage
                isZooming = true
                delegate?.scrollViewWillBeginZooming(this, with = delegate?.viewForZooming(`in` = this))
            }
            UIGestureRecognizer.State.changed -> {
                applyZoom(softZoomLimit(zoomStartScale * recognizer.scale), focus)
            }
            UIGestureRecognizer.State.ended, UIGestureRecognizer.State.cancelled -> {
                isZooming = false
                val settled = min(max(zoomScaleStorage, minimumZoomScale), maximumZoomScale)
                if (settled != zoomScaleStorage) {
                    zoomMotion = TimedMotion(AnimationClock.now(), zoomScaleStorage, settled, 0.25)
                    zoomFocus = focus
                    startTicking()
                }
                delegate?.scrollViewDidEndZooming(this, with = delegate?.viewForZooming(`in` = this), atScale = settled)
                if (settled == zoomScaleStorage) {
                    bounceBackIfNeeded(0.0, 0.0)
                }
            }
            else -> {}
        }
    }

    // Past the limits a pinch goes on at a fraction of the finger's change, as bouncesZoom does.
    private fun softZoomLimit(scale: Double): Double {
        if (!bouncesZoom) {
            return min(max(scale, minimumZoomScale), maximumZoomScale)
        }
        if (scale > maximumZoomScale) {
            return maximumZoomScale * (1.0 + (scale / maximumZoomScale - 1.0) * 0.3)
        }
        if (scale < minimumZoomScale) {
            return minimumZoomScale * (1.0 - (1.0 - scale / minimumZoomScale) * 0.3)
        }
        return scale
    }

    // Scales the zooming view about its top-left corner (its untransformed frame starts at the
    // content's origin, as a view pinned to contentLayoutGuide does), keeps the content point
    // under `focus` (in visible coordinates) in place, and sizes the content to it.
    private fun applyZoom(scale: Double, focus: CGPoint) {
        val view = delegate?.viewForZooming(`in` = this) ?: return
        val old = zoomScaleStorage
        if (scale == old || scale <= 0.0) {
            return
        }
        zoomScaleStorage = scale
        val size = view.bounds.size
        view.transform = makeTransform(scale, 0.0, 0.0, scale, (scale - 1.0) * size.width / 2, (scale - 1.0) * size.height / 2)
        val unscaled = contentSizeNow()
        contentSize = makeSize(unscaled.width / old * scale, unscaled.height / old * scale)
        val bounds = layer.bounds
        val contentX = (bounds.x0 + focus.x) / old
        val contentY = (bounds.y0 + focus.y) / old
        val target = if (isZooming) doubleArrayOf(contentX * scale - focus.x, contentY * scale - focus.y) else clampToRange(contentX * scale - focus.x, contentY * scale - focus.y)
        moveContent(target[0], target[1])
        delegate?.scrollViewDidZoom(this)
    }

    //
    // Motion after the finger
    //
    private enum class MotionKind {
        none,
        deceleration,
        animation
    }

    private var motionKind = MotionKind.none
    private var motionX: AxisMotion? = null
    private var motionY: AxisMotion? = null
    private var isTicking = false

    private val ticker = object : AnimationClock.Client {
        override fun tick(now: Double): Boolean {
            return step(now)
        }
    }

    private fun startDeceleration(vx: Double, vy: Double): Boolean {
        val now = AnimationClock.now()
        val bounds = layer.bounds
        val range = offsetRange()
        val rate = decelerationRate.rawValue
        motionX = axisMotion(now, bounds.x0, vx, range[0], range[2], rate)
        motionY = axisMotion(now, bounds.y0, vy, range[1], range[3], rate)
        if (motionX == null && motionY == null) {
            return false
        }
        motionKind = MotionKind.deceleration
        startTicking()
        return true
    }

    // Past an edge: back to it. Inside: a decay if the flick was fast enough.
    private fun axisMotion(now: Double, position: Double, velocity: Double, low: Double, high: Double, rate: Double): AxisMotion? {
        if (position < low) {
            return SpringMotion(now, position, low, velocity)
        }
        if (position > high) {
            return SpringMotion(now, position, high, velocity)
        }
        if (abs(velocity) < minimumFlickVelocity) {
            return null
        }
        return DecayMotion(now, position, velocity, rate)
    }

    // The page the flick points to (at most one page away), reached with a spring.
    private fun startPaging(vx: Double, vy: Double): Boolean {
        val now = AnimationClock.now()
        val bounds = layer.bounds
        val range = offsetRange()
        val x = pageTarget(bounds.x0, vx, bounds.w, range[0], range[2])
        val y = pageTarget(bounds.y0, vy, bounds.h, range[1], range[3])
        motionX = if (x == bounds.x0) null else SpringMotion(now, bounds.x0, x, vx, 18.0)
        motionY = if (y == bounds.y0) null else SpringMotion(now, bounds.y0, y, vy, 18.0)
        if (motionX == null && motionY == null) {
            return false
        }
        motionKind = MotionKind.deceleration
        startTicking()
        return true
    }

    private fun pageTarget(position: Double, velocity: Double, page: Double, low: Double, high: Double): Double {
        if (page <= 0.0) {
            return position
        }
        val current = (position - low) / page
        val index = when {
            velocity > minimumFlickVelocity -> kotlin.math.floor(current) + 1
            velocity < -minimumFlickVelocity -> kotlin.math.ceil(current) - 1
            else -> current.roundToInt().toDouble()
        }
        return min(max(low + index * page, low), high)
    }

    private fun bounceBackIfNeeded(vx: Double, vy: Double) {
        val bounds = layer.bounds
        val target = clampToRange(bounds.x0, bounds.y0)
        if (target[0] == bounds.x0 && target[1] == bounds.y0) {
            return
        }
        val now = AnimationClock.now()
        motionX = if (target[0] == bounds.x0) null else SpringMotion(now, bounds.x0, target[0], vx)
        motionY = if (target[1] == bounds.y0) null else SpringMotion(now, bounds.y0, target[1], vy)
        motionKind = MotionKind.deceleration
        isDecelerating = true
        startTicking()
    }

    private fun step(now: Double): Boolean {
        stepZoom(now)
        if (motionKind == MotionKind.none) {
            isTicking = zoomMotion != null || indicatorsShown(now)
            fadeIndicators(now)
            return isTicking
        }
        val bounds = layer.bounds
        val range = offsetRange()
        var x = bounds.x0
        var y = bounds.y0
        motionX?.let { motion ->
            x = motion.position(now)
            motionX = edgeChecked(motion, x, now, range[0], range[2], horizontal = true)
            x = clampedIfStopped(motionX, x, range[0], range[2])
        }
        motionY?.let { motion ->
            y = motion.position(now)
            motionY = edgeChecked(motion, y, now, range[1], range[3], horizontal = false)
            y = clampedIfStopped(motionY, y, range[1], range[3])
        }
        moveContent(x, y)
        if (motionX?.isFinished(now) == true) {
            moveContent(motionX!!.target, layer.bounds.y0)
            motionX = null
        }
        if (motionY?.isFinished(now) == true) {
            moveContent(layer.bounds.x0, motionY!!.target)
            motionY = null
        }
        if (motionX == null && motionY == null) {
            finishMotion()
        }
        return true
    }

    // A decay that crossed an edge turns into a spring back to it (or stops there, without bounces).
    private fun edgeChecked(motion: AxisMotion, position: Double, now: Double, low: Double, high: Double, horizontal: Boolean): AxisMotion? {
        if (motion !is DecayMotion || (position >= low && position <= high)) {
            return motion
        }
        val edge = if (position < low) low else high
        val canBounce = bounces && (if (horizontal) canScrollHorizontally() else canScrollVertically())
        if (!canBounce) {
            return null
        }
        return SpringMotion(now, position, edge, motion.velocity(now))
    }

    private fun clampedIfStopped(motion: AxisMotion?, position: Double, low: Double, high: Double): Double {
        if (motion != null) {
            return position
        }
        return min(max(position, low), high)
    }

    private fun stepZoom(now: Double) {
        val motion = zoomMotion ?: return
        applyZoom(motion.position(now), zoomFocus)
        if (!motion.isFinished(now)) {
            return
        }
        applyZoom(motion.target, zoomFocus)
        zoomMotion = null
        bounceBackIfNeeded(0.0, 0.0)
    }

    private fun finishMotion() {
        val kind = motionKind
        motionKind = MotionKind.none
        lastMoveTime = AnimationClock.now()
        if (kind == MotionKind.animation) {
            delegate?.scrollViewDidEndScrollingAnimation(this)
            return
        }
        if (!isDecelerating) {
            return
        }
        isDecelerating = false
        delegate?.scrollViewDidEndDecelerating(this)
    }

    private fun stopMotion() {
        if (motionKind == MotionKind.none) {
            return
        }
        motionKind = MotionKind.none
        motionX = null
        motionY = null
        isDecelerating = false
    }

    private fun startTicking() {
        if (isTicking) {
            return
        }
        isTicking = true
        AnimationClock.add(ticker)
    }

    private fun shifted(motion: AxisMotion, delta: Double, now: Double): AxisMotion {
        if (motion is TimedMotion) {
            return TimedMotion(now, motion.position(now) + delta, motion.target + delta, max(0.05, 0.3 - (now - motion.start)))
        }
        if (motion is SpringMotion) {
            return SpringMotion(now, motion.position(now) + delta, motion.target + delta, motion.velocity(now))
        }
        return DecayMotion(now, motion.position(now) + delta, motion.velocity(now), decelerationRate.rawValue)
    }

    //
    // Insets
    //
    // A content inset change moves resting content back into range (inside an animation block,
    // animated), and a spring back to an edge aims at the new edge: what a pull-to-refresh relies
    // on when it holds the top open while it reloads.
    private fun insetsDidChange(oldRange: DoubleArray) {
        adjustedContentInsetDidChange()
        placeIndicators()
        if (isDragging) {
            return
        }
        val bounds = layer.bounds
        if (motionKind == MotionKind.none) {
            val target = clampToRange(bounds.x0, bounds.y0)
            if (target[0] != bounds.x0 || target[1] != bounds.y0) {
                moveContent(target[0], target[1])
            }
            return
        }
        val now = AnimationClock.now()
        val range = offsetRange()
        motionX = motionX?.let { retargeted(it, now, oldRange[0], oldRange[2], range[0], range[2]) }
        motionY = motionY?.let { retargeted(it, now, oldRange[1], oldRange[3], range[1], range[3]) }
    }

    // A spring that was going to an edge goes to where that edge is now.
    private fun retargeted(motion: AxisMotion, now: Double, oldLow: Double, oldHigh: Double, low: Double, high: Double): AxisMotion {
        if (motion !is SpringMotion) {
            return motion
        }
        val edge = when (motion.target) {
            oldLow -> low
            oldHigh -> high
            else -> min(max(motion.target, low), high)
        }
        if (edge == motion.target) {
            return motion
        }
        return SpringMotion(now, motion.position(now), edge, motion.velocity(now))
    }

    // iOS keeps content that rests at its top (or left) edge at that edge when the safe area part
    // of the insets changes (the first layout in a window, a rotation).
    private fun followSafeArea() {
        val safe = currentSafeAdjustment()
        val old = safeAdjustment
        if (safe == old) {
            return
        }
        safeAdjustment = safe.copy()
        adjustedContentInsetDidChange()
        if (isDragging || motionKind != MotionKind.none) {
            return
        }
        val inset = contentInsetStorage
        val bounds = layer.bounds
        var x = bounds.x0
        var y = bounds.y0
        if (y == -(inset.top + old.top)) {
            y = -(inset.top + safe.top)
        }
        if (x == -(inset.left + old.left)) {
            x = -(inset.left + safe.left)
        }
        moveContent(x, y)
    }

    private fun currentSafeAdjustment(): UIEdgeInsets {
        val behavior = contentInsetAdjustmentBehavior
        if (behavior == ContentInsetAdjustmentBehavior.never) {
            return UIEdgeInsets.zero
        }
        val safe = safeAreaInsets
        val always = behavior == ContentInsetAdjustmentBehavior.always
        // .automatic adjusts top and bottom as for a list, the sides only when they scroll.
        val vertical = always || behavior == ContentInsetAdjustmentBehavior.automatic || canScrollVertically()
        val horizontal = always || canScrollHorizontally()
        return UIEdgeInsets(
            top = if (vertical) safe.top else 0.0,
            left = if (horizontal) safe.left else 0.0,
            bottom = if (vertical) safe.bottom else 0.0,
            right = if (horizontal) safe.right else 0.0
        )
    }

    //
    // Scroll indicators
    //
    private var verticalIndicator: CALayer? = null
    private var horizontalIndicator: CALayer? = null
    private var lastMoveTime = -1.0

    private fun indicatorsShown(now: Double): Boolean {
        return now - lastMoveTime < indicatorLinger + indicatorFade
    }

    // Shown while the content moves by finger or by itself (not when code sets the offset), then
    // faded out, as iOS's.
    private fun placeIndicators() {
        val moving = isDragging || motionKind != MotionKind.none || isZooming
        if (moving) {
            lastMoveTime = AnimationClock.now()
            startTicking()
        }
        val bounds = layer.bounds
        val size = contentSizeNow()
        val insets = adjustedContentInset
        verticalIndicator = placeIndicator(
            verticalIndicator,
            showsVerticalScrollIndicator && size.height + insets.top + insets.bottom > bounds.h,
            vertical = true
        )
        horizontalIndicator = placeIndicator(
            horizontalIndicator,
            showsHorizontalScrollIndicator && size.width + insets.left + insets.right > bounds.w,
            vertical = false
        )
    }

    private fun placeIndicator(existing: CALayer?, isNeeded: Boolean, vertical: Boolean): CALayer? {
        if (!isNeeded || lastMoveTime < 0) {
            existing?.isHidden = true
            return existing
        }
        val indicator = existing ?: makeIndicator()
        // Above the subviews added since: the last sublayer.
        if (layer.sublayerList.lastOrNull() !== indicator) {
            indicator.removeFromSuperlayer()
            layer.addSublayer(indicator)
        }
        indicator.isHidden = false
        indicator.frame = indicatorFrame(vertical)
        return indicator
    }

    private fun makeIndicator(): CALayer {
        val indicator = CALayer()
        indicator.backgroundColor = UIColor(white = 0.0, alpha = 0.35).cgColor
        indicator.cornerRadius = indicatorThickness / 2
        return indicator
    }

    // In content coordinates (the layer's), so it rides with the bounds origin.
    private fun indicatorFrame(vertical: Boolean): CGRect {
        val bounds = layer.bounds
        val size = contentSizeNow()
        val insets = adjustedContentInset
        if (vertical) {
            val indicatorInsets = verticalIndicatorInsetsStorage
            val track = bounds.h - indicatorInsets.top - indicatorInsets.bottom - insetsForIndicators(vertical = true) - 2 * indicatorMargin
            val total = max(size.height + insets.top + insets.bottom, 1.0)
            val length = indicatorLength(track * bounds.h / total, bounds.y0 + insets.top, size.height + insets.top + insets.bottom - bounds.h)
            val progress = ((bounds.y0 + insets.top) / max(total - bounds.h, 1.0)).coerceIn(0.0, 1.0)
            val y = bounds.y0 + indicatorInsets.top + safeAdjustmentForIndicators().top + indicatorMargin + (track - length) * progress
            return makeRect(bounds.x0 + bounds.w - indicatorInsets.right - indicatorThickness - indicatorMargin, y, indicatorThickness, length)
        }
        val indicatorInsets = horizontalIndicatorInsetsStorage
        val track = bounds.w - indicatorInsets.left - indicatorInsets.right - 2 * indicatorMargin
        val total = max(size.width + insets.left + insets.right, 1.0)
        val length = indicatorLength(track * bounds.w / total, bounds.x0 + insets.left, size.width + insets.left + insets.right - bounds.w)
        val progress = ((bounds.x0 + insets.left) / max(total - bounds.w, 1.0)).coerceIn(0.0, 1.0)
        val x = bounds.x0 + indicatorInsets.left + indicatorMargin + (track - length) * progress
        return makeRect(x, bounds.y0 + bounds.h - indicatorInsets.bottom - safeAdjustmentForIndicators().bottom - indicatorThickness - indicatorMargin, length, indicatorThickness)
    }

    // Past an edge the indicator shrinks by the overshoot, as iOS's does.
    private fun indicatorLength(natural: Double, offsetFromTop: Double, scrollable: Double): Double {
        val overshoot = if (offsetFromTop < 0) -offsetFromTop else max(offsetFromTop - max(scrollable, 0.0), 0.0)
        return max(natural - overshoot, minimumIndicatorLength)
    }

    private fun safeAdjustmentForIndicators(): UIEdgeInsets {
        if (!automaticallyAdjustsScrollIndicatorInsets) {
            return UIEdgeInsets.zero
        }
        return currentSafeAdjustment()
    }

    private fun insetsForIndicators(vertical: Boolean): Double {
        val safe = safeAdjustmentForIndicators()
        return if (vertical) safe.top + safe.bottom else safe.left + safe.right
    }

    private fun fadeIndicators(now: Double) {
        val idle = now - lastMoveTime - indicatorLinger
        val opacity = if (idle <= 0) 1.0 else max(1.0 - idle / indicatorFade, 0.0)
        verticalIndicator?.opacity = opacity.toFloat()
        horizontalIndicator?.opacity = opacity.toFloat()
    }

    //
    // Private
    //
    // contentSize as the constraints to contentLayoutGuide solved it in the last pass (the scroll
    // view itself may not lay out when only its content changed), else as code set it.
    private fun contentSizeNow(): CGSize {
        val solved = LayoutEngine.contentSize(of = this) ?: return contentSizeStorage
        val width = solved.width * zoomScaleStorage
        val height = solved.height * zoomScaleStorage
        if (width != contentSizeStorage.width || height != contentSizeStorage.height) {
            contentSizeStorage = makeSize(width, height)
            placeIndicators()
        }
        return contentSizeStorage
    }

    private fun moveContent(x: Double, y: Double) {
        val bounds = layer.bounds
        if (bounds.x0 == x && bounds.y0 == y) {
            return
        }
        this.bounds = makeRect(x, y, bounds.w, bounds.h)
    }

    private fun didScroll() {
        markNeedsLayout()
        placeIndicators()
        if (motionKind != MotionKind.none || isDragging) {
            verticalIndicator?.opacity = 1f
            horizontalIndicator?.opacity = 1f
        }
        delegate?.scrollViewDidScroll(this)
    }

    private fun canScrollVertically(): Boolean {
        val inset = contentInsetStorage
        return alwaysBounceVertical || contentSizeNow().height + inset.top + inset.bottom > layer.bounds.h || zoomScaleStorage > 1.0
    }

    private fun canScrollHorizontally(): Boolean {
        val inset = contentInsetStorage
        return alwaysBounceHorizontal || contentSizeNow().width + inset.left + inset.right > layer.bounds.w || zoomScaleStorage > 1.0
    }

    // The offset shown for a finger position `logical`: itself inside the range, rubber-banded past it.
    private fun banded(logical: Double, low: Double, high: Double, dimension: Double): Double {
        if (logical < low) {
            return if (bounces) low - ScrollPhysics.rubberBand(low - logical, dimension) else low
        }
        if (logical > high) {
            return if (bounces) high + ScrollPhysics.rubberBand(logical - high, dimension) else high
        }
        return logical
    }

    private fun unbanded(shown: Double, low: Double, high: Double, dimension: Double): Double {
        if (shown < low) {
            return low - ScrollPhysics.inverseRubberBand(low - shown, dimension)
        }
        if (shown > high) {
            return high + ScrollPhysics.inverseRubberBand(shown - high, dimension)
        }
        return shown
    }

    // The new start of a window `length` long at `start` that shows [itemStart, itemStart + itemLength].
    private fun reveal(start: Double, length: Double, itemStart: Double, itemLength: Double): Double {
        if (itemStart < start || itemLength > length) {
            return itemStart
        }
        if (itemStart + itemLength > start + length) {
            return itemStart + itemLength - length
        }
        return start
    }

    // The scroll view's own pan and its pinch work together, so a two-finger zoom can also move.
    private class ZoomGestureDelegate(private val scrollView: UIScrollView) : UIGestureRecognizerDelegate {

        override fun gestureRecognizer(gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith: UIGestureRecognizer): Boolean {
            return shouldRecognizeSimultaneouslyWith === scrollView.panGestureRecognizer
        }
    }

    //
    // Nested types
    //
    enum class ContentInsetAdjustmentBehavior(val rawValue: Int) {
        automatic(0),
        scrollableAxes(1),
        never(2),
        always(3);

        companion object {
            operator fun invoke(rawValue: Int): ContentInsetAdjustmentBehavior? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    enum class KeyboardDismissMode(val rawValue: Int) {
        none(0),
        onDrag(1),
        interactive(2),
        onDragWithAccessory(3),
        interactiveWithAccessory(4);

        companion object {
            operator fun invoke(rawValue: Int): KeyboardDismissMode? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    enum class IndicatorStyle(val rawValue: Int) {
        default(0),
        black(1),
        white(2);

        companion object {
            operator fun invoke(rawValue: Int): IndicatorStyle? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    // Swift's struct with a rawValue: how much of its velocity scrolling keeps per millisecond.
    class DecelerationRate(val rawValue: CGFloat) {

        override fun equals(other: Any?): Boolean {
            return other is DecelerationRate && other.rawValue == rawValue
        }

        override fun hashCode(): Int {
            return rawValue.hashCode()
        }

        companion object {
            val normal: DecelerationRate
                get() = DecelerationRate(ScrollPhysics.normalRate)

            val fast: DecelerationRate
                get() = DecelerationRate(ScrollPhysics.fastRate)
        }
    }

    private companion object {

        // Points per second under which a release does not decelerate.
        const val minimumFlickVelocity = 50.0
        const val indicatorThickness = 3.0
        const val indicatorMargin = 3.0
        const val minimumIndicatorLength = 7.0
        const val indicatorLinger = 0.5
        const val indicatorFade = 0.25
    }
}
