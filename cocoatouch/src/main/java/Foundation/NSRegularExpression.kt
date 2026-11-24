package Foundation

import java.util.regex.Matcher
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException


class NSTextCheckingResult internal constructor(private val matcher: Matcher) {

    private val starts: IntArray = IntArray(matcher.groupCount() + 1) { matcher.start(it) }
    private val ends: IntArray = IntArray(matcher.groupCount() + 1) { matcher.end(it) }

    val numberOfRanges: Int
        get() {
            return starts.size
        }

    val range: NSRange
        get() {
            return range(at = 0)
        }

    // A group that did not take part is {NSNotFound, 0}.
    fun range(at: Int): NSRange {
        if (starts[at] < 0) {
            return NSRange(location = NSNotFound, length = 0)
        }
        return NSRange(location = starts[at], length = ends[at] - starts[at])
    }
}


// ICU-flavoured regular expressions over java.util.regex: Unicode classes for \d \w \s \b, as ICU.
class NSRegularExpression(pattern: String, options: Options = Options()) {

    class Options private constructor(rawValue: Int) : OptionSet<Options>(rawValue) {

        constructor(vararg members: Options) : this(members.fold(0) { bits, member -> bits or member.rawValue })

        override fun make(rawValue: Int): Options {
            return Options(rawValue)
        }

        companion object {
            val caseInsensitive = Options(1)
            val allowCommentsAndWhitespace = Options(2)
            val ignoreMetacharacters = Options(4)
            val dotMatchesLineSeparators = Options(8)
            val anchorsMatchLines = Options(16)
        }
    }

    val pattern: String = pattern
    private val compiled: Pattern

    init {
        var flags = unicodeCharacterClassFlag or Pattern.UNICODE_CASE
        if (options.contains(Options.caseInsensitive)) {
            flags = flags or Pattern.CASE_INSENSITIVE
        }
        if (options.contains(Options.allowCommentsAndWhitespace)) {
            flags = flags or Pattern.COMMENTS
        }
        if (options.contains(Options.ignoreMetacharacters)) {
            flags = flags or Pattern.LITERAL
        }
        if (options.contains(Options.dotMatchesLineSeparators)) {
            flags = flags or Pattern.DOTALL
        }
        if (options.contains(Options.anchorsMatchLines)) {
            flags = flags or Pattern.MULTILINE
        }
        try {
            compiled = Pattern.compile(pattern, flags)
        } catch (error: PatternSyntaxException) {
            throw NSError(domain = "NSCocoaErrorDomain", code = 2048)
        }
    }

    fun firstMatch(`in`: String, range: NSRange, options: Any? = null): NSTextCheckingResult? {
        val matcher = compiled.matcher(`in`)
        matcher.region(range.location, range.location + range.length)
        // The region is the whole text for lookaround and anchors, as NSRegularExpression's default.
        matcher.useTransparentBounds(true)
        matcher.useAnchoringBounds(false)
        return if (matcher.find()) NSTextCheckingResult(matcher) else null
    }

    fun matches(`in`: String, range: NSRange, options: Any? = null): List<NSTextCheckingResult> {
        val matcher = compiled.matcher(`in`)
        matcher.region(range.location, range.location + range.length)
        matcher.useTransparentBounds(true)
        matcher.useAnchoringBounds(false)
        val results = ArrayList<NSTextCheckingResult>()
        while (matcher.find()) {
            results.add(NSTextCheckingResult(matcher))
        }
        return results
    }
}
