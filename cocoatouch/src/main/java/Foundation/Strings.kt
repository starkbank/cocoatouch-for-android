package Foundation

import java.text.BreakIterator
import java.text.Normalizer
import java.util.Locale as JavaLocale
import kotlin.reflect.KClass


// Swift's String, Character and Substring on Kotlin's String and Char.
//
// Character is Char (one UTF-16 unit) and Substring is String. `count`, `prefix`, `suffix`,
// `dropFirst` and `dropLast` count extended grapheme clusters as Swift does. A String.Index is an
// Int offset in UTF-16 units, so an NSRange and a Range<String.Index> are the same numbers.

typealias Character = Char
typealias Substring = String

// `String.CompareOptions` is `NSString.CompareOptions`; it cannot be nested in Kotlin's String.

val String.count: Int
    get() {
        if (isSimple(this)) {
            return length
        }
        return clusterOffsets(this).size - 1
    }

val CharSequence.isEmpty: Boolean
    get() {
        return length == 0
    }

val String.first: Char?
    get() {
        return firstOrNull()
    }

val String.last: Char?
    get() {
        return lastOrNull()
    }

val String.capitalized: String
    get() {
        val result = StringBuilder(length)
        var isWordStart = true
        for (character in this) {
            val isLetterOrDigit = character.isLetterOrDigit()
            result.append(if (isWordStart && isLetterOrDigit) character.uppercaseChar() else if (isLetterOrDigit) character.lowercaseChar() else character)
            isWordStart = !isLetterOrDigit && character != '\'' && character != '’'
        }
        return result.toString()
    }

val String.startIndex: Int
    get() {
        return 0
    }

val String.endIndex: Int
    get() {
        return length
    }

val String.unicodeScalars: UnicodeScalarView
    get() {
        return UnicodeScalarView(this)
    }

val String.utf8: UTF8View
    get() {
        return UTF8View(toByteArray(Charsets.UTF_8))
    }

val String.utf16: UTF16View
    get() {
        return UTF16View(this)
    }

fun String.index(after: Int): Int {
    return after + 1
}

fun String.index(i: Int, offsetBy: Int): Int {
    return i + offsetBy
}

operator fun String.get(range: IntRange): String {
    return substring(range.first, range.last + 1)
}

fun String.hasPrefix(prefix: String): Boolean {
    return startsWith(prefix)
}

fun String.hasSuffix(suffix: String): Boolean {
    return endsWith(suffix)
}

fun String.lowercased(): String {
    return lowercase(JavaLocale.ROOT)
}

fun String.uppercased(): String {
    return uppercase(JavaLocale.ROOT)
}

fun String.prefix(maxLength: Int): String {
    if (isSimple(this)) {
        return take(maxLength)
    }
    val offsets = clusterOffsets(this)
    return substring(0, offsets[min(maxLength, offsets.size - 1)])
}

fun String.suffix(maxLength: Int): String {
    if (isSimple(this)) {
        return takeLast(maxLength)
    }
    val offsets = clusterOffsets(this)
    return substring(offsets[max(offsets.size - 1 - maxLength, 0)])
}

// The Unit keeps this apart from `suffix(maxLength)`: Kotlin tells overloads by types, not names.
fun String.suffix(from: Int, unused: Unit = Unit): String {
    return substring(from)
}

fun String.dropFirst(k: Int = 1): String {
    if (isSimple(this)) {
        return drop(k)
    }
    val offsets = clusterOffsets(this)
    return substring(offsets[min(k, offsets.size - 1)])
}

fun String.dropLast(k: Int = 1): String {
    if (isSimple(this)) {
        return take(length - k)
    }
    val offsets = clusterOffsets(this)
    return substring(0, offsets[max(offsets.size - 1 - k, 0)])
}

fun String.firstIndex(of: Char): Int? {
    val index = indexOf(of)
    return if (index < 0) null else index
}

fun String.firstIndex(of: String): Int? {
    val index = indexOf(of)
    return if (index < 0) null else index
}

fun <R : Any> CharSequence.compactMap(transform: (Char) -> R?): List<R> {
    return mapNotNull(transform)
}

fun CharSequence.allSatisfy(predicate: (Char) -> Boolean): Boolean {
    return all(predicate)
}

fun String.contains(where: (Char) -> Boolean): Boolean {
    return any(where)
}

fun String.first(where: (Char) -> Boolean): Char? {
    return firstOrNull(where)
}

// `for (index, character) in text.enumerated()`: Swift's String is a Sequence of Characters.
fun String.enumerated(): List<EnumeratedElement<Char>> {
    var offset = 0
    return map { EnumeratedElement(offset++, it) }
}

// `Set(text)`: the set of the string's characters.
fun Set(elements: String): MutableSet<Char> {
    return elements.toCollection(LinkedHashSet())
}

// Swift's split: empty pieces are left out unless asked. Note it also wins over Kotlin's `split(",")`
// for a file that imports Foundation.*; Kotlin's keeps the empty pieces.
fun String.split(
    separator: Char,
    maxSplits: Int = Int.MAX_VALUE,
    omittingEmptySubsequences: Boolean = true
): List<String> {
    return split(separator = separator.toString(), maxSplits = maxSplits, omittingEmptySubsequences = omittingEmptySubsequences)
}

fun String.split(
    separator: String,
    maxSplits: Int = Int.MAX_VALUE,
    omittingEmptySubsequences: Boolean = true
): List<String> {
    val parts = ArrayList<String>()
    var start = 0
    while (parts.size < maxSplits) {
        val index = indexOf(separator, start)
        if (index < 0) {
            break
        }
        parts.add(substring(start, index))
        start = index + separator.length
    }
    parts.add(substring(start))
    return if (omittingEmptySubsequences) parts.filter { it.isNotEmpty() } else parts
}

fun String.split(
    maxSplits: Int = Int.MAX_VALUE,
    omittingEmptySubsequences: Boolean = true,
    whereSeparator: (Char) -> Boolean
): List<String> {
    val parts = ArrayList<String>()
    var start = 0
    for (index in indices) {
        if (parts.size >= maxSplits) {
            break
        }
        if (!whereSeparator(this[index])) {
            continue
        }
        parts.add(substring(start, index))
        start = index + 1
    }
    parts.add(substring(start))
    return if (omittingEmptySubsequences) parts.filter { it.isNotEmpty() } else parts
}

// Keeps the empty pieces, as Apple's: "%@ x" gives ["", " x"].
fun String.components(separatedBy: String): List<String> {
    if (separatedBy.isEmpty()) {
        return listOf(this)
    }
    return split(separator = separatedBy, omittingEmptySubsequences = false)
}

fun String.components(separatedBy: CharacterSet): List<String> {
    val parts = ArrayList<String>()
    val current = StringBuilder()
    forEachScalar { scalar ->
        if (separatedBy.contains(UnicodeScalar(scalar))) {
            parts.add(current.toString())
            current.setLength(0)
            return@forEachScalar
        }
        current.appendCodePoint(scalar)
    }
    parts.add(current.toString())
    return parts
}

fun String.trimmingCharacters(`in`: CharacterSet): String {
    val characters = `in`
    var start = 0
    var end = length
    while (start < end) {
        val scalar = codePointAt(start)
        if (!characters.contains(UnicodeScalar(scalar))) {
            break
        }
        start += java.lang.Character.charCount(scalar)
    }
    while (end > start) {
        val scalar = codePointBefore(end)
        if (!characters.contains(UnicodeScalar(scalar))) {
            break
        }
        end -= java.lang.Character.charCount(scalar)
    }
    return substring(start, end)
}

// Everything the set does not allow is written as %XX over its UTF-8 bytes.
fun String.addingPercentEncoding(withAllowedCharacters: CharacterSet): String? {
    val result = StringBuilder(length)
    forEachScalar { scalar ->
        if (withAllowedCharacters.contains(UnicodeScalar(scalar))) {
            result.appendCodePoint(scalar)
            return@forEachScalar
        }
        for (byte in kotlin.text.String(java.lang.Character.toChars(scalar)).toByteArray(Charsets.UTF_8)) {
            result.append('%').append("0123456789ABCDEF"[(byte.toInt() shr 4) and 15]).append("0123456789ABCDEF"[byte.toInt() and 15])
        }
    }
    return result.toString()
}

fun String.removingPercentEncoding(): String? {
    return try {
        java.net.URLDecoder.decode(replace("+", "%2B"), "UTF-8")
    } catch (error: IllegalArgumentException) {
        null
    }
}

fun String.replacingOccurrences(
    of: String,
    with: String,
    options: NSString.CompareOptions = NSString.CompareOptions(),
    range: IntRange? = null
): String {
    val from = range?.first ?: 0
    val to = if (range == null) length else range.last + 1
    val target = substring(from, to)
    val replaced = if (options.contains(NSString.CompareOptions.regularExpression)) {
        regexOf(of, options).matcher(target).replaceAll(with)
    } else {
        replaceLiteral(target, of, with, options)
    }
    return substring(0, from) + replaced + substring(to)
}

// `replacingCharacters(in: Range<String.Index>, with:)`: the range is the one `Range(nsRange, in:)` gives.
fun String.replacingCharacters(`in`: IntRange, with: String): String {
    return substring(0, `in`.first) + with + substring(`in`.last + 1)
}

// The span of the first match, in UTF-16 offsets, or nil.
fun String.range(
    of: String,
    options: NSString.CompareOptions = NSString.CompareOptions(),
    range: IntRange? = null
): IntRange? {
    val from = range?.first ?: 0
    val to = if (range == null) length else range.last + 1
    val found = findFirst(substring(from, to), of, options) ?: return null
    return (found.first + from)..(found.last + from)
}

fun String.folding(options: NSString.CompareOptions, locale: Locale?): String {
    return fold(this, options).text
}

fun String.caseInsensitiveCompare(other: String): ComparisonResult {
    return ComparisonResult(fold(this, NSString.CompareOptions(NSString.CompareOptions.caseInsensitive)).text.compareTo(fold(other, NSString.CompareOptions(NSString.CompareOptions.caseInsensitive)).text))
}

fun String.localizedCaseInsensitiveCompare(other: String): ComparisonResult {
    val collator = java.text.Collator.getInstance(Locale.current.javaLocale)
    collator.strength = java.text.Collator.SECONDARY
    return ComparisonResult(collator.compare(this, other))
}

fun String.compare(other: String, locale: Locale? = null): ComparisonResult {
    val collator = java.text.Collator.getInstance((locale ?: Locale.current).javaLocale)
    return ComparisonResult(collator.compare(this, other))
}

// Constructors: Swift's String(x), String(repeating:count:), String(format:), String(decoding:as:)

// Specific overloads, not Any: Kotlin's own String(CharArray) must keep resolving to Kotlin's.
fun String(value: Int): String {
    return value.toString()
}

fun String(value: Long): String {
    return value.toString()
}

fun String(value: Double): String {
    return swiftDescription(value)
}

fun String(value: Float): String {
    return swiftDescription(value.toDouble())
}

fun String(value: Boolean): String {
    return value.toString()
}

fun String(value: Char): String {
    return value.toString()
}

fun String(value: CharSequence): String {
    return value.toString()
}

fun String(value: UnicodeScalar): String {
    return value.toString()
}

// `String(describing: x)` for anything else.
fun String(describing: Any?): String {
    return when (describing) {
        is Double -> swiftDescription(describing)
        is Float -> swiftDescription(describing.toDouble())
        // A metatype prints its bare name, as Swift's `String(describing: type(of: page))`.
        is KClass<*> -> describing.simpleName ?: describing.toString()
        else -> describing.toString()
    }
}

fun String(characters: Iterable<Char>): String {
    val builder = StringBuilder()
    for (character in characters) {
        builder.append(character)
    }
    return builder.toString()
}

@JvmName("stringOfScalars")
fun String(scalars: Iterable<UnicodeScalar>): String {
    val builder = StringBuilder()
    for (scalar in scalars) {
        builder.appendCodePoint(scalar.value)
    }
    return builder.toString()
}

fun String(repeating: String, count: Int): String {
    return repeating.repeat(count)
}

fun String(repeating: Char, count: Int): String {
    return repeating.toString().repeat(count)
}

fun String(value: Int, radix: Int): String {
    return value.toString(radix)
}

class UTF8

fun String(decoding: Data, `as`: KClass<UTF8>): String {
    return kotlin.text.String(decoding.toByteArray(), Charsets.UTF_8)
}

// `String.Encoding.utf8`: Kotlin's String takes no nested type, so `Encoding` is read from its companion.
class StringEncoding private constructor(internal val charset: java.nio.charset.Charset) {

    companion object {
        val utf8 = StringEncoding(Charsets.UTF_8)
        val ascii = StringEncoding(Charsets.US_ASCII)
        val isoLatin1 = StringEncoding(Charsets.ISO_8859_1)
        val utf16 = StringEncoding(Charsets.UTF_16)
    }
}

val String.Companion.Encoding: StringEncoding.Companion
    get() {
        return StringEncoding
    }

// Null when the text has a character the encoding cannot write, unless the conversion may lose it.
fun String.data(using: StringEncoding, allowLossyConversion: Boolean = false): Data? {
    if (!allowLossyConversion && !using.charset.newEncoder().canEncode(this)) {
        return null
    }
    return Data(toByteArray(using.charset))
}

fun String(decoding: List<Int>, `as`: KClass<UTF8>): String {
    return kotlin.text.String(ByteArray(decoding.size) { decoding[it].toByte() }, Charsets.UTF_8)
}

// Swift's format directives on Java's: %@ is %s, the length modifiers go, and no locale applies.
fun String(format: String, vararg arguments: Any?): String {
    val directive = Regex("%(\\d+\\$)?([-+ 0#]*)(\\d+)?(\\.\\d+)?(hh|h|ll|l|q|z|t|j)?([a-zA-Z@%])")
    val converted = directive.replace(format) { match ->
        val conversion = match.groupValues[6]
        if (conversion == "@") {
            return@replace "%" + match.groupValues[1] + match.groupValues[2] + match.groupValues[3] + match.groupValues[4] + "s"
        }
        if (conversion == "u") {
            return@replace "%" + match.groupValues[1] + match.groupValues[2] + match.groupValues[3] + "d"
        }
        "%" + match.groupValues[1] + match.groupValues[2] + match.groupValues[3] + match.groupValues[4] + conversion
    }
    return java.lang.String.format(JavaLocale.ROOT, converted, *arguments)
}

// Array(text) is its characters.
fun Array(text: String): MutableList<Char> {
    return text.toMutableList()
}

// Characters

val Char.isNumber: Boolean
    get() {
        val type = java.lang.Character.getType(this)
        return type == java.lang.Character.DECIMAL_DIGIT_NUMBER.toInt() || type == java.lang.Character.LETTER_NUMBER.toInt() || type == java.lang.Character.OTHER_NUMBER.toInt()
    }

val Char.isLetter: Boolean
    get() {
        return java.lang.Character.isLetter(this)
    }

val Char.isWhitespace: Boolean
    get() {
        return java.lang.Character.isWhitespace(this) || java.lang.Character.isSpaceChar(this)
    }

val Char.isUppercase: Boolean
    get() {
        return java.lang.Character.isUpperCase(this)
    }

val Char.isLowercase: Boolean
    get() {
        return java.lang.Character.isLowerCase(this)
    }

val Char.isASCII: Boolean
    get() {
        return code < 128
    }

val Char.wholeNumberValue: Int?
    get() {
        if (java.lang.Character.getType(this) != java.lang.Character.DECIMAL_DIGIT_NUMBER.toInt()) {
            return null
        }
        return java.lang.Character.digit(this, 10)
    }

fun Char.uppercased(): String {
    return toString().uppercased()
}

fun Char.lowercased(): String {
    return toString().lowercased()
}

// Views

class UnicodeScalar(val value: Int) : Comparable<UnicodeScalar> {

    override fun compareTo(other: UnicodeScalar): Int {
        return value.compareTo(other.value)
    }

    override fun equals(other: Any?): Boolean {
        return other is UnicodeScalar && other.value == value
    }

    override fun hashCode(): Int {
        return value
    }

    override fun toString(): String {
        return kotlin.text.String(java.lang.Character.toChars(value))
    }
}

class UnicodeScalarView(text: String) : AbstractList<UnicodeScalar>() {

    private val scalars: IntArray = scalarsOf(text)

    override val size: Int
        get() {
            return scalars.size
        }

    override fun get(index: Int): UnicodeScalar {
        return UnicodeScalar(scalars[index])
    }
}

class UTF8View(private val bytes: ByteArray) : AbstractList<Int>() {

    override val size: Int
        get() {
            return bytes.size
        }

    override fun get(index: Int): Int {
        return bytes[index].toInt() and 0xFF
    }

    fun toByteArray(): ByteArray {
        return bytes
    }
}

class UTF16View(private val text: String) {

    val count: Int
        get() {
            return text.length
        }
}

enum class ComparisonResult(val rawValue: Int) {
    orderedAscending(-1),
    orderedSame(0),
    orderedDescending(1);

    companion object {

        operator fun invoke(comparison: Int): ComparisonResult {
            return if (comparison < 0) orderedAscending else if (comparison > 0) orderedDescending else orderedSame
        }
    }
}

// Internals

private fun scalarsOf(text: String): IntArray {
    val scalars = ArrayList<Int>(text.length)
    text.forEachScalar { scalars.add(it) }
    return scalars.toIntArray()
}

private fun isSimple(text: String): Boolean {
    for (character in text) {
        if (character.code >= 0x300) {
            return false
        }
    }
    return true
}

// The UTF-16 offset where each cluster starts, then the length.
private fun clusterOffsets(text: String): IntArray {
    val iterator = BreakIterator.getCharacterInstance(JavaLocale.ROOT)
    iterator.setText(text)
    val offsets = ArrayList<Int>()
    var offset = iterator.first()
    while (offset != BreakIterator.DONE) {
        offsets.add(offset)
        offset = iterator.next()
    }
    return offsets.toIntArray()
}

internal inline fun String.forEachScalar(action: (Int) -> Unit) {
    var index = 0
    while (index < length) {
        val scalar = codePointAt(index)
        action(scalar)
        index += java.lang.Character.charCount(scalar)
    }
}

private class Folded(val text: String, val origins: IntArray)

// Case and diacritics folded away as the options ask; origins maps each folded unit back to its place in the original.
private fun fold(text: String, options: NSString.CompareOptions): Folded {
    val isCaseInsensitive = options.contains(NSString.CompareOptions.caseInsensitive)
    val isDiacriticInsensitive = options.contains(NSString.CompareOptions.diacriticInsensitive)
    if (!isCaseInsensitive && !isDiacriticInsensitive) {
        return Folded(text, IntArray(text.length) { it })
    }
    val result = StringBuilder(text.length)
    val origins = ArrayList<Int>(text.length)
    for (index in text.indices) {
        var piece = text[index].toString()
        if (isDiacriticInsensitive) {
            piece = Normalizer.normalize(piece, Normalizer.Form.NFD).filter { java.lang.Character.getType(it) != java.lang.Character.NON_SPACING_MARK.toInt() }
        }
        if (isCaseInsensitive) {
            piece = piece.lowercase(JavaLocale.ROOT)
        }
        result.append(piece)
        for (unit in piece.indices) {
            origins.add(index)
        }
    }
    return Folded(result.toString(), origins.toIntArray())
}

// ICU's regex (NSRegularExpression's) reads \w, \d, \b and [[:alpha:]] by Unicode. Android's
// java.util.regex is ICU already and refuses the flag that asks for it; the JVM's needs it.
internal val unicodeCharacterClassFlag: Int = if (System.getProperty("java.vm.name") == "Dalvik") 0 else java.util.regex.Pattern.UNICODE_CHARACTER_CLASS

internal fun regexOf(pattern: String, options: NSString.CompareOptions): java.util.regex.Pattern {
    var flags = unicodeCharacterClassFlag or java.util.regex.Pattern.UNICODE_CASE
    if (options.contains(NSString.CompareOptions.caseInsensitive)) {
        flags = flags or java.util.regex.Pattern.CASE_INSENSITIVE
    }
    return java.util.regex.Pattern.compile(pattern, flags)
}

private fun findFirst(text: String, needle: String, options: NSString.CompareOptions): IntRange? {
    if (options.contains(NSString.CompareOptions.regularExpression)) {
        val matcher = regexOf(needle, options).matcher(text)
        val isFound = if (options.contains(NSString.CompareOptions.anchored)) matcher.lookingAt() else matcher.find()
        return if (isFound) matcher.start() until matcher.end() else null
    }
    val haystack = fold(text, options)
    val folded = fold(needle, options).text
    if (folded.isEmpty()) {
        return null
    }
    val isBackwards = options.contains(NSString.CompareOptions.backwards)
    val index = if (isBackwards) haystack.text.lastIndexOf(folded) else haystack.text.indexOf(folded)
    if (index < 0 || (options.contains(NSString.CompareOptions.anchored) && index != 0)) {
        return null
    }
    val start = haystack.origins[index]
    val end = haystack.origins[index + folded.length - 1] + 1
    return start until end
}

private fun replaceLiteral(text: String, target: String, replacement: String, options: NSString.CompareOptions): String {
    if (target.isEmpty()) {
        return text
    }
    if (!options.contains(NSString.CompareOptions.caseInsensitive) && !options.contains(NSString.CompareOptions.diacriticInsensitive)) {
        return text.replace(target, replacement)
    }
    val result = StringBuilder()
    var rest = text
    while (true) {
        val found = findFirst(rest, target, options)
        if (found == null) {
            result.append(rest)
            return result.toString()
        }
        result.append(rest, 0, found.first).append(replacement)
        rest = rest.substring(found.last + 1)
    }
}
