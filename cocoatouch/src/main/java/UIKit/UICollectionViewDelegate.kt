package UIKit

import Foundation.*


// Every method is optional; the defaults do what UIKit does when the delegate lacks one.
interface UICollectionViewDelegate : UIScrollViewDelegate {

    fun collectionViewShouldHighlightItemAt(collectionView: UICollectionView, shouldHighlightItemAt: IndexPath): Boolean {
        return true
    }

    fun collectionViewShouldSelectItemAt(collectionView: UICollectionView, shouldSelectItemAt: IndexPath): Boolean {
        return true
    }

    fun collectionViewDidSelectItemAt(collectionView: UICollectionView, didSelectItemAt: IndexPath) {}

    fun collectionViewDidDeselectItemAt(collectionView: UICollectionView, didDeselectItemAt: IndexPath) {}

    fun collectionViewWillDisplayForItemAt(collectionView: UICollectionView, willDisplay: UICollectionViewCell, forItemAt: IndexPath) {}

    fun collectionViewDidEndDisplayingForItemAt(collectionView: UICollectionView, didEndDisplaying: UICollectionViewCell, forItemAt: IndexPath) {}
}
