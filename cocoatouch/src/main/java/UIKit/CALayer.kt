package UIKit

import Foundation.*
import UIKit.android.AnimationClock
import UIKit.android.UIViewAnimation
import UIKit.android.boundPoint
import UIKit.android.boundRect
import UIKit.android.boundSize
import UIKit.android.decomposeTransform
import UIKit.android.identityTransform
import UIKit.android.isIdentityTransform
import UIKit.android.makePoint
import UIKit.android.makeRect
import UIKit.android.makeSize
import UIKit.android.w
import UIKit.android.h
import UIKit.android.x0
import UIKit.android.y0
import kotlin.math.max
import kotlin.math.min


// The model of what is drawn. A view's layer holds the view's geometry (position, bounds,
// transform), as on iOS: UIView's frame, bounds, center, transform and alpha read and write it.
// A layer that belongs to no view (a CAShapeLayer added with addSublayer) is drawn by the widget
// of the nearest view above it, in sublayer order, so it is drawn over the subviews added before it.
open class CALayer {

    // The view this layer backs (its delegate on iOS).
    @JvmField internal var view: UIView? = null

    var superlayer: CALayer? = null
        private set

    internal val sublayerList = ArrayList<CALayer>()

    var name: String? = null

    //
    // Geometry
    //
    internal var positionX = 0.0
    internal var positionY = 0.0
    internal var boundsX = 0.0
    internal var boundsY = 0.0
    internal var boundsWidth = 0.0
    internal var boundsHeight = 0.0
    internal var transformStorage: CGAffineTransform = identityTransform()

    var position: CGPoint
        get() {
            return boundPoint(makePoint(positionX, positionY)) { position = it }
        }
        set(value) {
            setGeometry(value.x, value.y, boundsX, boundsY, boundsWidth, boundsHeight)
        }

    var bounds: CGRect
        get() {
            return boundRect(makeRect(boundsX, boundsY, boundsWidth, boundsHeight)) { bounds = it }
        }
        set(value) {
            setGeometry(positionX, positionY, value.x0, value.y0, value.w, value.h)
        }

    // The anchor point is the centre: UIKit's default, and the only one the app uses.
    val anchorPoint: CGPoint
        get() {
            return makePoint(0.5, 0.5)
        }

    var frame: CGRect
        get() {
            return boundRect(exactFrame() ?: frameOf(positionX, positionY, boundsWidth, boundsHeight, transformStorage)) { frame = it }
        }
        set(value) {
            setGeometry(value.x0 + value.w / 2, value.y0 + value.h / 2, boundsX, boundsY, value.w, value.h)
            noteFrame(value)
        }

    // The frame last set, while position, size and transform are still what it made: `x - w / 2` does
    // not always give back the x that made `x + w / 2` (56 + 140.666/2 - 140.666/2 is 55.99999999999999),
    // and a frame set on the pixel grid must read back on it.
    private var setFrame: CGRect? = null
    private var setFrameCenterX = 0.0
    private var setFrameCenterY = 0.0

    internal fun noteFrame(value: CGRect) {
        setFrame = makeRect(value.x0, value.y0, value.w, value.h)
        setFrameCenterX = positionX
        setFrameCenterY = positionY
    }

    private fun exactFrame(): CGRect? {
        val frame = setFrame ?: return null
        if (positionX != setFrameCenterX || positionY != setFrameCenterY || boundsWidth != frame.w || boundsHeight != frame.h || !transformStorage.isIdentityTransform()) {
            return null
        }
        return frame
    }

    fun affineTransform(): CGAffineTransform {
        return transformStorage
    }

    fun setAffineTransform(m: CGAffineTransform) {
        if (m == transformStorage) {
            return
        }
        UIViewAnimation.willChange(this, UIViewAnimation.transform)
        transformStorage = m
        changed(UIViewAnimation.transform)
    }

    //
    // Appearance
    //
    var opacity: Float = 1f
        set(value) {
            if (value == field) {
                return
            }
            UIViewAnimation.willChange(this, UIViewAnimation.opacity)
            field = value
            changed(UIViewAnimation.opacity)
        }

    var isHidden: Boolean = false
        set(value) {
            if (value == field) {
                return
            }
            field = value
            changed("hidden")
        }

    var backgroundColor: CGColor? = null
        set(value) {
            if (value == field) {
                return
            }
            UIViewAnimation.willChange(this, UIViewAnimation.backgroundColor)
            field = value
            changed(UIViewAnimation.backgroundColor)
        }

    var cornerRadius: CGFloat = 0.0
        set(value) {
            if (value == field) {
                return
            }
            UIViewAnimation.willChange(this, UIViewAnimation.cornerRadius)
            field = value
            changed(UIViewAnimation.cornerRadius)
        }

    var maskedCorners: CACornerMask = CACornerMask(
        CACornerMask.layerMinXMinYCorner,
        CACornerMask.layerMaxXMinYCorner,
        CACornerMask.layerMinXMaxYCorner,
        CACornerMask.layerMaxXMaxYCorner
    )
        set(value) {
            field = value
            changed("maskedCorners")
        }

    var masksToBounds: Boolean = false
        set(value) {
            if (value == field) {
                return
            }
            field = value
            changed("masksToBounds")
        }

    var borderWidth: CGFloat = 0.0
        set(value) {
            field = value
            changed("borderWidth")
        }

    // Opaque black, as on iOS.
    var borderColor: CGColor? = CGColor(0.0, 0.0, 0.0, 1.0)
        set(value) {
            field = value
            changed("borderColor")
        }

    var shadowColor: CGColor? = CGColor(0.0, 0.0, 0.0, 1.0)
        set(value) {
            field = value
            changed("shadowColor")
        }

    var shadowOpacity: Float = 0f
        set(value) {
            field = value
            changed("shadowOpacity")
        }

    private var shadowOffsetStorage: CGSize = makeSize(0.0, -3.0)

    var shadowOffset: CGSize
        get() {
            return boundSize(shadowOffsetStorage.copy()) { shadowOffset = it }
        }
        set(value) {
            shadowOffsetStorage = value.copy()
            changed("shadowOffset")
        }

    var shadowRadius: CGFloat = 3.0
        set(value) {
            field = value
            changed("shadowRadius")
        }

    var shadowPath: CGPath? = null
        set(value) {
            field = value
            changed("shadowPath")
        }

    //
    // Sublayers
    //
    var sublayers: List<CALayer>?
        get() {
            if (sublayerList.isEmpty()) {
                return null
            }
            return sublayerList.toList()
        }
        set(value) {
            for (layer in sublayerList.toList()) {
                layer.removeFromSuperlayer()
            }
            for (layer in value ?: listOf()) {
                addSublayer(layer)
            }
        }

    fun addSublayer(layer: CALayer) {
        insertSublayer(layer, at = sublayerList.size - if (layer.superlayer === this) 1 else 0)
    }

    fun insertSublayer(layer: CALayer, at: Int) {
        val view = layer.view
        if (view != null && view.superview !== this.view) {
            // A view's layer moves with its view: the hierarchy of views decides.
            val host = this.view ?: return
            host.insertSubview(view, at = host.subviewCountBefore(layerIndex = at))
            return
        }
        layer.detach()
        sublayerList.add(min(max(at, 0), sublayerList.size), layer)
        layer.superlayer = this
        layer.didMoveToSuperlayer()
        changed("sublayers")
    }

    // insertSublayer(_:below:) and insertSublayer(_:above:) in one function (Kotlin cannot
    // overload by label): name the one Swift names.
    fun insertSublayer(layer: CALayer, below: CALayer? = null, above: CALayer? = null) {
        if (below != null) {
            val index = sublayerList.indexOf(below)
            return insertSublayer(layer, at = if (index < 0) 0 else index)
        }
        val index = sublayerList.indexOf(above)
        insertSublayer(layer, at = if (index < 0) sublayerList.size else index + 1)
    }

    fun removeFromSuperlayer() {
        val view = view
        if (view != null && view.superview != null) {
            view.removeFromSuperview()
            return
        }
        detach()
    }

    // Leaves the superlayer without touching views: UIView's hierarchy calls this.
    internal fun detach() {
        val parent = superlayer ?: return
        parent.sublayerList.remove(this)
        superlayer = null
        didMoveToSuperlayer()
        parent.changed("sublayers")
    }

    // The layer has a new superlayer, or none: a layer that shows a native Android view (a camera's
    // picture) puts it in, or takes it out of, the view that hosts it.
    internal open fun didMoveToSuperlayer() {}

    internal fun attach(to: CALayer, at: Int) {
        detach()
        to.sublayerList.add(min(max(at, 0), to.sublayerList.size), this)
        superlayer = to
    }

    //
    // Drawing
    //
    open fun setNeedsDisplay() {
        changed("contents")
    }

    open fun setNeedsLayout() {
        view?.setNeedsLayout()
    }

    open fun layoutSublayers() {}

    // What a subclass draws inside its bounds (a shape, a gradient), in pixels from the top left.
    internal open fun drawContents(canvas: android.graphics.Canvas, scale: Double) {}

    //
    // Animations
    //
    internal val animations = LinkedHashMap<String, RunningAnimation>()
    internal val viewAnimations = ArrayList<UIViewAnimation.PropertyAnimation>()
    private var anonymousKeys = 0

    open fun add(anim: CAAnimation, forKey: String?) {
        val key = forKey ?: "animation-${anonymousKeys++}"
        val copy = anim.copyAnimation()
        // Core Animation's beginTime is a moment in the layer's time (`convertTime(CACurrentMediaTime(),
        // from: nil) + delay`), and 0 means now.
        val start = if (copy.beginTime == 0.0) AnimationClock.now() else copy.beginTime
        animations[key] = RunningAnimation(copy, start)
        startTicking()
        changed("animations")
    }

    // Every layer here runs at speed 1 with no time offset, so a layer's time is the media time
    // (CACurrentMediaTime) and converting between two layers changes nothing.
    fun convertTime(t: CFTimeInterval, from: CALayer?): CFTimeInterval {
        return t
    }

    open fun animation(forKey: String): CAAnimation? {
        return animations[forKey]?.animation
    }

    // Null when no animation runs, as Swift's [String]?. A UIView.animate block's changes show
    // here under the property's key ("position", "bounds", "opacity", ...) while they run.
    open fun animationKeys(): List<String>? {
        val keys = LinkedHashSet<String>()
        for (running in viewAnimations) {
            keys.add(running.key)
        }
        keys.addAll(animations.keys)
        if (keys.isEmpty()) {
            return null
        }
        return keys.toList()
    }

    open fun removeAnimation(forKey: String) {
        if (animations.remove(forKey) == null) {
            UIViewAnimation.remove(this, key = forKey)
            return
        }
        changed("animations")
    }

    open fun removeAllAnimations() {
        animations.clear()
        UIViewAnimation.remove(this, key = null)
        changed("animations")
    }

    internal class RunningAnimation(
        val animation: CAAnimation,
        val startTime: Double
    )

    private val ticker = object : AnimationClock.Client {
        override fun tick(now: Double): Boolean {
            return tickAnimations(now)
        }
    }

    private fun startTicking() {
        AnimationClock.add(ticker)
    }

    private fun tickAnimations(now: Double): Boolean {
        val finished = animations.filter { it.value.animation.isFinished(now - it.value.startTime) }
        for ((key, running) in finished) {
            if (running.animation.isRemovedOnCompletion) {
                animations.remove(key)
            }
        }
        changed("animations")
        return animations.values.any { !it.animation.isFinished(now - it.startTime) }
    }

    // The value an explicit animation gives keyPath now, or null when none animates it.
    internal fun animatedValue(keyPath: String, now: Double): Double? {
        var value: Double? = null
        for (running in animations.values) {
            val animation = running.animation as? CAPropertyAnimation ?: continue
            if (animation.keyPath != keyPath) {
                continue
            }
            value = animation.value(elapsed = now - running.startTime) ?: value
        }
        return value
    }

    internal val hasAnimations: Boolean
        get() {
            return animations.isNotEmpty() || viewAnimations.isNotEmpty()
        }

    //
    // Presentation (what is on screen while animations run)
    //
    // The model value of an animatable key as numbers: what UIView.animate interpolates.
    internal fun modelVector(key: String): DoubleArray {
        return when (key) {
            UIViewAnimation.position -> doubleArrayOf(positionX, positionY)
            UIViewAnimation.bounds -> doubleArrayOf(boundsX, boundsY, boundsWidth, boundsHeight)
            UIViewAnimation.transform -> decomposeTransform(transformStorage)
            UIViewAnimation.opacity -> doubleArrayOf(opacity.toDouble())
            UIViewAnimation.cornerRadius -> doubleArrayOf(cornerRadius)
            UIViewAnimation.backgroundColor -> backgroundColor?.vector() ?: doubleArrayOf(0.0, 0.0, 0.0, 0.0)
            else -> doubleArrayOf()
        }
    }

    // UIView animations are additive, as on iOS since 8: the model holds the final value and each
    // running animation adds what is left of its way there.
    internal fun presentedVector(key: String, now: Double = AnimationClock.now()): DoubleArray {
        val vector = modelVector(key)
        for (running in viewAnimations) {
            if (running.key != key) {
                continue
            }
            running.addRemainder(to = vector, now = now)
        }
        return vector
    }

    internal fun isAnimating(key: String): Boolean {
        return viewAnimations.any { it.key == key }
    }

    // Tells whoever draws this layer that something changed.
    internal fun changed(key: String) {
        val view = view
        if (view != null) {
            view.layerDidChange(key)
            return
        }
        hostView()?.widget?.invalidate()
    }

    internal fun hostView(): UIView? {
        var layer: CALayer? = this
        while (layer != null) {
            val view = layer.view
            if (view != null) {
                return view
            }
            layer = layer.superlayer
        }
        return null
    }

    private fun setGeometry(x: Double, y: Double, bx: Double, by: Double, width: Double, height: Double) {
        val positionChanged = x != positionX || y != positionY
        val boundsChanged = bx != boundsX || by != boundsY || width != boundsWidth || height != boundsHeight
        if (!positionChanged && !boundsChanged) {
            return
        }
        if (positionChanged) {
            UIViewAnimation.willChange(this, UIViewAnimation.position)
        }
        if (boundsChanged) {
            UIViewAnimation.willChange(this, UIViewAnimation.bounds)
        }
        val oldWidth = boundsWidth
        val oldHeight = boundsHeight
        val oldX = boundsX
        val oldY = boundsY
        positionX = x
        positionY = y
        boundsX = bx
        boundsY = by
        boundsWidth = width
        boundsHeight = height
        val view = view
        if (view != null) {
            view.geometryDidChange(oldWidth, oldHeight, oldX != bx || oldY != by, positionChanged)
            return
        }
        layoutSublayers()
        changed("geometry")
    }

    internal companion object {

        fun frameOf(x: Double, y: Double, width: Double, height: Double, transform: CGAffineTransform): CGRect {
            if (transform.isIdentityTransform()) {
                return makeRect(x - width / 2, y - height / 2, width, height)
            }
            // The box around the transformed bounds, as UIKit's frame is.
            var minX = Double.MAX_VALUE
            var minY = Double.MAX_VALUE
            var maxX = -Double.MAX_VALUE
            var maxY = -Double.MAX_VALUE
            for (corner in arrayOf(doubleArrayOf(-1.0, -1.0), doubleArrayOf(1.0, -1.0), doubleArrayOf(-1.0, 1.0), doubleArrayOf(1.0, 1.0))) {
                val dx = corner[0] * width / 2
                val dy = corner[1] * height / 2
                val px = x + transform.a * dx + transform.c * dy + transform.tx
                val py = y + transform.b * dx + transform.d * dy + transform.ty
                minX = min(minX, px)
                minY = min(minY, py)
                maxX = max(maxX, px)
                maxY = max(maxY, py)
            }
            return makeRect(minX, minY, maxX - minX, maxY - minY)
        }
    }
}
