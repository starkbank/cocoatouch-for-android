package UIKit.android

import Foundation.*
import UIKit.CGContext
import UIKit.UIAccessibilityTraits
import UIKit.UIControl
import UIKit.UIScreen
import UIKit.UITapGestureRecognizer
import UIKit.UIView
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt


// The Android view of one UIView (contract 2-4 of ARCHITECTURE.md). It computes nothing: it is
// placed at its owner's frame by its parent widget, places its children at theirs, and draws its
// owner's layer. Points become pixels here only, through UIScreen.main.scale, rounded to the grid.
//
// Children: the optional native view first (index 0, filling the bounds, drawn under everything),
// then one child widget per subview in subview order.
@SuppressLint("ViewConstructor")
class UIViewWidget(context: Context, val owner: UIView) : ViewGroup(context) {

    var nativeView: View? = null
        private set

    // The native view is TalkBack's node for the owner (a field's EditText).
    internal var isNativeViewAccessible = false
        private set

    // Whether touches on the owner also reach the native view (an EditText needs them; a TextView
    // that only shows text does not mind).
    var forwardsTouchesToNativeView = true

    private val scale: Double
        get() {
            return UIScreen.main.scale
        }

    private var touchSession: TouchSession? = null
    private var crossDissolve: CrossDissolve? = null
    private val crossDissolveEnds = ArrayList<() -> Unit>()

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        accessibilityDelegate = WidgetAccessibility()
    }

    //
    // Native view
    //
    // Puts view under the subviews, filling the bounds. isAccessible leaves it to TalkBack (an
    // editable field); otherwise the owner's accessibility properties speak for it.
    fun installNativeView(view: View, isAccessible: Boolean = false) {
        removeNativeView()
        nativeView = view
        isNativeViewAccessible = isAccessible
        if (!isAccessible) {
            view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        addView(view, 0)
        requestLayout()
    }

    fun removeNativeView() {
        val view = nativeView ?: return
        removeView(view)
        nativeView = null
        isNativeViewAccessible = false
    }

    // The native view's size, in points, for a proposed size in points: a dimension of
    // CGFloat.greatestFiniteMagnitude (or <= 0) is unconstrained.
    fun nativeSizeThatFits(size: CGSize): CGSize {
        val view = nativeView ?: return makeSize(0.0, 0.0)
        view.measure(specFor(size.width), specFor(size.height))
        return makeSize(view.measuredWidth / scale, view.measuredHeight / scale)
    }

    private fun specFor(points: Double): Int {
        if (points <= 0 || points >= 1e7 || points.isInfinite()) {
            return MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        }
        return MeasureSpec.makeMeasureSpec((points * scale).roundToInt(), MeasureSpec.AT_MOST)
    }

    //
    // Children
    //
    internal fun childIndex(forSubviewAt: Int): Int {
        val offset = if (nativeView != null) 1 else 0
        return min(forSubviewAt + offset, childCount)
    }

    internal fun reorderChild(child: View, index: Int) {
        if (child.parent !== this) {
            return
        }
        detachViewFromParent(child)
        attachViewToParent(child, min(index, childCount), child.layoutParams ?: generateDefaultLayoutParams())
        invalidate()
    }

    override fun generateDefaultLayoutParams(): LayoutParams {
        return LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
    }

    //
    // Measure and layout
    //
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (parent !is UIViewWidget) {
            adoptHostSize(widthMeasureSpec, heightMeasureSpec)
            UIViewLayout.layoutIfNeeded(owner, fromHost = true)
        }
        val bounds = owner.layer.bounds
        val width = sizeFor(widthMeasureSpec, bounds.w)
        val height = sizeFor(heightMeasureSpec, bounds.h)
        nativeView?.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
        )
        for (subview in owner.subviewList) {
            val child = subview.widget
            if (child.parent !== this) {
                continue
            }
            val rect = child.pixelRect()
            child.measure(
                MeasureSpec.makeMeasureSpec(rect.width(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(rect.height(), MeasureSpec.EXACTLY)
            )
        }
        setMeasuredDimension(width, height)
    }

    // A widget hosted by Android (the window's root, a cell in a native list) takes the size it is given.
    private fun adoptHostSize(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val bounds = owner.bounds
        var width = bounds.w
        var height = bounds.h
        if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) {
            width = MeasureSpec.getSize(widthMeasureSpec) / scale
        }
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            height = MeasureSpec.getSize(heightMeasureSpec) / scale
        }
        if (width == bounds.w && height == bounds.h) {
            return
        }
        val frame = owner.frame
        owner.frame = makeRect(frame.x0, frame.y0, width, height)
    }

    private fun sizeFor(spec: Int, points: Double): Int {
        if (MeasureSpec.getMode(spec) == MeasureSpec.EXACTLY) {
            return MeasureSpec.getSize(spec)
        }
        return (points * scale).roundToInt()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        layoutChildren()
    }

    internal fun layoutChildren() {
        nativeView?.let { native ->
            if (native.measuredWidth != width || native.measuredHeight != height || native.isLayoutRequested) {
                native.measure(
                    MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
                )
            }
            native.layout(0, 0, width, height)
        }
        for (subview in owner.subviewList) {
            subview.widget.place()
        }
    }

    // Puts this widget where its owner's frame is in its superview, unless a layout pass is running
    // (the Android layout that follows places everything) or Android hosts it elsewhere.
    internal fun placeInParent() {
        if (UIViewLayout.isRunning || parent !is UIViewWidget) {
            return
        }
        place()
        applyPresentation()
    }

    // A frame written inside a layout pass is placed by the Android layout that follows, which
    // re-measures and lays out only widgets marked for it: mark this one and every widget above it
    // (requestLayout is not allowed in the middle of a traversal, forceLayout is). Without the mark,
    // a view whose superview kept its size (a button's title and background after the button grew in
    // a later pass) stays where the previous layout put it.
    internal fun forceLayoutUpwards() {
        var view: View? = this
        while (view is UIViewWidget) {
            view.forceLayout()
            view = view.parent as? View
        }
    }

    private fun place() {
        if (parent !is UIViewWidget) {
            return
        }
        val rect = pixelRect()
        if (measuredWidth != rect.width() || measuredHeight != rect.height() || isLayoutRequested) {
            measure(
                MeasureSpec.makeMeasureSpec(rect.width(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(rect.height(), MeasureSpec.EXACTLY)
            )
        }
        layout(rect.left, rect.top, rect.right, rect.bottom)
        pivotX = rect.width() / 2f
        pivotY = rect.height() / 2f
    }

    // The owner's untransformed frame in the parent widget, in pixels: its centre and bounds size,
    // shifted by the superview's bounds origin (a scrolled view), each edge rounded to the grid.
    private fun pixelRect(): android.graphics.Rect {
        val layer = owner.layer
        val position = layer.presentedVector(UIViewAnimation.position)
        val bounds = layer.presentedVector(UIViewAnimation.bounds)
        val superLayer = owner.superview?.layer
        val superBounds = superLayer?.presentedVector(UIViewAnimation.bounds)
        val originX = superBounds?.get(0) ?: 0.0
        val originY = superBounds?.get(1) ?: 0.0
        val s = scale
        val left = ((position[0] - bounds[2] / 2 - originX) * s).roundToInt()
        val top = ((position[1] - bounds[3] / 2 - originY) * s).roundToInt()
        val right = ((position[0] + bounds[2] / 2 - originX) * s).roundToInt()
        val bottom = ((position[1] + bounds[3] / 2 - originY) * s).roundToInt()
        return android.graphics.Rect(left, top, max(right, left), max(bottom, top))
    }

    // Alpha, visibility and transform as they are on screen now (model plus running animations).
    internal fun applyPresentation() {
        val layer = owner.layer
        val now = AnimationClock.now()
        visibility = if (layer.isHidden) View.INVISIBLE else View.VISIBLE
        val opacity = layer.animatedValue("opacity", now) ?: layer.presentedVector(UIViewAnimation.opacity, now)[0]
        alpha = opacity.toFloat().coerceIn(0f, 1f)
        val transform = layer.presentedVector(UIViewAnimation.transform, now)
        val s = scale
        val scaleBoth = layer.animatedValue("transform.scale", now)
        translationX = ((layer.animatedValue("transform.translation.x", now) ?: transform[0]) * s).toFloat()
        translationY = ((layer.animatedValue("transform.translation.y", now) ?: transform[1]) * s).toFloat()
        scaleX = (layer.animatedValue("transform.scale.x", now) ?: scaleBoth ?: transform[2]).toFloat()
        scaleY = (layer.animatedValue("transform.scale.y", now) ?: scaleBoth ?: transform[3]).toFloat()
        val rotation = layer.animatedValue("transform.rotation.z", now) ?: layer.animatedValue("transform.rotation", now) ?: transform[4]
        this.rotation = Math.toDegrees(rotation).toFloat()
        invalidate()
    }

    //
    // Drawing
    //
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val shape = Path()
    private val shapeRect = RectF()

    override fun dispatchDraw(canvas: Canvas) {
        val layer = owner.layer
        val now = AnimationClock.now()
        val s = scale
        val width = width.toFloat()
        val height = height.toFloat()
        val radius = layer.presentedVector(UIViewAnimation.cornerRadius, now)[0] * s
        val background = layer.presentedVector(UIViewAnimation.backgroundColor, now)
        LayerRenderer.roundedRect(shape, shapeRect, 0f, 0f, width, height, radius.toFloat(), layer.maskedCorners)
        LayerRenderer.drawShadow(canvas, layer, shape, background, s, fillPaint)
        val clips = layer.masksToBounds
        val saved = canvas.save()
        if (clips) {
            canvas.clipPath(shape)
        }
        if (background[3] > 0) {
            fillPaint.reset()
            fillPaint.isAntiAlias = true
            fillPaint.color = LayerRenderer.argb(background)
            canvas.drawPath(shape, fillPaint)
        }
        drawOwnerContent(canvas)
        val drawingTime = drawingTime
        nativeView?.let { drawChild(canvas, it, drawingTime) }
        val bounds = layer.presentedVector(UIViewAnimation.bounds, now)
        for (sublayer in layer.sublayerList.toList()) {
            val view = sublayer.view
            if (view != null) {
                // drawChild draws whatever it is given: ViewGroup's own dispatchDraw is what skips
                // the children that are not visible, so a hidden view is skipped here.
                if (view.widget.parent === this && view.widget.visibility == View.VISIBLE) {
                    drawChild(canvas, view.widget, drawingTime)
                }
                continue
            }
            LayerRenderer.draw(canvas, sublayer, s, -bounds[0], -bounds[1], now)
        }
        canvas.restoreToCount(saved)
        LayerRenderer.drawBorder(canvas, layer, width, height, radius.toFloat(), s, strokePaint)
        drawCrossDissolve(canvas)
    }

    private fun drawOwnerContent(canvas: Canvas) {
        if (!drawsItself(owner.javaClass)) {
            return
        }
        val saved = canvas.save()
        val bounds = owner.bounds
        canvas.scale(scale.toFloat(), scale.toFloat())
        canvas.translate(-bounds.x0.toFloat(), -bounds.y0.toFloat())
        CGContext.withCurrent(CGContext(canvas)) {
            owner.draw(bounds)
        }
        canvas.restoreToCount(saved)
    }

    //
    // Cross dissolve (UIView.transition)
    //
    // What this widget showed before a change made in the current turn of the main loop (a window's
    // root swapped). iOS's cross dissolve starts from the last frame Core Animation committed, so
    // `rootViewController = x` then `UIView.transition(with: window)` fades from the old content.
    private var pictureBeforeChange: Bitmap? = null

    internal val crossDissolveSnapshot: Bitmap?
        get() {
            return crossDissolve?.bitmap
        }

    internal fun rememberPictureBeforeChange() {
        if (pictureBeforeChange != null) {
            return
        }
        pictureBeforeChange = picture() ?: return
        AnimationClock.post { pictureBeforeChange = null }
    }

    private fun picture(): Bitmap? {
        if (width <= 0 || height <= 0) {
            return null
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        return bitmap
    }

    internal fun beginCrossDissolve(duration: Double) {
        val bitmap = pictureBeforeChange ?: picture() ?: return
        pictureBeforeChange = null
        val dissolve = CrossDissolve(bitmap, AnimationClock.now(), duration)
        crossDissolve = dissolve
        AnimationClock.add(object : AnimationClock.Client {
            override fun tick(now: Double): Boolean {
                invalidate()
                if (now - dissolve.start < dissolve.duration && crossDissolve === dissolve) {
                    return true
                }
                if (crossDissolve === dissolve) {
                    crossDissolve = null
                }
                val ends = crossDissolveEnds.toList()
                crossDissolveEnds.clear()
                ends.forEach { it() }
                return false
            }
        })
        invalidate()
    }

    internal fun onCrossDissolveEnd(block: () -> Unit) {
        if (crossDissolve == null) {
            AnimationClock.post(block)
            return
        }
        crossDissolveEnds.add(block)
    }

    private fun drawCrossDissolve(canvas: Canvas) {
        val dissolve = crossDissolve ?: return
        val progress = ((AnimationClock.now() - dissolve.start) / dissolve.duration).coerceIn(0.0, 1.0)
        fillPaint.reset()
        fillPaint.alpha = ((1 - progress) * 255).roundToInt()
        canvas.drawBitmap(dissolve.bitmap, 0f, 0f, fillPaint)
    }

    private class CrossDissolve(
        val bitmap: Bitmap,
        val start: Double,
        val duration: Double
    )

    //
    // Touches
    //
    // Android hands touches to the widget at the top of a UIKit hierarchy; it hit-tests and
    // dispatches them the UIKit way. Widgets below never see Android's dispatch.
    @SuppressLint("ClickableViewAccessibility")
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (parent is UIViewWidget) {
            return false
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            touchSession?.cancel(event)
            touchSession = TouchSession(this)
        }
        val session = touchSession ?: return false
        session.handle(event)
        if (session.isOver) {
            touchSession = null
        }
        return true
    }

    // A point of this (root) widget's pixels in its owner's coordinates.
    internal fun pointFromPixels(x: Float, y: Float): CGPoint {
        val bounds = owner.bounds
        return makePoint(bounds.x0 + x / scale, bounds.y0 + y / scale)
    }

    // A point in owner's coordinates, in the pixels of its native view.
    internal fun pixelsFromPoint(point: CGPoint): FloatArray {
        val bounds = owner.bounds
        return floatArrayOf(((point.x - bounds.x0) * scale).toFloat(), ((point.y - bounds.y0) * scale).toFloat())
    }

    //
    // Accessibility
    //
    internal fun accessibilityDidChange() {
        importantForAccessibility = when {
            owner.accessibilityElementsHidden || owner.isCoveredByPresentation -> View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            owner.isAccessibilityElement -> View.IMPORTANT_FOR_ACCESSIBILITY_YES
            else -> View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        if (isAttachedToWindow) {
            sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
        }
    }

    // TalkBack's focus on the owner: on the native view when that is its node.
    private val accessibilityNode: View
        get() {
            return nativeView?.takeIf { isNativeViewAccessible } ?: this
        }

    internal val hasAccessibilityFocus: Boolean
        get() {
            return accessibilityNode.isAccessibilityFocused
        }

    // Moves TalkBack's focus to the owner; false when TalkBack is off or the widget is in no window.
    internal fun takeAccessibilityFocus(): Boolean {
        return accessibilityNode.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
    }

    private inner class WidgetAccessibility : AccessibilityDelegate() {

        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            val owner = owner
            if (!owner.isAccessibilityElement) {
                return
            }
            val traits = owner.accessibilityTraits
            val label = owner.accessibilityLabel
            // A switch is checked or not: UIKit's "1" or "0" is not read out as its state.
            val isOn = owner.accessibilityToggleState
            val value = owner.accessibilityValue?.takeUnless { isOn != null && (it == "1" || it == "0") }
            info.contentDescription = listOfNotNull(label, value?.takeIf { Build.VERSION.SDK_INT < 30 }).joinToString(", ")
            if (Build.VERSION.SDK_INT >= 30 && value != null) {
                info.stateDescription = value
            }
            if (Build.VERSION.SDK_INT >= 26) {
                info.hintText = owner.accessibilityHint
            }
            info.className = when {
                isOn != null -> "android.widget.Switch"
                traits.contains(UIAccessibilityTraits.button) || owner is UIControl -> "android.widget.Button"
                traits.contains(UIAccessibilityTraits.image) -> "android.widget.ImageView"
                traits.contains(UIAccessibilityTraits.staticText) -> "android.widget.TextView"
                else -> "android.view.View"
            }
            info.isSelected = traits.contains(UIAccessibilityTraits.selected)
            info.isEnabled = !traits.contains(UIAccessibilityTraits.notEnabled) && ((owner as? UIControl)?.isEnabled ?: true)
            if (Build.VERSION.SDK_INT >= 28) {
                info.isHeading = traits.contains(UIAccessibilityTraits.header)
                info.isScreenReaderFocusable = true
            }
            if (isOn != null) {
                info.isCheckable = true
                info.isChecked = isOn
            }
            // Only what a double tap does something to offers it: a text that just reads is not
            // announced as one to activate. A disabled one keeps its role and loses the action, as
            // an Android view does.
            val isActionable = isActionable(traits)
            info.isClickable = isActionable
            if (isActionable && info.isEnabled) {
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
            }
            owner.accessibilityCustomActions?.forEachIndexed { index, action ->
                info.addAction(AccessibilityNodeInfo.AccessibilityAction(customActionBase + index, action.name))
            }
        }

        override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
            val owner = owner
            val custom = owner.accessibilityCustomActions?.getOrNull(action - customActionBase)
            if (custom != null) {
                return custom.perform()
            }
            if (action != AccessibilityNodeInfo.ACTION_CLICK) {
                return super.performAccessibilityAction(host, action, args)
            }
            if (owner.accessibilityActivate()) {
                return true
            }
            return activateByTap()
        }
    }

    // What a tap in the middle of the owner would do: a control's touch up inside, or the tap
    // recognizer of the owner or of a view above it.
    private fun activateByTap(): Boolean {
        val control = owner as? UIControl
        if (control != null && control.isEnabled) {
            control.sendActions(`for` = UIControl.Event.touchUpInside)
            return true
        }
        val activate = tapActivation() ?: return false
        activate()
        return true
    }

    // What a tap on the owner reaches first on the way up: an enabled tap recognizer, or the table
    // or collection that selects the row the owner is in.
    private fun tapActivation(): (() -> Unit)? {
        var view: UIView? = owner
        while (view != null) {
            val above = view
            val tap = above.gestureRecognizerList.firstOrNull { it is UITapGestureRecognizer && it.isEnabled }
            if (tap != null) {
                return { tap.fireAsActivation() }
            }
            if (above.selectsRow(containing = owner)) {
                return { above.selectRow(containing = owner) }
            }
            view = above.superview
        }
        return null
    }

    // Whether activating the owner does anything: a control, a button or a link by its traits, an
    // accessibilityActivate of its own, a tap recognizer on it or above it, or a row that selects.
    private fun isActionable(traits: UIAccessibilityTraits): Boolean {
        if (owner is UIControl || traits.contains(UIAccessibilityTraits.button) || traits.contains(UIAccessibilityTraits.link)) {
            return true
        }
        return activatesItself(owner.javaClass) || tapActivation() != null
    }

    companion object {

        // The Android views that draw what a UIView shows (a label's text, an image view's picture, a
        // field's text, a picker's values, a PDF's pages), by class name. A recorder that hides content
        // by view class (a session replay) has to hide these: none is a TextView or an ImageView but
        // the field's.
        val contentClassNames: List<String> = listOf(
            UILabelTextView::class.java.name,
            UIImageViewContent::class.java.name,
            UITextInputEditText::class.java.name,
            UIDatePickerWheels::class.java.name,
            UIDatePickerCalendar::class.java.name,
            PDFKit.PDFPagesWidget::class.java.name,
        )

        private const val customActionBase = 0x0C0C0000

        private val drawingClasses = java.util.concurrent.ConcurrentHashMap<Class<*>, Boolean>()
        private val activatingClasses = java.util.concurrent.ConcurrentHashMap<Class<*>, Boolean>()

        // Whether a UIView subclass overrides accessibilityActivate().
        private fun activatesItself(type: Class<*>): Boolean {
            return activatingClasses.getOrPut(type) {
                runCatching { type.getMethod("accessibilityActivate").declaringClass != UIView::class.java }.getOrDefault(false)
            }
        }

        // Whether a UIView subclass overrides draw(_ rect:): only those get a CGContext.
        private fun drawsItself(type: Class<*>): Boolean {
            return drawingClasses.getOrPut(type) {
                runCatching { type.getMethod("draw", CGRect::class.java).declaringClass != UIView::class.java }.getOrDefault(false)
            }
        }
    }
}
