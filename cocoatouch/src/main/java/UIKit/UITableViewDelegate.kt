package UIKit

import Foundation.*


// Every method is optional; the defaults do what UIKit does when the delegate lacks one (a height
// is the table's own property, a view is none).
interface UITableViewDelegate : UIScrollViewDelegate {

    fun tableViewHeightForRowAt(tableView: UITableView, heightForRowAt: IndexPath): CGFloat {
        return tableView.rowHeight
    }

    fun tableViewHeightForHeaderInSection(tableView: UITableView, heightForHeaderInSection: Int): CGFloat {
        return tableView.sectionHeaderHeight
    }

    fun tableViewHeightForFooterInSection(tableView: UITableView, heightForFooterInSection: Int): CGFloat {
        return tableView.sectionFooterHeight
    }

    fun tableViewViewForHeaderInSection(tableView: UITableView, viewForHeaderInSection: Int): UIView? {
        return null
    }

    fun tableViewViewForFooterInSection(tableView: UITableView, viewForFooterInSection: Int): UIView? {
        return null
    }

    fun tableViewWillDisplayForRowAt(tableView: UITableView, willDisplay: UITableViewCell, forRowAt: IndexPath) {}

    fun tableViewDidEndDisplayingForRowAt(tableView: UITableView, didEndDisplaying: UITableViewCell, forRowAt: IndexPath) {}

    fun tableViewShouldHighlightRowAt(tableView: UITableView, shouldHighlightRowAt: IndexPath): Boolean {
        return true
    }

    fun tableViewWillSelectRowAt(tableView: UITableView, willSelectRowAt: IndexPath): IndexPath? {
        return willSelectRowAt
    }

    fun tableViewDidSelectRowAt(tableView: UITableView, didSelectRowAt: IndexPath) {}

    fun tableViewDidDeselectRowAt(tableView: UITableView, didDeselectRowAt: IndexPath) {}
}


// UITableView.delegate is typed as its superclass's (a Kotlin property cannot narrow its type
// in a subclass), so Swift's `table.delegate?.tableView?(table, didSelectRowAt: path)` reaches
// the table delegate's method through this, and does nothing for another delegate, as `?` does.
fun UIScrollViewDelegate.tableViewDidSelectRowAt(tableView: UITableView, didSelectRowAt: IndexPath) {
    (this as? UITableViewDelegate)?.tableViewDidSelectRowAt(tableView, didSelectRowAt = didSelectRowAt)
}
