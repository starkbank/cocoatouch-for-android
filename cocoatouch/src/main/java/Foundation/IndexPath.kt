package Foundation


// A row (item) in a section. `IndexPath(row: 0, section: 0)`; a collection view's `IndexPath(item:section:)`.
data class IndexPath(val row: Int, val section: Int) : Comparable<IndexPath> {

    companion object {

        operator fun invoke(item: Int, section: Int): IndexPath {
            return IndexPath(row = item, section = section)
        }
    }

    val item: Int
        get() {
            return row
        }

    override fun compareTo(other: IndexPath): Int {
        if (section != other.section) {
            return section.compareTo(other.section)
        }
        return row.compareTo(other.row)
    }
}
