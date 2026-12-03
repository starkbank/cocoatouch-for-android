package UIKit

import Foundation.*
import UIKit.autolayout.GuideRole
import UIKit.autolayout.ItemState
import UIKit.autolayout.LayoutContentHooks
import UIKit.autolayout.LayoutEngine
import UIKit.autolayout.LayoutInsets
import UIKit.autolayout.LayoutItem
import UIKit.autolayout.StackArrangement
import UIKit.autolayout.systemGuide


// UIView's Auto Layout members, as extensions so the engine's state stays in UIKit.autolayout
// (UIView keeps only the `autoLayoutStorage` slot).

//
// Anchors
//
val UIView.leadingAnchor: NSLayoutXAxisAnchor
    get() = NSLayoutXAxisAnchor(this, NSLayoutConstraint.Attribute.leading)

val UIView.trailingAnchor: NSLayoutXAxisAnchor
    get() = NSLayoutXAxisAnchor(this, NSLayoutConstraint.Attribute.trailing)

val UIView.leftAnchor: NSLayoutXAxisAnchor
    get() = NSLayoutXAxisAnchor(this, NSLayoutConstraint.Attribute.left)

val UIView.rightAnchor: NSLayoutXAxisAnchor
    get() = NSLayoutXAxisAnchor(this, NSLayoutConstraint.Attribute.right)

val UIView.centerXAnchor: NSLayoutXAxisAnchor
    get() = NSLayoutXAxisAnchor(this, NSLayoutConstraint.Attribute.centerX)

val UIView.topAnchor: NSLayoutYAxisAnchor
    get() = NSLayoutYAxisAnchor(this, NSLayoutConstraint.Attribute.top)

val UIView.bottomAnchor: NSLayoutYAxisAnchor
    get() = NSLayoutYAxisAnchor(this, NSLayoutConstraint.Attribute.bottom)

val UIView.centerYAnchor: NSLayoutYAxisAnchor
    get() = NSLayoutYAxisAnchor(this, NSLayoutConstraint.Attribute.centerY)

val UIView.firstBaselineAnchor: NSLayoutYAxisAnchor
    get() = NSLayoutYAxisAnchor(this, NSLayoutConstraint.Attribute.firstBaseline)

val UIView.lastBaselineAnchor: NSLayoutYAxisAnchor
    get() = NSLayoutYAxisAnchor(this, NSLayoutConstraint.Attribute.lastBaseline)

val UIView.widthAnchor: NSLayoutDimension
    get() = NSLayoutDimension(this, NSLayoutConstraint.Attribute.width)

val UIView.heightAnchor: NSLayoutDimension
    get() = NSLayoutDimension(this, NSLayoutConstraint.Attribute.height)

//
// Constraints
//
val UIView.constraints: List<NSLayoutConstraint>
    get() = layoutItem.layoutState.constraints.toList()

fun UIView.addConstraint(constraint: NSLayoutConstraint) {
    constraint.install(layoutItem)
}

fun UIView.addConstraints(constraints: List<NSLayoutConstraint>) {
    for (constraint in constraints) {
        constraint.install(layoutItem)
    }
}

fun UIView.removeConstraint(constraint: NSLayoutConstraint) {
    if (constraint.owner !== layoutItem) {
        return
    }
    constraint.removeFromOwner()
}

fun UIView.removeConstraints(constraints: List<NSLayoutConstraint>) {
    for (constraint in constraints) {
        removeConstraint(constraint)
    }
}

// removeFromSuperview: "removes any constraints that refer to the view you are removing, or that
// refer to any view in the subtree of the view you are removing", held by the views it leaves.
internal fun UIView.removeConstraintsLeaving(ancestor: UIView) {
    var holder: UIView? = ancestor
    while (holder != null) {
        val item = holder.autoLayoutStorage as? ViewItem
        if (item != null && item.layoutState.constraints.isNotEmpty()) {
            for (constraint in item.layoutState.constraints.toList()) {
                if (isInSubtree(constraint.firstLayoutItem) || isInSubtree(constraint.secondLayoutItem)) {
                    constraint.removeFromOwner()
                }
            }
        }
        holder = holder.superview
    }
}

private fun UIView.isInSubtree(item: LayoutItem?): Boolean {
    val view = when (item) {
        is ViewItem -> item.view
        is GuideItem -> item.guide.owningView
        else -> null
    }
    return view?.isDescendant(of = this) == true
}

//
// Layout guides
//
val UIView.safeAreaLayoutGuide: UILayoutGuide
    get() = systemLayoutGuide(GuideRole.safeArea)

val UIView.layoutMarginsGuide: UILayoutGuide
    get() = systemLayoutGuide(GuideRole.margins)

// Follows the keyboard: its top is the keyboard's top where the keyboard covers this view, the
// bottom of the safe area otherwise. The keyboard's frame comes from LayoutEngine.setKeyboardFrame.
val UIView.keyboardLayoutGuide: UILayoutGuide
    get() = systemLayoutGuide(GuideRole.keyboard)

// UIScrollView's: only meaningful on a scroll view (UIScrollView and its subclasses).
val UIView.contentLayoutGuide: UILayoutGuide
    get() = systemLayoutGuide(GuideRole.content)

// UIScrollView's: only meaningful on a scroll view (UIScrollView and its subclasses).
val UIView.frameLayoutGuide: UILayoutGuide
    get() = systemLayoutGuide(GuideRole.frame)

val UIView.layoutGuides: List<UILayoutGuide>
    get() = layoutItem.layoutState.layoutGuides.toList()

fun UIView.addLayoutGuide(layoutGuide: UILayoutGuide) {
    val previous = layoutGuide.ownerItem
    if (previous === layoutItem) {
        return
    }
    previous?.layoutState?.layoutGuides?.remove(layoutGuide)
    layoutGuide.ownerItem = layoutItem
    layoutItem.layoutState.layoutGuides.add(layoutGuide)
    setNeedsLayout()
}

fun UIView.removeLayoutGuide(layoutGuide: UILayoutGuide) {
    if (layoutGuide.ownerItem !== layoutItem) {
        return
    }
    layoutItem.layoutState.layoutGuides.remove(layoutGuide)
    layoutGuide.ownerItem = null
    setNeedsLayout()
}

//
// Content priorities
//
fun UIView.setContentHuggingPriority(priority: UILayoutPriority, `for`: NSLayoutConstraint.Axis) {
    layoutItem.layoutState.hugging[`for`.rawValue] = priority.rawValue
    setNeedsLayout()
}

fun UIView.contentHuggingPriority(`for`: NSLayoutConstraint.Axis): UILayoutPriority {
    return UILayoutPriority(layoutItem.layoutState.hugging[`for`.rawValue])
}

fun UIView.setContentCompressionResistancePriority(priority: UILayoutPriority, `for`: NSLayoutConstraint.Axis) {
    layoutItem.layoutState.compressionResistance[`for`.rawValue] = priority.rawValue
    setNeedsLayout()
}

fun UIView.contentCompressionResistancePriority(`for`: NSLayoutConstraint.Axis): UILayoutPriority {
    return UILayoutPriority(layoutItem.layoutState.compressionResistance[`for`.rawValue])
}

//
// Fitting size
//
// Both priorities fittingSizeLevel, as on iOS: the content decides, the target only breaks ties.
fun UIView.systemLayoutSizeFitting(targetSize: CGSize): CGSize {
    return systemLayoutSizeFitting(
        targetSize,
        withHorizontalFittingPriority = UILayoutPriority.fittingSizeLevel,
        verticalFittingPriority = UILayoutPriority.fittingSizeLevel
    )
}

fun UIView.systemLayoutSizeFitting(
    targetSize: CGSize,
    withHorizontalFittingPriority: UILayoutPriority,
    verticalFittingPriority: UILayoutPriority
): CGSize {
    return LayoutEngine.fittingSize(
        view = this,
        targetSize = targetSize,
        horizontalPriority = withHorizontalFittingPriority.rawValue.toDouble(),
        verticalPriority = verticalFittingPriority.rawValue.toDouble()
    )
}

//
// The engine's handle on a view
//
internal val UIView.layoutItem: ViewItem
    get() {
        val existing = autoLayoutStorage as? ViewItem
        if (existing != null) {
            return existing
        }
        val item = ViewItem(this)
        autoLayoutStorage = item
        return item
    }

internal fun layoutItemOf(item: Any?): LayoutItem? {
    if (item is LayoutItem) {
        return item
    }
    if (item is UIView) {
        return item.layoutItem
    }
    if (item is UILayoutGuide) {
        return item.item
    }
    return null
}

private fun UIView.systemLayoutGuide(role: GuideRole): UILayoutGuide {
    val item = layoutItem
    systemGuide(item, role)
    return item.layoutState.systemGuides[role]!!
}


// The engine works on alignment rectangles, as Apple's: a view whose alignmentRectInsets are not
// zero is placed by its content, not its frame. Transforms are left alone: the engine sets the
// bounds' size and the center.
internal class ViewItem(val view: UIView) : LayoutItem {

    override val layoutState = ItemState()

    override val layoutParent: LayoutItem?
        get() {
            return view.superview?.layoutItem
        }

    override val layoutDescription: String
        get() {
            return "${view.javaClass.simpleName}:0x${Integer.toHexString(System.identityHashCode(view))}"
        }

    override val layoutSubitems: List<LayoutItem>
        get() {
            val subviews = view.subviewList
            return List(subviews.size) { subviews[it].layoutItem }
        }

    override val isLayoutHidden: Boolean
        get() {
            return view.isHidden
        }

    override val translatesAutoresizingMaskIntoConstraints: Boolean
        get() {
            return view.translatesAutoresizingMaskIntoConstraints
        }

    override val currentFrame: CGRect
        get() {
            val bounds = view.bounds
            val center = view.center
            val frame = CGRect(
                x = center.x - bounds.size.width / 2,
                y = center.y - bounds.size.height / 2,
                width = bounds.size.width,
                height = bounds.size.height
            )
            return view.alignmentRect(forFrame = frame)
        }

    override val autoresizingFlags: Int
        get() {
            return view.autoresizingMask.rawValue
        }

    override val intrinsicSize: CGSize
        get() {
            return view.intrinsicContentSize
        }

    override val safeAreaInsets: LayoutInsets
        get() {
            val insets = view.safeAreaInsets
            return LayoutInsets(top = insets.top, left = insets.left, bottom = insets.bottom, right = insets.right)
        }

    override val marginInsets: LayoutInsets
        get() {
            val insets = view.layoutMargins
            return LayoutInsets(top = insets.top, left = insets.left, bottom = insets.bottom, right = insets.right)
        }

    override val isScrollContainer: Boolean
        get() {
            return scrollViewClass?.isInstance(view) == true
        }

    override val stackArrangement: StackArrangement?
        get() {
            return (view as? UIStackView)?.arrangement()
        }

    override val needsLayout: Boolean
        get() {
            return view.needsLayout
        }

    override fun markNeedsLayout() {
        view.markNeedsLayout()
    }

    override fun applyFrame(frame: CGRect) {
        val target = view.frame(forAlignmentRect = frame)
        val bounds = view.bounds
        if (bounds.size.width != target.size.width || bounds.size.height != target.size.height) {
            view.bounds = CGRect(x = bounds.origin.x, y = bounds.origin.y, width = target.size.width, height = target.size.height)
        }
        view.center = CGPoint(x = target.origin.x + target.size.width / 2, y = target.origin.y + target.size.height / 2)
        // The frame on the pixel grid reads back as it was solved, not as center minus half the size.
        view.layer.noteFrame(target)
    }

    override fun requestLayout() {
        view.setNeedsLayout()
    }

    override fun intrinsicHeight(forWidth: CGFloat): CGFloat? {
        return (view as? LayoutContentHooks)?.intrinsicHeight(forWidth = forWidth)
    }

    override fun baselineOffset(): CGFloat? {
        return (view as? LayoutContentHooks)?.baselineOffset()
    }

    override fun toString(): String {
        return layoutDescription
    }

    companion object {

        // UIScrollView is looked up by name: its subclasses (table, collection, text views) are
        // scroll containers too, and the engine does not depend on the class being there.
        private val scrollViewClass: Class<*>? by lazy {
            try {
                Class.forName("UIKit.UIScrollView")
            } catch (error: ClassNotFoundException) {
                null
            }
        }
    }
}
