package UIKit.autolayout

import UIKit.NSLayoutConstraint


internal data class StackKey(
    val stack: LayoutItem,
    val kind: String,
    val item: LayoutItem?
)


// Priorities UIStackView uses for its own preferences (Apple's "UISV-*" constraints): below any
// content priority, so they only settle what nothing else decides.
private const val canvasHuggingPriority = 49.0
private const val ambiguitySuppressionPriority = 25.0
private const val baselinePlacementPriority = 24.0
private const val distributionPriority = 999.0


// The constraints UIKit's stack view generates among its arranged subviews. A hidden arranged
// subview takes no room and no spacing; keys follow the arranged views, so adding one changes only
// the constraints around it.
internal fun LayoutPass.emitStack(stack: LayoutItem, arrangement: StackArrangement) {
    val items = arrangement.arranged.filter { !it.isLayoutHidden && it.layoutParent === stack }
    val horizontal = arrangement.axis == StackAxis.horizontal
    val axis = if (horizontal) horizontalAttributes else verticalAttributes
    val cross = if (horizontal) verticalAttributes else horizontalAttributes
    if (items.isEmpty()) {
        stackRelate(stack, "emptyLength", null, stack, axis.size, Relation.equal, null, axis.size, 0.0, canvasHuggingPriority)
        stackRelate(stack, "emptyThickness", null, stack, cross.size, Relation.equal, null, cross.size, 0.0, canvasHuggingPriority)
        return
    }
    val container = if (arrangement.isLayoutMarginsRelative) systemGuide(stack, GuideRole.margins) else stack
    referencedBy(stack)
    emitStackAxis(stack, arrangement, items, container, axis)
    emitStackCross(stack, arrangement, items, container, cross, horizontal)
}


private class AxisAttributes(
    val leading: NSLayoutConstraint.Attribute,
    val trailing: NSLayoutConstraint.Attribute,
    val center: NSLayoutConstraint.Attribute,
    val size: NSLayoutConstraint.Attribute
)


private val horizontalAttributes = AxisAttributes(
    leading = NSLayoutConstraint.Attribute.leading,
    trailing = NSLayoutConstraint.Attribute.trailing,
    center = NSLayoutConstraint.Attribute.centerX,
    size = NSLayoutConstraint.Attribute.width
)


private val verticalAttributes = AxisAttributes(
    leading = NSLayoutConstraint.Attribute.top,
    trailing = NSLayoutConstraint.Attribute.bottom,
    center = NSLayoutConstraint.Attribute.centerY,
    size = NSLayoutConstraint.Attribute.height
)


private fun LayoutPass.emitStackAxis(
    stack: LayoutItem,
    arrangement: StackArrangement,
    items: List<LayoutItem>,
    container: LayoutItem,
    axis: AxisAttributes
) {
    val first = items.first()
    val last = items.last()
    val required = Solver.required
    stackRelate(stack, "leading", first, first, axis.leading, Relation.equal, container, axis.leading, 0.0, required)
    stackRelate(stack, "trailing", last, last, axis.trailing, Relation.equal, container, axis.trailing, 0.0, required)
    val distribution = arrangement.distribution
    val isSpaced = distribution == StackDistribution.equalSpacing || distribution == StackDistribution.equalCentering
    val gapRelation = if (isSpaced) Relation.greaterThanOrEqual else Relation.equal
    var totalSpacing = 0.0
    for (index in 1 until items.size) {
        val previous = items[index - 1]
        val spacing = arrangement.customSpacing[previous] ?: arrangement.spacing
        totalSpacing += spacing
        stackRelate(stack, "spacing", items[index], items[index], axis.leading, gapRelation, previous, axis.trailing, spacing, required)
    }
    when (distribution) {
        StackDistribution.fill -> {
            return
        }
        StackDistribution.fillEqually -> {
            for (index in 1 until items.size) {
                stackRelate(stack, "equalSize", items[index], items[index], axis.size, Relation.equal, first, axis.size, 0.0, required)
            }
        }
        StackDistribution.fillProportionally -> {
            emitProportional(stack, items, container, axis, totalSpacing)
        }
        StackDistribution.equalSpacing -> {
            for (index in 2 until items.size) {
                emitEqualDistance(stack, "equalSpacing", items, index, axis.leading, axis.trailing, required)
            }
        }
        StackDistribution.equalCentering -> {
            for (index in 2 until items.size) {
                emitEqualDistance(stack, "equalCentering", items, index, axis.center, axis.center, distributionPriority)
            }
        }
    }
}


// Each view's length is its share of the intrinsic lengths, of the length left after spacing.
private fun LayoutPass.emitProportional(
    stack: LayoutItem,
    items: List<LayoutItem>,
    container: LayoutItem,
    axis: AxisAttributes,
    totalSpacing: Double
) {
    val horizontal = axis === horizontalAttributes
    val lengths = items.map { item ->
        val size = item.intrinsicSize
        maxOf(if (horizontal) size.width else size.height, 0.0)
    }
    val total = lengths.sum()
    if (total <= epsilon) {
        return
    }
    for (index in items.indices) {
        val share = lengths[index] / total
        val terms = ArrayList<Term>(2)
        var constant = appendAttribute(items[index], axis.size, 1.0, terms)
        constant += appendAttribute(container, axis.size, -share, terms)
        constant += share * totalSpacing
        add(Bucket.stack, Spec(StackKey(stack, "proportional", items[index]), terms, constant, Relation.equal, distributionPriority, null))
    }
}


// (items[index].a - items[index - 1].b) == (items[1].a - items[0].b): the gaps (or the distances
// between centers) are all the same.
private fun LayoutPass.emitEqualDistance(
    stack: LayoutItem,
    kind: String,
    items: List<LayoutItem>,
    index: Int,
    a: NSLayoutConstraint.Attribute,
    b: NSLayoutConstraint.Attribute,
    priority: Double
) {
    val terms = ArrayList<Term>(8)
    var constant = appendAttribute(items[index], a, 1.0, terms)
    constant += appendAttribute(items[index - 1], b, -1.0, terms)
    constant += appendAttribute(items[1], a, -1.0, terms)
    constant += appendAttribute(items[0], b, 1.0, terms)
    add(Bucket.stack, Spec(StackKey(stack, kind, items[index]), terms, constant, Relation.equal, priority, null))
}


private fun LayoutPass.emitStackCross(
    stack: LayoutItem,
    arrangement: StackArrangement,
    items: List<LayoutItem>,
    container: LayoutItem,
    cross: AxisAttributes,
    horizontal: Boolean
) {
    val required = Solver.required
    var alignment = arrangement.alignment
    // Baselines only mean something side by side; a vertical stack fills instead.
    val isBaseline = alignment == StackAlignment.firstBaseline || alignment == StackAlignment.lastBaseline
    if (isBaseline && !horizontal) {
        alignment = StackAlignment.fill
    }
    val first = items.first()
    for (item in items) {
        when (alignment) {
            StackAlignment.fill -> {
                stackRelate(stack, "crossLeading", item, item, cross.leading, Relation.equal, container, cross.leading, 0.0, required)
                stackRelate(stack, "crossTrailing", item, item, cross.trailing, Relation.equal, container, cross.trailing, 0.0, required)
            }
            StackAlignment.leading -> {
                stackRelate(stack, "crossLeading", item, item, cross.leading, Relation.equal, container, cross.leading, 0.0, required)
                stackRelate(stack, "crossTrailing", item, item, cross.trailing, Relation.lessThanOrEqual, container, cross.trailing, 0.0, required)
            }
            StackAlignment.trailing -> {
                stackRelate(stack, "crossLeading", item, item, cross.leading, Relation.greaterThanOrEqual, container, cross.leading, 0.0, required)
                stackRelate(stack, "crossTrailing", item, item, cross.trailing, Relation.equal, container, cross.trailing, 0.0, required)
            }
            StackAlignment.center -> {
                stackRelate(stack, "crossCenter", item, item, cross.center, Relation.equal, container, cross.center, 0.0, required)
                stackRelate(stack, "crossLeading", item, item, cross.leading, Relation.greaterThanOrEqual, container, cross.leading, 0.0, required)
            }
            StackAlignment.firstBaseline, StackAlignment.lastBaseline -> {
                val baseline = if (alignment == StackAlignment.firstBaseline) NSLayoutConstraint.Attribute.firstBaseline else NSLayoutConstraint.Attribute.lastBaseline
                if (item !== first) {
                    stackRelate(stack, "baseline", item, item, baseline, Relation.equal, first, baseline, 0.0, required)
                }
                stackRelate(stack, "crossLeading", item, item, cross.leading, Relation.greaterThanOrEqual, container, cross.leading, 0.0, required)
                stackRelate(stack, "crossTrailing", item, item, cross.trailing, Relation.lessThanOrEqual, container, cross.trailing, 0.0, required)
                // With room to spare the row sits at the top (first baseline) or the bottom (last).
                val edge = if (alignment == StackAlignment.firstBaseline) cross.leading else cross.trailing
                stackRelate(stack, "baselinePlacement", item, item, edge, Relation.equal, container, edge, 0.0, baselinePlacementPriority)
            }
        }
        if (alignment != StackAlignment.fill) {
            stackRelate(stack, "ambiguitySuppression", item, item, cross.size, Relation.equal, null, cross.size, 0.0, ambiguitySuppressionPriority)
        }
    }
    if (alignment != StackAlignment.fill) {
        stackRelate(stack, "canvasHugging", null, stack, cross.size, Relation.equal, null, cross.size, 0.0, canvasHuggingPriority)
    }
}


private fun LayoutPass.stackRelate(
    stack: LayoutItem,
    kind: String,
    keyItem: LayoutItem?,
    first: LayoutItem,
    firstAttribute: NSLayoutConstraint.Attribute,
    relation: Relation,
    second: LayoutItem?,
    secondAttribute: NSLayoutConstraint.Attribute,
    constant: Double,
    priority: Double
) {
    relate(Bucket.stack, StackKey(stack, kind, keyItem), first, firstAttribute, relation, second, secondAttribute, 1.0, constant, priority, null)
}
