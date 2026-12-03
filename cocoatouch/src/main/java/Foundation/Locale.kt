package Foundation


class Locale private constructor(val identifier: String, val javaLocale: java.util.Locale) {

    companion object {

        val current: Locale
            get() {
                val locale = java.util.Locale.getDefault()
                return Locale(locale.toString(), locale)
            }

        val preferredLanguages: List<String>
            get() {
                return listOf(java.util.Locale.getDefault().toLanguageTag())
            }

        // "en_US_POSIX" is the fixed, English-digits locale used to read and write machine formats.
        operator fun invoke(identifier: String): Locale {
            if (identifier == "en_US_POSIX") {
                return Locale(identifier, java.util.Locale.US)
            }
            return Locale(identifier, java.util.Locale.forLanguageTag(identifier.replace('_', '-')))
        }
    }

    val languageCode: String?
        get() {
            return javaLocale.language.ifEmpty { null }
        }

    val regionCode: String?
        get() {
            return javaLocale.country.ifEmpty { null }
        }

    // The region's name in this locale's language: "BR" is "Brasil" in Portuguese.
    fun localizedString(forRegionCode: String): String? {
        val name = java.util.Locale("", forRegionCode).getDisplayCountry(javaLocale)
        return if (name.isEmpty() || name == forRegionCode) null else name
    }

    override fun equals(other: Any?): Boolean {
        return other is Locale && other.identifier == identifier
    }

    override fun hashCode(): Int {
        return identifier.hashCode()
    }

    override fun toString(): String {
        return identifier
    }
}
