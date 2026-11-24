package UIKit

import Foundation.*
import UIKit.autolayout.GuideRole
import UIKit.autolayout.ItemState
import UIKit.autolayout.LayoutItem


// A rectangle the engine solves like a view, without a view. The system guides (safe area, layout
// margins, keyboard, a scroll view's content and frame) are made by the engine, which also
// defines their place from their owning view.
open class UILayoutGuide : NSObject {

    internal val role: GuideRole
    internal val item: GuideItem
    internal var ownerItem: LayoutItem?

    constructor() : super() {
        role = GuideRole.custom
        item = GuideItem(this)
        ownerItem = null
    }

    internal constructor(role: GuideRole, owner: LayoutItem) : super() {
        this.role = role
        item = GuideItem(this)
        ownerItem = owner
    }

    open var identifier: String = ""

    // Set by addLayoutGuide(_:) and removeLayoutGuide(_:).
    open var owningView: UIView?
        get() {
            return (ownerItem as? ViewItem)?.view
        }
        set(value) {
            ownerItem?.let { owner -> owner.layoutState.layoutGuides.remove(this) }
            ownerItem = null
            if (value != null) {
                value.addLayoutGuide(this)
            }
        }

    // In the owning view's coordinates, as the last layout pass placed it.
    open val layoutFrame: CGRect
        get() {
            return item.layoutState.guideFrame ?: CGRect(x = 0.0, y = 0.0, width = 0.0, height = 0.0)
        }

    val leadingAnchor: NSLayoutXAxisAnchor
        get() = NSLayoutXAxisAnchor(this, NSLayoutConstraint.Attribute.leading)

    val trailingAnchor: NSLayoutXAxisAnchor
        get() = NSLayoutXAxisAnchor(this, NSLayoutConstraint.Attribute.trailing)

    val leftAnchor: NSLayoutXAxisAnchor
        get() = NSLayoutXAxisAnchor(this, NSLayoutConstraint.Attribute.left)

    val rightAnchor: NSLayoutXAxisAnchor
        get() = NSLayoutXAxisAnchor(this, NSLayoutConstraint.Attribute.right)

    val centerXAnchor: NSLayoutXAxisAnchor
        get() = NSLayoutXAxisAnchor(this, NSLayoutConstraint.Attribute.centerX)

    val topAnchor: NSLayoutYAxisAnchor
        get() = NSLayoutYAxisAnchor(this, NSLayoutConstraint.Attribute.top)

    val bottomAnchor: NSLayoutYAxisAnchor
        get() = NSLayoutYAxisAnchor(this, NSLayoutConstraint.Attribute.bottom)

    val centerYAnchor: NSLayoutYAxisAnchor
        get() = NSLayoutYAxisAnchor(this, NSLayoutConstraint.Attribute.centerY)

    val widthAnchor: NSLayoutDimension
        get() = NSLayoutDimension(this, NSLayoutConstraint.Attribute.width)

    val heightAnchor: NSLayoutDimension
        get() = NSLayoutDimension(this, NSLayoutConstraint.Attribute.height)

    override fun toString(): String {
        return item.layoutDescription
    }
}


// The engine's handle on a guide.
internal class GuideItem(val guide: UILayoutGuide) : LayoutItem {

    override val layoutState = ItemState()

    override val layoutParent: LayoutItem?
        get() {
            return guide.ownerItem
        }

    override val layoutDescription: String
        get() {
            val name = if (guide.identifier.isEmpty()) guide.role.name else "'${guide.identifier}'"
            return "UILayoutGuide(${name}) of ${guide.ownerItem?.layoutDescription}"
        }

    override val guideRole: GuideRole
        get() {
            return guide.role
        }

    override val currentFrame: CGRect
        get() {
            return guide.layoutFrame
        }

    // The pass keeps the frame in layoutState.guideFrame, which layoutFrame reads.
    override fun applyFrame(frame: CGRect) {
    }

    override fun requestLayout() {
        guide.ownerItem?.requestLayout()
    }

    override fun toString(): String {
        return layoutDescription
    }
}
