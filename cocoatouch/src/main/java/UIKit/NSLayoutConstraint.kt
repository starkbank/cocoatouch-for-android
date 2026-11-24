package UIKit

import Foundation.*
import UIKit.autolayout.LayoutItem


// Apple's constraint. Swift's initialiser has two parameters labelled `attribute`, which Kotlin
// cannot have: the second one is `toAttribute` here,
// `NSLayoutConstraint(item = a, attribute = .., relatedBy = .., toItem = b, toAttribute = .., multiplier = 1.0, constant = 0.0)`.
//
// An active constraint belongs to a view (its `constraints`): the closest common ancestor of its
// items when activated, the receiver of `addConstraint`.
open class NSLayoutConstraint(
    item: Any,
    attribute: Attribute,
    relatedBy: Relation,
    toItem: Any?,
    toAttribute: Attribute,
    multiplier: CGFloat = 1.0,
    constant: CGFloat = 0.0
) : NSObject() {

    val firstItem: Any? = item
    val firstAttribute: Attribute = attribute
    val relation: Relation = relatedBy
    val secondItem: Any? = toItem
    val secondAttribute: Attribute = toAttribute
    val multiplier: CGFloat = multiplier

    @JvmField internal val firstLayoutItem: LayoutItem? = layoutItemOf(item)
    @JvmField internal val secondLayoutItem: LayoutItem? = layoutItemOf(toItem)
    @JvmField internal var owner: LayoutItem? = null

    open var constant: CGFloat = constant
        set(value) {
            if (value == field) {
                return
            }
            field = value
            owner?.requestLayout()
        }

    open var priority: UILayoutPriority = UILayoutPriority.required
        set(value) {
            if (value == field) {
                return
            }
            field = value
            owner?.requestLayout()
        }

    open var identifier: String? = null

    open var isActive: Boolean
        get() {
            return owner != null
        }
        set(value) {
            if (!value) {
                return removeFromOwner()
            }
            if (owner != null) {
                return
            }
            val first = firstLayoutItem ?: return
            install(commonOwner(first, secondLayoutItem))
        }

    internal fun install(newOwner: LayoutItem) {
        if (owner === newOwner) {
            return
        }
        removeFromOwner()
        owner = newOwner
        newOwner.layoutState.constraints.add(this)
        newOwner.requestLayout()
    }

    internal fun removeFromOwner() {
        val current = owner ?: return
        current.layoutState.constraints.remove(this)
        owner = null
        current.requestLayout()
    }

    override fun toString(): String {
        val name = identifier?.let { " '${it}'" } ?: ""
        val first = "${firstLayoutItem?.layoutDescription ?: firstItem}.${firstAttribute}"
        val relationText = when (relation) {
            Relation.lessThanOrEqual -> "<="
            Relation.equal -> "=="
            Relation.greaterThanOrEqual -> ">="
        }
        val second = if (secondItem == null) "" else " ${secondLayoutItem?.layoutDescription ?: secondItem}.${secondAttribute}" + (if (multiplier != 1.0) " * ${multiplier}" else "")
        val constantText = if (constant == 0.0 && secondItem != null) "" else (if (secondItem == null) " ${constant}" else " + ${constant}")
        val priorityText = if (priority.rawValue >= 1000f) "" else " @${priority.rawValue}"
        return "<NSLayoutConstraint${name} ${first} ${relationText}${second}${constantText}${priorityText}>"
    }

    enum class Attribute(val rawValue: Int) {
        left(1),
        right(2),
        top(3),
        bottom(4),
        leading(5),
        trailing(6),
        width(7),
        height(8),
        centerX(9),
        centerY(10),
        lastBaseline(11),
        firstBaseline(12),
        leftMargin(13),
        rightMargin(14),
        topMargin(15),
        bottomMargin(16),
        leadingMargin(17),
        trailingMargin(18),
        centerXWithinMargins(19),
        centerYWithinMargins(20),
        notAnAttribute(0);

        companion object {
            operator fun invoke(rawValue: Int): Attribute? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    enum class Relation(val rawValue: Int) {
        lessThanOrEqual(-1),
        equal(0),
        greaterThanOrEqual(1);

        companion object {
            operator fun invoke(rawValue: Int): Relation? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    enum class Axis(val rawValue: Int) {
        horizontal(0),
        vertical(1);

        companion object {
            operator fun invoke(rawValue: Int): Axis? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    companion object {

        fun activate(constraints: List<NSLayoutConstraint>) {
            for (constraint in constraints) {
                constraint.isActive = true
            }
        }

        fun deactivate(constraints: List<NSLayoutConstraint>) {
            for (constraint in constraints) {
                constraint.isActive = false
            }
        }
    }
}


// Where an activated constraint goes: the closest view both items are in (a guide counts as its
// owning view). iOS throws when there is none; here the first item's view takes it, and the next
// layout pass drops it if the items are still apart.
private fun commonOwner(first: LayoutItem, second: LayoutItem?): LayoutItem {
    val firstView = viewItemOf(first)
    if (second == null) {
        return firstView
    }
    val ancestors = HashSet<LayoutItem>()
    var current: LayoutItem? = firstView
    while (current != null) {
        ancestors.add(current)
        current = current.layoutParent
    }
    current = viewItemOf(second)
    while (current != null) {
        if (ancestors.contains(current)) {
            return current
        }
        current = current.layoutParent
    }
    return firstView
}


private fun viewItemOf(item: LayoutItem): LayoutItem {
    if (item.guideRole == null) {
        return item
    }
    return item.layoutParent ?: item
}
