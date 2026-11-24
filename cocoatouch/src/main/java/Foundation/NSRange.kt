package Foundation


const val NSNotFound: Int = Int.MAX_VALUE

data class NSRange(var location: Int, var length: Int) {

    companion object {

        // `NSRange(text.startIndex..., in: text)` is `NSRange(text.startIndex until text.endIndex, `in` = text)`.
        // A String.Index is a UTF-16 offset here, so the numbers carry over.
        operator fun invoke(range: IntRange, `in`: String): NSRange {
            return NSRange(location = range.first, length = range.last + 1 - range.first)
        }
    }

    val upperBound: Int
        get() {
            return location + length
        }
}

// `Range(nsRange, in: text)`: nil when the range does not lie inside the text.
fun Range(range: NSRange, `in`: String): IntRange? {
    if (range.location == NSNotFound || range.location < 0 || range.length < 0 || range.location + range.length > `in`.length) {
        return null
    }
    return range.location until (range.location + range.length)
}
