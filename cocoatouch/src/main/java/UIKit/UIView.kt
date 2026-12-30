package UIKit

import Foundation.*
import UIKit.android.combinedRawValue
import UIKit.android.TextRendering
import UIKit.android.UIViewAnimation
import UIKit.android.UIViewLayout
import UIKit.android.UIViewWidget
import UIKit.android.boundPoint
import UIKit.android.boundRect
import UIKit.android.h
import UIKit.android.makePoint
import UIKit.android.makeRect
import UIKit.android.makeSize
import UIKit.android.w
import UIKit.android.x0
import UIKit.android.y0
import UIKit.autolayout.LayoutEngine
import android.view.ViewGroup
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min


// UIKit's view over one Android ViewGroup (widget). Geometry lives in the layer, in points; the
// widget places its child widgets at their views' frames and draws what the layer says.
//
// A subclass that shows a native Android view (a label's TextView, a field's EditText) installs it
// with `widget.installNativeView(view)`: it fills the bounds, under the subviews. It reports its size
// to Auto Layout by overriding `intrinsicContentSize` (helped by `widget.nativeSizeThatFits(size)`),
// and calls `invalidateIntrinsicContentSize()` when its content changes.
open class UIView : UIResponder, UICoordinateSpace, UIViewProtocol {

    val layer: CALayer
    val widget: UIViewWidget

    // Auto Layout's per-view state, owned by UIKit.autolayout.
    @JvmField internal var autoLayoutStorage: Any? = null

    // The controller whose root view this is (set by UIViewController): the next responder, and the
    // receiver of viewWillLayoutSubviews/viewDidLayoutSubviews.
    @JvmField internal var owningController: UIResponder? = null
    @JvmField internal var willLayoutSubviews: (() -> Unit)? = null
    @JvmField internal var didLayoutSubviews: (() -> Unit)? = null

    // Set on a layout root by UIWindow (the window's insets); every view derives its own from it.
    @JvmField internal var rootSafeAreaInsets: UIEdgeInsets = UIEdgeInsets.zero

    @JvmField internal var needsLayout = true
    @JvmField internal var needsUpdateConstraints = true
    @JvmField internal val subviewList = ArrayList<UIView>()
    @JvmField internal val gestureRecognizerList = ArrayList<UIGestureRecognizer>()
    private var superviewStorage: UIView? = null
    private var tintColorStorage: UIColor? = null
    private var tintAdjustmentModeStorage = TintAdjustmentMode.automatic

    constructor(frame: CGRect) : super() {
        layer = CALayer()
        layer.view = this
        layer.positionX = frame.x0 + frame.w / 2
        layer.positionY = frame.y0 + frame.h / 2
        layer.boundsWidth = frame.w
        layer.boundsHeight = frame.h
        layer.noteFrame(frame)
        widget = UIViewWidget(UIApplication.shared.context, this)
    }

    constructor() : this(frame = makeRect(0.0, 0.0, 0.0, 0.0))

    // As a xib builds it: the builder puts the xib's frame in the coder under "frame" (when it has
    // one) so a subclass's init sees its size, then sets the other properties.
    constructor(coder: NSCoder) : this(frame = coder.decodeObject(forKey = "frame") as? CGRect ?: makeRect(0.0, 0.0, 0.0, 0.0))

    //
    // Geometry
    //
    override val uiView: UIView
        get() {
            return this
        }

    open var frame: CGRect
        get() {
            return boundRect(layer.frame) { frame = it }
        }
        set(value) {
            layer.frame = value
        }

    override var bounds: CGRect
        get() {
            return boundRect(layer.bounds) { bounds = it }
        }
        set(value) {
            layer.bounds = value
        }

    open var center: CGPoint
        get() {
            return boundPoint(layer.position) { center = it }
        }
        set(value) {
            layer.position = value
        }

    open var transform: CGAffineTransform
        get() {
            return layer.affineTransform()
        }
        set(value) {
            layer.setAffineTransform(value)
        }

    //
    // Appearance
    //
    open var alpha: CGFloat
        get() {
            return layer.opacity.toDouble()
        }
        set(value) {
            layer.opacity = value.coerceIn(0.0, 1.0).toFloat()
        }

    open var isHidden: Boolean
        get() {
            return layer.isHidden
        }
        set(value) {
            if (value == layer.isHidden) {
                return
            }
            layer.isHidden = value
            // A stack view arranges by what is shown.
            LayoutEngine.invalidate(view = this)
            superview?.markNeedsLayout()
        }

    open var backgroundColor: UIColor? = null
        set(value) {
            field = value
            layer.backgroundColor = value?.cgColor
        }

    // Inherited: a view without its own takes its superview's, and the app's default at the top.
    open var tintColor: UIColor?
        get() {
            if (tintAdjustmentMode == TintAdjustmentMode.dimmed) {
                return UIView.dimmedTintColor
            }
            return tintColorStorage ?: superview?.tintColor ?: UIView.defaultTintColor
        }
        set(value) {
            val old = tintColor
            tintColorStorage = value
            if (old != tintColor) {
                propagateTintColorChange()
            }
        }

    open fun tintColorDidChange() {}

    // Inherited while automatic: a view takes its superview's, and normal at the top. Dimmed greys the tint.
    open var tintAdjustmentMode: TintAdjustmentMode
        get() {
            if (tintAdjustmentModeStorage != TintAdjustmentMode.automatic) {
                return tintAdjustmentModeStorage
            }
            return superview?.tintAdjustmentMode ?: TintAdjustmentMode.normal
        }
        set(value) {
            tintAdjustmentModeStorage = value
            propagateTintAdjustmentChange()
        }

    open var clipsToBounds: Boolean
        get() {
            return layer.masksToBounds
        }
        set(value) {
            layer.masksToBounds = value
        }

    open var isUserInteractionEnabled: Boolean = true

    open var contentMode: ContentMode = ContentMode.scaleToFill
        set(value) {
            field = value
            widget.invalidate()
        }

    open var tag: Int = 0

    open var isOpaque: Boolean = true

    open var autoresizesSubviews: Boolean = true

    open var autoresizingMask: AutoresizingMask = AutoresizingMask()

    //
    // Hierarchy
    //
    open val superview: UIView?
        get() {
            return superviewStorage
        }

    open val subviews: List<UIView>
        get() {
            return subviewList.toList()
        }

    // The window at the top of this view's hierarchy, if the top is a window.
    open val window: UIWindow?
        get() {
            return rootView() as? UIWindow
        }

    // Out of every superview and window: what UIKit holds it by is gone.
    internal override val mayBeReleased: Boolean
        get() {
            return superview == null && window == null
        }

    override val next: UIResponder?
        get() {
            return owningController ?: superview
        }

    open fun addSubview(view: UIView) {
        if (view.superview === this) {
            return bringSubviewToFront(view)
        }
        insertSubview(view, at = subviewList.size)
    }

    open fun insertSubview(view: UIView, at: Int) {
        if (view === this) {
            return
        }
        val index = min(max(at, 0), subviewList.size - if (view.superview === this) 1 else 0)
        if (view.superview === this) {
            return reorder(view, index)
        }
        move(view, index)
    }

    // insertSubview(_:aboveSubview:) and insertSubview(_:belowSubview:) in one function, since
    // Kotlin cannot overload by label: name the one Swift names.
    fun insertSubview(view: UIView, aboveSubview: UIView? = null, belowSubview: UIView? = null) {
        val others = subviewList.filter { it !== view }
        if (belowSubview != null) {
            val index = others.indexOf(belowSubview)
            return insertSubview(view, at = if (index < 0) 0 else index)
        }
        val index = others.indexOf(aboveSubview)
        insertSubview(view, at = if (index < 0) others.size else index + 1)
    }

    open fun bringSubviewToFront(view: UIView) {
        if (view.superview !== this) {
            return
        }
        reorder(view, subviewList.size - 1)
    }

    open fun sendSubviewToBack(view: UIView) {
        if (view.superview !== this) {
            return
        }
        reorder(view, 0)
    }

    open fun removeFromSuperview() {
        val old = superview ?: return
        val oldWindow = window
        willMove(toSuperview = null)
        if (oldWindow != null) {
            notifyWillMove(toWindow = null)
        }
        old.willRemoveSubview(this)
        if (UIResponder.current is UIView && (UIResponder.current as UIView).isDescendant(of = this)) {
            UIResponder.current?.resignFirstResponder()
        }
        old.subviewList.remove(this)
        layer.detach()
        (widget.parent as? ViewGroup)?.removeView(widget)
        superviewStorage = null
        removeConstraintsLeaving(old)
        LayoutEngine.invalidate(view = this)
        LayoutEngine.invalidate(view = old)
        old.markNeedsLayout()
        if (oldWindow != null) {
            dropAnimationsOffWindow()
            notifyDidMoveToWindow()
        }
        didMoveToSuperview()
        if (tintColorStorage == null) {
            propagateTintColorChange()
        }
    }

    open fun isDescendant(of: UIView): Boolean {
        var view: UIView? = this
        while (view != null) {
            if (view === of) {
                return true
            }
            view = view.superview
        }
        return false
    }

    open fun viewWithTag(tag: Int): UIView? {
        if (this.tag == tag) {
            return this
        }
        for (subview in subviewList) {
            val found = subview.viewWithTag(tag)
            if (found != null) {
                return found
            }
        }
        return null
    }

    open fun willMove(toSuperview: UIView?) {}

    open fun didMoveToSuperview() {}

    open fun willMove(toWindow: UIWindow?) {}

    open fun didMoveToWindow() {}

    open fun didAddSubview(subview: UIView) {}

    open fun willRemoveSubview(subview: UIView) {}

    //
    // Layout
    //
    open var translatesAutoresizingMaskIntoConstraints: Boolean = true
        set(value) {
            if (value == field) {
                return
            }
            field = value
            LayoutEngine.invalidate(view = this)
        }

    open val intrinsicContentSize: CGSize
        get() {
            return makeSize(UIView.noIntrinsicMetric, UIView.noIntrinsicMetric)
        }

    open fun invalidateIntrinsicContentSize() {
        LayoutEngine.invalidate(view = this)
        markNeedsLayout()
        superview?.markNeedsLayout()
    }

    // The system's font size or display size changed: whatever was measured with the old one is
    // measured again, here and below. A view that keeps text measurements drops them first.
    // A table or a collection: whether a touch on view, which is inside it, selects a row, and
    // that selection. TalkBack's activation of a row goes through them (UIViewWidget).
    internal open fun selectsRow(containing: UIView): Boolean {
        return false
    }

    internal open fun selectRow(containing: UIView) {}

    private var textMetricsGeneration = TextRendering.generation

    internal open fun textMetricsDidChange() {
        textMetricsGeneration = TextRendering.generation
        invalidateIntrinsicContentSize()
        for (subview in subviewList.toList()) {
            subview.textMetricsDidChange()
        }
    }

    open fun sizeThatFits(size: CGSize): CGSize {
        return bounds.size
    }

    open fun sizeToFit() {
        val size = sizeThatFits(bounds.size)
        val frame = frame
        this.frame = makeRect(frame.x0, frame.y0, size.width, size.height)
    }

    open fun setNeedsLayout() {
        markNeedsLayout()
        LayoutEngine.invalidate(view = this)
    }

    open fun layoutIfNeeded() {
        UIViewLayout.layoutIfNeeded(this)
    }

    // The engine's frames are already in place when this runs: an override adjusts what they leave.
    open fun layoutSubviews() {}

    open fun updateConstraints() {}

    open fun setNeedsUpdateConstraints() {
        needsUpdateConstraints = true
        markNeedsLayout()
        LayoutEngine.invalidate(view = this)
    }

    open fun updateConstraintsIfNeeded() {
        UIViewLayout.updateConstraints(this)
    }

    open val safeAreaInsets: UIEdgeInsets
        get() {
            return UIViewLayout.safeAreaInsets(this)
        }

    open fun safeAreaInsetsDidChange() {}

    private var layoutMarginsStorage = UIEdgeInsets(top = 8.0, left = 8.0, bottom = 8.0, right = 8.0)

    open var layoutMargins: UIEdgeInsets
        get() {
            return layoutMarginsStorage.bound { layoutMargins = it }
        }
        set(value) {
            if (value == layoutMarginsStorage) {
                return
            }
            layoutMarginsStorage = value.copy()
            layoutMarginsDidChange()
            LayoutEngine.invalidate(view = this)
            markNeedsLayout()
        }

    // Leading is left: the app is laid out left to right.
    open var directionalLayoutMargins: NSDirectionalEdgeInsets
        get() {
            val margins = layoutMarginsStorage
            return NSDirectionalEdgeInsets(top = margins.top, leading = margins.left, bottom = margins.bottom, trailing = margins.right)
                .bound { directionalLayoutMargins = it }
        }
        set(value) {
            layoutMargins = UIEdgeInsets(top = value.top, left = value.leading, bottom = value.bottom, right = value.trailing)
        }

    open var preservesSuperviewLayoutMargins: Boolean = false

    open var insetsLayoutMarginsFromSafeArea: Boolean = true

    open fun layoutMarginsDidChange() {}

    open val alignmentRectInsets: UIEdgeInsets
        get() {
            return UIEdgeInsets.zero
        }

    open fun alignmentRect(forFrame: CGRect): CGRect {
        val insets = alignmentRectInsets
        return makeRect(
            forFrame.x0 + insets.left,
            forFrame.y0 + insets.top,
            forFrame.w - insets.left - insets.right,
            forFrame.h - insets.top - insets.bottom
        )
    }

    open fun frame(forAlignmentRect: CGRect): CGRect {
        val insets = alignmentRectInsets
        return makeRect(
            forAlignmentRect.x0 - insets.left,
            forAlignmentRect.y0 - insets.top,
            forAlignmentRect.w + insets.left + insets.right,
            forAlignmentRect.h + insets.top + insets.bottom
        )
    }

    //
    // Drawing
    //
    // Called with a CGContext over the widget's canvas, in points, under the subviews.
    open fun draw(rect: CGRect) {}

    open fun setNeedsDisplay() {
        widget.invalidate()
    }

    open fun awakeFromNib() {}

    //
    // Traits
    //
    open var overrideUserInterfaceStyle: UIUserInterfaceStyle = UIUserInterfaceStyle.unspecified
        set(value) {
            val previous = traitCollection
            field = value
            notifyTraitChange(previous)
        }

    open val traitCollection: UITraitCollection
        get() {
            var view: UIView? = this
            while (view != null) {
                if (view.overrideUserInterfaceStyle != UIUserInterfaceStyle.unspecified) {
                    return UITraitCollection(userInterfaceStyle = view.overrideUserInterfaceStyle)
                }
                view = view.superview
            }
            return UITraitCollection.current
        }

    open fun traitCollectionDidChange(previousTraitCollection: UITraitCollection?) {}

    //
    // Coordinates and touches
    //
    // convert(_:to:) and convert(_:from:) are one function: name the label Swift writes.
    override fun convert(point: CGPoint, to: UICoordinateSpace?, from: UICoordinateSpace?): CGPoint {
        if (from !== UICoordinateSpaceUnspecified) {
            return convertPoint(point, from = from)
        }
        val target = (if (to === UICoordinateSpaceUnspecified) null else to) ?: rootView()
        val screen = toScreen(point)
        if (target is UIView) {
            return target.fromScreen(screen)
        }
        // The only other space is the screen's.
        return screen
    }

    private fun convertPoint(point: CGPoint, from: UICoordinateSpace?): CGPoint {
        val source = from ?: rootView()
        if (source is UIView) {
            return fromScreen(source.toScreen(point))
        }
        return source.convert(point, to = this)
    }

    override fun convert(rect: CGRect, to: UICoordinateSpace?, from: UICoordinateSpace?): CGRect {
        return mapRect(rect) { convert(it, to = to, from = from) }
    }

    open fun hitTest(point: CGPoint, with: UIEvent?): UIView? {
        if (isHidden || !isUserInteractionEnabled || alpha < 0.01) {
            return null
        }
        if (!point(inside = point, with = with)) {
            return null
        }
        for (subview in subviewList.reversed()) {
            val hit = subview.hitTest(subview.fromSuperview(point), with = with)
            if (hit != null) {
                return hit
            }
        }
        return this
    }

    open fun point(inside: CGPoint, with: UIEvent?): Boolean {
        val bounds = bounds
        return inside.x >= bounds.x0 && inside.x < bounds.x0 + bounds.w && inside.y >= bounds.y0 && inside.y < bounds.y0 + bounds.h
    }

    open var gestureRecognizers: List<UIGestureRecognizer>?
        get() {
            if (gestureRecognizerList.isEmpty()) {
                return null
            }
            return gestureRecognizerList.toList()
        }
        set(value) {
            for (recognizer in gestureRecognizerList.toList()) {
                removeGestureRecognizer(recognizer)
            }
            for (recognizer in value ?: listOf()) {
                addGestureRecognizer(recognizer)
            }
        }

    open fun addGestureRecognizer(gestureRecognizer: UIGestureRecognizer) {
        gestureRecognizer.view?.removeGestureRecognizer(gestureRecognizer)
        gestureRecognizerList.add(gestureRecognizer)
        gestureRecognizer.view = this
    }

    open fun removeGestureRecognizer(gestureRecognizer: UIGestureRecognizer) {
        if (!gestureRecognizerList.remove(gestureRecognizer)) {
            return
        }
        gestureRecognizer.view = null
    }

    open fun gestureRecognizerShouldBegin(gestureRecognizer: UIGestureRecognizer): Boolean {
        return true
    }

    // Asks the first responder inside this view to resign; with force it resigns whatever it answers.
    open fun endEditing(force: Boolean): Boolean {
        val responder = UIResponder.current as? UIView ?: return true
        if (!responder.isDescendant(of = this)) {
            return true
        }
        if (responder.resignFirstResponder()) {
            return true
        }
        if (!force) {
            return false
        }
        UIResponder.current = null
        return true
    }

    //
    // Accessibility (read by the widget's AccessibilityDelegate)
    //
    open var isAccessibilityElement: Boolean = false
        set(value) {
            field = value
            widget.accessibilityDidChange()
        }

    open var accessibilityLabel: String? = null
        set(value) {
            field = value
            widget.accessibilityDidChange()
        }

    open var accessibilityValue: String? = null
        set(value) {
            field = value
            widget.accessibilityDidChange()
        }

    open var accessibilityHint: String? = null
        set(value) {
            field = value
            widget.accessibilityDidChange()
        }

    open var accessibilityIdentifier: String? = null

    open var accessibilityTraits: UIAccessibilityTraits = UIAccessibilityTraits.none
        get() {
            return field.bound { accessibilityTraits = it }
        }
        set(value) {
            field = value.copy()
            widget.accessibilityDidChange()
        }

    open var accessibilityElementsHidden: Boolean = false
        set(value) {
            field = value
            widget.accessibilityDidChange()
        }

    open var accessibilityCustomActions: List<UIAccessibilityCustomAction>? = null
        set(value) {
            field = value
            widget.accessibilityDidChange()
        }

    // What a double tap with VoiceOver (TalkBack) does; false lets the default (a tap) happen.
    open fun accessibilityActivate(): Boolean {
        return false
    }

    // On or off, for a view that is one or the other (a switch): TalkBack says it as a checked state.
    internal open val accessibilityToggleState: Boolean?
        get() {
            return null
        }

    // Set by a presentation over this view, as UIKit's modal view: TalkBack reaches nothing in it.
    internal var isCoveredByPresentation: Boolean = false
        set(value) {
            field = value
            widget.accessibilityDidChange()
        }

    //
    // Internals shared with the widget, the layout pass and the layer
    //
    internal fun rootView(): UIView {
        var view = this
        while (true) {
            view = view.superview ?: return view
        }
    }

    // Inside a pass the pass itself picks the mark up; outside, Android's next layout runs one.
    internal fun markNeedsLayout() {
        needsLayout = true
        if (UIViewLayout.isRunning) {
            return
        }
        widget.requestLayout()
    }

    // The subview index a layer index of this view's layer corresponds to.
    internal fun subviewCountBefore(layerIndex: Int): Int {
        var count = 0
        val sublayers = layer.sublayerList
        for (index in 0 until min(layerIndex, sublayers.size)) {
            if (sublayers[index].view != null) {
                count += 1
            }
        }
        return count
    }

    // Where a subview's widget is added: this widget, unless a subclass hosts its subviews' widgets
    // itself (a list that recycles them), which returns null.
    internal open fun widgetContainer(forSubview: UIView): ViewGroup? {
        return widget
    }

    internal fun layerDidChange(key: String) {
        when (key) {
            UIViewAnimation.opacity, UIViewAnimation.transform, "hidden", "animations" -> widget.applyPresentation()
            else -> widget.invalidate()
        }
    }

    internal fun geometryDidChange(oldWidth: Double, oldHeight: Double, originChanged: Boolean, positionChanged: Boolean) {
        val bounds = bounds
        val sizeChanged = oldWidth != bounds.w || oldHeight != bounds.h
        if (sizeChanged) {
            UIViewLayout.autoresizeSubviews(this, oldWidth, oldHeight)
            markNeedsLayout()
            UIViewLayout.frameChangedByCode(this)
        }
        if (positionChanged && !sizeChanged) {
            UIViewLayout.frameChangedByCode(this)
        }
        if (originChanged) {
            widget.layoutChildren()
        }
        if (UIViewLayout.isRunning && (sizeChanged || positionChanged)) {
            widget.forceLayoutUpwards()
        }
        widget.placeInParent()
        widget.invalidate()
    }

    internal fun presentationDidChange() {
        widget.applyPresentation()
        widget.placeInParent()
        widget.layoutChildren()
        widget.invalidate()
    }

    // Local point to the superview's coordinates, through center, bounds and transform as UIKit does.
    internal fun toSuperview(point: CGPoint): CGPoint {
        val layer = layer
        val dx = point.x - (layer.boundsX + layer.boundsWidth / 2)
        val dy = point.y - (layer.boundsY + layer.boundsHeight / 2)
        val m = layer.transformStorage
        return makePoint(
            layer.positionX + m.a * dx + m.c * dy + m.tx,
            layer.positionY + m.b * dx + m.d * dy + m.ty
        )
    }

    internal fun fromSuperview(point: CGPoint): CGPoint {
        val layer = layer
        val m = layer.transformStorage
        val x = point.x - layer.positionX - m.tx
        val y = point.y - layer.positionY - m.ty
        val determinant = m.a * m.d - m.b * m.c
        if (determinant == 0.0) {
            return makePoint(layer.boundsX + layer.boundsWidth / 2, layer.boundsY + layer.boundsHeight / 2)
        }
        val localX = (m.d * x - m.c * y) / determinant
        val localY = (-m.b * x + m.a * y) / determinant
        return makePoint(localX + layer.boundsX + layer.boundsWidth / 2, localY + layer.boundsY + layer.boundsHeight / 2)
    }

    // Screen coordinates: the root view's frame is where it is on the screen.
    internal fun toScreen(point: CGPoint): CGPoint {
        var current = point
        var view: UIView? = this
        while (view != null) {
            current = view.toSuperview(current)
            view = view.superview
        }
        return current
    }

    internal fun fromScreen(point: CGPoint): CGPoint {
        val chain = ArrayList<UIView>()
        var view: UIView? = this
        while (view != null) {
            chain.add(view)
            view = view.superview
        }
        var current = point
        for (index in chain.indices.reversed()) {
            current = chain[index].fromSuperview(current)
        }
        return current
    }

    private fun mapRect(rect: CGRect, map: (CGPoint) -> CGPoint): CGRect {
        val corners = listOf(
            map(makePoint(rect.x0, rect.y0)),
            map(makePoint(rect.x0 + rect.w, rect.y0)),
            map(makePoint(rect.x0, rect.y0 + rect.h)),
            map(makePoint(rect.x0 + rect.w, rect.y0 + rect.h))
        )
        val minX = corners.minOf { it.x }
        val minY = corners.minOf { it.y }
        val width = corners.maxOf { it.x } - minX
        val height = corners.maxOf { it.y } - minY
        // Between views with no transform the rect only moves, and UIKit keeps its size as it is;
        // the corners carry the float error of the walk through every superview.
        val tolerance = 1e-6
        if (abs(width - rect.w) < tolerance && abs(height - rect.h) < tolerance) {
            return makeRect(minX, minY, rect.w, rect.h)
        }
        return makeRect(minX, minY, width, height)
    }

    private fun move(view: UIView, index: Int) {
        val oldWindow = view.window
        val newWindow = window
        view.willMove(toSuperview = this)
        if (oldWindow !== newWindow) {
            view.notifyWillMove(toWindow = newWindow)
        }
        val old = view.superview
        if (old != null) {
            old.willRemoveSubview(view)
            old.subviewList.remove(view)
            old.markNeedsLayout()
            LayoutEngine.invalidate(view = old)
        }
        (view.widget.parent as? ViewGroup)?.removeView(view.widget)
        val layerIndex = if (index < subviewList.size) layer.sublayerList.indexOf(subviewList[index].layer) else layer.sublayerList.size
        subviewList.add(index, view)
        view.layer.attach(to = layer, at = layerIndex)
        view.superviewStorage = this
        widgetContainer(forSubview = view)?.addView(view.widget, widget.childIndex(forSubviewAt = index))
        LayoutEngine.invalidate(view = view)
        markNeedsLayout()
        if (oldWindow !== newWindow) {
            if (newWindow == null) {
                view.dropAnimationsOffWindow()
            }
            view.notifyDidMoveToWindow()
        }
        view.didMoveToSuperview()
        didAddSubview(view)
        if (view.tintColorStorage == null) {
            view.propagateTintColorChange()
        }
    }

    private fun reorder(view: UIView, index: Int) {
        subviewList.remove(view)
        subviewList.add(index, view)
        val sublayers = layer.sublayerList
        sublayers.remove(view.layer)
        val next = subviewList.getOrNull(index + 1)
        sublayers.add(if (next == null) sublayers.size else sublayers.indexOf(next.layer), view.layer)
        widget.reorderChild(view.widget, widget.childIndex(forSubviewAt = index))
        widget.invalidate()
    }

    private fun notifyWillMove(toWindow: UIWindow?) {
        willMove(toWindow = toWindow)
        (owningController as? UIViewController)?.viewWillMove(toWindow = toWindow)
        for (subview in subviewList.toList()) {
            subview.notifyWillMove(toWindow = toWindow)
        }
    }

    private fun notifyDidMoveToWindow() {
        // In no window when the system's font size changed (a cell in the pool, a screen not yet
        // shown): it is told now, before it is laid out.
        if (window != null && textMetricsGeneration != TextRendering.generation) {
            textMetricsDidChange()
        }
        didMoveToWindow()
        (owningController as? UIViewController)?.viewDidMoveToWindow()
        for (subview in subviewList.toList()) {
            subview.notifyDidMoveToWindow()
        }
    }

    // A layer's explicit animations end when it leaves the window, as on iOS.
    private fun dropAnimationsOffWindow() {
        dropAnimations(layer)
    }

    // Off the window, Core Animation removes a layer's animations, UIView.animate's included: their
    // completions come with finished false, and nothing keeps the layer running.
    private fun dropAnimations(layer: CALayer) {
        if (layer.animations.isNotEmpty()) {
            layer.animations.clear()
            layer.changed("animations")
        }
        UIViewAnimation.remove(layer, key = null)
        for (sublayer in layer.sublayerList.toList()) {
            dropAnimations(sublayer)
        }
    }

    private fun propagateTintAdjustmentChange() {
        tintColorDidChange()
        for (subview in subviewList.toList()) {
            if (subview.tintAdjustmentModeStorage == TintAdjustmentMode.automatic) {
                subview.propagateTintAdjustmentChange()
            }
        }
    }

    private fun propagateTintColorChange() {
        tintColorDidChange()
        for (subview in subviewList.toList()) {
            if (subview.tintColorStorage == null) {
                subview.propagateTintColorChange()
            }
        }
    }

    private fun notifyTraitChange(previous: UITraitCollection) {
        if (previous == traitCollection) {
            return
        }
        traitCollectionDidChange(previous)
        for (subview in subviewList.toList()) {
            subview.notifyTraitChange(previous)
        }
    }

    //
    // Nested types
    //
    class AutoresizingMask(rawValue: Int) : OptionSet<AutoresizingMask>(rawValue) {

        constructor(vararg members: AutoresizingMask) : this(combinedRawValue(members))

        override fun make(rawValue: Int): AutoresizingMask {
            return AutoresizingMask(rawValue)
        }

        companion object {

            val flexibleLeftMargin: AutoresizingMask
                get() = AutoresizingMask(1 shl 0)

            val flexibleWidth: AutoresizingMask
                get() = AutoresizingMask(1 shl 1)

            val flexibleRightMargin: AutoresizingMask
                get() = AutoresizingMask(1 shl 2)

            val flexibleTopMargin: AutoresizingMask
                get() = AutoresizingMask(1 shl 3)

            val flexibleHeight: AutoresizingMask
                get() = AutoresizingMask(1 shl 4)

            val flexibleBottomMargin: AutoresizingMask
                get() = AutoresizingMask(1 shl 5)
        }
    }

    class AnimationOptions(rawValue: Int) : OptionSet<AnimationOptions>(rawValue) {

        constructor(vararg members: AnimationOptions) : this(combinedRawValue(members))

        override fun make(rawValue: Int): AnimationOptions {
            return AnimationOptions(rawValue)
        }

        internal val curve: Int
            get() {
                return (rawValue shr 16) and 3
            }

        internal val transition: Int
            get() {
                return (rawValue shr 20) and 7
            }

        companion object {

            val layoutSubviews: AnimationOptions
                get() = AnimationOptions(1 shl 0)

            val allowUserInteraction: AnimationOptions
                get() = AnimationOptions(1 shl 1)

            val beginFromCurrentState: AnimationOptions
                get() = AnimationOptions(1 shl 2)

            val repeat: AnimationOptions
                get() = AnimationOptions(1 shl 3)

            val autoreverse: AnimationOptions
                get() = AnimationOptions(1 shl 4)

            val curveEaseInOut: AnimationOptions
                get() = AnimationOptions(0 shl 16)

            val curveEaseIn: AnimationOptions
                get() = AnimationOptions(1 shl 16)

            val curveEaseOut: AnimationOptions
                get() = AnimationOptions(2 shl 16)

            val curveLinear: AnimationOptions
                get() = AnimationOptions(3 shl 16)

            val transitionNone: AnimationOptions
                get() = AnimationOptions(0 shl 20)

            val transitionCrossDissolve: AnimationOptions
                get() = AnimationOptions(5 shl 20)
        }
    }

    enum class TintAdjustmentMode(val rawValue: Int) {
        automatic(0),
        normal(1),
        dimmed(2)
    }

    enum class ContentMode(val rawValue: Int) {
        scaleToFill(0),
        scaleAspectFit(1),
        scaleAspectFill(2),
        redraw(3),
        center(4),
        top(5),
        bottom(6),
        left(7),
        right(8),
        topLeft(9),
        topRight(10),
        bottomLeft(11),
        bottomRight(12);

        companion object {
            operator fun invoke(rawValue: Int): ContentMode? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    companion object {

        const val noIntrinsicMetric: CGFloat = -1.0

        val layoutFittingCompressedSize: CGSize
            get() = makeSize(0.0, 0.0)

        val layoutFittingExpandedSize: CGSize
            get() = makeSize(10_000_000.0, 10_000_000.0)

        // The tint a view gets when nothing above it sets one: UIKit's system blue.
        // What a dimmed tint shows: UIKit's grey.
        internal val dimmedTintColor: UIColor = UIColor(white = 0.56, alpha = 1.0)

        internal val defaultTintColor: UIColor
            get() = UIColor.systemBlue

        val areAnimationsEnabled: Boolean
            get() = UIViewAnimation.areAnimationsEnabled

        fun setAnimationsEnabled(enabled: Boolean) {
            UIViewAnimation.areAnimationsEnabled = enabled
        }

        fun performWithoutAnimation(actionsWithoutAnimation: () -> Unit) {
            UIViewAnimation.performWithoutAnimation(actionsWithoutAnimation)
        }

        // `UIView.animate(withDuration = 0.2) { ... }`: Kotlin gives a trailing lambda to the last
        // parameter, so each Swift signature with a defaulted completion has a form that ends at
        // animations, and one that takes completion.
        fun animate(withDuration: TimeInterval, animations: () -> Unit) {
            animate(withDuration = withDuration, delay = 0.0, options = AnimationOptions(), animations = animations, completion = null)
        }

        fun animate(withDuration: TimeInterval, animations: () -> Unit, completion: ((Boolean) -> Unit)?) {
            animate(withDuration = withDuration, delay = 0.0, options = AnimationOptions(), animations = animations, completion = completion)
        }

        fun animate(withDuration: TimeInterval, delay: TimeInterval, options: AnimationOptions = AnimationOptions(), animations: () -> Unit) {
            animate(withDuration = withDuration, delay = delay, options = options, animations = animations, completion = null)
        }

        fun animate(
            withDuration: TimeInterval,
            delay: TimeInterval,
            options: AnimationOptions = AnimationOptions(),
            animations: () -> Unit,
            completion: ((Boolean) -> Unit)?
        ) {
            val curve = when (options.curve) {
                1 -> CAMediaTimingFunction(name = CAMediaTimingFunctionName.easeIn)
                2 -> CAMediaTimingFunction(name = CAMediaTimingFunctionName.easeOut)
                3 -> CAMediaTimingFunction(name = CAMediaTimingFunctionName.linear)
                else -> CAMediaTimingFunction(name = CAMediaTimingFunctionName.easeInEaseOut)
            }
            UIViewAnimation.animate(
                withDuration,
                delay,
                UIViewAnimation.curve(curve),
                options.contains(AnimationOptions.repeat),
                options.contains(AnimationOptions.autoreverse),
                animations,
                completion
            )
        }

        fun animate(
            withDuration: TimeInterval,
            delay: TimeInterval,
            usingSpringWithDamping: CGFloat,
            initialSpringVelocity: CGFloat,
            options: AnimationOptions = AnimationOptions(),
            animations: () -> Unit
        ) {
            animate(
                withDuration = withDuration,
                delay = delay,
                usingSpringWithDamping = usingSpringWithDamping,
                initialSpringVelocity = initialSpringVelocity,
                options = options,
                animations = animations,
                completion = null
            )
        }

        fun animate(
            withDuration: TimeInterval,
            delay: TimeInterval,
            usingSpringWithDamping: CGFloat,
            initialSpringVelocity: CGFloat,
            options: AnimationOptions = AnimationOptions(),
            animations: () -> Unit,
            completion: ((Boolean) -> Unit)?
        ) {
            val spring = UIViewAnimation.spring(usingSpringWithDamping, initialSpringVelocity, withDuration)
            UIViewAnimation.animate(
                withDuration,
                delay,
                spring,
                options.contains(AnimationOptions.repeat),
                options.contains(AnimationOptions.autoreverse),
                animations,
                completion
            )
        }

        // The view's current picture fades into what the block leaves (transitionCrossDissolve);
        // the block's own changes are not animated one by one.
        fun transition(
            with: UIView,
            duration: TimeInterval,
            options: AnimationOptions = AnimationOptions(),
            animations: (() -> Unit)?,
            completion: ((Boolean) -> Unit)? = null
        ) {
            val crossDissolve = options.transition == 5 && UIViewAnimation.areAnimationsEnabled
            if (crossDissolve) {
                with.widget.beginCrossDissolve(duration)
            }
            UIViewAnimation.performWithoutAnimation {
                animations?.invoke()
            }
            if (completion == null) {
                return
            }
            if (!crossDissolve) {
                UIKit.android.AnimationClock.post { completion(true) }
                return
            }
            with.widget.onCrossDissolveEnd { completion(true) }
        }
    }
}
