package UIKit


// A place in a text field's or text view's text: a UTF-16 offset, as UIKit's are.
open class UITextPosition internal constructor(internal val offset: Int) {

    override fun equals(other: Any?): Boolean {
        return other is UITextPosition && other.offset == offset
    }

    override fun hashCode(): Int {
        return offset
    }
}
