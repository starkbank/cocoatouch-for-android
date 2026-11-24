package UIKit

import Foundation.*


// A string with attributes over ranges of its UTF-16 units, as Foundation's. The attributes are kept
// as runs that cover the whole string in order, neighbours with equal attributes merged.
//
// Swift's `effectiveRange: &range` is an `NSRange` passed in and filled in place; `nil` is `null`.
// A Swift dictionary literal of attributes is `mapOf(NSAttributedString.Key.font to font, ...)`;
// a null value (Swift's `x as Any` of a nil) is left out.
open class NSAttributedString : NSObject {

    internal var text: String
    internal val runs: ArrayList<AttributeRun>

    constructor(string: String, attributes: Map<Key, Any?>? = null) : super() {
        text = string
        runs = ArrayList()
        if (string.isNotEmpty()) {
            runs.add(AttributeRun(string.length, cleaned(attributes)))
        }
    }

    constructor(attributedString: NSAttributedString) : super() {
        text = attributedString.text
        runs = ArrayList(attributedString.runs.map { AttributeRun(it.length, it.attributes) })
    }

    constructor() : this(string = "")

    val string: String
        get() {
            return text
        }

    val length: Int
        get() {
            return text.length
        }

    fun attribute(name: Key, at: Int, effectiveRange: NSRange?): Any? {
        val index = runIndex(at)
        fill(effectiveRange, index)
        if (index < 0) {
            return null
        }
        return runs[index].attributes[name]
    }

    fun attributes(at: Int, effectiveRange: NSRange?): Map<Key, Any> {
        val index = runIndex(at)
        fill(effectiveRange, index)
        if (index < 0) {
            return mapOf()
        }
        return runs[index].attributes
    }

    fun attributedSubstring(from: NSRange): NSAttributedString {
        checkRange(from)
        val result = NSAttributedString(string = text.substring(from.location, from.location + from.length))
        result.runs.clear()
        forEachRun(from) { start, end, attributes ->
            result.runs.add(AttributeRun(end - start, attributes))
        }
        return result
    }

    // Calls block with each stretch of range where name has one value (null where it is absent).
    fun enumerateAttribute(
        name: Key,
        `in`: NSRange,
        options: EnumerationOptions = EnumerationOptions(),
        using: (Any?, NSRange, BooleanArray) -> Unit
    ) {
        checkRange(`in`)
        val stop = booleanArrayOf(false)
        val stretches = ArrayList<Triple<Int, Int, Any?>>()
        forEachRun(`in`) { start, end, attributes ->
            val value = attributes[name]
            val last = stretches.lastOrNull()
            if (last != null && last.third == value && last.second == start) {
                stretches[stretches.size - 1] = Triple(last.first, end, value)
                return@forEachRun
            }
            stretches.add(Triple(start, end, value))
        }
        for (stretch in stretches) {
            using(stretch.third, NSRange(location = stretch.first, length = stretch.second - stretch.first), stop)
            if (stop[0]) {
                return
            }
        }
    }

    fun isEqual(to: NSAttributedString): Boolean {
        return text == to.text && runs == to.runs
    }

    override fun equals(other: Any?): Boolean {
        return other is NSAttributedString && isEqual(to = other)
    }

    override fun hashCode(): Int {
        return text.hashCode() * 31 + runs.hashCode()
    }

    override fun toString(): String {
        return text
    }

    //
    // Run storage, shared with NSMutableAttributedString and AttributedString
    //
    // The run holding the unit at index, or -1 when there is none.
    internal fun runIndex(at: Int): Int {
        if (at < 0 || at >= text.length) {
            if (at != 0 || text.isNotEmpty()) {
                throw IndexOutOfBoundsException("NSAttributedString index ${at} out of bounds (length ${text.length})")
            }
            return -1
        }
        var start = 0
        for ((index, run) in runs.withIndex()) {
            if (at < start + run.length) {
                return index
            }
            start += run.length
        }
        return -1
    }

    internal fun runStart(index: Int): Int {
        var start = 0
        for (position in 0 until index) {
            start += runs[position].length
        }
        return start
    }

    internal fun forEachRun(range: NSRange, block: (Int, Int, Map<Key, Any>) -> Unit) {
        var start = 0
        val end = range.location + range.length
        for (run in runs) {
            val runEnd = start + run.length
            val from = maxOf(start, range.location)
            val to = minOf(runEnd, end)
            if (from < to) {
                block(from, to, run.attributes)
            }
            start = runEnd
        }
    }

    internal fun checkRange(range: NSRange) {
        if (range.location < 0 || range.length < 0 || range.location + range.length > text.length) {
            throw IndexOutOfBoundsException("NSAttributedString range {${range.location}, ${range.length}} out of bounds (length ${text.length})")
        }
    }

    // Replaces the attributes over range with what change makes of each run's.
    internal fun changeAttributes(range: NSRange, change: (Map<Key, Any>) -> Map<Key, Any>) {
        checkRange(range)
        if (range.length == 0) {
            return
        }
        split(at = range.location)
        split(at = range.location + range.length)
        var start = 0
        for (run in runs) {
            if (start >= range.location && start < range.location + range.length) {
                run.attributes = change(run.attributes)
            }
            start += run.length
        }
        merge()
    }

    internal fun replace(range: NSRange, with: NSAttributedString) {
        checkRange(range)
        split(at = range.location)
        split(at = range.location + range.length)
        val before = ArrayList<AttributeRun>()
        val after = ArrayList<AttributeRun>()
        var start = 0
        for (run in runs) {
            if (start < range.location) {
                before.add(run)
            }
            if (start >= range.location + range.length) {
                after.add(run)
            }
            start += run.length
        }
        runs.clear()
        runs.addAll(before)
        runs.addAll(with.runs.map { AttributeRun(it.length, it.attributes) })
        runs.addAll(after)
        text = text.substring(0, range.location) + with.text + text.substring(range.location + range.length)
        merge()
    }

    // The attributes a plain string inserted at location takes: those of the unit before it, as
    // Foundation's replaceCharacters(in:with:) gives them (or of the first unit, at the start).
    internal fun attributesForInsertion(at: Int): Map<Key, Any> {
        if (text.isEmpty()) {
            return mapOf()
        }
        val index = runIndex(if (at > 0) at - 1 else 0)
        if (index < 0) {
            return mapOf()
        }
        return runs[index].attributes
    }

    private fun split(at: Int) {
        var start = 0
        for ((index, run) in runs.withIndex()) {
            if (at > start && at < start + run.length) {
                runs.add(index + 1, AttributeRun(start + run.length - at, run.attributes))
                run.length = at - start
                return
            }
            start += run.length
        }
    }

    private fun merge() {
        var index = 0
        while (index < runs.size) {
            val run = runs[index]
            if (run.length == 0) {
                runs.removeAt(index)
                continue
            }
            if (index > 0 && runs[index - 1].attributes == run.attributes) {
                runs[index - 1].length += run.length
                runs.removeAt(index)
                continue
            }
            index += 1
        }
    }

    private fun fill(effectiveRange: NSRange?, index: Int) {
        if (effectiveRange == null) {
            return
        }
        if (index < 0) {
            effectiveRange.location = 0
            effectiveRange.length = 0
            return
        }
        effectiveRange.location = runStart(index)
        effectiveRange.length = runs[index].length
    }

    //
    // Nested types
    //
    class Key(val rawValue: String) {

        override fun equals(other: Any?): Boolean {
            return other is Key && other.rawValue == rawValue
        }

        override fun hashCode(): Int {
            return rawValue.hashCode()
        }

        override fun toString(): String {
            return rawValue
        }

        companion object {
            val font = Key("NSFont")
            val foregroundColor = Key("NSColor")
            val backgroundColor = Key("NSBackgroundColor")
            val underlineStyle = Key("NSUnderline")
            val underlineColor = Key("NSUnderlineColor")
            val strikethroughStyle = Key("NSStrikethrough")
            val kern = Key("NSKern")
            val baselineOffset = Key("NSBaselineOffset")
            val link = Key("NSLink")
        }
    }

    class EnumerationOptions(rawValue: Int) : OptionSet<EnumerationOptions>(rawValue) {

        constructor(vararg members: EnumerationOptions) : this(members.fold(0) { bits, member -> bits or member.rawValue })

        override fun make(rawValue: Int): EnumerationOptions {
            return EnumerationOptions(rawValue)
        }

        companion object {
            val reverse = EnumerationOptions(1 shl 1)
            val longestEffectiveRangeNotRequired = EnumerationOptions(1 shl 20)
        }
    }

    internal companion object {

        fun cleaned(attributes: Map<Key, Any?>?): Map<Key, Any> {
            val result = LinkedHashMap<Key, Any>()
            for ((key, value) in attributes ?: return result) {
                if (value != null) {
                    result[key] = value
                }
            }
            return result
        }
    }
}


internal class AttributeRun(var length: Int, var attributes: Map<NSAttributedString.Key, Any>) {

    override fun equals(other: Any?): Boolean {
        return other is AttributeRun && other.length == length && other.attributes == attributes
    }

    override fun hashCode(): Int {
        return length * 31 + attributes.hashCode()
    }
}

