package Foundation


// NSString as the bridge a String goes through: `text as NSString` is `NSString(text)`.
// (UIKit adds `size(withAttributes:)` as an extension.)
class NSString(val string: String) {

    class CompareOptions private constructor(rawValue: Int) : OptionSet<CompareOptions>(rawValue) {

        constructor(vararg members: CompareOptions) : this(members.fold(0) { bits, member -> bits or member.rawValue })

        override fun make(rawValue: Int): CompareOptions {
            return CompareOptions(rawValue)
        }

        companion object {
            val caseInsensitive = CompareOptions(1)
            val literal = CompareOptions(2)
            val backwards = CompareOptions(4)
            val anchored = CompareOptions(8)
            val numeric = CompareOptions(64)
            val diacriticInsensitive = CompareOptions(128)
            val widthInsensitive = CompareOptions(256)
            val forcedOrdering = CompareOptions(512)
            val regularExpression = CompareOptions(1024)
        }
    }

    val length: Int
        get() {
            return string.length
        }

    fun range(
        of: String,
        options: CompareOptions = CompareOptions(),
        range: NSRange? = null
    ): NSRange {
        val span = if (range == null) null else range.location until (range.location + range.length)
        val found = string.range(of = of, options = options, range = span) ?: return NSRange(location = NSNotFound, length = 0)
        return NSRange(location = found.first, length = found.last + 1 - found.first)
    }

    // "receipt.pdf" is "receipt"; a leading dot alone (".hidden") is no extension, as Apple's.
    val deletingPathExtension: String
        get() {
            val slash = string.lastIndexOf('/')
            val dot = string.lastIndexOf('.')
            if (dot <= slash + 1 || dot == string.length - 1) {
                return string
            }
            return string.substring(0, dot)
        }

    fun replacingCharacters(`in`: NSRange, with: String): String {
        return string.substring(0, `in`.location) + with + string.substring(`in`.location + `in`.length)
    }

    fun substring(with: NSRange): String {
        return string.substring(with.location, with.location + with.length)
    }

    override fun equals(other: Any?): Boolean {
        return other is NSString && other.string == string
    }

    override fun hashCode(): Int {
        return string.hashCode()
    }

    override fun toString(): String {
        return string
    }
}
