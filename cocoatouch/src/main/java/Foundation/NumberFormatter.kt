package Foundation

import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.NumberFormat


// Numbers as text for a locale. Grouping and decimal marks come from the locale ("1.234,56" in
// Portuguese, "1,234.56" in English); halves round to even, as Apple's default.
class NumberFormatter {

    enum class Style {
        none,
        decimal,
        currency,
        percent
    }

    var numberStyle: Style = Style.none
    var locale: Locale = Locale.current
    var usesGroupingSeparator: Boolean? = null
    var currencyCode: String? = null
    var currencySymbol: String? = null
    var minimumIntegerDigits: Int = 1

    // Until set, the style decides: decimal 0...3 digits, currency 2...2, none and percent 0...0.
    var minimumFractionDigits: Int
        get() {
            return explicitMinimum ?: min(defaultMinimum(), maximumFractionDigits)
        }
        set(value) {
            explicitMinimum = value
        }

    var maximumFractionDigits: Int
        get() {
            return explicitMaximum ?: max(defaultMaximum(), explicitMinimum ?: 0)
        }
        set(value) {
            explicitMaximum = value
        }

    private var explicitMinimum: Int? = null
    private var explicitMaximum: Int? = null

    fun string(from: Number): String? {
        val format = build()
        val value = from
        if (value is Double && (value.isNaN() || value.isInfinite())) {
            return if (value.isNaN()) "NaN" else if (value > 0) "∞" else "-∞"
        }
        return when (value) {
            is Int, is Long, is Short, is Byte -> format.format(value.toLong())
            is java.math.BigDecimal -> format.format(value)
            else -> format.format(value.toDouble())
        }
    }

    fun number(from: String): NSNumber? {
        val format = build()
        val position = java.text.ParsePosition(0)
        val parsed = format.parse(from, position) ?: return null
        if (position.index != from.length) {
            return null
        }
        return NSNumber(parsed)
    }

    private fun defaultMinimum(): Int {
        return if (numberStyle == Style.currency) 2 else 0
    }

    private fun defaultMaximum(): Int {
        return when (numberStyle) {
            Style.decimal -> 3
            Style.currency -> 2
            else -> 0
        }
    }

    private fun build(): DecimalFormat {
        val javaLocale = locale.javaLocale
        val base = when (numberStyle) {
            Style.currency -> NumberFormat.getCurrencyInstance(javaLocale)
            Style.percent -> NumberFormat.getPercentInstance(javaLocale)
            else -> NumberFormat.getNumberInstance(javaLocale)
        }
        val format = base as DecimalFormat
        format.roundingMode = RoundingMode.HALF_EVEN
        format.minimumFractionDigits = minimumFractionDigits
        format.maximumFractionDigits = maximumFractionDigits
        format.minimumIntegerDigits = minimumIntegerDigits
        format.isGroupingUsed = usesGroupingSeparator ?: (numberStyle != Style.none)
        if (numberStyle == Style.currency) {
            val code = currencyCode
            if (code != null) {
                format.currency = java.util.Currency.getInstance(code)
            }
            if (currencySymbol != null) {
                val symbols = format.decimalFormatSymbols
                symbols.currencySymbol = currencySymbol
                format.decimalFormatSymbols = symbols
            }
        }
        return format
    }
}
