package UIKit

import Foundation.*


// Only what UIScrollView.refreshControl needs to exist: the app pulls to refresh with its own
// PullRefreshView and only checks that no scroll view has one. The control holds its state; it
// does not draw a spinner or react to pulls.
open class UIRefreshControl : UIControl {

    constructor() : super()

    constructor(coder: NSCoder) : super(coder)

    var isRefreshing: Boolean = false
        private set

    open fun beginRefreshing() {
        isRefreshing = true
    }

    open fun endRefreshing() {
        isRefreshing = false
    }
}
