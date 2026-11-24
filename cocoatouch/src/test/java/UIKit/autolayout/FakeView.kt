package UIKit.autolayout

import Foundation.*
import UIKit.NSLayoutConstraint
import UIKit.UILayoutPriority


// A view as the engine sees it, without Android: what the engine reads is plain state here.
internal class FakeView(
    val name: String,
    var frame: CGRect = CGRect(x = 0.0, y = 0.0, width = 0.0, height = 0.0)
) : LayoutItem {

    override val layoutState = ItemState()
    var parent: FakeView? = null
    val children = ArrayList<FakeView>()
    var hidden = false
    var translatesMask = false
    var mask = 0
    var intrinsic = CGSize(width = -1.0, height = -1.0)
    var heightForWidth: ((Double) -> Double)? = null
    var baseline: Double? = null
    var arrangement: StackArrangement? = null
    var safeArea = LayoutInsets.zero
    var margins = LayoutInsets.zero
    var isScroll = false
    var frameWrites = 0
    var heightQuestions = 0

    override val layoutParent: LayoutItem?
        get() = parent

    override val layoutDescription: String
        get() = name

    override val layoutSubitems: List<LayoutItem>
        get() = children

    override val isLayoutHidden: Boolean
        get() = hidden

    override val translatesAutoresizingMaskIntoConstraints: Boolean
        get() = translatesMask

    override val currentFrame: CGRect
        get() = frame

    override val autoresizingFlags: Int
        get() = mask

    override val intrinsicSize: CGSize
        get() = intrinsic

    override val safeAreaInsets: LayoutInsets
        get() = safeArea

    override val marginInsets: LayoutInsets
        get() = margins

    override val isScrollContainer: Boolean
        get() = isScroll

    override val stackArrangement: StackArrangement?
        get() = arrangement

    override fun applyFrame(frame: CGRect) {
        this.frame = frame
        frameWrites += 1
    }

    override fun intrinsicHeight(forWidth: CGFloat): CGFloat? {
        val measure = heightForWidth ?: return null
        heightQuestions += 1
        return measure(forWidth)
    }

    override fun baselineOffset(): CGFloat? {
        return baseline
    }

    override fun toString(): String {
        return name
    }

    fun add(child: FakeView): FakeView {
        child.parent = this
        children.add(child)
        return child
    }
}


internal fun constrain(
    first: Any,
    firstAttribute: NSLayoutConstraint.Attribute,
    relation: NSLayoutConstraint.Relation = NSLayoutConstraint.Relation.equal,
    second: Any? = null,
    secondAttribute: NSLayoutConstraint.Attribute = firstAttribute,
    multiplier: Double = 1.0,
    constant: Double = 0.0,
    priority: Float = 1000f
): NSLayoutConstraint {
    val constraint = NSLayoutConstraint(
        item = first,
        attribute = firstAttribute,
        relatedBy = relation,
        toItem = second,
        toAttribute = if (second == null) NSLayoutConstraint.Attribute.notAnAttribute else secondAttribute,
        multiplier = multiplier,
        constant = constant
    )
    constraint.priority = UILayoutPriority(priority)
    constraint.isActive = true
    return constraint
}


internal fun rect(x: Double, y: Double, width: Double, height: Double): CGRect {
    return CGRect(x = x, y = y, width = width, height = height)
}
