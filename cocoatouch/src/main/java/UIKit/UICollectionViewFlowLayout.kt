package UIKit

import Foundation.*
import UIKit.android.boundSize
import UIKit.android.makeRect
import UIKit.android.makeSize
import kotlin.math.max


// Items in lines: rows that wrap for .vertical scrolling, columns that wrap for .horizontal. Each
// line starts at the section inset and keeps minimumInteritemSpacing between its items; lines
// keep minimumLineSpacing. Sizes and spacings come from a UICollectionViewDelegateFlowLayout when
// the delegate is one. With estimatedItemSize set, an item takes the size its cell measures when
// it first shows. Section headers and footers (headerReferenceSize) are not laid out.
open class UICollectionViewFlowLayout : UICollectionViewLayout {

    constructor() : super()

    constructor(coder: NSCoder) : super(coder)

    private var itemSizeStorage: CGSize = makeSize(50.0, 50.0)
    private var estimatedItemSizeStorage: CGSize = makeSize(0.0, 0.0)
    private var headerSizeStorage: CGSize = makeSize(0.0, 0.0)
    private var footerSizeStorage: CGSize = makeSize(0.0, 0.0)
    private var sectionInsetStorage: UIEdgeInsets = UIEdgeInsets.zero

    open var itemSize: CGSize
        get() {
            return boundSize(itemSizeStorage) { itemSize = it }
        }
        set(value) {
            itemSizeStorage = value.copy()
            invalidateLayout()
        }

    open var estimatedItemSize: CGSize
        get() {
            return boundSize(estimatedItemSizeStorage) { estimatedItemSize = it }
        }
        set(value) {
            estimatedItemSizeStorage = value.copy()
            measuredSizes.clear()
            invalidateLayout()
        }

    open var headerReferenceSize: CGSize
        get() {
            return boundSize(headerSizeStorage) { headerReferenceSize = it }
        }
        set(value) {
            headerSizeStorage = value.copy()
        }

    open var footerReferenceSize: CGSize
        get() {
            return boundSize(footerSizeStorage) { footerReferenceSize = it }
        }
        set(value) {
            footerSizeStorage = value.copy()
        }

    open var minimumLineSpacing: CGFloat = 10.0
        set(value) {
            field = value
            invalidateLayout()
        }

    open var minimumInteritemSpacing: CGFloat = 10.0
        set(value) {
            field = value
            invalidateLayout()
        }

    open var sectionInset: UIEdgeInsets
        get() {
            return sectionInsetStorage.bound { sectionInset = it }
        }
        set(value) {
            sectionInsetStorage = value.copy()
            invalidateLayout()
        }

    open var scrollDirection: UICollectionView.ScrollDirection = UICollectionView.ScrollDirection.vertical
        set(value) {
            field = value
            invalidateLayout()
        }

    //
    // UICollectionViewLayout
    //
    private val frames = ArrayList<ArrayList<CGRect>>()
    private var contentSize: CGSize = makeSize(0.0, 0.0)

    override fun prepare() {
        super.prepare()
        frames.clear()
        val collectionView = collectionView ?: return
        val bounds = collectionView.bounds
        val isVertical = scrollDirection == UICollectionView.ScrollDirection.vertical
        // `along` runs with the scrolling, `across` within a line.
        var along = 0.0
        val acrossLength = if (isVertical) bounds.size.width else bounds.size.height
        for (section in 0 until collectionView.numberOfSections) {
            val inset = insetFor(section)
            val lineSpacing = lineSpacingFor(section)
            val itemSpacing = interitemSpacingFor(section)
            val acrossStart = if (isVertical) inset.left else inset.top
            val acrossEnd = acrossLength - (if (isVertical) inset.right else inset.bottom)
            along += if (isVertical) inset.top else inset.left
            val sectionFrames = ArrayList<CGRect>()
            var across = acrossStart
            var lineThickness = 0.0
            for (item in 0 until collectionView.numberOfItems(inSection = section)) {
                val size = sizeFor(IndexPath(item = item, section = section))
                val itemAcross = if (isVertical) size.width else size.height
                val itemAlong = if (isVertical) size.height else size.width
                if (across > acrossStart && across + itemAcross > acrossEnd) {
                    along += lineThickness + lineSpacing
                    across = acrossStart
                    lineThickness = 0.0
                }
                sectionFrames.add(if (isVertical) makeRect(across, along, size.width, size.height) else makeRect(along, across, size.width, size.height))
                across += itemAcross + itemSpacing
                lineThickness = max(lineThickness, itemAlong)
            }
            along += lineThickness + (if (isVertical) inset.bottom else inset.right)
            frames.add(sectionFrames)
        }
        contentSize = if (isVertical) makeSize(bounds.size.width, along) else makeSize(along, bounds.size.height)
    }

    override val collectionViewContentSize: CGSize
        get() {
            return contentSize.copy()
        }

    override fun layoutAttributesForElements(`in`: CGRect): List<UICollectionViewLayoutAttributes>? {
        val attributes = ArrayList<UICollectionViewLayoutAttributes>()
        for ((section, sectionFrames) in frames.withIndex()) {
            for ((item, frame) in sectionFrames.withIndex()) {
                if (!frame.intersects(`in`)) {
                    continue
                }
                attributes.add(attributesFor(IndexPath(item = item, section = section), frame))
            }
        }
        return attributes
    }

    override fun layoutAttributesForItem(at: IndexPath): UICollectionViewLayoutAttributes? {
        val frame = frames.getOrNull(at.section)?.getOrNull(at.item) ?: return null
        return attributesFor(at, frame)
    }

    //
    // For UICollectionView (self-sizing items)
    //
    internal val measuredSizes = HashMap<IndexPath, CGSize>()

    internal val isSelfSizing: Boolean
        get() {
            return estimatedItemSizeStorage.width != 0.0 || estimatedItemSizeStorage.height != 0.0
        }

    //
    // Private
    //
    private fun attributesFor(path: IndexPath, frame: CGRect): UICollectionViewLayoutAttributes {
        val attributes = UICollectionViewLayoutAttributes(forCellWith = path)
        attributes.frame = frame.copy()
        return attributes
    }

    private val flowDelegate: UICollectionViewDelegateFlowLayout?
        get() {
            return collectionView?.delegate as? UICollectionViewDelegateFlowLayout
        }

    private fun sizeFor(path: IndexPath): CGSize {
        if (isSelfSizing) {
            val estimate = if (estimatedItemSizeStorage.width > 0.0) estimatedItemSizeStorage else itemSizeStorage
            return measuredSizes[path] ?: estimate
        }
        val collectionView = collectionView ?: return itemSizeStorage
        return flowDelegate?.collectionViewLayoutSizeForItemAt(collectionView, layout = this, sizeForItemAt = path) ?: itemSizeStorage
    }

    private fun insetFor(section: Int): UIEdgeInsets {
        val collectionView = collectionView ?: return sectionInsetStorage
        return flowDelegate?.collectionViewLayoutInsetForSectionAt(collectionView, layout = this, insetForSectionAt = section) ?: sectionInsetStorage
    }

    private fun lineSpacingFor(section: Int): CGFloat {
        val collectionView = collectionView ?: return minimumLineSpacing
        return flowDelegate?.collectionViewLayoutMinimumLineSpacingForSectionAt(collectionView, layout = this, minimumLineSpacingForSectionAt = section) ?: minimumLineSpacing
    }

    private fun interitemSpacingFor(section: Int): CGFloat {
        val collectionView = collectionView ?: return minimumInteritemSpacing
        return flowDelegate?.collectionViewLayoutMinimumInteritemSpacingForSectionAt(collectionView, layout = this, minimumInteritemSpacingForSectionAt = section) ?: minimumInteritemSpacing
    }

    companion object {

        val automaticSize: CGSize
            get() {
                return makeSize(-1.0, -1.0)
            }
    }
}
