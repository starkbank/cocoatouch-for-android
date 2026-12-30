package UIKit

import Foundation.*
import UIKit.android.ReuseQueue
import UIKit.android.combinedRawValue
import UIKit.android.h
import UIKit.android.makePoint
import UIKit.android.makeRect
import UIKit.android.makeSize
import UIKit.android.w
import UIKit.android.x0
import UIKit.android.y0
import kotlin.math.abs
import kotlin.reflect.KClass


// UIKit's collection view on UIScrollView, with the table's reuse model: each layout pass places
// cells for the items its layout puts in view and recycles the others, so `reloadData()` then
// `layoutIfNeeded()` builds the visible cells synchronously.
open class UICollectionView : UIScrollView {

    constructor(frame: CGRect, collectionViewLayout: UICollectionViewLayout) : super(frame) {
        this.collectionViewLayout = collectionViewLayout
    }

    // From a xib the builder sets collectionViewLayout (the xib's flow layout) after this.
    constructor(coder: NSCoder) : super(coder)

    private var layoutStorage: UICollectionViewLayout = UICollectionViewFlowLayout()

    init {
        layoutStorage.collectionView = this
    }

    open var collectionViewLayout: UICollectionViewLayout
        get() {
            return layoutStorage
        }
        set(value) {
            if (value === layoutStorage) {
                return
            }
            layoutStorage.collectionView = null
            layoutStorage = value
            value.collectionView = this
            layoutDidInvalidate()
        }

    open var dataSource: UICollectionViewDataSource? = null
        set(value) {
            field = value
            reloadData()
        }

    // Typed as UIScrollView's: a Kotlin property cannot narrow its type in a subclass.
    override var delegate: UIScrollViewDelegate?
        get() {
            return super.delegate
        }
        set(value) {
            super.delegate = value
            layoutDidInvalidate()
        }

    open var allowsSelection: Boolean = true

    open var allowsMultipleSelection: Boolean = false

    open var backgroundView: UIView? = null
        set(value) {
            if (field !== value) {
                field?.removeFromSuperview()
            }
            field = value
            if (value != null && value.superview !== this) {
                insertSubview(value, at = 0)
            }
            setNeedsLayout()
        }

    //
    // Registration and reuse
    //
    private val reuseQueue = ReuseQueue(UICollectionViewCell::class.java) { type, _ -> constructCell(type) }

    open fun register(nib: UINib?, forCellWithReuseIdentifier: String) {
        reuseQueue.register(nib, forCellWithReuseIdentifier)
    }

    open fun register(cellClass: KClass<*>?, forCellWithReuseIdentifier: String) {
        reuseQueue.register(cellClass?.java, forCellWithReuseIdentifier)
    }

    open fun dequeueReusableCell(withReuseIdentifier: String, `for`: IndexPath): UICollectionViewCell {
        val reused = reuseQueue.dequeue(withReuseIdentifier)
        if (reused != null) {
            reused.prepareForReuse()
            return sized(reused, `for`)
        }
        val cell = reuseQueue.make(withReuseIdentifier)
            ?: throw IllegalStateException("could not dequeue a cell with identifier ${withReuseIdentifier} - must register a nib or a class for the identifier")
        cell.reuseIdentifier = withReuseIdentifier
        return sized(cell, `for`)
    }

    //
    // Data
    //
    open fun reloadData() {
        needsCellReload = true
        counts = null
        selected.clear()
        (layoutStorage as? UICollectionViewFlowLayout)?.measuredSizes?.clear()
        layoutDidInvalidate()
    }

    open val numberOfSections: Int
        get() {
            return currentCounts().size
        }

    open fun numberOfItems(inSection: Int): Int {
        return currentCounts().getOrNull(inSection) ?: 0
    }

    //
    // Cells and positions
    //
    open fun cellForItem(at: IndexPath): UICollectionViewCell? {
        updateVisibleCellsNow()
        return visible[at]
    }

    open fun indexPath(`for`: UICollectionViewCell): IndexPath? {
        for ((path, cell) in visible) {
            if (cell === `for`) {
                return path
            }
        }
        return null
    }

    // The item under a point in the collection view's (content) coordinates.
    open fun indexPathForItem(at: CGPoint): IndexPath? {
        prepareIfNeeded()
        val probe = makeRect(at.x, at.y, 1.0, 1.0)
        val attributes = layoutStorage.layoutAttributesForElements(`in` = probe) ?: return null
        return attributes.firstOrNull { it.frame.contains(at) }?.indexPath
    }

    open val visibleCells: List<UICollectionViewCell>
        get() {
            updateVisibleCellsNow()
            return visible.keys.sorted().mapNotNull { visible[it] }
        }

    open val indexPathsForVisibleItems: List<IndexPath>
        get() {
            updateVisibleCellsNow()
            return visible.keys.sorted()
        }

    open fun layoutAttributesForItem(at: IndexPath): UICollectionViewLayoutAttributes? {
        prepareIfNeeded()
        return layoutStorage.layoutAttributesForItem(at = at)
    }

    open fun scrollToItem(at: IndexPath, atScrollPosition: ScrollPosition, animated: Boolean) {
        val frame = layoutAttributesForItem(at = at)?.frame ?: return
        val bounds = bounds
        val insets = adjustedContentInset
        var x = bounds.x0
        var y = bounds.y0
        if (atScrollPosition.contains(ScrollPosition.left)) {
            x = frame.x0 - insets.left
        }
        if (atScrollPosition.contains(ScrollPosition.centeredHorizontally)) {
            x = frame.x0 + frame.w / 2 - (bounds.w - insets.left - insets.right) / 2 - insets.left
        }
        if (atScrollPosition.contains(ScrollPosition.right)) {
            x = frame.x0 + frame.w - bounds.w + insets.right
        }
        if (atScrollPosition.contains(ScrollPosition.top)) {
            y = frame.y0 - insets.top
        }
        if (atScrollPosition.contains(ScrollPosition.centeredVertically)) {
            y = frame.y0 + frame.h / 2 - (bounds.h - insets.top - insets.bottom) / 2 - insets.top
        }
        if (atScrollPosition.contains(ScrollPosition.bottom)) {
            y = frame.y0 + frame.h - bounds.h + insets.bottom
        }
        val target = clampToRange(x, y)
        setContentOffset(makePoint(target[0], target[1]), animated = animated)
    }

    //
    // Selection
    //
    open val indexPathsForSelectedItems: List<IndexPath>?
        get() {
            return selected.sorted()
        }

    open fun selectItem(at: IndexPath?, animated: Boolean, scrollPosition: ScrollPosition) {
        if (at == null) {
            for (path in selected.toList()) {
                deselectItem(at = path, animated = animated)
            }
            return
        }
        if (!allowsMultipleSelection) {
            for (path in selected.toList()) {
                if (path != at) {
                    deselectItem(at = path, animated = animated)
                }
            }
        }
        selected.add(at)
        visible[at]?.isSelected = true
        if (!scrollPosition.isEmpty) {
            scrollToItem(at = at, atScrollPosition = scrollPosition, animated = animated)
        }
    }

    open fun deselectItem(at: IndexPath, animated: Boolean) {
        selected.remove(at)
        visible[at]?.isSelected = false
    }

    //
    // Layout
    //
    override fun layoutSubviews() {
        super.layoutSubviews()
        layoutItems()
    }

    //
    // For UICollectionViewLayout
    //
    internal fun layoutDidInvalidate() {
        isLayoutValid = false
        setNeedsLayout()
    }

    // Self-sized items were measured with the old font size.
    override fun textMetricsDidChange() {
        (layoutStorage as? UICollectionViewFlowLayout)?.measuredSizes?.clear()
        layoutDidInvalidate()
        super.textMetricsDidChange()
    }

    //
    // Touches: a tap on an item highlights and selects it unless it became a scroll.
    //
    private var touchedItem: IndexPath? = null
    private var touchStart: CGPoint = makePoint(0.0, 0.0)

    override fun touchesBegan(touches: Set<UITouch>, with: UIEvent?) {
        val touch = touches.firstOrNull() ?: return
        cancelTouchSelection()
        if (!allowsSelection || touchStoppedMotion || isDragging) {
            return
        }
        val location = touch.location(`in` = this)
        val path = indexPathForItem(at = location) ?: return
        if (collectionDelegate?.collectionViewShouldHighlightItemAt(this, shouldHighlightItemAt = path) == false) {
            return
        }
        touchedItem = path
        touchStart = location
        visible[path]?.isHighlighted = true
    }

    override fun touchesMoved(touches: Set<UITouch>, with: UIEvent?) {
        val touch = touches.firstOrNull() ?: return
        if (touchedItem == null) {
            return
        }
        val location = touch.location(`in` = this)
        if (abs(location.x - touchStart.x) > touchSlop || abs(location.y - touchStart.y) > touchSlop) {
            cancelTouchSelection()
        }
    }

    override fun touchesEnded(touches: Set<UITouch>, with: UIEvent?) {
        val path = touchedItem ?: return
        cancelTouchSelection()
        selectByTouch(path)
    }

    // The item a touch in the middle of view would select, when the collection selects by touch.
    private fun itemTouched(through: UIView): IndexPath? {
        if (through === this || !allowsSelection) {
            return null
        }
        val bounds = through.bounds
        val path = indexPathForItem(at = through.convert(makePoint(bounds.midX, bounds.midY), to = this)) ?: return null
        if (collectionDelegate?.collectionViewShouldHighlightItemAt(this, shouldHighlightItemAt = path) == false) {
            return null
        }
        return path
    }

    override fun selectsRow(containing: UIView): Boolean {
        return itemTouched(through = containing) != null
    }

    override fun selectRow(containing: UIView) {
        selectByTouch(itemTouched(through = containing) ?: return)
    }

    private fun selectByTouch(path: IndexPath) {
        val delegate = collectionDelegate
        if (delegate?.collectionViewShouldSelectItemAt(this, shouldSelectItemAt = path) == false) {
            return
        }
        if (allowsMultipleSelection && selected.contains(path)) {
            deselectItem(at = path, animated = false)
            delegate?.collectionViewDidDeselectItemAt(this, didDeselectItemAt = path)
            return
        }
        if (!allowsMultipleSelection) {
            for (other in selected.toList()) {
                if (other == path) {
                    continue
                }
                deselectItem(at = other, animated = false)
                delegate?.collectionViewDidDeselectItemAt(this, didDeselectItemAt = other)
            }
        }
        selectItem(at = path, animated = false, scrollPosition = ScrollPosition())
        delegate?.collectionViewDidSelectItemAt(this, didSelectItemAt = path)
    }

    override fun touchesCancelled(touches: Set<UITouch>, with: UIEvent?) {
        cancelTouchSelection()
    }

    //
    // Private
    //
    private var counts: List<Int>? = null
    private var needsCellReload = true
    private var isLayoutValid = false
    private var preparedSize: CGSize = makeSize(-1.0, -1.0)
    private val visible = LinkedHashMap<IndexPath, UICollectionViewCell>()
    private val selected = LinkedHashSet<IndexPath>()
    private var isLayingOut = false

    private val collectionDelegate: UICollectionViewDelegate?
        get() {
            return delegate as? UICollectionViewDelegate
        }

    private fun currentCounts(): List<Int> {
        val existing = counts
        if (existing != null) {
            return existing
        }
        val source = dataSource
        val sections = if (source == null) 0 else maxOf(source.numberOfSections(`in` = this), 0)
        val fresh = List(sections) { maxOf(source!!.collectionViewNumberOfItemsInSection(this, numberOfItemsInSection = it), 0) }
        counts = fresh
        return fresh
    }

    // The layout prepares again when invalidated or when the size of the view changed.
    private fun prepareIfNeeded() {
        val size = bounds.size
        if (isLayoutValid && size.width == preparedSize.width && size.height == preparedSize.height) {
            return
        }
        isLayoutValid = true
        preparedSize = size.copy()
        layoutStorage.prepare()
        contentSize = layoutStorage.collectionViewContentSize
    }

    private fun updateVisibleCellsNow() {
        if (needsCellReload || needsLayout) {
            layoutItems()
        }
    }

    private fun layoutItems() {
        if (isLayingOut) {
            return
        }
        isLayingOut = true
        try {
            layoutItemsNow()
        } finally {
            isLayingOut = false
        }
    }

    private fun layoutItemsNow() {
        if (needsCellReload) {
            needsCellReload = false
            for ((path, cell) in visible.toList()) {
                endDisplaying(cell, path)
            }
            visible.clear()
        }
        val bounds = bounds
        backgroundView?.frame = makeRect(bounds.x0, bounds.y0, bounds.w, bounds.h)
        val shown = ArrayList<IndexPath>()
        var wanted: List<UICollectionViewLayoutAttributes> = listOf()
        // Self-sizing items change the layout once they are measured: one more round places them.
        for (attempt in 0 until 3) {
            prepareIfNeeded()
            wanted = layoutStorage.layoutAttributesForElements(`in` = this.bounds) ?: listOf()
            var measured = false
            for (attributes in wanted) {
                val path = attributes.indexPath
                if (visible[path] == null) {
                    val cell = makeCell(path) ?: continue
                    visible[path] = cell
                    shown.add(path)
                }
                measured = measureIfNeeded(path, visible[path]!!, attributes) || measured
            }
            if (!measured) {
                break
            }
            isLayoutValid = false
        }
        val keep = wanted.map { it.indexPath }.toHashSet()
        for ((path, cell) in visible.toList()) {
            if (keep.contains(path)) {
                continue
            }
            visible.remove(path)
            endDisplaying(cell, path)
        }
        for (attributes in wanted) {
            val cell = visible[attributes.indexPath] ?: continue
            if (cell.frame != attributes.frame) {
                cell.frame = attributes.frame
            }
            cell.alpha = attributes.alpha
            cell.isHidden = attributes.isHidden
        }
        for (path in shown) {
            val cell = visible[path] ?: continue
            collectionDelegate?.collectionViewWillDisplayForItemAt(this, willDisplay = cell, forItemAt = path)
        }
    }

    private fun makeCell(path: IndexPath): UICollectionViewCell? {
        val source = dataSource ?: return null
        val cell = source.collectionViewCellForItemAt(this, cellForItemAt = path)
        cell.isHighlighted = false
        cell.isSelected = selected.contains(path)
        if (cell.superview !== this) {
            addSubview(cell)
        }
        return cell
    }

    // With estimatedItemSize, an item takes its cell's fitting size the first time it shows.
    private fun measureIfNeeded(path: IndexPath, cell: UICollectionViewCell, attributes: UICollectionViewLayoutAttributes): Boolean {
        val flow = layoutStorage as? UICollectionViewFlowLayout ?: return false
        if (!flow.isSelfSizing || flow.measuredSizes.containsKey(path)) {
            return false
        }
        val fitted = cell.contentView.systemLayoutSizeFitting(
            attributes.frame.size,
            withHorizontalFittingPriority = UILayoutPriority.fittingSizeLevel,
            verticalFittingPriority = UILayoutPriority.fittingSizeLevel
        )
        flow.measuredSizes[path] = fitted
        return fitted != attributes.frame.size
    }

    private fun sized(cell: UICollectionViewCell, path: IndexPath): UICollectionViewCell {
        val frame = layoutAttributesForItem(at = path)?.frame ?: return cell
        cell.frame = frame
        return cell
    }

    private fun endDisplaying(cell: UICollectionViewCell, path: IndexPath) {
        cell.removeFromSuperview()
        cell.isHighlighted = false
        collectionDelegate?.collectionViewDidEndDisplayingForItemAt(this, didEndDisplaying = cell, forItemAt = path)
        val identifier = cell.reuseIdentifier ?: return
        reuseQueue.enqueue(cell, identifier)
    }

    private fun cancelTouchSelection() {
        val path = touchedItem ?: return
        visible[path]?.isHighlighted = false
        touchedItem = null
    }

    private fun constructCell(type: Class<out UICollectionViewCell>): UICollectionViewCell {
        val framed = try {
            type.getDeclaredConstructor(CGRect::class.java)
        } catch (error: NoSuchMethodException) {
            null
        }
        if (framed != null) {
            framed.isAccessible = true
            return framed.newInstance(makeRect(0.0, 0.0, 0.0, 0.0))
        }
        val plain = type.getDeclaredConstructor()
        plain.isAccessible = true
        return plain.newInstance()
    }

    //
    // Nested types
    //
    enum class ScrollDirection(val rawValue: Int) {
        vertical(0),
        horizontal(1);

        companion object {
            operator fun invoke(rawValue: Int): ScrollDirection? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    // An option set, as Apple's: `UICollectionView.ScrollPosition.centeredHorizontally`, `ScrollPosition()`.
    class ScrollPosition(rawValue: Int) : OptionSet<ScrollPosition>(rawValue) {

        constructor(vararg members: ScrollPosition) : this(combinedRawValue(members))

        override fun make(rawValue: Int): ScrollPosition {
            return ScrollPosition(rawValue)
        }

        companion object {

            val top: ScrollPosition
                get() = ScrollPosition(1 shl 0)

            val centeredVertically: ScrollPosition
                get() = ScrollPosition(1 shl 1)

            val bottom: ScrollPosition
                get() = ScrollPosition(1 shl 2)

            val left: ScrollPosition
                get() = ScrollPosition(1 shl 3)

            val centeredHorizontally: ScrollPosition
                get() = ScrollPosition(1 shl 4)

            val right: ScrollPosition
                get() = ScrollPosition(1 shl 5)
        }
    }

    private companion object {
        const val touchSlop = 10.0
    }
}
