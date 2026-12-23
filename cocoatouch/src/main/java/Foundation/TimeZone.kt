package Foundation

import android.annotation.SuppressLint
import java.time.ZoneId


class TimeZone private constructor(val javaZone: java.util.TimeZone) {

    companion object {

        val current: TimeZone
            get() {
                return TimeZone(java.util.TimeZone.getDefault())
            }

        // Apple's list: the zones of the tz database's zone.tab, by their IANA names
        // ("America/Argentina/Buenos_Aires", "Asia/Kolkata"), and "GMT"; never an alias (US/Eastern, UTC,
        // Brazil/East), alphabetical. TimeZone(identifier:) still takes the aliases, as Apple's does.
        val knownTimeZoneIdentifiers: List<String> by lazy {
            knownIdentifiers { ianaIdOf(it) }
        }

        // Lint wants API 36 for getIanaID, and minSdk is 26. The call is safe: ianaLocations returns before
        // it below API 35 and catches the NoSuchMethodError of a device whose ICU is older.
        @SuppressLint("NewApi")
        private fun ianaIdOf(identifier: String): String? {
            return android.icu.util.TimeZone.getIanaID(identifier)
        }

        // ianaId is ICU's getIanaID; a test hands in one that is missing.
        internal fun knownIdentifiers(ianaId: (String) -> String?): List<String> {
            return ((ianaLocations(ianaId) ?: regionCityIds()) + "GMT").sorted()
        }

        private val tzRegions = setOf("Africa", "America", "Antarctica", "Arctic", "Asia", "Atlantic", "Australia", "Europe", "Indian", "Pacific")

        // ICU's canonical locations, by their IANA names: ICU's own canonical IDs are CLDR's, which keep
        // the old names (America/Buenos_Aires, Asia/Calcutta). getIanaID is declared from Android 15 (API
        // 35), but ICU ships in the i18n mainline module, and an Android 15 device whose module predates
        // ICU 74 (the starkPort emulator image) has no such method: the call then throws
        // NoSuchMethodError, and the list falls back. Null before API 35, and under a plain JVM, where
        // android.jar is stubs (SDK_INT 0).
        private fun ianaLocations(ianaId: (String) -> String?): Set<String>? {
            if (android.os.Build.VERSION.SDK_INT < 35) {
                return null
            }
            val canonical = android.icu.util.TimeZone.SystemTimeZoneType.CANONICAL_LOCATION
            val ids: Set<String> = android.icu.util.TimeZone.getAvailableIDs(canonical, null, null) ?: return null
            val names = try {
                ids.mapNotNull { ianaId(it) }.filter { it != android.icu.util.TimeZone.UNKNOWN_ZONE_ID }.toSet()
            } catch (missing: NoSuchMethodError) {
                return null
            }
            return names.takeIf { it.isNotEmpty() }
        }

        // Before Android 15: every Region/City name the platform knows, the tz database's links among
        // them (America/Buenos_Aires beside America/Argentina/Buenos_Aires): a superset of Apple's list.
        private fun regionCityIds(): Set<String> {
            return ZoneId.getAvailableZoneIds().filter { it.contains('/') && tzRegions.contains(it.substringBefore('/')) }.toSet()
        }

        operator fun invoke(identifier: String): TimeZone? {
            if (identifier == "UTC" || identifier == "GMT") {
                return TimeZone(java.util.TimeZone.getTimeZone(identifier))
            }
            if (!ZoneId.getAvailableZoneIds().contains(identifier)) {
                return null
            }
            return TimeZone(java.util.TimeZone.getTimeZone(identifier))
        }

        operator fun invoke(secondsFromGMT: Int): TimeZone? {
            if (Math.abs(secondsFromGMT) > 18 * 3600) {
                return null
            }
            if (secondsFromGMT == 0) {
                return TimeZone(java.util.TimeZone.getTimeZone("GMT"))
            }
            return TimeZone(java.util.TimeZone.getTimeZone(ZoneId.ofOffset("GMT", java.time.ZoneOffset.ofTotalSeconds(secondsFromGMT))))
        }
    }

    val identifier: String
        get() {
            return javaZone.id
        }

    fun secondsFromGMT(`for`: Date = Date()): Int {
        return javaZone.getOffset((`for`.timeIntervalSince1970 * 1000).toLong()) / 1000
    }

    override fun equals(other: Any?): Boolean {
        return other is TimeZone && other.javaZone.id == javaZone.id
    }

    override fun hashCode(): Int {
        return javaZone.id.hashCode()
    }

    override fun toString(): String {
        return identifier
    }
}
