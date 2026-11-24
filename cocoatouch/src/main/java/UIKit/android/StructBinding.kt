package UIKit.android

import Foundation.*


// Swift's write-through on struct-valued properties (`scrollView.contentOffset.y = 0`): the getter
// hands out a copy whose change writes a fresh copy back through the property's setter.

internal fun boundPoint(value: CGPoint, write: (CGPoint) -> Unit): CGPoint {
    val bound = value.copy()
    bound.onChange = { write(bound.copy()) }
    return bound
}

internal fun boundSize(value: CGSize, write: (CGSize) -> Unit): CGSize {
    val bound = value.copy()
    bound.onChange = { write(bound.copy()) }
    return bound
}
