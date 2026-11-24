package UIKit.autolayout

import Foundation.*
import UIKit.NSLayoutConstraint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round


// One solver per layout root, kept between passes: each pass describes every constraint it wants
// (a Spec, with a stable key), and only the difference reaches the solver. A constant that moved is
// an incremental update; a constraint that appeared or went away is one add or remove.
internal class RootState {

    var solver = Solver()
    val vars = HashMap<LayoutItem, ItemVars>()
    val installed = HashMap<Any, Installed>()
    val logged = HashSet<Any>()
    var generation = 0
}


// An item's variables in a root's solver, in the root's coordinates.
internal class ItemVars(name: String) {

    val left = Variable("${name}.left")
    val top = Variable("${name}.top")
    val width = Variable("${name}.width")
    val height = Variable("${name}.height")
    var generation = 0
}


// `terms + constant relation 0`, at a priority on Apple's scale.
internal class Spec(
    val key: Any,
    val terms: List<Term>,
    val constant: Double,
    val relation: Relation,
    val priority: Double,
    val source: Any?,
    val weight: Double = 1.0
) {

    fun hasShapeOf(other: Spec): Boolean {
        if (relation != other.relation || priority != other.priority || weight != other.weight || terms.size != other.terms.size) {
            return false
        }
        for (index in terms.indices) {
            val mine = terms[index]
            val theirs = other.terms[index]
            if (mine.variable !== theirs.variable || mine.coefficient != theirs.coefficient) {
                return false
            }
        }
        return true
    }
}


// A spec as it is in the solver; `constraint` is null while the solver refuses it (broken).
internal class Installed(
    var spec: Spec,
    val constraint: Constraint?
)


internal sealed class PassMode {

    // The root keeps the size of its frame and the solved frames are written.
    object layout : PassMode()

    // systemLayoutSizeFitting: the root's size is the target at the given priorities, nothing is
    // written, the solved size is returned.
    class fitting(
        val width: Double,
        val height: Double,
        val horizontalPriority: Double,
        val verticalPriority: Double
    ) : PassMode()
}


internal enum class Bucket {
    frames,
    guides,
    user,
    stack,
    content
}


internal data class ImplicitKey(
    val item: LayoutItem,
    val kind: ImplicitKind
)


internal enum class ImplicitKind {
    rootLeft,
    rootTop,
    rootWidth,
    rootHeight,
    positionX,
    positionY,
    sizeWidth,
    sizeHeight,
    huggingWidth,
    huggingHeight,
    compressionWidth,
    compressionHeight,
    nonNegativeWidth,
    nonNegativeHeight,
    undecidedWidth,
    undecidedHeight,
    guideLeft,
    guideTop,
    guideWidth,
    guideHeight,
    keyboardBottom,
    keyboardAboveKeyboard,
    keyboardAboveSafeArea,
    keyboardLowest
}


// Above every priority a xib or the app can give (999 at most) and below required: what the
// engine itself prefers but may give up for a required constraint.
internal const val enginePreferredPriority = 999.9

// Below every priority a xib or the app can give (1 at least): what decides only what nothing else does.
internal const val undecidedSizePriority = 0.001

// How much a sibling's place moves the weight of its content constraints within their priority
// level (contentWeights): small enough that a weight stays near 1 for any number of subviews.
internal const val siblingTieStep = 1.0e-6


internal var conflictLogger: (String) -> Unit = { message ->
    android.util.Log.w("UIKit", message)
}


internal class LayoutPass(
    private val root: LayoutItem,
    private val state: RootState,
    private val mode: PassMode,
    private val scale: Double
) {

    private val views = ArrayList<LayoutItem>()
    private val inTree = HashSet<LayoutItem>()
    private val siblingIndex = HashMap<LayoutItem, Int>()
    private val participating = ArrayList<LayoutItem>()
    private val referenced = HashSet<LayoutItem>()
    private val buckets = Array(Bucket.entries.size) { ArrayList<Spec>() }
    private val heightItems = ArrayList<LayoutItem>()
    private val usedHeights = HashMap<LayoutItem, Double>()
    private var generation = 0
    private val usedSafeAreas = ArrayList<Pair<LayoutItem, LayoutInsets>>()

    // The root's solved size (rounded to the pixel grid).
    fun run(): CGSize {
        generation = state.generation + 1
        state.generation = generation
        collect(root)
        participate(root)
        for (view in views) {
            gatherOwned(view)
            val arrangement = view.stackArrangement
            if (arrangement != null) {
                emitStack(view, arrangement)
            }
        }
        var index = 0
        while (index < participating.size) {
            emitImplicit(participating[index])
            index += 1
        }
        sync()
        dropStaleItems()
        state.solver.updateVariables()
        refineHeights()
        val rootVars = state.vars[root]!!
        val size = CGSize(width = roundToPixel(rootVars.width.value), height = roundToPixel(rootVars.height.value))
        if (mode is PassMode.layout) {
            writeFrames()
        }
        return size
    }

    // Whether a safe area this pass used changed with the frames it wrote.
    fun insetsMoved(): Boolean {
        return usedSafeAreas.any { (owner, insets) -> owner.safeAreaInsets != insets }
    }

    //
    // Gathering
    //
    private fun collect(view: LayoutItem) {
        views.add(view)
        inTree.add(view)
        for ((index, child) in view.layoutSubitems.withIndex()) {
            siblingIndex[child] = index
            collect(child)
        }
    }

    fun vars(item: LayoutItem): ItemVars {
        participate(item)
        return state.vars[item]!!
    }

    private fun participate(item: LayoutItem) {
        val existing = state.vars[item]
        if (existing != null && existing.generation == generation) {
            return
        }
        val itemVars = existing ?: ItemVars(item.layoutDescription)
        itemVars.generation = generation
        state.vars[item] = itemVars
        participating.add(item)
    }

    private fun gatherOwned(owner: LayoutItem) {
        val owned = owner.layoutState.constraints
        if (owned.isEmpty()) {
            return
        }
        for (constraint in ArrayList(owned)) {
            val first = constraint.firstLayoutItem ?: continue
            val second = constraint.secondLayoutItem
            // iOS deactivates a constraint when one of its views leaves the owner's hierarchy.
            if (!isWithin(first, owner) || (second != null && !isWithin(second, owner))) {
                constraint.isActive = false
                continue
            }
            emitUser(constraint, first, second)
        }
    }

    private fun emitUser(constraint: NSLayoutConstraint, first: LayoutItem, second: LayoutItem?) {
        val relation = relationOf(constraint.relation)
        val priority = constraint.priority.rawValue.toDouble()
        if (second == null || constraint.secondAttribute == NSLayoutConstraint.Attribute.notAnAttribute) {
            relate(Bucket.user, constraint, first, constraint.firstAttribute, relation, null, NSLayoutConstraint.Attribute.notAnAttribute, 0.0, constraint.constant, priority, constraint)
            return
        }
        val firstItem = contentItem(first, constraint.firstAttribute, second)
        val secondItem = contentItem(second, constraint.secondAttribute, first)
        relate(Bucket.user, constraint, firstItem, constraint.firstAttribute, relation, secondItem, constraint.secondAttribute, constraint.multiplier, constraint.constant, priority, constraint)
    }

    // `first.firstAttribute relation second.secondAttribute * multiplier + constant`.
    fun relate(
        bucket: Bucket,
        key: Any,
        first: LayoutItem,
        firstAttribute: NSLayoutConstraint.Attribute,
        relation: Relation,
        second: LayoutItem?,
        secondAttribute: NSLayoutConstraint.Attribute,
        multiplier: Double,
        constant: Double,
        priority: Double,
        source: Any?
    ) {
        val terms = ArrayList<Term>(4)
        var expressionConstant = appendAttribute(first, firstAttribute, 1.0, terms)
        if (second != null) {
            expressionConstant += appendAttribute(second, secondAttribute, -multiplier, terms)
        }
        expressionConstant -= constant
        add(bucket, Spec(key, terms, expressionConstant, relation, priority, source))
    }

    fun add(bucket: Bucket, spec: Spec) {
        buckets[bucket.ordinal].add(spec)
    }

    fun referencedBy(item: LayoutItem) {
        referenced.add(item)
    }

    // Adds `factor * item.attribute` to the terms; returns the constant part times the factor.
    fun appendAttribute(item: LayoutItem, attribute: NSLayoutConstraint.Attribute, factor: Double, terms: ArrayList<Term>): Double {
        if (attribute == NSLayoutConstraint.Attribute.notAnAttribute) {
            return 0.0
        }
        // A view constrained through one of its guides is laid out by constraints too, not pinned.
        referenced.add(item)
        val owner = if (item.guideRole != null) item.layoutParent else null
        if (owner != null) {
            referenced.add(owner)
        }
        val marginItem = marginTarget(item, attribute)
        if (marginItem != null) {
            return appendAttribute(marginItem, unmargined(attribute), factor, terms)
        }
        val itemVars = vars(item)
        when (attribute) {
            NSLayoutConstraint.Attribute.left, NSLayoutConstraint.Attribute.leading -> {
                terms.add(Term(itemVars.left, factor))
            }
            NSLayoutConstraint.Attribute.right, NSLayoutConstraint.Attribute.trailing -> {
                terms.add(Term(itemVars.left, factor))
                terms.add(Term(itemVars.width, factor))
            }
            NSLayoutConstraint.Attribute.top -> {
                terms.add(Term(itemVars.top, factor))
            }
            NSLayoutConstraint.Attribute.bottom -> {
                terms.add(Term(itemVars.top, factor))
                terms.add(Term(itemVars.height, factor))
            }
            NSLayoutConstraint.Attribute.width -> {
                terms.add(Term(itemVars.width, factor))
            }
            NSLayoutConstraint.Attribute.height -> {
                terms.add(Term(itemVars.height, factor))
            }
            NSLayoutConstraint.Attribute.centerX -> {
                terms.add(Term(itemVars.left, factor))
                terms.add(Term(itemVars.width, factor * 0.5))
            }
            NSLayoutConstraint.Attribute.centerY -> {
                terms.add(Term(itemVars.top, factor))
                terms.add(Term(itemVars.height, factor * 0.5))
            }
            NSLayoutConstraint.Attribute.firstBaseline, NSLayoutConstraint.Attribute.lastBaseline -> {
                terms.add(Term(itemVars.top, factor))
                val offset = item.baselineOffset()
                if (offset == null) {
                    terms.add(Term(itemVars.height, factor))
                    return 0.0
                }
                return offset * factor
            }
            else -> {
                return 0.0
            }
        }
        return 0.0
    }

    // A margin attribute of a view is the same edge of its layoutMarginsGuide.
    private fun marginTarget(item: LayoutItem, attribute: NSLayoutConstraint.Attribute): LayoutItem? {
        if (item.guideRole != null || unmargined(attribute) == attribute) {
            return null
        }
        return systemGuide(item, GuideRole.margins)
    }

    // Apple's rule for scroll views: the edges of a scroll view, constrained to something inside
    // it, are the edges of its content.
    private fun contentItem(item: LayoutItem, attribute: NSLayoutConstraint.Attribute, other: LayoutItem): LayoutItem {
        if (!item.isScrollContainer || !isContentAttribute(attribute) || !isStrictlyInside(other, item)) {
            return item
        }
        return systemGuide(item, GuideRole.content)
    }

    //
    // Implicit constraints
    //
    private fun emitImplicit(item: LayoutItem) {
        val role = item.guideRole
        if (role != null) {
            emitGuide(item, role)
            return
        }
        if (item === root) {
            emitRoot()
            return
        }
        val parent = item.layoutParent
        if (parent == null || !inTree.contains(parent)) {
            return
        }
        participate(parent)
        if (item.translatesAutoresizingMaskIntoConstraints || !referenced.contains(item)) {
            emitAutoresizing(item, parent)
            return
        }
        emitContentSize(item)
    }

    private fun emitRoot() {
        val rootVars = vars(root)
        add(Bucket.frames, Spec(ImplicitKey(root, ImplicitKind.rootLeft), listOf(Term(rootVars.left, 1.0)), 0.0, Relation.equal, Solver.required, "root left"))
        add(Bucket.frames, Spec(ImplicitKey(root, ImplicitKind.rootTop), listOf(Term(rootVars.top, 1.0)), 0.0, Relation.equal, Solver.required, "root top"))
        val fitting = mode as? PassMode.fitting
        if (fitting == null) {
            val frame = root.currentFrame
            add(Bucket.frames, Spec(ImplicitKey(root, ImplicitKind.rootWidth), listOf(Term(rootVars.width, 1.0)), -frame.size.width, Relation.equal, Solver.required, "root width"))
            add(Bucket.frames, Spec(ImplicitKey(root, ImplicitKind.rootHeight), listOf(Term(rootVars.height, 1.0)), -frame.size.height, Relation.equal, Solver.required, "root height"))
            return
        }
        add(Bucket.frames, Spec(ImplicitKey(root, ImplicitKind.rootWidth), listOf(Term(rootVars.width, 1.0)), -fitting.width, Relation.equal, clampPriority(fitting.horizontalPriority), "fitting width"))
        add(Bucket.frames, Spec(ImplicitKey(root, ImplicitKind.rootHeight), listOf(Term(rootVars.height, 1.0)), -fitting.height, Relation.equal, clampPriority(fitting.verticalPriority), "fitting height"))
        emitContentSize(root)
    }

    // iOS's autoresizing-mask constraints: the frame follows the parent's size as the mask says,
    // from the frame it has now. Also what pins a view no constraint names.
    private fun emitAutoresizing(item: LayoutItem, parent: LayoutItem) {
        val flags = if (item.translatesAutoresizingMaskIntoConstraints) item.autoresizingFlags else 0
        val itemVars = vars(item)
        val parentVars = vars(parent)
        val frame = item.currentFrame
        val parentSize = parent.currentFrame.size
        emitAxis(
            item = item,
            position = itemVars.left,
            size = itemVars.width,
            parentPosition = parentVars.left,
            parentSize = parentVars.width,
            origin = frame.origin.x,
            length = frame.size.width,
            parentLength = parentSize.width,
            flexibleBefore = (flags and AutoresizingFlags.flexibleLeftMargin) != 0,
            flexibleSize = (flags and AutoresizingFlags.flexibleWidth) != 0,
            flexibleAfter = (flags and AutoresizingFlags.flexibleRightMargin) != 0,
            positionKind = ImplicitKind.positionX,
            sizeKind = ImplicitKind.sizeWidth
        )
        emitAxis(
            item = item,
            position = itemVars.top,
            size = itemVars.height,
            parentPosition = parentVars.top,
            parentSize = parentVars.height,
            origin = frame.origin.y,
            length = frame.size.height,
            parentLength = parentSize.height,
            flexibleBefore = (flags and AutoresizingFlags.flexibleTopMargin) != 0,
            flexibleSize = (flags and AutoresizingFlags.flexibleHeight) != 0,
            flexibleAfter = (flags and AutoresizingFlags.flexibleBottomMargin) != 0,
            positionKind = ImplicitKind.positionY,
            sizeKind = ImplicitKind.sizeHeight
        )
    }

    private fun emitAxis(
        item: LayoutItem,
        position: Variable,
        size: Variable,
        parentPosition: Variable,
        parentSize: Variable,
        origin: Double,
        length: Double,
        parentLength: Double,
        flexibleBefore: Boolean,
        flexibleSize: Boolean,
        flexibleAfter: Boolean,
        positionKind: ImplicitKind,
        sizeKind: ImplicitKind
    ) {
        // A change of the parent's length is shared by the flexible parts, in proportion to their
        // current lengths (equally when they are all zero), as UIKit's autoresizing does.
        val before = if (flexibleBefore) max(origin, 0.0) else 0.0
        val middle = if (flexibleSize) max(length, 0.0) else 0.0
        val after = if (flexibleAfter) max(parentLength - origin - length, 0.0) else 0.0
        val flexibleCount = listOf(flexibleBefore, flexibleSize, flexibleAfter).count { it }
        val total = before + middle + after
        var positionShare = 0.0
        var sizeShare = 0.0
        if (flexibleCount > 0 && total > epsilon) {
            positionShare = before / total
            sizeShare = middle / total
        }
        if (flexibleCount > 0 && total <= epsilon) {
            positionShare = if (flexibleBefore) 1.0 / flexibleCount else 0.0
            sizeShare = if (flexibleSize) 1.0 / flexibleCount else 0.0
        }
        val positionTerms = listOf(Term(position, 1.0), Term(parentPosition, -1.0), Term(parentSize, -positionShare))
        add(Bucket.frames, Spec(ImplicitKey(item, positionKind), positionTerms, -(origin - positionShare * parentLength), Relation.equal, Solver.required, null))
        val sizeTerms = listOf(Term(size, 1.0), Term(parentSize, -sizeShare))
        add(Bucket.frames, Spec(ImplicitKey(item, sizeKind), sizeTerms, -(length - sizeShare * parentLength), Relation.equal, Solver.required, null))
    }

    // Content hugging and compression resistance around the intrinsic content size.
    private fun emitContentSize(item: LayoutItem) {
        val size = item.intrinsicSize
        val itemVars = vars(item)
        val itemState = item.layoutState
        if (size.width >= 0.0) {
            emitContentAxis(item, itemVars.width, size.width, itemState.hugging[0], itemState.compressionResistance[0], ImplicitKind.huggingWidth, ImplicitKind.compressionWidth)
        }
        if (size.width < 0.0) {
            emitUndecidedSize(item, itemVars.width, ImplicitKind.undecidedWidth)
        }
        if (size.height < 0.0) {
            emitUndecidedSize(item, itemVars.height, ImplicitKind.undecidedHeight)
            return
        }
        var height = size.height
        if (!itemState.hookHeight.isNaN()) {
            height = itemState.hookHeight
        }
        usedHeights[item] = height
        heightItems.add(item)
        emitContentAxis(item, itemVars.height, height, itemState.hugging[1], itemState.compressionResistance[1], ImplicitKind.huggingHeight, ImplicitKind.compressionHeight)
    }

    // A size no constraint decides (an ambiguous layout) is zero, as Apple's engine leaves it: a table whose
    // height nothing fixes is 0 high, not whatever the solver's history gives. The lowest level of all, so it
    // never moves a size anything else decides.
    private fun emitUndecidedSize(item: LayoutItem, size: Variable, kind: ImplicitKind) {
        add(Bucket.content, Spec(ImplicitKey(item, kind), listOf(Term(size, 1.0)), 0.0, Relation.equal, undecidedSizePriority, null))
    }

    // Content hugging and compression resistance, and the floor at zero UIKit keeps a squeezed view
    // at: a label pressed past its compression resistance stops at width 0, and the space it cannot
    // give comes out of its neighbours (it never goes negative, as it did here).
    private fun emitContentAxis(item: LayoutItem, size: Variable, length: Double, hugging: Float, compression: Float, huggingKind: ImplicitKind, compressionKind: ImplicitKind) {
        val terms = listOf(Term(size, 1.0))
        val place = siblingIndex[item] ?: 0
        val floorKind = if (compressionKind == ImplicitKind.compressionWidth) ImplicitKind.nonNegativeWidth else ImplicitKind.nonNegativeHeight
        add(Bucket.content, Spec(ImplicitKey(item, huggingKind), terms, -length, Relation.lessThanOrEqual, clampPriority(hugging.toDouble()), null, huggingWeight(place)))
        add(Bucket.content, Spec(ImplicitKey(item, compressionKind), terms, -length, Relation.greaterThanOrEqual, clampPriority(compression.toDouble()), null, compressionWeight(place)))
        add(Bucket.content, Spec(ImplicitKey(item, floorKind), terms, 0.0, Relation.greaterThanOrEqual, enginePreferredPriority, null))
    }

    // Ties between equal priorities, settled as UIKit's engine settles them (measured on iOS 27.2,
    // in a stack view and between plain constraints alike): of siblings that do not fit, the later
    // one in subview order is compressed first; of siblings with room to spare, the earlier one is
    // stretched first. So a later sibling's compression resistance and an earlier sibling's hugging
    // weigh a little less. This also makes the solution unique, so the incremental solver no longer
    // lands on another vertex after a constant moves (a field typed into used to crush its label).
    private fun compressionWeight(place: Int): Double {
        return 1.0 - siblingTieStep * place
    }

    private fun huggingWeight(place: Int): Double {
        return 1.0 + siblingTieStep * place
    }

    private fun emitGuide(guide: LayoutItem, role: GuideRole) {
        val owner = guide.layoutParent ?: return
        if (!inTree.contains(owner)) {
            return
        }
        val guideVars = vars(guide)
        val ownerVars = vars(owner)
        when (role) {
            GuideRole.custom -> {
                return
            }
            GuideRole.safeArea -> {
                val insets = owner.safeAreaInsets
                usedSafeAreas.add(Pair(owner, insets))
                emitInset(guide, guideVars, ownerVars, insets)
            }
            GuideRole.margins -> {
                emitInset(guide, guideVars, ownerVars, owner.marginInsets)
            }
            GuideRole.frame -> {
                emitInset(guide, guideVars, ownerVars, LayoutInsets.zero)
            }
            GuideRole.content -> {
                emitEqual(guide, ImplicitKind.guideLeft, guideVars.left, ownerVars.left, 0.0)
                emitEqual(guide, ImplicitKind.guideTop, guideVars.top, ownerVars.top, 0.0)
            }
            GuideRole.keyboard -> {
                emitKeyboard(guide, guideVars, owner, ownerVars)
            }
        }
    }

    private fun emitInset(guide: LayoutItem, guideVars: ItemVars, ownerVars: ItemVars, insets: LayoutInsets) {
        emitEqual(guide, ImplicitKind.guideLeft, guideVars.left, ownerVars.left, insets.left)
        emitEqual(guide, ImplicitKind.guideTop, guideVars.top, ownerVars.top, insets.top)
        emitEqual(guide, ImplicitKind.guideWidth, guideVars.width, ownerVars.width, -insets.left - insets.right)
        emitEqual(guide, ImplicitKind.guideHeight, guideVars.height, ownerVars.height, -insets.top - insets.bottom)
    }

    // `variable == other + constant`, required.
    private fun emitEqual(guide: LayoutItem, kind: ImplicitKind, variable: Variable, other: Variable, constant: Double) {
        add(Bucket.guides, Spec(ImplicitKey(guide, kind), listOf(Term(variable, 1.0), Term(other, -1.0)), -constant, Relation.equal, Solver.required, null))
    }

    // The keyboard guide spans the owner's width and ends at its bottom; its top is the keyboard's
    // top where the keyboard covers the owner, the top of the bottom safe area otherwise.
    private fun emitKeyboard(guide: LayoutItem, guideVars: ItemVars, owner: LayoutItem, ownerVars: ItemVars) {
        emitEqual(guide, ImplicitKind.guideLeft, guideVars.left, ownerVars.left, 0.0)
        emitEqual(guide, ImplicitKind.guideWidth, guideVars.width, ownerVars.width, 0.0)
        val description: String? = null
        val bottom = listOf(Term(guideVars.top, 1.0), Term(guideVars.height, 1.0), Term(ownerVars.top, -1.0), Term(ownerVars.height, -1.0))
        add(Bucket.guides, Spec(ImplicitKey(guide, ImplicitKind.keyboardBottom), bottom, 0.0, Relation.equal, Solver.required, description))
        val insets = owner.safeAreaInsets
        usedSafeAreas.add(Pair(owner, insets))
        val safeBottom = insets.bottom
        val aboveSafeArea = listOf(Term(guideVars.top, 1.0), Term(ownerVars.top, -1.0), Term(ownerVars.height, -1.0))
        add(Bucket.guides, Spec(ImplicitKey(guide, ImplicitKind.keyboardAboveSafeArea), aboveSafeArea, safeBottom, Relation.lessThanOrEqual, Solver.required, description))
        add(Bucket.guides, Spec(ImplicitKey(guide, ImplicitKind.keyboardLowest), aboveSafeArea, safeBottom, Relation.greaterThanOrEqual, enginePreferredPriority, description))
        // While the keyboard is down the limit is far below anything, so the constraint stays
        // in place and only its constant moves when the keyboard does.
        val keyboardTop = root.layoutState.keyboardFrame?.origin?.y ?: 1.0e6
        add(Bucket.guides, Spec(ImplicitKey(guide, ImplicitKind.keyboardAboveKeyboard), listOf(Term(guideVars.top, 1.0)), -keyboardTop, Relation.lessThanOrEqual, Solver.required, description))
    }

    //
    // Solver
    //
    private fun sync() {
        val desired = HashMap<Any, Spec>()
        for (bucket in buckets) {
            for (spec in bucket) {
                desired[spec.key] = spec
            }
        }
        val solver = state.solver
        // Removals first, so a constraint that replaces another never meets it in the solver.
        val iterator = state.installed.entries.iterator()
        while (iterator.hasNext()) {
            val (key, installed) = iterator.next()
            val wanted = desired[key]
            val keep = installed.constraint != null && wanted != null && installed.spec.hasShapeOf(wanted) &&
                (wanted.priority < Solver.required || wanted.constant == installed.spec.constant)
            if (keep) {
                continue
            }
            if (installed.constraint != null) {
                solver.removeConstraint(installed.constraint)
            }
            iterator.remove()
        }
        for (bucket in buckets) {
            for (spec in bucket) {
                val installed = state.installed[spec.key]
                if (installed == null) {
                    install(spec)
                    continue
                }
                if (installed.spec.constant != spec.constant) {
                    solver.setConstant(installed.constraint!!, spec.constant)
                }
                installed.spec = spec
            }
        }
    }

    private fun install(spec: Spec) {
        val constraint = Constraint(Expression(spec.terms, spec.constant), spec.relation, clampPriority(spec.priority), spec.weight)
        try {
            state.solver.addConstraint(constraint)
            state.installed[spec.key] = Installed(spec, constraint)
        } catch (error: UnsatisfiableConstraintException) {
            state.installed[spec.key] = Installed(spec, null)
            logConflict(spec)
        }
    }

    // A changed constant of an installed spec, outside sync (the second pass of text heights).
    private fun updateConstant(key: Any, constant: Double) {
        val installed = state.installed[key] ?: return
        val constraint = installed.constraint ?: return
        val spec = installed.spec
        installed.spec = Spec(spec.key, spec.terms, constant, spec.relation, spec.priority, spec.source, spec.weight)
        try {
            state.solver.setConstant(constraint, constant)
        } catch (error: UnsatisfiableConstraintException) {
            state.installed[key] = Installed(installed.spec, null)
            logConflict(installed.spec)
        }
    }

    private fun logConflict(spec: Spec) {
        if (!state.logged.add(spec.key)) {
            return
        }
        conflictLogger("Unable to simultaneously satisfy constraints. Will attempt to recover by breaking constraint ${spec.source ?: spec.key}")
    }

    private fun dropStaleItems() {
        val iterator = state.vars.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val itemVars = entry.value
            if (itemVars.generation == generation) {
                continue
            }
            entry.key.layoutState.solvedFrame = null
            state.solver.removeVariable(itemVars.left)
            state.solver.removeVariable(itemVars.top)
            state.solver.removeVariable(itemVars.width)
            state.solver.removeVariable(itemVars.height)
            iterator.remove()
        }
    }

    // The second pass: a view whose height follows its width (wrapping text) is asked its height
    // at the solved width, and the layout is solved again until the heights settle.
    private fun refineHeights() {
        for (attempt in 0 until 3) {
            var changed = false
            for (item in heightItems) {
                val itemState = item.layoutState
                val width = state.vars[item]!!.width.value
                if (abs(width - itemState.hookWidth) > epsilon || itemState.hookHeight.isNaN()) {
                    val height = item.intrinsicHeight(forWidth = width) ?: continue
                    itemState.hookWidth = width
                    itemState.hookHeight = height
                }
                val height = itemState.hookHeight
                if (height == usedHeights[item]) {
                    continue
                }
                usedHeights[item] = height
                updateConstant(ImplicitKey(item, ImplicitKind.huggingHeight), -height)
                updateConstant(ImplicitKey(item, ImplicitKind.compressionHeight), -height)
                changed = true
            }
            if (!changed) {
                return
            }
            state.solver.updateVariables()
        }
    }

    //
    // Frames
    //
    private fun writeFrames() {
        // Parents before children: a parent's new frame may resize its children by their
        // autoresizing masks, and the solved frame of each child must be the last word.
        for (view in views) {
            if (view === root) {
                continue
            }
            val itemVars = state.vars[view] ?: continue
            if (itemVars.generation != generation) {
                continue
            }
            val parent = view.layoutParent ?: continue
            val parentVars = state.vars[parent] ?: continue
            val frame = relativeFrame(itemVars, parentVars)
            val solved = view.layoutState.solvedFrame
            val isNewSolution = solved == null || !isSameFrame(frame, solved)
            view.layoutState.solvedFrame = frame
            // UIKit hands a view the engine's values while laying out its superview, right before the
            // superview's layoutSubviews, and a new solution is what makes the superview lay out. So a
            // frame the superview's layoutSubviews set over a solution that did not change stays.
            if (!isNewSolution && !parent.needsLayout) {
                continue
            }
            if (isSameFrame(frame, view.currentFrame)) {
                continue
            }
            if (isNewSolution) {
                parent.markNeedsLayout()
            }
            view.applyFrame(frame)
        }
        for (item in participating) {
            if (item.guideRole == null) {
                continue
            }
            val ownerVars = state.vars[item.layoutParent ?: continue] ?: continue
            val frame = relativeFrame(state.vars[item]!!, ownerVars)
            item.layoutState.guideFrame = frame
            item.applyFrame(frame)
        }
    }

    // Each edge is rounded to the pixel grid in the parent's coordinates, as UIKit rounds a frame in its
    // superview's: a 1-point line at the bottom of a view that sits between two pixels of the window
    // stays 1 point. Differences of rounded edges are on the grid too, but carry the float error of
    // dividing by the scale (24 can come out as 23.999999999999943): rounding again gives the grid's
    // own value, as UIKit's frames have.
    private fun relativeFrame(itemVars: ItemVars, parentVars: ItemVars): CGRect {
        val left = itemVars.left.value - parentVars.left.value
        val top = itemVars.top.value - parentVars.top.value
        val minX = roundToPixel(left)
        val minY = roundToPixel(top)
        val maxX = roundToPixel(left + itemVars.width.value)
        val maxY = roundToPixel(top + itemVars.height.value)
        return CGRect(
            x = minX,
            y = minY,
            width = roundToPixel(maxX - minX),
            height = roundToPixel(maxY - minY)
        )
    }

    private fun isSameFrame(a: CGRect, b: CGRect): Boolean {
        val tolerance = 1.0e-3
        return abs(a.origin.x - b.origin.x) < tolerance && abs(a.origin.y - b.origin.y) < tolerance &&
            abs(a.size.width - b.size.width) < tolerance && abs(a.size.height - b.size.height) < tolerance
    }

    private fun roundToPixel(value: Double): Double {
        if (scale <= 0.0) {
            return value
        }
        return round(value * scale) / scale
    }

    //
    // Hierarchy
    //
    // Whether the item (a guide through its owning view) is the owner or inside it.
    private fun isWithin(item: LayoutItem, owner: LayoutItem): Boolean {
        var current: LayoutItem? = if (item.guideRole != null) item.layoutParent else item
        while (current != null) {
            if (current === owner) {
                return true
            }
            current = current.layoutParent
        }
        return false
    }

    private fun isStrictlyInside(item: LayoutItem, container: LayoutItem): Boolean {
        val start = if (item.guideRole != null) item.layoutParent else item
        if (start == null || start === container) {
            return false
        }
        return isWithin(start, container)
    }
}


internal fun systemGuide(owner: LayoutItem, role: GuideRole): LayoutItem {
    val guides = owner.layoutState.systemGuides
    val existing = guides[role]
    if (existing != null) {
        return existing.item
    }
    val guide = UIKit.UILayoutGuide(role = role, owner = owner)
    guides[role] = guide
    return guide.item
}


internal fun clampPriority(priority: Double): Double {
    if (priority >= Solver.required) {
        return Solver.required
    }
    return max(priority, 0.0)
}


internal fun relationOf(relation: NSLayoutConstraint.Relation): Relation {
    return when (relation) {
        NSLayoutConstraint.Relation.lessThanOrEqual -> Relation.lessThanOrEqual
        NSLayoutConstraint.Relation.equal -> Relation.equal
        NSLayoutConstraint.Relation.greaterThanOrEqual -> Relation.greaterThanOrEqual
    }
}


internal fun unmargined(attribute: NSLayoutConstraint.Attribute): NSLayoutConstraint.Attribute {
    return when (attribute) {
        NSLayoutConstraint.Attribute.leftMargin -> NSLayoutConstraint.Attribute.left
        NSLayoutConstraint.Attribute.rightMargin -> NSLayoutConstraint.Attribute.right
        NSLayoutConstraint.Attribute.topMargin -> NSLayoutConstraint.Attribute.top
        NSLayoutConstraint.Attribute.bottomMargin -> NSLayoutConstraint.Attribute.bottom
        NSLayoutConstraint.Attribute.leadingMargin -> NSLayoutConstraint.Attribute.leading
        NSLayoutConstraint.Attribute.trailingMargin -> NSLayoutConstraint.Attribute.trailing
        NSLayoutConstraint.Attribute.centerXWithinMargins -> NSLayoutConstraint.Attribute.centerX
        NSLayoutConstraint.Attribute.centerYWithinMargins -> NSLayoutConstraint.Attribute.centerY
        else -> attribute
    }
}


private fun isContentAttribute(attribute: NSLayoutConstraint.Attribute): Boolean {
    return when (attribute) {
        NSLayoutConstraint.Attribute.width, NSLayoutConstraint.Attribute.height, NSLayoutConstraint.Attribute.notAnAttribute -> false
        else -> unmargined(attribute) == attribute
    }
}
