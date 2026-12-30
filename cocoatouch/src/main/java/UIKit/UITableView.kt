package UIKit

import Foundation.*
import UIKit.android.ReuseQueue
import UIKit.android.h
import UIKit.android.makePoint
import UIKit.android.makeRect
import UIKit.android.makeSize
import UIKit.android.w
import UIKit.android.x0
import UIKit.android.y0
import android.os.Handler
import android.os.Looper
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.reflect.KClass


// UIKit's table on UIScrollView. Only the rows in view have cells: each layout pass asks the data
// source for the rows that came into view and puts the cells that left it in the reuse pool, so
// `reloadData()` then `layoutIfNeeded()` builds the visible cells synchronously. Row heights come
// from the delegate or rowHeight; an automaticDimension row is measured with
// systemLayoutSizeFitting at the table's width when it first shows (estimatedRowHeight until
// then) and its height is kept until the data or the width changes. Plain-style section headers
// and footers float, as on iOS.
open class UITableView : UIScrollView {

    constructor(frame: CGRect, style: Style) : super(frame) {
        this.style = style
    }

    constructor(frame: CGRect) : super(frame)

    constructor() : super()

    constructor(coder: NSCoder) : super(coder)

    var style: Style = Style.plain
        private set

    open var dataSource: UITableViewDataSource? = null
        set(value) {
            field = value
            reloadData()
        }

    // Typed as UIScrollView's: see UITableViewDelegate.kt for `table.delegate?.tableViewDidSelectRowAt(...)`.
    override var delegate: UIScrollViewDelegate?
        get() {
            return super.delegate
        }
        set(value) {
            super.delegate = value
            invalidateGeometry()
        }

    //
    // Metrics
    //
    open var rowHeight: CGFloat = automaticDimension
        set(value) {
            field = value
            invalidateGeometry()
        }

    open var estimatedRowHeight: CGFloat = automaticDimension
        set(value) {
            field = value
            invalidateGeometry()
        }

    open var sectionHeaderHeight: CGFloat = automaticDimension
        set(value) {
            field = value
            invalidateGeometry()
        }

    open var sectionFooterHeight: CGFloat = automaticDimension
        set(value) {
            field = value
            invalidateGeometry()
        }

    open var estimatedSectionHeaderHeight: CGFloat = automaticDimension

    open var estimatedSectionFooterHeight: CGFloat = automaticDimension

    // Space above each section header (iOS 15's plain style default is 22 points).
    open var sectionHeaderTopPadding: CGFloat = automaticDimension
        set(value) {
            field = value
            invalidateGeometry()
        }

    open var separatorStyle: UITableViewCell.SeparatorStyle = UITableViewCell.SeparatorStyle.singleLine
        set(value) {
            field = value
            setNeedsLayout()
        }

    open var separatorColor: UIColor? = UIColor.separator
        set(value) {
            field = value
            setNeedsLayout()
        }

    private var separatorInsetStorage = UIEdgeInsets(top = 0.0, left = 16.0, bottom = 0.0, right = 0.0)

    open var separatorInset: UIEdgeInsets
        get() {
            return separatorInsetStorage.bound { separatorInset = it }
        }
        set(value) {
            separatorInsetStorage = value.copy()
            setNeedsLayout()
        }

    open var allowsSelection: Boolean = true

    open var allowsMultipleSelection: Boolean = false

    //
    // Header, footer and background
    //
    // Sized by its frame's height, at the table's width, above the first section.
    open var tableHeaderView: UIView? = null
        set(value) {
            if (field !== value) {
                field?.removeFromSuperview()
            }
            field = value
            adoptTableView(value)
        }

    // Below the last section.
    open var tableFooterView: UIView? = null
        set(value) {
            if (field !== value) {
                field?.removeFromSuperview()
            }
            field = value
            adoptTableView(value)
        }

    // Fills the table behind everything and does not scroll.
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
    private val reuseQueue = ReuseQueue(UITableViewCell::class.java) { type, identifier -> constructCell(type, identifier) }

    open fun register(nib: UINib?, forCellReuseIdentifier: String) {
        reuseQueue.register(nib, forCellReuseIdentifier)
    }

    open fun register(cellClass: KClass<*>?, forCellReuseIdentifier: String) {
        reuseQueue.register(cellClass?.java, forCellReuseIdentifier)
    }

    // A waiting cell (after prepareForReuse) or a new one from the registration; nil when neither.
    open fun dequeueReusableCell(withIdentifier: String): UITableViewCell? {
        val reused = reuseQueue.dequeue(withIdentifier)
        if (reused != null) {
            reused.prepareForReuse()
            return reused
        }
        val cell = reuseQueue.make(withIdentifier) ?: return null
        cell.reuseIdentifier = withIdentifier
        return cell
    }

    // As above, sized for the row; nothing registered under the identifier is a programming error.
    open fun dequeueReusableCell(withIdentifier: String, `for`: IndexPath): UITableViewCell {
        val cell = dequeueReusableCell(withIdentifier = withIdentifier)
            ?: throw IllegalStateException("unable to dequeue a cell with identifier ${withIdentifier} - must register a nib or a class for the identifier")
        ensureGeometry()
        val height = rowHeightAt(`for`) ?: cell.bounds.h
        cell.frame = makeRect(0.0, rowTopAt(`for`) ?: 0.0, bounds.w, height)
        return cell
    }

    //
    // Data
    //
    open fun reloadData() {
        needsCellReload = true
        hasData = false
        measuredHeights.clear()
        selected.clear()
        setNeedsLayout()
    }

    // The rows' cells and heights are asked again; animation is not reproduced.
    open fun reloadRows(at: List<IndexPath>, with: RowAnimation) {
        for (path in at) {
            measuredHeights.remove(path)
            val cell = visible.remove(path) ?: continue
            endDisplaying(cell, path)
        }
        hasData = false
        setNeedsLayout()
    }

    open val numberOfSections: Int
        get() {
            ensureGeometry()
            return sections.size
        }

    open fun numberOfRows(inSection: Int): Int {
        ensureGeometry()
        return sections.getOrNull(inSection)?.rowCount ?: 0
    }

    //
    // Cells and positions
    //
    // The cell shown at the row, or nil when the row is not in view.
    open fun cellForRow(at: IndexPath): UITableViewCell? {
        updateVisibleCellsNow()
        return visible[at]
    }

    open fun indexPath(`for`: UITableViewCell): IndexPath? {
        for ((path, cell) in visible) {
            if (cell === `for`) {
                return path
            }
        }
        return null
    }

    // The row under a point in the table's (content) coordinates.
    open fun indexPathForRow(at: CGPoint): IndexPath? {
        ensureGeometry()
        val y = at.y
        for ((index, section) in sections.withIndex()) {
            if (y < section.rowsTop || y >= section.footerTop) {
                continue
            }
            val row = rowAt(section, y)
            if (row >= 0) {
                return IndexPath(row = row, section = index)
            }
        }
        return null
    }

    open val visibleCells: List<UITableViewCell>
        get() {
            updateVisibleCellsNow()
            return inViewPaths().mapNotNull { visible[it] }
        }

    open val indexPathsForVisibleRows: List<IndexPath>?
        get() {
            updateVisibleCellsNow()
            return inViewPaths()
        }

    open fun rectForRow(at: IndexPath): CGRect {
        ensureGeometry()
        val top = rowTopAt(at) ?: return makeRect(0.0, 0.0, 0.0, 0.0)
        return makeRect(0.0, top, bounds.w, rowHeightAt(at) ?: 0.0)
    }

    open fun scrollToRow(at: IndexPath, atScrollPosition: ScrollPosition, animated: Boolean) {
        ensureGeometry()
        if (rowTopAt(at) == null) {
            return
        }
        pendingScroll = if (animated) null else PendingScroll(at, atScrollPosition)
        val target = scrollTarget(at, atScrollPosition)
        setContentOffset(makePoint(contentOffset.x, target), animated = animated)
    }

    //
    // Selection
    //
    open val indexPathForSelectedRow: IndexPath?
        get() {
            return selected.minOrNull()
        }

    open val indexPathsForSelectedRows: List<IndexPath>?
        get() {
            if (selected.isEmpty()) {
                return null
            }
            return selected.sorted()
        }

    open fun selectRow(at: IndexPath?, animated: Boolean, scrollPosition: ScrollPosition) {
        if (at == null) {
            for (path in selected.toList()) {
                deselectRow(at = path, animated = animated)
            }
            return
        }
        if (!allowsMultipleSelection) {
            for (path in selected.toList()) {
                if (path != at) {
                    deselectRow(at = path, animated = animated)
                }
            }
        }
        selected.add(at)
        visible[at]?.setSelected(true, animated = animated)
        if (scrollPosition != ScrollPosition.none) {
            scrollToRow(at = at, atScrollPosition = scrollPosition, animated = animated)
        }
    }

    open fun deselectRow(at: IndexPath, animated: Boolean) {
        selected.remove(at)
        visible[at]?.setSelected(false, animated = animated)
    }

    //
    // Layout
    //
    override fun layoutSubviews() {
        super.layoutSubviews()
        layoutTable()
    }

    //
    // Touches: a tap on a row highlights it and selects it, unless it became a scroll (the pan
    // cancels the touch) or the table was moving when the finger landed.
    //
    private var touchedRow: IndexPath? = null
    private var touchStart: CGPoint = makePoint(0.0, 0.0)
    private val highlightHandler by lazy { Handler(Looper.getMainLooper()) }
    private val highlightTouchedRow = Runnable { highlight(touchedRow, true) }

    override fun touchesBegan(touches: Set<UITouch>, with: UIEvent?) {
        val touch = touches.firstOrNull() ?: return
        cancelTouchSelection()
        if (!allowsSelection || touchStoppedMotion || isDragging) {
            return
        }
        val location = touch.location(`in` = this)
        val path = indexPathForRow(at = location) ?: return
        if (tableDelegate?.tableViewShouldHighlightRowAt(this, shouldHighlightRowAt = path) == false) {
            return
        }
        touchedRow = path
        touchStart = location
        highlightHandler.postDelayed(highlightTouchedRow, highlightDelayMillis)
    }

    override fun touchesMoved(touches: Set<UITouch>, with: UIEvent?) {
        val touch = touches.firstOrNull() ?: return
        if (touchedRow == null) {
            return
        }
        val location = touch.location(`in` = this)
        if (abs(location.x - touchStart.x) > touchSlop || abs(location.y - touchStart.y) > touchSlop) {
            cancelTouchSelection()
        }
    }

    override fun touchesEnded(touches: Set<UITouch>, with: UIEvent?) {
        val path = touchedRow ?: return
        highlightHandler.removeCallbacks(highlightTouchedRow)
        touchedRow = null
        highlight(path, false)
        selectByTouch(path)
    }

    override fun touchesCancelled(touches: Set<UITouch>, with: UIEvent?) {
        cancelTouchSelection()
    }

    //
    // Private: data and geometry
    //
    // A section's vertical layout, in content coordinates: padding, header, rows, footer.
    private class Section(val rowCount: Int) {
        var top = 0.0
        var padding = 0.0
        var headerHeight = 0.0
        var footerHeight = 0.0
        val rowHeights = DoubleArray(rowCount)
        val rowTops = DoubleArray(rowCount)
        // True while the row's height is an estimate (an automatic row not measured yet).
        val isEstimated = BooleanArray(rowCount)
        var rowsTop = 0.0
        var footerTop = 0.0
        var bottom = 0.0
    }

    private class PendingScroll(val path: IndexPath, val position: ScrollPosition)

    private var sections: List<Section> = listOf()
    private var hasData = false
    private var needsCellReload = true
    private var geometryWidth = -1.0
    private var footerTop = 0.0
    private val measuredHeights = HashMap<IndexPath, Double>()
    private val visible = LinkedHashMap<IndexPath, UITableViewCell>()
    private val selected = LinkedHashSet<IndexPath>()
    private val headerViews = HashMap<Int, UIView?>()
    private val footerViews = HashMap<Int, UIView?>()
    private var pendingScroll: PendingScroll? = null

    private val tableDelegate: UITableViewDelegate?
        get() {
            return delegate as? UITableViewDelegate
        }

    private fun invalidateGeometry() {
        hasData = false
        setNeedsLayout()
    }

    // Self-sized rows were measured with the old font size.
    override fun textMetricsDidChange() {
        measuredHeights.clear()
        invalidateGeometry()
        super.textMetricsDidChange()
    }

    // Counts and heights, asked again after reloadData, a change of metrics or of width.
    private fun ensureGeometry() {
        val width = bounds.w
        if (hasData && width == geometryWidth) {
            return
        }
        if (hasData) {
            // Self-sized rows depend on the width.
            measuredHeights.clear()
        }
        hasData = true
        geometryWidth = width
        val source = dataSource
        val count = if (source == null) 0 else max(source.numberOfSections(`in` = this), 0)
        clearSectionViews()
        sections = List(count) { index -> buildSection(index, source!!) }
        computeTops()
    }

    private fun buildSection(index: Int, source: UITableViewDataSource): Section {
        val section = Section(max(source.tableViewNumberOfRowsInSection(this, numberOfRowsInSection = index), 0))
        for (row in 0 until section.rowCount) {
            val path = IndexPath(row = row, section = index)
            val explicit = tableDelegate?.tableViewHeightForRowAt(this, heightForRowAt = path) ?: rowHeight
            if (explicit >= 0.0) {
                section.rowHeights[row] = explicit
                continue
            }
            val measured = measuredHeights[path]
            section.isEstimated[row] = measured == null
            section.rowHeights[row] = measured ?: estimatedHeight()
        }
        section.headerHeight = headerHeight(index)
        section.footerHeight = footerHeight(index)
        section.padding = if (section.headerHeight > 0.0 && style == Style.plain) headerPadding() else 0.0
        return section
    }

    private fun estimatedHeight(): Double {
        if (estimatedRowHeight > 0.0) {
            return estimatedRowHeight
        }
        if (rowHeight > 0.0) {
            return rowHeight
        }
        return defaultRowHeight
    }

    private fun headerPadding(): Double {
        if (sectionHeaderTopPadding >= 0.0) {
            return sectionHeaderTopPadding
        }
        return defaultHeaderPadding
    }

    private fun headerHeight(section: Int): Double {
        val height = tableDelegate?.tableViewHeightForHeaderInSection(this, heightForHeaderInSection = section) ?: sectionHeaderHeight
        if (height >= 0.0) {
            return height
        }
        val view = headerView(section) ?: return 0.0
        return fittedHeight(view)
    }

    private fun footerHeight(section: Int): Double {
        val height = tableDelegate?.tableViewHeightForFooterInSection(this, heightForFooterInSection = section) ?: sectionFooterHeight
        if (height >= 0.0) {
            return height
        }
        val view = footerView(section) ?: return 0.0
        return fittedHeight(view)
    }

    private fun clearSectionViews() {
        for (view in headerViews.values + footerViews.values) {
            view?.removeFromSuperview()
        }
        headerViews.clear()
        footerViews.clear()
    }

    private fun headerView(section: Int): UIView? {
        if (!headerViews.containsKey(section)) {
            headerViews[section] = tableDelegate?.tableViewViewForHeaderInSection(this, viewForHeaderInSection = section)
        }
        return headerViews[section]
    }

    private fun footerView(section: Int): UIView? {
        if (!footerViews.containsKey(section)) {
            footerViews[section] = tableDelegate?.tableViewViewForFooterInSection(this, viewForFooterInSection = section)
        }
        return footerViews[section]
    }

    private fun fittedHeight(view: UIView): Double {
        val target = makeSize(bounds.w, UIView.layoutFittingCompressedSize.height)
        return view.systemLayoutSizeFitting(
            target,
            withHorizontalFittingPriority = UILayoutPriority.required,
            verticalFittingPriority = UILayoutPriority.fittingSizeLevel
        ).height
    }

    // Prefix sums of every height, from under the table header; sets contentSize.
    private fun computeTops() {
        var y = tableHeaderView?.frame?.height ?: 0.0
        for (section in sections) {
            section.top = y
            y += section.padding + section.headerHeight
            section.rowsTop = y
            for (row in 0 until section.rowCount) {
                section.rowTops[row] = y
                y += section.rowHeights[row]
            }
            section.footerTop = y
            y += section.footerHeight
            section.bottom = y
        }
        footerTop = y
        y += tableFooterView?.frame?.height ?: 0.0
        contentSize = makeSize(bounds.w, y)
    }

    private fun rowTopAt(path: IndexPath): Double? {
        val section = sections.getOrNull(path.section) ?: return null
        if (path.row < 0 || path.row >= section.rowCount) {
            return null
        }
        return section.rowTops[path.row]
    }

    private fun rowHeightAt(path: IndexPath): Double? {
        val section = sections.getOrNull(path.section) ?: return null
        if (path.row < 0 || path.row >= section.rowCount) {
            return null
        }
        return section.rowHeights[path.row]
    }

    // The row whose span holds y (binary search), -1 when none.
    private fun rowAt(section: Section, y: Double): Int {
        var low = 0
        var high = section.rowCount - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val top = section.rowTops[middle]
            if (y < top) {
                high = middle - 1
                continue
            }
            if (y >= top + section.rowHeights[middle]) {
                low = middle + 1
                continue
            }
            return middle
        }
        return -1
    }

    // The first row that ends below y.
    private fun firstRowEndingBelow(section: Section, y: Double): Int {
        var low = 0
        var high = section.rowCount
        while (low < high) {
            val middle = (low + high) ushr 1
            if (section.rowTops[middle] + section.rowHeights[middle] <= y) {
                low = middle + 1
                continue
            }
            high = middle
        }
        return low
    }

    // Rows that meet [top, bottom), in order.
    private fun pathsBetween(top: Double, end: Double): List<IndexPath> {
        val paths = ArrayList<IndexPath>()
        if (end < top) {
            return paths
        }
        // A table no taller than zero (as an ambiguous layout leaves one) still shows the row at its top edge, as
        // UIKit does: its visible cells hold that row.
        val bottom = if (end > top) end else top + emptySpan
        for ((index, section) in sections.withIndex()) {
            if (section.footerTop <= top || section.rowsTop >= bottom) {
                continue
            }
            var row = firstRowEndingBelow(section, top)
            while (row < section.rowCount && section.rowTops[row] < bottom) {
                paths.add(IndexPath(row = row, section = index))
                row += 1
            }
        }
        return paths
    }

    private fun inViewPaths(): List<IndexPath> {
        val bounds = bounds
        return pathsBetween(bounds.y0, bounds.y0 + bounds.h).filter { visible.containsKey(it) }
    }

    //
    // Private: the layout of cells
    //
    // What iOS does when asked for its cells with a layout pending: it lays them out now.
    private fun updateVisibleCellsNow() {
        if (needsCellReload || needsLayout) {
            layoutTable()
        }
    }

    private var isLayingOut = false

    private fun layoutTable() {
        // A delegate method called from here (willDisplay) may ask for the visible cells.
        if (isLayingOut) {
            return
        }
        isLayingOut = true
        try {
            layoutTableNow()
        } finally {
            isLayingOut = false
        }
    }

    private fun layoutTableNow() {
        if (needsCellReload) {
            needsCellReload = false
            for ((path, cell) in visible.toList()) {
                endDisplaying(cell, path)
            }
            visible.clear()
            clearSectionViews()
        }
        ensureGeometry()
        val bounds = bounds
        tableHeaderView?.let { header ->
            header.frame = makeRect(0.0, 0.0, bounds.w, header.frame.height)
        }
        computeTops()
        val shown = fillRows()
        placeSectionViews()
        tableFooterView?.let { footer ->
            footer.frame = makeRect(0.0, footerTop, bounds.w, footer.frame.height)
        }
        backgroundView?.frame = makeRect(bounds.x0, bounds.y0, bounds.w, bounds.h)
        for (path in shown) {
            val cell = visible[path] ?: continue
            tableDelegate?.tableViewWillDisplayForRowAt(this, willDisplay = cell, forRowAt = path)
        }
    }

    // Gives a cell to every row in view (measuring automatic rows, which moves the rows after them)
    // and takes the cells of the rows that left. Returns the rows that just came into view.
    private fun fillRows(): List<IndexPath> {
        val shown = ArrayList<IndexPath>()
        var wanted: List<IndexPath> = listOf()
        if (bounds.w <= 0.0 || dataSource == null) {
            recycleExcept(wanted)
            return shown
        }
        for (attempt in 0 until maxFillRounds) {
            val bounds = bounds
            wanted = pathsBetween(bounds.y0, bounds.y0 + bounds.h)
            // The cells that left go back to the queue first, so the rows coming in reuse them.
            recycleExcept(wanted)
            var changed = false
            var shift = 0.0
            for (path in wanted) {
                var cell = visible[path]
                if (cell == null) {
                    cell = makeCell(path) ?: continue
                    visible[path] = cell
                    shown.add(path)
                }
                val delta = measureIfNeeded(path, cell)
                if (delta == 0.0) {
                    continue
                }
                changed = true
                // A row partly above the top grew or shrank: the content keeps still on screen.
                if (rowTopAt(path)!! < bounds.y0) {
                    shift += delta
                }
            }
            if (!changed && pendingScroll == null) {
                break
            }
            computeTops()
            if (shift != 0.0) {
                shiftContent(0.0, shift)
            }
            if (resolvePendingScroll()) {
                continue
            }
            if (!changed) {
                break
            }
        }
        pendingScroll = null
        recycleExcept(wanted)
        for (path in wanted) {
            val cell = visible[path] ?: continue
            placeCell(cell, path)
        }
        return shown.filter { visible.containsKey(it) }
    }

    // The offset a scrollToRow asked for, again now that the rows around it have their real
    // heights. True when it moved the content.
    private fun resolvePendingScroll(): Boolean {
        val pending = pendingScroll ?: return false
        val target = scrollTarget(pending.path, pending.position)
        if (target == bounds.y0) {
            pendingScroll = null
            return false
        }
        contentOffset = makePoint(bounds.x0, target)
        return true
    }

    private fun scrollTarget(path: IndexPath, position: ScrollPosition): Double {
        val top = rowTopAt(path) ?: return bounds.y0
        val height = rowHeightAt(path) ?: 0.0
        val insets = adjustedContentInset
        val bounds = bounds
        val visibleHeight = bounds.h - insets.top - insets.bottom
        val y = when (position) {
            ScrollPosition.top -> top - insets.top
            ScrollPosition.middle -> top + height / 2 - visibleHeight / 2 - insets.top
            ScrollPosition.bottom -> top + height - bounds.h + insets.bottom
            ScrollPosition.none -> noneTarget(top, height, bounds.y0 + insets.top, visibleHeight) - insets.top
        }
        return clampToRange(bounds.x0, y)[1]
    }

    // ScrollPosition.none: the least move that shows the row.
    private fun noneTarget(top: Double, height: Double, visibleTop: Double, visibleHeight: Double): Double {
        if (top < visibleTop) {
            return top
        }
        if (top + height > visibleTop + visibleHeight) {
            return top + height - visibleHeight
        }
        return visibleTop
    }

    private fun makeCell(path: IndexPath): UITableViewCell? {
        val source = dataSource ?: return null
        val cell = source.tableViewCellForRowAt(this, cellForRowAt = path)
        val height = rowHeightAt(path) ?: 0.0
        cell.frame = makeRect(0.0, rowTopAt(path) ?: 0.0, bounds.w, height)
        cell.isHighlighted = false
        cell.setSelected(selected.contains(path), animated = false)
        if (cell.superview !== this) {
            addSubview(cell)
        }
        return cell
    }

    // Measures an automatic row the first time it shows; returns how much its height changed.
    private fun measureIfNeeded(path: IndexPath, cell: UITableViewCell): Double {
        val section = sections[path.section]
        if (!section.isEstimated[path.row]) {
            return 0.0
        }
        val width = bounds.w
        cell.frame = makeRect(0.0, section.rowTops[path.row], width, cell.frame.height)
        val fitted = cell.contentView.systemLayoutSizeFitting(
            makeSize(width, UIView.layoutFittingCompressedSize.height),
            withHorizontalFittingPriority = UILayoutPriority.required,
            verticalFittingPriority = UILayoutPriority.fittingSizeLevel
        ).height
        val height = fitted + separatorThickness()
        measuredHeights[path] = height
        section.isEstimated[path.row] = false
        val delta = height - section.rowHeights[path.row]
        section.rowHeights[path.row] = height
        return delta
    }

    private fun separatorThickness(): Double {
        if (separatorStyle == UITableViewCell.SeparatorStyle.none) {
            return 0.0
        }
        return 1.0 / UIScreen.main.scale
    }

    private fun placeCell(cell: UITableViewCell, path: IndexPath) {
        val section = sections[path.section]
        val frame = makeRect(0.0, section.rowTops[path.row], bounds.w, section.rowHeights[path.row])
        if (cell.frame != frame) {
            cell.frame = frame
        }
        cell.showSeparator(
            shown = separatorStyle != UITableViewCell.SeparatorStyle.none,
            color = separatorColor,
            inset = separatorInsetStorage
        )
    }

    private fun recycleExcept(wanted: List<IndexPath>) {
        val keep = wanted.toHashSet()
        for ((path, cell) in visible.toList()) {
            if (keep.contains(path)) {
                continue
            }
            visible.remove(path)
            endDisplaying(cell, path)
        }
    }

    private fun endDisplaying(cell: UITableViewCell, path: IndexPath) {
        cell.removeFromSuperview()
        cell.isHighlighted = false
        tableDelegate?.tableViewDidEndDisplayingForRowAt(this, didEndDisplaying = cell, forRowAt = path)
        val identifier = cell.reuseIdentifier ?: return
        reuseQueue.enqueue(cell, identifier)
    }

    // Plain style: a header stays at the top of the visible area while its section is in view,
    // pushed up by the section's end; a footer stays at the bottom the same way.
    private fun placeSectionViews() {
        val bounds = bounds
        val insets = adjustedContentInset
        val visibleTop = bounds.y0 + insets.top
        val visibleBottom = bounds.y0 + bounds.h - insets.bottom
        val floats = style == Style.plain
        for ((index, section) in sections.withIndex()) {
            val inView = section.bottom > bounds.y0 && section.top < bounds.y0 + bounds.h
            val headerTop = section.top + section.padding
            val header = if (section.headerHeight > 0.0) headerView(index) else null
            if (header != null) {
                var y = headerTop
                if (floats) {
                    y = min(max(headerTop, visibleTop), section.bottom - section.headerHeight)
                }
                placeSectionView(header, inView, y, section.headerHeight)
            }
            val footer = if (section.footerHeight > 0.0) footerView(index) else null
            if (footer != null) {
                var y = section.footerTop
                if (floats) {
                    y = max(min(section.footerTop, visibleBottom - section.footerHeight), section.rowsTop)
                }
                placeSectionView(footer, inView, y, section.footerHeight)
            }
        }
    }

    private fun placeSectionView(view: UIView, inView: Boolean, y: Double, height: Double) {
        if (!inView) {
            view.removeFromSuperview()
            return
        }
        val frame = makeRect(0.0, y, bounds.w, height)
        if (view.frame != frame) {
            view.frame = frame
        }
        if (view.superview !== this || subviewList.lastOrNull() !== view) {
            addSubview(view)
        }
    }

    private fun adoptTableView(view: UIView?) {
        if (view != null) {
            if (bounds.w > 0.0) {
                val frame = view.frame
                view.frame = makeRect(0.0, frame.y0, bounds.w, frame.h)
            }
            if (view.superview !== this) {
                addSubview(view)
            }
        }
        setNeedsLayout()
    }

    //
    // Private: touches
    //
    private fun highlight(path: IndexPath?, highlighted: Boolean) {
        val cell = visible[path ?: return] ?: return
        cell.setHighlighted(highlighted, animated = false)
    }

    private fun cancelTouchSelection() {
        highlightHandler.removeCallbacks(highlightTouchedRow)
        highlight(touchedRow, false)
        touchedRow = null
    }

    // The row a touch in the middle of view would select, when the table selects by touch.
    private fun rowTouched(through: UIView): IndexPath? {
        if (through === this || !allowsSelection) {
            return null
        }
        val bounds = through.bounds
        val path = indexPathForRow(at = through.convert(makePoint(bounds.midX, bounds.midY), to = this)) ?: return null
        if (tableDelegate?.tableViewShouldHighlightRowAt(this, shouldHighlightRowAt = path) == false) {
            return null
        }
        return path
    }

    override fun selectsRow(containing: UIView): Boolean {
        return rowTouched(through = containing) != null
    }

    override fun selectRow(containing: UIView) {
        selectByTouch(rowTouched(through = containing) ?: return)
    }

    private fun selectByTouch(path: IndexPath) {
        val delegate = tableDelegate
        val target = if (delegate == null) path else delegate.tableViewWillSelectRowAt(this, willSelectRowAt = path) ?: return
        if (allowsMultipleSelection && selected.contains(target)) {
            deselectRow(at = target, animated = false)
            delegate?.tableViewDidDeselectRowAt(this, didDeselectRowAt = target)
            return
        }
        if (!allowsMultipleSelection) {
            for (other in selected.toList()) {
                if (other == target) {
                    continue
                }
                deselectRow(at = other, animated = false)
                delegate?.tableViewDidDeselectRowAt(this, didDeselectRowAt = other)
            }
        }
        selectRow(at = target, animated = false, scrollPosition = ScrollPosition.none)
        delegate?.tableViewDidSelectRowAt(this, didSelectRowAt = target)
    }

    private fun constructCell(type: Class<out UITableViewCell>, identifier: String): UITableViewCell {
        val styled = try {
            type.getDeclaredConstructor(UITableViewCell.CellStyle::class.java, String::class.java)
        } catch (error: NoSuchMethodException) {
            null
        }
        if (styled != null) {
            styled.isAccessible = true
            return styled.newInstance(UITableViewCell.CellStyle.default, identifier)
        }
        val plain = type.getDeclaredConstructor()
        plain.isAccessible = true
        return plain.newInstance()
    }

    //
    // Nested types
    //
    enum class Style(val rawValue: Int) {
        plain(0),
        grouped(1),
        insetGrouped(2);

        companion object {
            operator fun invoke(rawValue: Int): Style? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    enum class ScrollPosition(val rawValue: Int) {
        none(0),
        top(1),
        middle(2),
        bottom(3);

        companion object {
            operator fun invoke(rawValue: Int): ScrollPosition? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    enum class RowAnimation(val rawValue: Int) {
        fade(0),
        right(1),
        left(2),
        top(3),
        bottom(4),
        none(5),
        middle(6),
        automatic(100);

        companion object {
            operator fun invoke(rawValue: Int): RowAnimation? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    companion object {

        const val automaticDimension: CGFloat = -1.0

        private const val defaultRowHeight = 44.0
        private const val defaultHeaderPadding = 22.0
        // Fill passes when measured rows move the others (or a scrollToRow is re-aimed).
        private const val maxFillRounds = 4
        // The span an empty visible area is looked up with: what is under its top edge.
        private const val emptySpan = 1.0e-6
        private const val highlightDelayMillis = 100L
        private const val touchSlop = 10.0
    }
}
