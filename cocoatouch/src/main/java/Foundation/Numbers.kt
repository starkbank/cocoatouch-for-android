package Foundation

import java.math.BigDecimal


// Swift's numeric initialisers and globals. `CGFloat` and `TimeInterval` are Double.
typealias CGFloat = Double
typealias TimeInterval = Double

val Int.Companion.max: Int
    get() {
        return Int.MAX_VALUE
    }

val Int.Companion.min: Int
    get() {
        return Int.MIN_VALUE
    }

val Double.Companion.pi: Double
    get() {
        return Math.PI
    }

val Double.Companion.infinity: Double
    get() {
        return POSITIVE_INFINITY
    }

val Double.Companion.greatestFiniteMagnitude: Double
    get() {
        return MAX_VALUE
    }

val Double.Companion.leastNonzeroMagnitude: Double
    get() {
        return MIN_VALUE
    }

// Int

fun Int(value: Int): Int {
    return value
}

fun Int(value: Long): Int {
    return Math.toIntExact(value)
}

// Swift truncates toward zero and traps when the value does not fit.
fun Int(value: Double): Int {
    if (value.isNaN() || value >= 2147483648.0 || value <= -2147483649.0) {
        throw ArithmeticException("Double value cannot be converted to Int: $value")
    }
    return value.toInt()
}

fun Int(text: String, radix: Int = 10): Int? {
    val value = parseInteger(text, radix) ?: return null
    return if (value < Int.MIN_VALUE || value > Int.MAX_VALUE) null else value.toInt()
}

fun Long(value: Int): Long {
    return value.toLong()
}

fun Long(value: Long): Long {
    return value
}

fun Long(value: Double): Long {
    if (value.isNaN() || value >= 9.223372036854775807E18 || value < -9.223372036854775808E18) {
        throw ArithmeticException("Double value cannot be converted to Int: $value")
    }
    return value.toLong()
}

fun Long(text: String, radix: Int = 10): Long? {
    return parseInteger(text, radix)
}

// UInt32 is a Long here: it never exceeds what the app reads (colour digits).
fun UInt32(text: String, radix: Int = 10): Long? {
    val value = parseInteger(text, radix) ?: return null
    return if (value < 0 || value > 4294967295L) null else value
}

// ASCII digits only, one optional sign: what Swift reads, not Kotlin's Unicode digits.
private fun parseInteger(text: String, radix: Int): Long? {
    if (text.isEmpty()) {
        return null
    }
    val isNegative = text[0] == '-'
    var index = if (text[0] == '-' || text[0] == '+') 1 else 0
    if (index == text.length) {
        return null
    }
    // Accumulated negative so Long.MIN_VALUE parses.
    var result = 0L
    try {
        while (index < text.length) {
            val digit = if (text[index].code < 128) java.lang.Character.digit(text[index], radix) else -1
            if (digit < 0) {
                return null
            }
            result = Math.subtractExact(Math.multiplyExact(result, radix.toLong()), digit.toLong())
            index += 1
        }
        return if (isNegative) result else Math.negateExact(result)
    } catch (error: ArithmeticException) {
        return null
    }
}

// Double and CGFloat

fun Double(value: Int): Double {
    return value.toDouble()
}

fun Double(value: Long): Double {
    return value.toDouble()
}

fun Double(value: Double): Double {
    return value
}

fun Double(value: Float): Double {
    return value.toDouble()
}

fun Double(text: String): Double? {
    // Swift parses what strtod does over the whole string: Java's own parser also takes a "f"/"d"
    // suffix and surrounding spaces, which Swift rejects.
    if (decimalGrammar.matches(text)) {
        return text.toDouble()
    }
    return when (text.trimStart('+', '-').lowercase()) {
        "inf", "infinity" -> if (text.startsWith("-")) Double.NEGATIVE_INFINITY else Double.POSITIVE_INFINITY
        "nan" -> Double.NaN
        else -> null
    }
}

private val decimalGrammar = Regex("^[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?$")

fun CGFloat(value: Int): Double {
    return value.toDouble()
}

// `CFTimeInterval(index)`: CFTimeInterval is a Double, which Kotlin cannot build from an Int.
fun CFTimeInterval(value: Int): Double {
    return value.toDouble()
}

fun CGFloat(value: Long): Double {
    return value.toDouble()
}

fun CGFloat(value: Double): Double {
    return value
}

fun CGFloat(value: Float): Double {
    return value.toDouble()
}

fun CGFloat(value: UByte): Double {
    return value.toDouble()
}

// Swift's `.rounded()`: halves go away from zero (Kotlin's round() goes to even).
fun Double.rounded(): Double {
    if (isNaN() || isInfinite()) {
        return this
    }
    val magnitude = Math.abs(this)
    val whole = Math.floor(magnitude)
    val rounded = if (magnitude - whole >= 0.5) whole + 1.0 else whole
    return if (this < 0) -rounded else rounded
}

// Globals

fun <T : Comparable<T>> min(first: T, second: T): T {
    return if (second < first) second else first
}

fun <T : Comparable<T>> max(first: T, second: T): T {
    return if (second > first) second else first
}

fun <T : Comparable<T>> min(first: T, second: T, third: T): T {
    return min(min(first, second), third)
}

fun <T : Comparable<T>> max(first: T, second: T, third: T): T {
    return max(max(first, second), third)
}

fun abs(value: Int): Int {
    return if (value < 0) -value else value
}

fun abs(value: Long): Long {
    return if (value < 0) -value else value
}

fun abs(value: Double): Double {
    return Math.abs(value)
}

fun ceil(value: Double): Double {
    return Math.ceil(value)
}

fun floor(value: Double): Double {
    return Math.floor(value)
}

fun round(value: Double): Double {
    return value.rounded()
}

fun pow(base: Double, exponent: Double): Double {
    return Math.pow(base, exponent)
}

fun sqrt(value: Double): Double {
    return Math.sqrt(value)
}

// The text Swift's `String(double)` and `"\(double)"` write: the shortest digits that read back,
// plain from 1e-4 up to 1e16, exponent form ("1e-05", "1.5e+16") outside, ".0" on a whole value.
fun swiftDescription(value: Double): String {
    if (value.isNaN()) {
        return "nan"
    }
    if (value.isInfinite()) {
        return if (value > 0) "inf" else "-inf"
    }
    if (value == 0.0) {
        return if (1.0 / value < 0) "-0.0" else "0.0"
    }
    val digits = shortestDigits(value)
    val exponent = digits.unscaledValue().abs().toString().length - digits.scale() - 1
    if (exponent < -4 || exponent >= 16) {
        return exponentForm(digits, exponent)
    }
    val plain = digits.toPlainString()
    return if (plain.contains('.')) plain else "$plain.0"
}

// JSONSerialization writes a whole double without ".0" ("1"), and the rest as Swift does.
fun jsonDescription(value: Double): String {
    val text = swiftDescription(value)
    return if (text.endsWith(".0")) text.dropLast(2) else text
}

private fun shortestDigits(value: Double): BigDecimal {
    return BigDecimal(java.lang.Double.toString(Math.abs(value))).stripTrailingZeros().let {
        if (value < 0) it.negate() else it
    }
}

private fun exponentForm(digits: BigDecimal, exponent: Int): String {
    val unscaled = digits.unscaledValue().abs().toString()
    val sign = if (digits.signum() < 0) "-" else ""
    val mantissa = if (unscaled.length == 1) unscaled else unscaled[0].toString() + "." + unscaled.substring(1)
    val exponentSign = if (exponent < 0) "-" else "+"
    val magnitude = Math.abs(exponent).toString().padStart(2, '0')
    return "${sign}${mantissa}e${exponentSign}${magnitude}"
}
