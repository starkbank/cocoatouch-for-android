package Foundation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config


// The zone list on Android 15. ICU comes from the i18n mainline module, so an API 35 device may lack
// getIanaID (the starkPort emulator does): the list must still be Apple's shape, not a crash. Before the
// fix, the first spending rule shown on the device (SpendingRuleText) threw NoSuchMethodError.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimeZoneOnAndroidTest {

    @Test
    fun aMissingGetIanaIdFallsBackToTheRegionCityNames() {
        val known = TimeZone.knownIdentifiers { throw NoSuchMethodError("android.icu.util.TimeZone.getIanaID") }
        assertTrue(known.contains("America/Sao_Paulo"))
        assertTrue(known.contains("GMT"))
        assertEquals(known.sorted(), known)
        assertTrue(known.none { it == "US/Eastern" || it == "UTC" })
    }

    @Test
    fun withGetIanaIdTheListIsIcusLocationsByTheirIanaNames() {
        val known = TimeZone.knownTimeZoneIdentifiers
        assertTrue(known.contains("America/Argentina/Buenos_Aires"))
        assertTrue(known.contains("Asia/Kolkata"))
        assertTrue(!known.contains("Asia/Calcutta"))
    }
}
