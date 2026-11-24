package UIKit.autolayout

import Foundation.*
import UIKit.UIScreen
import UIKit.UIView
import UIKit.layoutItem


// The engine's entry points for UIKit (ARCHITECTURE.md, contracts 4 and 5).
//
// - UIView: `layout(root)` from its layout pass, `invalidate(view)` when a view's content, hierarchy
//   or need for layout changes.
// - The keyboard's owner: `setKeyboardFrame(root, frame)` whenever the keyboard moves.
// - UIScrollView: `contentSize(of: scrollView)` after a pass, for the size its content solved to.
// - systemLayoutSizeFitting (UIViewAutoLayout.kt): `fittingSize`.
object LayoutEngine {

    // The pixel grid frames are rounded to. A function so JVM tests run without a screen.
    internal var screenScale: () -> Double = {
        UIScreen.main.scale
    }

    // Solves every active constraint of the hierarchy `root` is in, from its topmost view, which
    // keeps the size of its frame, and writes the frames of the views constraints place.
    fun layout(root: UIView) {
        var top = root
        while (true) {
            top = top.superview ?: break
        }
        layoutItems(top.layoutItem, screenScale())
    }

    // The view's content changed: the height it gave for a width is asked again.
    fun invalidate(view: UIView) {
        val item = view.autoLayoutStorage as? LayoutItem ?: return
        item.layoutState.hookWidth = Double.NaN
        item.layoutState.hookHeight = Double.NaN
    }

    // The keyboard's frame in the coordinates of `root` (the view UIView's pass lays out: the
    // window's root), null when it is down. Every keyboardLayoutGuide under root follows it.
    fun setKeyboardFrame(root: UIView, frame: CGRect?) {
        val item = root.layoutItem
        if (item.layoutState.keyboardFrame == frame) {
            return
        }
        item.layoutState.keyboardFrame = frame
        root.setNeedsLayout()
    }

    // The size of a scroll view's content as its contentLayoutGuide solved in the last pass; null
    // when no constraint defines it (the scroll view's contentSize is then set by code).
    fun contentSize(of: UIView): CGSize? {
        val guide = of.layoutItem.layoutState.systemGuides[GuideRole.content] ?: return null
        return guide.item.layoutState.guideFrame?.size
    }

    // systemLayoutSizeFitting: the view's subtree alone, its size the target at the given
    // priorities (1000 is required). Writes nothing. The solver is kept on the view, so sizing the
    // same cell again only updates what changed.
    fun fittingSize(view: UIView, targetSize: CGSize, horizontalPriority: Double, verticalPriority: Double): CGSize {
        return fitItems(view.layoutItem, targetSize, horizontalPriority, verticalPriority, screenScale())
    }

    internal fun layoutItems(root: LayoutItem, scale: Double) {
        val state = rootState(root)
        // The views' safe areas follow the frames just written: when one moved, solve once more.
        for (attempt in 0 until 2) {
            val pass = LayoutPass(root, state, PassMode.layout, scale)
            pass.run()
            if (!pass.insetsMoved()) {
                return
            }
        }
    }

    internal fun fitItems(root: LayoutItem, targetSize: CGSize, horizontalPriority: Double, verticalPriority: Double, scale: Double): CGSize {
        val mode = PassMode.fitting(
            width = targetSize.width,
            height = targetSize.height,
            horizontalPriority = horizontalPriority,
            verticalPriority = verticalPriority
        )
        return LayoutPass(root, rootState(root), mode, scale).run()
    }

    private fun rootState(root: LayoutItem): RootState {
        val existing = root.layoutState.root
        if (existing != null) {
            return existing
        }
        val state = RootState()
        root.layoutState.root = state
        return state
    }
}
