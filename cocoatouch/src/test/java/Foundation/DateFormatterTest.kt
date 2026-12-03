package Foundation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test


class DateFormatterTest {

    private fun formatter(pattern: String, zone: String = "UTC", locale: String = "en_US_POSIX"): DateFormatter {
        val formatter = DateFormatter()
        formatter.locale = Locale(identifier = locale)
        formatter.calendar = Calendar(identifier = Calendar.Identifier.gregorian)
        formatter.timeZone = TimeZone(identifier = zone)!!
        formatter.dateFormat = pattern
        return formatter
    }

    private fun instant(text: String): Date {
        return Date(timeIntervalSince1970 = java.time.Instant.parse(text).epochSecond.toDouble())
    }

    @Test
    fun formatsTheApiDayAndTheNumericDay() {
        val moment = instant("2026-11-14T15:00:00Z")
        assertEquals("2026-11-14", formatter("yyyy-MM-dd").string(from = moment))
        assertEquals("14/11/2026", formatter("dd/MM/yyyy").string(from = moment))
        assertEquals("14/11/26", formatter("dd/MM/yy").string(from = moment))
    }

    @Test
    fun formatsInTheFormattersTimeZone() {
        val moment = instant("2026-11-14T02:30:00Z")
        assertEquals("2026-11-13 23:30", formatter("yyyy-MM-dd HH:mm", zone = "America/Sao_Paulo").string(from = moment))
        assertEquals("2026-11-14 11:30", formatter("yyyy-MM-dd HH:mm", zone = "Asia/Tokyo").string(from = moment))
    }

    @Test
    fun formatsNamesInTheLocale() {
        val moment = instant("2026-11-14T15:00:00Z")
        assertEquals("14 Nov 2026 - 15:00", formatter("dd MMM yyyy - HH:mm", locale = "en").string(from = moment))
        assertEquals("Saturday, November 14", formatter("EEEE, MMMM d", locale = "en").string(from = moment))
        assertEquals("Sat", formatter("EEE", locale = "en").string(from = moment))
        assertEquals("Nov", formatter("MMM", locale = "en").string(from = moment))
    }

    @Test
    fun formatsHoursAmPmFractionAndOffsets() {
        val moment = Date(timeIntervalSince1970 = java.time.Instant.parse("2026-11-14T00:05:09Z").epochSecond + 0.123456)
        assertEquals("12:05:09 AM", formatter("h:mm:ss a").string(from = moment))
        assertEquals("00:05:09.123", formatter("HH:mm:ss.SSS").string(from = moment))
        assertEquals("Z", formatter("XXX").string(from = moment))
        assertEquals("-03:00", formatter("XXX", zone = "America/Sao_Paulo").string(from = moment))
        assertEquals("-0300", formatter("Z", zone = "America/Sao_Paulo").string(from = moment))
        assertEquals("+09:00", formatter("xxx", zone = "Asia/Tokyo").string(from = moment))
        assertEquals("GMT-3", formatter("z", zone = "America/Sao_Paulo").string(from = moment))
    }

    @Test
    fun quotedTextIsLiteral() {
        val moment = instant("2026-11-14T15:00:00Z")
        assertEquals("2026-11-14T15:00:00Z", formatter("yyyy-MM-dd'T'HH:mm:ssXXX").string(from = moment))
        assertEquals("it's 15", formatter("'it''s' HH").string(from = moment))
    }

    @Test
    fun readsTheShapesTheApiWrites() {
        val parser = formatter("yyyy-MM-dd'T'HH:mm:ss.SSSXXX")
        val read = parser.date(from = "2022-04-15T19:24:00.123456+00:00")!!
        assertEquals(java.time.Instant.parse("2022-04-15T19:24:00Z").epochSecond + 0.123456, read.timeIntervalSince1970, 1e-6)
        assertEquals(java.time.Instant.parse("2022-01-03T10:00:00Z").epochSecond + 0.5, parser.date(from = "2022-01-03T10:00:00.5+00:00")!!.timeIntervalSince1970, 1e-6)
        assertEquals(instant("2022-04-15T22:24:00Z"), formatter("yyyy-MM-dd'T'HH:mm:ssXXX").date(from = "2022-04-15T19:24:00-03:00"))
        assertEquals(instant("2022-04-15T19:24:00Z"), formatter("yyyy-MM-dd'T'HH:mm:ss").date(from = "2022-04-15T19:24:00"))
    }

    @Test
    fun aBareTimeIsOnTheEpochDay() {
        assertEquals(8 * 3600.0 + 30 * 60, formatter("HH:mm").date(from = "08:30")!!.timeIntervalSince1970, 0.0)
    }

    @Test
    fun readingIsStrict() {
        val parser = formatter("yyyy-MM-dd")
        assertNotNull(parser.date(from = "2024-02-29"))
        assertNull(parser.date(from = "2023-02-29"))
        assertNull(parser.date(from = "2022-13-01"))
        assertNull(parser.date(from = "2022-00-10"))
        assertNull(parser.date(from = "2022-04-15x"))
        assertNull(parser.date(from = "garbage"))
        assertNull(parser.date(from = ""))
        assertNull(formatter("HH:mm").date(from = "24:00"))
        assertNull(formatter("HH:mm").date(from = "10:60"))
    }

    @Test
    fun readsMonthNamesAndTwelveHourClocks() {
        assertEquals(instant("2026-11-14T00:00:00Z"), formatter("dd MMM yyyy", locale = "en").date(from = "14 Nov 2026"))
        assertEquals(instant("2026-11-14T15:30:00Z"), formatter("yyyy-MM-dd h:mm a").date(from = "2026-11-14 3:30 PM"))
        assertEquals(instant("2026-11-14T00:30:00Z"), formatter("yyyy-MM-dd h:mm a").date(from = "2026-11-14 12:30 AM"))
    }

    @Test
    fun theMonthLabelOfAChartIsReadFromItsPrefix() {
        val parser = formatter("yyyy-MM", zone = "UTC")
        val date = parser.date(from = "2026-11-01".prefix("yyyy-MM".count))
        assertEquals("Nov", formatter("MMM", locale = "en").string(from = date!!))
    }

    @Test
    fun theIso8601FormatterReadsAndWritesGmt() {
        val iso = ISO8601DateFormatter()
        val date = iso.date(from = "2026-11-14T15:00:00Z")!!
        assertEquals(instant("2026-11-14T15:00:00Z"), date)
        assertEquals("2026-11-14T15:00:00Z", iso.string(from = date))
        assertNull(iso.date(from = "2026-11-14"))
    }

    @Test
    fun theCalendarDoesDayArithmeticInItsZone() {
        val calendar = Calendar(identifier = Calendar.Identifier.gregorian)
        calendar.timeZone = TimeZone(identifier = "America/Sao_Paulo")!!
        val noon = calendar.date(from = DateComponents(year = 2026, month = 11, day = 14, hour = 12))!!
        assertEquals(instant("2026-11-14T15:00:00Z"), noon)
        assertEquals(instant("2026-11-14T03:00:00Z"), calendar.startOfDay(`for` = noon))
        assertEquals(instant("2026-11-13T15:00:00Z"), calendar.date(byAdding = Calendar.Component.day, value = -1, to = noon))
        assertEquals(instant("2026-10-14T15:00:00Z"), calendar.date(byAdding = Calendar.Component.month, value = -1, to = noon))
        val parts = calendar.dateComponents(setOf(Calendar.Component.year, Calendar.Component.month), from = noon)
        assertEquals(2026, parts.year)
        assertEquals(11, parts.month)
        assertNull(parts.day)
        assertEquals(10, calendar.dateComponents(setOf(Calendar.Component.day), from = noon, to = noon.addingTimeInterval(10 * 86400.0 + 5)).day)
        assertEquals(ComparisonResult.orderedSame, calendar.compare(noon, to = noon.addingTimeInterval(3600.0), toGranularity = Calendar.Component.day))
        assertEquals(ComparisonResult.orderedAscending, calendar.compare(noon, to = noon.addingTimeInterval(86400.0), toGranularity = Calendar.Component.day))
        assertEquals(listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"), Calendar(identifier = Calendar.Identifier.gregorian).also { it.locale = Locale(identifier = "en") }.shortWeekdaySymbols)
    }

    @Test
    fun timeZonesAreFoundByNameOrOffset() {
        assertNotNull(TimeZone(identifier = "America/Sao_Paulo"))
        assertNull(TimeZone(identifier = "Mars/Base"))
        assertEquals(-10800, TimeZone(identifier = "America/Sao_Paulo")!!.secondsFromGMT(`for` = instant("2026-11-14T15:00:00Z")))
        assertEquals(0, TimeZone(secondsFromGMT = 0)!!.secondsFromGMT())
        assertEquals(3600, TimeZone(secondsFromGMT = 3600)!!.secondsFromGMT())
        assertEquals(true, TimeZone.knownTimeZoneIdentifiers.contains("America/Sao_Paulo"))
    }

    // Apple's list has the tz database's locations and GMT, alphabetical, and no alias; the aliases
    // are still taken by name.
    @Test
    fun knownTimeZonesAreApplesLocationsWithoutAliases() {
        val known = TimeZone.knownTimeZoneIdentifiers
        assertEquals(true, known.contains("GMT"))
        assertEquals(true, known.contains("Europe/London"))
        assertEquals(true, known.contains("America/Argentina/Buenos_Aires"))
        for (alias in listOf("US/Eastern", "Brazil/East", "UTC", "Zulu", "Cuba", "Etc/GMT+3", "SystemV/EST5")) {
            assertEquals(alias, false, known.contains(alias))
        }
        assertEquals(known.sorted(), known)
        assertEquals(known.toSet().count(), known.count())
        assertNotNull(TimeZone(identifier = "US/Eastern"))
        assertNotNull(TimeZone(identifier = "UTC"))
    }

    @Test
    fun dateIsComparableAndDoesIntervalMath() {
        val first = Date(timeIntervalSince1970 = 100.0)
        val second = first.addingTimeInterval(5.0)
        assertEquals(true, first < second)
        assertEquals(5.0, second.timeIntervalSince(first), 0.0)
        assertEquals(first, Date(timeIntervalSince1970 = 100.0))
        assertEquals(true, Date(timeIntervalSinceNow = 10.0) > Date())
        assertEquals(978307200.0, Date(timeIntervalSinceReferenceDate = 0.0).timeIntervalSince1970, 0.0)
    }

    @Test
    fun numberFormatterWritesTheMoneyAmount() {
        val formatter = NumberFormatter()
        formatter.numberStyle = NumberFormatter.Style.decimal
        formatter.minimumFractionDigits = 2
        formatter.maximumFractionDigits = 2
        formatter.locale = Locale(identifier = "pt")
        assertEquals("1.234,56", formatter.string(from = NSNumber(value = 123456 / 100.0)))
        formatter.locale = Locale(identifier = "en")
        assertEquals("1,234.56", formatter.string(from = NSNumber(value = 123456 / 100.0)))
        assertEquals("0.05", formatter.string(from = NSNumber(value = 5 / 100.0)))
        assertEquals("0.12", formatter.string(from = NSNumber(value = 0.125)))
        assertEquals(1234.5, formatter.number(from = "1,234.50"))
        assertNull(formatter.number(from = "abc"))
    }
}
