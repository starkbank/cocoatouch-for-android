package UIKit

import Foundation.*
import UIKit.android.makeSize


// The base a collection view asks where its items go: prepare() once the layout is invalid, then
// the content size and the attributes of the items in a rectangle.
open class UICollectionViewLayout : NSObject {

    constructor() : super()

    constructor(coder: NSCoder) : super()

    // Set by the collection view that uses the layout.
    var collectionView: UICollectionView? = null
        internal set

    open fun prepare() {}

    open val collectionViewContentSize: CGSize
        get() {
            return makeSize(0.0, 0.0)
        }

    open fun layoutAttributesForElements(`in`: CGRect): List<UICollectionViewLayoutAttributes>? {
        return null
    }

    open fun layoutAttributesForItem(at: IndexPath): UICollectionViewLayoutAttributes? {
        return null
    }

    // Whether a change of the collection view's bounds (its size, or a scroll) needs prepare() again.
    open fun shouldInvalidateLayout(forBoundsChange: CGRect): Boolean {
        val bounds = collectionView?.bounds ?: return false
        return bounds.size.width != forBoundsChange.size.width || bounds.size.height != forBoundsChange.size.height
    }

    open fun invalidateLayout() {
        collectionView?.layoutDidInvalidate()
    }
}
