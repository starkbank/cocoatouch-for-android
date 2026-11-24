package UIKit

import Foundation.*


// The two required methods are abstract; the optional one has what UIKit does without it.
interface UITableViewDataSource {

    fun tableViewNumberOfRowsInSection(tableView: UITableView, numberOfRowsInSection: Int): Int

    fun tableViewCellForRowAt(tableView: UITableView, cellForRowAt: IndexPath): UITableViewCell

    fun numberOfSections(`in`: UITableView): Int {
        return 1
    }
}
