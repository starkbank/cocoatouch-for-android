package Foundation

import java.math.BigDecimal
import java.math.BigInteger


// JSON as Apple's JSONSerialization reads and writes it.
//
// Reading gives Map<String, Any?> (a LinkedHashMap, in document order), List<Any?>, String,
// Boolean, NSNull for null, and numbers as: Long for an integer that fits, Double for any other.
// A translated `as? Int`, `as? Long` or `as? Double` on such a value must be `.asInt`,
// `.asLong` or `.asDouble` (below): a Kotlin cast cannot see that Long 3 is also an Int.
//
// Writing is byte for byte what iOS writes for the same input, since the text is signed:
// no spaces, "/" written "\/", non-ASCII left as it is, keys in insertion order or, with
// `.sortedKeys`, in the order NSString's compare gives them (see sortedKeyOrder), whole doubles
// without ".0".
object JSONSerialization {

    class ReadingOptions private constructor(rawValue: Int) : OptionSet<ReadingOptions>(rawValue) {

        constructor(vararg members: ReadingOptions) : this(members.fold(0) { bits, member -> bits or member.rawValue })

        override fun make(rawValue: Int): ReadingOptions {
            return ReadingOptions(rawValue)
        }

        companion object {
            val mutableContainers = ReadingOptions(1)
            val mutableLeaves = ReadingOptions(2)
            val fragmentsAllowed = ReadingOptions(4)
            val allowFragments = fragmentsAllowed
        }
    }

    class WritingOptions private constructor(rawValue: Int) : OptionSet<WritingOptions>(rawValue) {

        constructor(vararg members: WritingOptions) : this(members.fold(0) { bits, member -> bits or member.rawValue })

        override fun make(rawValue: Int): WritingOptions {
            return WritingOptions(rawValue)
        }

        companion object {
            val prettyPrinted = WritingOptions(1)
            val sortedKeys = WritingOptions(2)
            val fragmentsAllowed = WritingOptions(4)
            val withoutEscapingSlashes = WritingOptions(8)
        }
    }

    fun jsonObject(with: Data, options: ReadingOptions = ReadingOptions()): Any? {
        return JsonReader(String(decoding = with, `as` = UTF8::class), options.contains(ReadingOptions.fragmentsAllowed)).read()
    }

    fun data(withJSONObject: Any?, options: WritingOptions = WritingOptions()): Data {
        return Data(JsonWriter(options).write(withJSONObject).toByteArray(Charsets.UTF_8))
    }

    fun isValidJSONObject(obj: Any?): Boolean {
        return tryOrNull { JsonWriter(WritingOptions()).write(obj) } != null
    }
}

internal fun jsonError(message: String): NSError {
    return NSError(domain = "NSCocoaErrorDomain", code = 3840, userInfo = mapOf("NSDebugDescription" to message))
}

// Number casts for values that came out of JSON (or any Any): Kotlin's `as? Int` fails on a Long.
val Any?.asInt: Int?
    get() {
        val number = this as? Number ?: return null
        if (number is Double || number is Float) {
            val value = number.toDouble()
            return if (value == Math.rint(value) && Math.abs(value) <= Int.MAX_VALUE) value.toInt() else null
        }
        val value = number.toLong()
        return if (value < Int.MIN_VALUE || value > Int.MAX_VALUE) null else value.toInt()
    }

val Any?.asLong: Long?
    get() {
        val number = this as? Number ?: return null
        if (number is Double || number is Float) {
            val value = number.toDouble()
            return if (value == Math.rint(value) && Math.abs(value) < 9.2e18) value.toLong() else null
        }
        return number.toLong()
    }

val Any?.asDouble: Double?
    get() {
        return (this as? Number)?.toDouble()
    }

val Any?.asBool: Boolean?
    get() {
        return this as? Boolean
    }

private class JsonReader(private val text: String, private val isFragmentAllowed: Boolean) {

    private var position = 0

    fun read(): Any? {
        skipWhitespace()
        if (position >= text.length) {
            throw jsonError("No value.")
        }
        val value = readValue(0)
        skipWhitespace()
        if (position < text.length) {
            throw jsonError("Unexpected character after the value at $position.")
        }
        if (!isFragmentAllowed && value !is Map<*, *> && value !is List<*>) {
            throw jsonError("JSON text did not start with array or object and option to allow fragments not set.")
        }
        return value
    }

    private fun readValue(depth: Int): Any? {
        if (depth > 512) {
            throw jsonError("Too many nested arrays or dictionaries.")
        }
        if (position >= text.length) {
            throw jsonError("Unexpected end of file.")
        }
        return when (val character = text[position]) {
            '{' -> readObject(depth)
            '[' -> readArray(depth)
            '"' -> readString()
            't' -> readWord("true", true)
            'f' -> readWord("false", false)
            'n' -> readWord("null", NSNull())
            else -> if (character == '-' || character in '0'..'9') readNumber() else throw jsonError("Invalid value around character $position.")
        }
    }

    private fun readWord(word: String, value: Any): Any {
        if (!text.startsWith(word, position)) {
            throw jsonError("Invalid value around character $position.")
        }
        position += word.length
        return value
    }

    private fun readObject(depth: Int): Map<String, Any?> {
        val result = LinkedHashMap<String, Any?>()
        position += 1
        skipWhitespace()
        if (peek() == '}') {
            position += 1
            return result
        }
        while (true) {
            skipWhitespace()
            if (peek() != '"') {
                throw jsonError("Unexpected character around $position: a key was expected.")
            }
            val key = readString()
            skipWhitespace()
            if (peek() != ':') {
                throw jsonError("Unexpected character around $position: ':' was expected.")
            }
            position += 1
            skipWhitespace()
            result.put(key, readValue(depth + 1))
            skipWhitespace()
            val next = peek()
            position += 1
            if (next == '}') {
                return result
            }
            if (next != ',') {
                throw jsonError("Unexpected character around ${position - 1}: ',' or '}' was expected.")
            }
        }
    }

    private fun readArray(depth: Int): List<Any?> {
        val result = ArrayList<Any?>()
        position += 1
        skipWhitespace()
        if (peek() == ']') {
            position += 1
            return result
        }
        while (true) {
            skipWhitespace()
            result.add(readValue(depth + 1))
            skipWhitespace()
            val next = peek()
            position += 1
            if (next == ']') {
                return result
            }
            if (next != ',') {
                throw jsonError("Unexpected character around ${position - 1}: ',' or ']' was expected.")
            }
        }
    }

    private fun readString(): String {
        position += 1
        val result = StringBuilder()
        while (true) {
            if (position >= text.length) {
                throw jsonError("Unterminated string.")
            }
            val character = text[position]
            position += 1
            if (character == '"') {
                return result.toString()
            }
            if (character.code < 0x20) {
                throw jsonError("Unescaped control character in a string.")
            }
            if (character != '\\') {
                result.append(character)
                continue
            }
            if (position >= text.length) {
                throw jsonError("Unterminated string.")
            }
            val escaped = text[position]
            position += 1
            when (escaped) {
                '"' -> result.append('"')
                '\\' -> result.append('\\')
                '/' -> result.append('/')
                'b' -> result.append('\b')
                'f' -> result.append('\u000c')
                'n' -> result.append('\n')
                'r' -> result.append('\r')
                't' -> result.append('\t')
                'u' -> {
                    if (position + 4 > text.length) {
                        throw jsonError("Invalid unicode escape.")
                    }
                    val code = text.substring(position, position + 4).toIntOrNull(16) ?: throw jsonError("Invalid unicode escape.")
                    result.append(code.toChar())
                    position += 4
                }
                else -> throw jsonError("Invalid escape sequence around character ${position - 1}.")
            }
        }
    }

    private fun readNumber(): Any {
        val start = position
        if (peek() == '-') {
            position += 1
        }
        if (peek() == '0') {
            position += 1
        } else if (peek() in '1'..'9') {
            skipDigits()
        } else {
            throw jsonError("Invalid number around character $start.")
        }
        var isInteger = true
        if (peek() == '.') {
            isInteger = false
            position += 1
            if (peek() !in '0'..'9') {
                throw jsonError("Invalid number around character $start.")
            }
            skipDigits()
        }
        if (peek() == 'e' || peek() == 'E') {
            isInteger = false
            position += 1
            if (peek() == '+' || peek() == '-') {
                position += 1
            }
            if (peek() !in '0'..'9') {
                throw jsonError("Invalid number around character $start.")
            }
            skipDigits()
        }
        val literal = text.substring(start, position)
        if (isInteger) {
            return literal.toLongOrNull() ?: literal.toDouble()
        }
        return literal.toDouble()
    }

    private fun skipDigits() {
        while (peek() in '0'..'9') {
            position += 1
        }
    }

    private fun peek(): Char {
        return if (position < text.length) text[position] else '\u0000'
    }

    private fun skipWhitespace() {
        while (position < text.length && (text[position] == ' ' || text[position] == '\n' || text[position] == '\r' || text[position] == '\t')) {
            position += 1
        }
    }
}

internal class JsonWriter(options: JSONSerialization.WritingOptions) {

    private val isPretty = options.contains(JSONSerialization.WritingOptions.prettyPrinted)
    private val isSorted = options.contains(JSONSerialization.WritingOptions.sortedKeys)
    private val isFragmentAllowed = options.contains(JSONSerialization.WritingOptions.fragmentsAllowed)
    private val isSlashEscaped = !options.contains(JSONSerialization.WritingOptions.withoutEscapingSlashes)
    private val out = StringBuilder()

    fun write(value: Any?): String {
        if (!isFragmentAllowed && value !is Map<*, *> && value !is List<*>) {
            throw NSError(domain = "NSInvalidArgumentException", code = 0, userInfo = mapOf("reason" to "Invalid top-level type in JSON write"))
        }
        writeValue(value, 0)
        return out.toString()
    }

    private fun writeValue(value: Any?, depth: Int) {
        when (value) {
            null, is NSNull -> out.append("null")
            is String -> writeString(value)
            is Boolean -> out.append(if (value) "true" else "false")
            is Int, is Long, is Short, is Byte, is BigInteger -> out.append(value.toString())
            is Double -> writeDouble(value)
            is Float -> writeDouble(java.lang.Float.toString(value).toDouble().also { checkFinite(value.toDouble()) })
            is BigDecimal -> out.append(value.toPlainString())
            is Map<*, *> -> writeObject(value, depth)
            is Iterable<*> -> writeArray(value.toList(), depth)
            is Array<*> -> writeArray(value.toList(), depth)
            else -> throw NSError(domain = "NSInvalidArgumentException", code = 0, userInfo = mapOf("reason" to "Invalid type in JSON write (${value.javaClass.name})"))
        }
    }

    private fun checkFinite(value: Double) {
        if (value.isNaN() || value.isInfinite()) {
            throw NSError(domain = "NSInvalidArgumentException", code = 0, userInfo = mapOf("reason" to "Invalid number value ($value) in JSON write"))
        }
    }

    private fun writeDouble(value: Double) {
        checkFinite(value)
        out.append(jsonDescription(value))
    }

    private fun writeObject(map: Map<*, *>, depth: Int) {
        if (map.isEmpty()) {
            out.append("{}")
            return
        }
        for (key in map.keys) {
            if (key !is String) {
                throw NSError(domain = "NSInvalidArgumentException", code = 0, userInfo = mapOf("reason" to "Invalid object, keys must be strings"))
            }
        }
        val keys = map.keys.map { it as String }
        val ordered = if (isSorted) keys.sortedWith(sortedKeyOrder) else keys
        out.append('{')
        for ((index, key) in ordered.withIndex()) {
            if (index > 0) {
                out.append(',')
            }
            newline(depth + 1)
            writeString(key)
            out.append(if (isPretty) " : " else ":")
            writeValue(map[key], depth + 1)
        }
        newline(depth)
        out.append('}')
    }

    private fun writeArray(items: List<Any?>, depth: Int) {
        if (items.isEmpty()) {
            out.append("[]")
            return
        }
        out.append('[')
        for ((index, item) in items.withIndex()) {
            if (index > 0) {
                out.append(',')
            }
            newline(depth + 1)
            writeValue(item, depth + 1)
        }
        newline(depth)
        out.append(']')
    }

    private fun newline(depth: Int) {
        if (!isPretty) {
            return
        }
        out.append('\n')
        for (level in 0 until depth) {
            out.append("  ")
        }
    }

    private fun writeString(text: String) {
        out.append('"')
        for (character in text) {
            when {
                character == '"' -> out.append("\\\"")
                character == '\\' -> out.append("\\\\")
                character == '/' && isSlashEscaped -> out.append("\\/")
                character == '\b' -> out.append("\\b")
                character == '\u000c' -> out.append("\\f")
                character == '\n' -> out.append("\\n")
                character == '\r' -> out.append("\\r")
                character == '\t' -> out.append("\\t")
                character.code < 0x20 -> out.append("\\u").append(Integer.toHexString(character.code).padStart(4, '0'))
                else -> out.append(character)
            }
        }
        out.append('"')
    }
}


// Apple sorts `.sortedKeys` with `key.compare(other, options: [.numeric, .caseInsensitive,
// .forcedOrdering], locale: .system)` (NSJSONSerialization, and swift-foundation's JSONWriter on
// Darwin), not by code unit: "cardholder" < "cardId", "item2" < "item10", "a" < "B".
internal val sortedKeyOrder = Comparator<String> { a, b -> compareAsNSString(a, b) }

private val rootCollator: java.text.Collator = java.text.Collator.getInstance(java.util.Locale.ROOT)

private fun compareAsNSString(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        if (a[i] in '0'..'9' && b[j] in '0'..'9') {
            val endA = digitRunEnd(a, i)
            val endB = digitRunEnd(b, j)
            val order = compareDigitRuns(a.substring(i, endA), b.substring(j, endB))
            if (order != 0) {
                return order
            }
            i = endA
            j = endB
            continue
        }
        val left = a[i].lowercaseChar()
        val right = b[j].lowercaseChar()
        if (left == right) {
            i += 1
            j += 1
            continue
        }
        // Letters and digits of ASCII order as their folded code; anything else (punctuation,
        // accents) goes through the locale's collation, as the system locale makes CFString do.
        if (left.isAsciiLetterOrDigit() && right.isAsciiLetterOrDigit()) {
            return left.compareTo(right)
        }
        val collated = rootCollator.compare(a.substring(i), b.substring(j))
        if (collated != 0) {
            return collated
        }
        return left.compareTo(right)
    }
    val remaining = (a.length - i).compareTo(b.length - j)
    if (remaining != 0) {
        return remaining
    }
    // .forcedOrdering: strings equal but for case or leading zeros still get a fixed order.
    return a.compareTo(b)
}

private fun digitRunEnd(text: String, start: Int): Int {
    var end = start
    while (end < text.length && text[end] in '0'..'9') {
        end += 1
    }
    return end
}

private fun compareDigitRuns(a: String, b: String): Int {
    val left = a.trimStart('0')
    val right = b.trimStart('0')
    if (left.length != right.length) {
        return left.length.compareTo(right.length)
    }
    return left.compareTo(right)
}

private fun Char.isAsciiLetterOrDigit(): Boolean {
    return this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'
}
