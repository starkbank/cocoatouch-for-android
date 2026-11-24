package UIKit.android

import Foundation.*
import UIKit.UIEdgeInsets
import UIKit.UIView
import UIKit.autolayout.LayoutEngine
import kotlin.math.max
import kotlin.math.min


// The layout pass (contract 5): from the top of the hierarchy, updateConstraints where asked, the
// engine solves and writes frames, then layoutSubviews runs top-down on every view that needs it.
// What layoutSubviews changes (a constraint's constant, a frame others are pinned to) runs the
// pass again, a few times at most, as UIKit does.
internal object UIViewLayout {

    private const val maxRounds = 8

    var isRunning = false
        private set

    private var isSolving = false
    private var changedOutsideSolve = false

    fun layoutIfNeeded(view: UIView, fromHost: Boolean = false) {
        val root = view.rootView()
        val wasRunning = isRunning
        isRunning = true
        try {
            for (round in 0 until maxRounds) {
                changedOutsideSolve = false
                updateConstraints(root)
                isSolving = true
                try {
                    LayoutEngine.layout(root = root)
                } finally {
                    isSolving = false
                }
                layoutSubtree(view)
                if (!changedOutsideSolve && !needsLayout(view)) {
                    break
                }
            }
        } finally {
            isRunning = wasRunning
        }
        // Run from code, outside Android's own layout: the widgets follow at its next traversal.
        if (!wasRunning && !fromHost) {
            root.widget.requestLayout()
        }
    }

    // updateConstraints from the leaves up, on the views that asked for it.
    fun updateConstraints(view: UIView) {
        for (subview in view.subviewList.toList()) {
            updateConstraints(subview)
        }
        if (!view.needsUpdateConstraints) {
            return
        }
        view.needsUpdateConstraints = false
        view.updateConstraints()
    }

    // A frame set by code, outside the engine's own writing, changes what the engine solves.
    fun frameChangedByCode(view: UIView) {
        if (isSolving) {
            return
        }
        changedOutsideSolve = isRunning
        LayoutEngine.invalidate(view = view)
    }

    // The autoresizing mask: each flexible part (margin or size) takes a share of the change in the
    // superview's size in proportion to its current length, as UIKit's springs and struts.
    fun autoresizeSubviews(view: UIView, oldWidth: Double, oldHeight: Double) {
        if (!view.autoresizesSubviews) {
            return
        }
        val bounds = view.bounds
        for (subview in view.subviewList.toList()) {
            val mask = subview.autoresizingMask
            if (mask.isEmpty || !subview.translatesAutoresizingMaskIntoConstraints) {
                continue
            }
            val frame = subview.frame
            val horizontal = resize(
                frame.x0,
                frame.w,
                oldWidth,
                bounds.w,
                mask.contains(UIView.AutoresizingMask.flexibleLeftMargin),
                mask.contains(UIView.AutoresizingMask.flexibleWidth),
                mask.contains(UIView.AutoresizingMask.flexibleRightMargin)
            )
            val vertical = resize(
                frame.y0,
                frame.h,
                oldHeight,
                bounds.h,
                mask.contains(UIView.AutoresizingMask.flexibleTopMargin),
                mask.contains(UIView.AutoresizingMask.flexibleHeight),
                mask.contains(UIView.AutoresizingMask.flexibleBottomMargin)
            )
            subview.frame = makeRect(horizontal[0], vertical[0], horizontal[1], vertical[1])
        }
    }

    private fun resize(
        origin: Double,
        length: Double,
        oldTotal: Double,
        newTotal: Double,
        flexibleStart: Boolean,
        flexibleLength: Boolean,
        flexibleEnd: Boolean
    ): DoubleArray {
        val change = newTotal - oldTotal
        val end = oldTotal - origin - length
        val parts = doubleArrayOf(
            if (flexibleStart) max(origin, 0.0) else 0.0,
            if (flexibleLength) max(length, 0.0) else 0.0,
            if (flexibleEnd) max(end, 0.0) else 0.0
        )
        val flexible = booleanArrayOf(flexibleStart, flexibleLength, flexibleEnd)
        val count = flexible.count { it }
        if (count == 0 || change == 0.0) {
            return doubleArrayOf(origin, length)
        }
        val total = parts.sum()
        val shares = DoubleArray(3) { index ->
            if (!flexible[index]) 0.0 else if (total > 0) change * parts[index] / total else change / count
        }
        return doubleArrayOf(origin + shares[0], max(length + shares[1], 0.0))
    }

    // A view's safe area: the part of the root's insets (the window's) that overlaps the view.
    fun safeAreaInsets(view: UIView): UIEdgeInsets {
        val root = view.rootView()
        val insets = root.rootSafeAreaInsets
        if (insets == UIEdgeInsets.zero) {
            return UIEdgeInsets.zero
        }
        val rootBounds = root.bounds
        val frame = view.convert(view.bounds, to = root)
        return UIEdgeInsets(
            top = clamp(rootBounds.y0 + insets.top - frame.y0, frame.h),
            left = clamp(rootBounds.x0 + insets.left - frame.x0, frame.w),
            bottom = clamp(frame.y0 + frame.h - (rootBounds.y0 + rootBounds.h - insets.bottom), frame.h),
            right = clamp(frame.x0 + frame.w - (rootBounds.x0 + rootBounds.w - insets.right), frame.w)
        )
    }

    // Called by UIWindow when the system bars or the cutout change.
    fun setSafeAreaInsets(root: UIView, insets: UIEdgeInsets) {
        if (root.rootSafeAreaInsets == insets) {
            return
        }
        root.rootSafeAreaInsets = insets
        notifySafeAreaChange(root)
    }

    private fun notifySafeAreaChange(view: UIView) {
        view.safeAreaInsetsDidChange()
        LayoutEngine.invalidate(view = view)
        view.setNeedsLayout()
        for (subview in view.subviewList.toList()) {
            notifySafeAreaChange(subview)
        }
    }

    private fun clamp(value: Double, limit: Double): Double {
        return min(max(value, 0.0), max(limit, 0.0))
    }

    private fun layoutSubtree(view: UIView) {
        if (view.needsLayout) {
            view.needsLayout = false
            view.willLayoutSubviews?.invoke()
            view.layoutSubviews()
            view.layer.layoutSublayers()
            view.didLayoutSubviews?.invoke()
        }
        for (subview in view.subviewList.toList()) {
            layoutSubtree(subview)
        }
    }

    private fun needsLayout(view: UIView): Boolean {
        if (view.needsLayout) {
            return true
        }
        return view.subviewList.any { needsLayout(it) }
    }
}
