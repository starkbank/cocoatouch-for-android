package UIKit

import Foundation.*


// A Swift struct: a property that holds one returns a copy bound to its owner (onChange), so
// `scrollView.contentInset.bottom = 8` sets the property again, as Swift's write-through does.
class UIEdgeInsets(
    top: CGFloat = 0.0,
    left: CGFloat = 0.0,
    bottom: CGFloat = 0.0,
    right: CGFloat = 0.0
) {

    // Called after any field changes; copy() leaves it behind.
    internal var onChange: (() -> Unit)? = null

    var top: CGFloat = top
        set(value) {
            field = value
            onChange?.invoke()
        }

    var left: CGFloat = left
        set(value) {
            field = value
            onChange?.invoke()
        }

    var bottom: CGFloat = bottom
        set(value) {
            field = value
            onChange?.invoke()
        }

    var right: CGFloat = right
        set(value) {
            field = value
            onChange?.invoke()
        }

    fun copy(top: CGFloat = this.top, left: CGFloat = this.left, bottom: CGFloat = this.bottom, right: CGFloat = this.right): UIEdgeInsets {
        return UIEdgeInsets(top = top, left = left, bottom = bottom, right = right)
    }

    // The bound copy a struct-valued property's getter returns (for the authors of UIKit's views).
    internal fun bound(write: (UIEdgeInsets) -> Unit): UIEdgeInsets {
        val value = copy()
        value.onChange = { write(value.copy()) }
        return value
    }

    override fun equals(other: Any?): Boolean {
        return other is UIEdgeInsets && other.top == top && other.left == left && other.bottom == bottom && other.right == right
    }

    override fun hashCode(): Int {
        return listOf(top, left, bottom, right).hashCode()
    }

    override fun toString(): String {
        return "UIEdgeInsets(top: ${top}, left: ${left}, bottom: ${bottom}, right: ${right})"
    }

    companion object {
        val zero: UIEdgeInsets
            get() {
                return UIEdgeInsets()
            }
    }
}


class NSDirectionalEdgeInsets(
    top: CGFloat = 0.0,
    leading: CGFloat = 0.0,
    bottom: CGFloat = 0.0,
    trailing: CGFloat = 0.0
) {

    internal var onChange: (() -> Unit)? = null

    var top: CGFloat = top
        set(value) {
            field = value
            onChange?.invoke()
        }

    var leading: CGFloat = leading
        set(value) {
            field = value
            onChange?.invoke()
        }

    var bottom: CGFloat = bottom
        set(value) {
            field = value
            onChange?.invoke()
        }

    var trailing: CGFloat = trailing
        set(value) {
            field = value
            onChange?.invoke()
        }

    fun copy(
        top: CGFloat = this.top,
        leading: CGFloat = this.leading,
        bottom: CGFloat = this.bottom,
        trailing: CGFloat = this.trailing
    ): NSDirectionalEdgeInsets {
        return NSDirectionalEdgeInsets(top = top, leading = leading, bottom = bottom, trailing = trailing)
    }

    internal fun bound(write: (NSDirectionalEdgeInsets) -> Unit): NSDirectionalEdgeInsets {
        val value = copy()
        value.onChange = { write(value.copy()) }
        return value
    }

    override fun equals(other: Any?): Boolean {
        return other is NSDirectionalEdgeInsets &&
            other.top == top && other.leading == leading && other.bottom == bottom && other.trailing == trailing
    }

    override fun hashCode(): Int {
        return listOf(top, leading, bottom, trailing).hashCode()
    }

    override fun toString(): String {
        return "NSDirectionalEdgeInsets(top: ${top}, leading: ${leading}, bottom: ${bottom}, trailing: ${trailing})"
    }

    companion object {
        val zero: NSDirectionalEdgeInsets
            get() {
                return NSDirectionalEdgeInsets()
            }
    }
}
