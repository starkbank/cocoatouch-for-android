package UIKit

import Foundation.*
import UIKit.android.makeRect


// Where a layout puts one item, in the collection view's content coordinates.
open class UICollectionViewLayoutAttributes : NSObject {

    constructor(forCellWith: IndexPath) : super() {
        indexPath = forCellWith
    }

    var indexPath: IndexPath

    open var frame: CGRect = makeRect(0.0, 0.0, 0.0, 0.0)

    open var alpha: CGFloat = 1.0

    open var isHidden: Boolean = false

    open var zIndex: Int = 0

    open val size: CGSize
        get() {
            return frame.size
        }

    open val center: CGPoint
        get() {
            return CGPoint(x = frame.midX, y = frame.midY)
        }
}
