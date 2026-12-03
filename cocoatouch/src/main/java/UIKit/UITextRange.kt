package UIKit


open class UITextRange internal constructor(open val start: UITextPosition, open val end: UITextPosition) {

    open val isEmpty: Boolean
        get() {
            return start.offset == end.offset
        }

    override fun equals(other: Any?): Boolean {
        return other is UITextRange && other.start == start && other.end == end
    }

    override fun hashCode(): Int {
        return start.offset * 31 + end.offset
    }
}
