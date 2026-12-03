package UIKit.autolayout

import Foundation.*
import UIKit.NSLayoutConstraint
import UIKit.UILayoutGuide


// What a view needs beyond intrinsicContentSize. A UIView subclass implements it (UILabel, a text
// view): the engine asks every view taking part in a pass.
interface LayoutContentHooks {

    // The height of the content laid out at this width, for content that wraps (a multi-line label):
    // the engine solves, asks this at the solved width, and solves again, as iOS does with
    // preferredMaxLayoutWidth. Null when the height does not depend on the width.
    fun intrinsicHeight(forWidth: CGFloat): CGFloat? {
        return null
    }

    // Distance from the view's top to its text baseline, for the baseline anchors and stack view
    // baseline alignment. Null puts the baseline at the bottom.
    fun baselineOffset(): CGFloat? {
        return null
    }
}


// The engine's view of a view or a layout guide (ARCHITECTURE.md, contract 6). The solver's
// variables (left, top, width, height, in the layout root's coordinates) live in the root's
// RootState; everything else the engine reads comes from here. Members only views have keep the
// defaults on guides.
internal interface LayoutItem : LayoutContentHooks {

    val layoutState: ItemState

    // The superview of a view; the owning view of a guide.
    val layoutParent: LayoutItem?

    val layoutDescription: String

    // Null for a view.
    val guideRole: GuideRole?
        get() {
            return null
        }

    val layoutSubitems: List<LayoutItem>
        get() {
            return emptyList()
        }

    val isLayoutHidden: Boolean
        get() {
            return false
        }

    val translatesAutoresizingMaskIntoConstraints: Boolean
        get() {
            return false
        }

    // In the parent's coordinates.
    val currentFrame: CGRect

    // UIView.AutoresizingMask's raw value (AutoresizingFlags).
    val autoresizingFlags: Int
        get() {
            return 0
        }

    // Width or height below zero is UIView.noIntrinsicMetric.
    val intrinsicSize: CGSize
        get() {
            return CGSize(width = -1.0, height = -1.0)
        }

    val safeAreaInsets: LayoutInsets
        get() {
            return LayoutInsets.zero
        }

    val marginInsets: LayoutInsets
        get() {
            return LayoutInsets.zero
        }

    // A UIScrollView: its edges, seen from its content, are its content layout guide.
    val isScrollContainer: Boolean
        get() {
            return false
        }

    // A UIStackView's arrangement.
    val stackArrangement: StackArrangement?
        get() {
            return null
        }

    // A view's needsLayout: its layoutSubviews runs in this pass.
    val needsLayout: Boolean
        get() {
            return false
        }

    fun markNeedsLayout() {
    }

    // Writes the solved frame, in the parent's coordinates (the owning view's for a guide).
    fun applyFrame(frame: CGRect)

    // A constraint the item owns changed: the next pass must run.
    fun requestLayout() {
    }
}


enum class GuideRole {
    custom,
    safeArea,
    margins,
    keyboard,
    content,
    frame
}


data class LayoutInsets(
    val top: CGFloat,
    val left: CGFloat,
    val bottom: CGFloat,
    val right: CGFloat
) {

    companion object {

        val zero = LayoutInsets(top = 0.0, left = 0.0, bottom = 0.0, right = 0.0)
    }
}


// UIView.AutoresizingMask's raw values, as Apple's.
internal object AutoresizingFlags {

    const val flexibleLeftMargin = 1
    const val flexibleWidth = 2
    const val flexibleRightMargin = 4
    const val flexibleTopMargin = 8
    const val flexibleHeight = 16
    const val flexibleBottomMargin = 32
}


enum class StackAxis {
    horizontal,
    vertical
}


enum class StackDistribution {
    fill,
    fillEqually,
    fillProportionally,
    equalSpacing,
    equalCentering
}


enum class StackAlignment {
    fill,
    leading,
    firstBaseline,
    center,
    trailing,
    lastBaseline
}


internal class StackArrangement(
    val axis: StackAxis,
    val distribution: StackDistribution,
    val alignment: StackAlignment,
    val spacing: CGFloat,
    // Spacing after an arranged item, where setCustomSpacing(_:after:) set one.
    val customSpacing: Map<LayoutItem, CGFloat>,
    val arranged: List<LayoutItem>,
    val isLayoutMarginsRelative: Boolean
)


// What the engine keeps on each item: the constraints it owns (UIView.constraints), its guides,
// its content priorities and, on a layout root, the root's solver.
internal class ItemState {

    val constraints = ArrayList<NSLayoutConstraint>()
    val layoutGuides = ArrayList<UILayoutGuide>()
    val systemGuides = HashMap<GuideRole, UILayoutGuide>()

    // [horizontal, vertical], Apple's defaults.
    val hugging = floatArrayOf(250f, 250f)
    val compressionResistance = floatArrayOf(750f, 750f)

    var root: RootState? = null

    // Keyboard frame in this root's coordinates, null while the keyboard is down.
    var keyboardFrame: CGRect? = null

    // The last answer of intrinsicHeight(forWidth:), so a stable layout asks once.
    var hookWidth = Double.NaN
    var hookHeight = Double.NaN

    // A guide's solved frame in its owning view's coordinates; null until a pass placed it.
    var guideFrame: CGRect? = null

    // A view's frame as the last pass solved it, in its parent's coordinates; null until one did.
    var solvedFrame: CGRect? = null
}
