package UIKit

import Foundation.*
import UIKit.autolayout.LayoutItem
import UIKit.autolayout.StackAlignment
import UIKit.autolayout.StackArrangement
import UIKit.autolayout.StackAxis
import UIKit.autolayout.StackDistribution


// As UIKit's: the stack view lays out nothing itself; the engine generates constraints among its
// arranged subviews from axis, distribution, alignment and spacing (UIKit.autolayout.emitStack).
// A hidden arranged subview takes no room and no spacing.
open class UIStackView : UIView {

    private val arrangedList = ArrayList<UIView>()
    private val customSpacings = HashMap<UIView, CGFloat>()

    constructor(frame: CGRect) : super(frame)

    constructor() : super()

    constructor(coder: NSCoder) : super(coder)

    constructor(arrangedSubviews: List<UIView>) : super() {
        for (view in arrangedSubviews) {
            addArrangedSubview(view)
        }
    }

    open val arrangedSubviews: List<UIView>
        get() {
            return arrangedList.toList()
        }

    open var axis: NSLayoutConstraint.Axis = NSLayoutConstraint.Axis.horizontal
        set(value) {
            field = value
            setNeedsLayout()
        }

    open var distribution: Distribution = Distribution.fill
        set(value) {
            field = value
            setNeedsLayout()
        }

    open var alignment: Alignment = Alignment.fill
        set(value) {
            field = value
            setNeedsLayout()
        }

    open var spacing: CGFloat = 0.0
        set(value) {
            field = value
            setNeedsLayout()
        }

    open var isLayoutMarginsRelativeArrangement: Boolean = false
        set(value) {
            field = value
            setNeedsLayout()
        }

    // Kept for the API; baselines of arranged views are not used for spacing.
    open var isBaselineRelativeArrangement: Boolean = false

    open fun addArrangedSubview(view: UIView) {
        insertArrangedSubview(view, at = arrangedList.size)
    }

    open fun insertArrangedSubview(view: UIView, at: Int) {
        arrangedList.remove(view)
        arrangedList.add(at.coerceIn(0, arrangedList.size), view)
        view.translatesAutoresizingMaskIntoConstraints = false
        if (view.superview !== this) {
            addSubview(view)
        }
        setNeedsLayout()
    }

    // The view stays a subview, as on iOS; only removeFromSuperview() takes it away.
    open fun removeArrangedSubview(view: UIView) {
        if (!arrangedList.remove(view)) {
            return
        }
        customSpacings.remove(view)
        setNeedsLayout()
    }

    open fun setCustomSpacing(spacing: CGFloat, after: UIView) {
        if (spacing == UIStackView.spacingUseDefault) {
            customSpacings.remove(after)
        }
        if (spacing != UIStackView.spacingUseDefault) {
            customSpacings[after] = spacing
        }
        setNeedsLayout()
    }

    open fun customSpacing(after: UIView): CGFloat {
        return customSpacings[after] ?: UIStackView.spacingUseDefault
    }

    override fun willRemoveSubview(subview: UIView) {
        super.willRemoveSubview(subview)
        arrangedList.remove(subview)
        customSpacings.remove(subview)
    }

    internal fun arrangement(): StackArrangement {
        val spacings = HashMap<LayoutItem, CGFloat>()
        for ((view, value) in customSpacings) {
            spacings[view.layoutItem] = value
        }
        return StackArrangement(
            axis = if (axis == NSLayoutConstraint.Axis.horizontal) StackAxis.horizontal else StackAxis.vertical,
            distribution = distribution.stackDistribution,
            alignment = alignment.stackAlignment,
            spacing = spacing,
            customSpacing = spacings,
            arranged = arrangedList.map { it.layoutItem },
            isLayoutMarginsRelative = isLayoutMarginsRelativeArrangement
        )
    }

    enum class Distribution(val rawValue: Int, internal val stackDistribution: StackDistribution) {
        fill(0, StackDistribution.fill),
        fillEqually(1, StackDistribution.fillEqually),
        fillProportionally(2, StackDistribution.fillProportionally),
        equalSpacing(3, StackDistribution.equalSpacing),
        equalCentering(4, StackDistribution.equalCentering);

        companion object {
            operator fun invoke(rawValue: Int): Distribution? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    // `top` is `leading` and `bottom` is `trailing`, as in Swift (same raw values).
    enum class Alignment(val rawValue: Int, internal val stackAlignment: StackAlignment) {
        fill(0, StackAlignment.fill),
        leading(1, StackAlignment.leading),
        top(1, StackAlignment.leading),
        firstBaseline(2, StackAlignment.firstBaseline),
        center(3, StackAlignment.center),
        trailing(4, StackAlignment.trailing),
        bottom(4, StackAlignment.trailing),
        lastBaseline(5, StackAlignment.lastBaseline);

        companion object {
            operator fun invoke(rawValue: Int): Alignment? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    companion object {

        val spacingUseDefault: CGFloat = Float.MAX_VALUE.toDouble()

        val spacingUseSystem: CGFloat = Float.MIN_VALUE.toDouble()
    }
}
