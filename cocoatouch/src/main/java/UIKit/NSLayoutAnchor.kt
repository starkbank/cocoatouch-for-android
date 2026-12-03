package UIKit

import Foundation.*


// Apple's anchors. Swift overloads `constraint(equalTo:)`, `constraint(greaterThanOrEqualTo:)`...
// by label only, which Kotlin cannot; each anchor type has one `constraint` whose labels are all
// optional, so every Swift call reads the same: `a.constraint(equalTo = b, constant = 8.0)`,
// `a.widthAnchor.constraint(equalToConstant = 40.0)`. Exactly one relation label must be given.
open class NSLayoutAnchor<AnchorType> internal constructor(
    internal val item: Any,
    internal val attribute: NSLayoutConstraint.Attribute
) {

    internal fun makeConstraint(
        equalTo: NSLayoutAnchor<*>?,
        greaterThanOrEqualTo: NSLayoutAnchor<*>?,
        lessThanOrEqualTo: NSLayoutAnchor<*>?,
        multiplier: CGFloat,
        constant: CGFloat
    ): NSLayoutConstraint {
        val relation = when {
            equalTo != null -> NSLayoutConstraint.Relation.equal
            greaterThanOrEqualTo != null -> NSLayoutConstraint.Relation.greaterThanOrEqual
            lessThanOrEqualTo != null -> NSLayoutConstraint.Relation.lessThanOrEqual
            else -> throw IllegalArgumentException("NSLayoutAnchor.constraint needs equalTo, greaterThanOrEqualTo or lessThanOrEqualTo")
        }
        val other = equalTo ?: greaterThanOrEqualTo ?: lessThanOrEqualTo!!
        return NSLayoutConstraint(
            item = item,
            attribute = attribute,
            relatedBy = relation,
            toItem = other.item,
            toAttribute = other.attribute,
            multiplier = multiplier,
            constant = constant
        )
    }
}


class NSLayoutXAxisAnchor internal constructor(
    item: Any,
    attribute: NSLayoutConstraint.Attribute
) : NSLayoutAnchor<NSLayoutXAxisAnchor>(item, attribute) {

    fun constraint(
        equalTo: NSLayoutXAxisAnchor? = null,
        greaterThanOrEqualTo: NSLayoutXAxisAnchor? = null,
        lessThanOrEqualTo: NSLayoutXAxisAnchor? = null,
        constant: CGFloat = 0.0
    ): NSLayoutConstraint {
        return makeConstraint(equalTo, greaterThanOrEqualTo, lessThanOrEqualTo, 1.0, constant)
    }
}


class NSLayoutYAxisAnchor internal constructor(
    item: Any,
    attribute: NSLayoutConstraint.Attribute
) : NSLayoutAnchor<NSLayoutYAxisAnchor>(item, attribute) {

    fun constraint(
        equalTo: NSLayoutYAxisAnchor? = null,
        greaterThanOrEqualTo: NSLayoutYAxisAnchor? = null,
        lessThanOrEqualTo: NSLayoutYAxisAnchor? = null,
        constant: CGFloat = 0.0
    ): NSLayoutConstraint {
        return makeConstraint(equalTo, greaterThanOrEqualTo, lessThanOrEqualTo, 1.0, constant)
    }
}


class NSLayoutDimension internal constructor(
    item: Any,
    attribute: NSLayoutConstraint.Attribute
) : NSLayoutAnchor<NSLayoutDimension>(item, attribute) {

    fun constraint(
        equalTo: NSLayoutDimension? = null,
        greaterThanOrEqualTo: NSLayoutDimension? = null,
        lessThanOrEqualTo: NSLayoutDimension? = null,
        multiplier: CGFloat = 1.0,
        constant: CGFloat = 0.0,
        equalToConstant: CGFloat? = null,
        greaterThanOrEqualToConstant: CGFloat? = null,
        lessThanOrEqualToConstant: CGFloat? = null
    ): NSLayoutConstraint {
        val fixed = equalToConstant ?: greaterThanOrEqualToConstant ?: lessThanOrEqualToConstant
        if (fixed == null) {
            return makeConstraint(equalTo, greaterThanOrEqualTo, lessThanOrEqualTo, multiplier, constant)
        }
        val relation = when {
            equalToConstant != null -> NSLayoutConstraint.Relation.equal
            greaterThanOrEqualToConstant != null -> NSLayoutConstraint.Relation.greaterThanOrEqual
            else -> NSLayoutConstraint.Relation.lessThanOrEqual
        }
        return NSLayoutConstraint(
            item = item,
            attribute = attribute,
            relatedBy = relation,
            toItem = null,
            toAttribute = NSLayoutConstraint.Attribute.notAnAttribute,
            multiplier = 1.0,
            constant = fixed
        )
    }
}
