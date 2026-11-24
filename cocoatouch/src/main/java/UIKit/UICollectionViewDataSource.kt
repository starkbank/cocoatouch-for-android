package UIKit

import Foundation.*


interface UICollectionViewDataSource {

    fun collectionViewNumberOfItemsInSection(collectionView: UICollectionView, numberOfItemsInSection: Int): Int

    fun collectionViewCellForItemAt(collectionView: UICollectionView, cellForItemAt: IndexPath): UICollectionViewCell

    fun numberOfSections(`in`: UICollectionView): Int {
        return 1
    }
}
