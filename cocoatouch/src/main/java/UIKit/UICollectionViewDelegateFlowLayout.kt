package UIKit

import Foundation.*


// The defaults are the flow layout's own properties, what UIKit uses when a method is missing.
interface UICollectionViewDelegateFlowLayout : UICollectionViewDelegate {

    fun collectionViewLayoutSizeForItemAt(collectionView: UICollectionView, layout: UICollectionViewLayout, sizeForItemAt: IndexPath): CGSize {
        return (layout as? UICollectionViewFlowLayout)?.itemSize ?: CGSize(width = 0.0, height = 0.0)
    }

    fun collectionViewLayoutInsetForSectionAt(collectionView: UICollectionView, layout: UICollectionViewLayout, insetForSectionAt: Int): UIEdgeInsets {
        return (layout as? UICollectionViewFlowLayout)?.sectionInset ?: UIEdgeInsets.zero
    }

    fun collectionViewLayoutMinimumLineSpacingForSectionAt(collectionView: UICollectionView, layout: UICollectionViewLayout, minimumLineSpacingForSectionAt: Int): CGFloat {
        return (layout as? UICollectionViewFlowLayout)?.minimumLineSpacing ?: 0.0
    }

    fun collectionViewLayoutMinimumInteritemSpacingForSectionAt(collectionView: UICollectionView, layout: UICollectionViewLayout, minimumInteritemSpacingForSectionAt: Int): CGFloat {
        return (layout as? UICollectionViewFlowLayout)?.minimumInteritemSpacing ?: 0.0
    }
}
