package Foundation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test


class StringShimsTest {

    @Test
    fun countsGraphemeClusters() {
        assertEquals(3, "abc".count)
        assertEquals(1, "é".count)
        assertEquals(13, String(repeating = "é", count = 13).count)
        assertEquals(26, "é".repeat(13).unicodeScalars.count)
        assertEquals(0, "".count)
        assertTrue("".isEmpty)
        assertFalse(" ".isEmpty)
    }

    @Test
    fun prefixSuffixAndDropsAreSafePastTheEnd() {
        assertEquals("ab", "abcdef".prefix(2))
        assertEquals("abcdef", "abcdef".prefix(99))
        assertEquals("ef", "abcdef".suffix(2))
        assertEquals("bcdef", "abcdef".dropFirst())
        assertEquals("def", "abcdef".dropFirst(3))
        assertEquals("abcde", "abcdef".dropLast())
        assertEquals("", "abc".dropFirst(9))
        assertEquals("éx", "éxyz".prefix(2))
        assertEquals("Pix", "pix".prefix(1).uppercased() + "pix".dropFirst())
    }

    @Test
    fun firstAndLastAreNullableProperties() {
        assertEquals('a', "abc".first)
        assertEquals('c', "abc".last)
        assertNull("".first)
    }

    @Test
    fun hasPrefixAndSuffix() {
        assertTrue("paymentRequestType".hasPrefix("payment"))
        assertTrue("x.starkbank.com".hasSuffix("starkbank.com"))
        assertFalse("a".hasPrefix("ab"))
    }

    @Test
    fun capitalizedTitleCasesEveryWord() {
        assertEquals("Confirmed", "confirmed".capitalized)
        assertEquals("Paymentrequest", "paymentRequest".capitalized)
        assertEquals("Hello World", "hello wORLD".capitalized)
        assertEquals("Don't Go", "don't go".capitalized)
    }

    @Test
    fun splitOmitsEmptyPiecesUnlessAsked() {
        assertEquals(listOf("a", "b"), "a,,b".split(separator = ","))
        assertEquals(listOf("a", "", "b"), "a,,b".split(separator = ",", omittingEmptySubsequences = false))
        assertEquals(listOf("a", "b,c"), "a,b,c".split(separator = ',', maxSplits = 1))
        assertEquals(listOf("Maria", "Silva"), "  Maria   Silva ".split(whereSeparator = { it.isWhitespace }))
        assertEquals(listOf("", "x"), ";x".split(separator = ";", omittingEmptySubsequences = false))
        assertEquals(listOf("a", "b", "c"), "a%@b%@c".components(separatedBy = "%@"))
    }

    @Test
    fun trimmingUsesTheCharacterSet() {
        assertEquals("a b", " \n a b\t ".trimmingCharacters(`in` = CharacterSet.whitespacesAndNewlines))
        assertEquals("a \n", " a \n".trimmingCharacters(`in` = CharacterSet.whitespaces))
        assertEquals("seg", "seg.".trimmingCharacters(`in` = CharacterSet(charactersIn = ".")))
    }

    @Test
    fun replacingOccurrencesLiteralAndRegular() {
        assertEquals("a b c", "a_b_c".replacingOccurrences(of = "_", with = " "))
        assertEquals("Hi Ana", "Hi {name}".replacingOccurrences(of = "{name}", with = "Ana"))
        assertEquals("%2B", "+".replacingOccurrences(of = "\\+", with = "%2B", options = NSString.CompareOptions(NSString.CompareOptions.regularExpression)))
        assertEquals("X-X", "a-b".replacingOccurrences(of = "[a-z]", with = "X", options = NSString.CompareOptions(NSString.CompareOptions.regularExpression)))
        assertEquals("HI hi", "hi hi".replacingOccurrences(of = "HI", with = "HI", options = NSString.CompareOptions(NSString.CompareOptions.caseInsensitive), range = 0..1))
    }

    @Test
    fun rangeOfFindsLiteralsRegexesAndFoldsAccents() {
        val regex = NSString.CompareOptions(NSString.CompareOptions.regularExpression)
        assertEquals(1..3, "a123b".range(of = "[0-9]+", options = regex))
        assertNull("abc".range(of = "[0-9]", options = regex))
        assertNull("zone/Sao".range(of = "^[A-Za-z_]+\\z", options = regex))
        val folding = NSString.CompareOptions(NSString.CompareOptions.caseInsensitive, NSString.CompareOptions.diacriticInsensitive)
        assertEquals(0..3, "Álvaro".range(of = "alva", options = folding))
        assertEquals(1..1, "São Paulo".range(of = "ã", options = NSString.CompareOptions(NSString.CompareOptions.literal)))
        assertNull("abc".range(of = "B"))
        assertEquals("alvaro", "Álvaro".folding(options = folding, locale = null))
        assertEquals(ComparisonResult.orderedSame, "ABC".caseInsensitiveCompare("abc"))
    }

    @Test
    fun percentEncodingEscapesWhatTheSetDoesNotAllow() {
        assertEquals("a%20b%2Fé", "a b/é".addingPercentEncoding(withAllowedCharacters = CharacterSet.alphanumerics))
        assertEquals("a%2Bb%40c", "a+b@c".addingPercentEncoding(withAllowedCharacters = CharacterSet.alphanumerics))
        assertEquals("%F0%9F%98%80", "😀".addingPercentEncoding(withAllowedCharacters = CharacterSet(charactersIn = "a")))
    }

    @Test
    fun integerAndDoubleParsingIsSwifts() {
        assertEquals(12, Int("12"))
        assertEquals(-5, Int("-5"))
        assertEquals(5, Int("+5"))
        assertNull(Int(" 5"))
        assertNull(Int("5 "))
        assertNull(Int("1.5"))
        assertNull(Int(""))
        assertNull(Int("-"))
        assertNull(Int("٢"))
        assertNull(Int("99999999999"))
        assertEquals(255, Int("ff", radix = 16))
        assertEquals(0x0070E0L, UInt32("0070E0", radix = 16))
        assertEquals(1.5, Double("1.5"))
        assertNull(Double("1.5f"))
        assertNull(Double(" 1"))
        assertEquals(3, Int(3.99))
        assertEquals(-3, Int(-3.99))
    }

    @Test
    fun stringOfNumbersIsSwiftDescription() {
        assertEquals("5", String(5))
        assertEquals("1.0", String(1.0))
        assertEquals("1731873645.123456", String(1731873645.123456))
        assertEquals("0.0001", String(0.0001))
        assertEquals("1e-05", String(0.00001))
        assertEquals("1e+16", String(1e16))
        assertEquals("1000000000000000.0", String(1e15))
        assertEquals("-2.5", String(-2.5))
        assertEquals("a", String('a'))
        assertEquals("ab", String(listOf('a', 'b')))
        assertEquals("x", String(describing = "x"))
    }

    @Test
    fun stringFormatTranslatesCocoaDirectives() {
        assertEquals("05:07", String(format = "%02d:%02d", 5, 7))
        assertEquals("1B2C3D", String(format = "%02X%02X%02X", 27, 44, 61))
        assertEquals("ab", String(format = "%02x", 171))
        assertEquals("Selected: 2 of x", String(format = "Selected: %@ of %@", "2", "x"))
        assertEquals("100%", String(format = "%d%%", 100))
        assertEquals("7 / 9", String(format = "%2\$ld / %1\$ld", 9L, 7L))
    }

    @Test
    fun roundedGoesAwayFromZero() {
        assertEquals(3.0, 2.5.rounded(), 0.0)
        assertEquals(-3.0, (-2.5).rounded(), 0.0)
        assertEquals(2.0, 2.4.rounded(), 0.0)
        assertEquals(26, Int((0.1 * 255).rounded()))
    }

    @Test
    fun charactersAnswerAsSwiftCharacters() {
        assertTrue('7'.isNumber)
        assertTrue('٢'.isNumber)
        assertFalse('٢'.isASCII)
        assertTrue('x'.isLetter)
        assertTrue(' '.isWhitespace)
        assertTrue('A'.isUppercase)
        assertEquals(2, '٢'.wholeNumberValue)
        assertNull('x'.wholeNumberValue)
        assertEquals("123", "a1b2c3".filter { it.isASCII && it.isNumber })
        assertTrue("2580".allSatisfy { it.isASCII && it.isNumber })
    }

    @Test
    fun utf8ViewMakesData() {
        val data = Data("é".utf8)
        assertEquals(2, data.count)
        assertEquals("é", String(decoding = data, `as` = UTF8::class))
        assertEquals(listOf(0xC3, 0xA9), "é".utf8.toList())
    }

    @Test
    fun indicesAndSlicesAreUtf16Offsets() {
        val uri = "data:application/pdf;base64,AAAA"
        val comma = uri.firstIndex(of = ',')!!
        assertEquals("application/pdf;base64", uri[uri.index(uri.startIndex, offsetBy = 5) until comma])
        assertEquals("AAAA", uri.suffix(from = uri.index(after = comma)))
        val range = NSRange("hello world".range(of = "world")!!, `in` = "hello world")
        assertEquals(NSRange(location = 6, length = 5), range)
        assertEquals(6 until 11, Range(range, `in` = "hello world"))
        assertNull(Range(NSRange(location = 8, length = 9), `in` = "hello world"))
    }

    @Test
    fun regularExpressionReadsGroups() {
        val text = "every monday, friday from 9:00 to 18:00 in America/Sao_Paulo"
        val regex = NSRegularExpression(pattern = "\\bfrom +(\\d{1,2}:\\d{1,2})", options = NSRegularExpression.Options(NSRegularExpression.Options.caseInsensitive))
        val match = regex.firstMatch(`in` = text, range = NSRange(0 until text.length, `in` = text))!!
        assertEquals(2, match.numberOfRanges)
        assertEquals("9:00", Range(match.range(at = 1), `in` = text)?.let { text[it] })
        assertNull(NSRegularExpression(pattern = "x").firstMatch(`in` = text, range = NSRange(location = 0, length = text.length)))
        assertNull(tryOrNull { NSRegularExpression(pattern = "(") })
    }

    @Test
    fun nsStringReplacesCharactersInARange() {
        assertEquals("abXef", NSString("abcdef").replacingCharacters(`in` = NSRange(location = 2, length = 2), with = "X"))
        assertEquals(NSRange(location = 3, length = 2), NSString("abcdef").range(of = "de"))
        assertEquals(NSNotFound, NSString("abcdef").range(of = "zz").location)
    }

    @Test
    fun aStringIsASequenceOfCharacters() {
        assertEquals('8', "a 8 9".first(where = { it.isDigit() }))
        assertNull("abc".first(where = { it.isDigit() }))
        assertEquals(listOf(0 to 'a', 1 to 'b'), "ab".enumerated().map { (offset, character) -> offset to character })
        assertEquals(1, Set("1111").count)
        assertEquals(setOf('a', 'b'), Set("abba"))
    }

    @Test
    fun deletesThePathExtension() {
        assertEquals("receipt", NSString("receipt.pdf").deletingPathExtension)
        assertEquals("a/receipt.v2", NSString("a/receipt.v2.png").deletingPathExtension)
        assertEquals("receipt", NSString("receipt").deletingPathExtension)
        assertEquals(".hidden", NSString(".hidden").deletingPathExtension)
        assertEquals("a.b/file", NSString("a.b/file").deletingPathExtension)
    }

    // Swift prints a metatype's bare name, which tests compare with page names.
    @Test
    fun describesATypeByItsBareName() {
        assertEquals("StringShimsTest", String(describing = type(of = this)))
        assertEquals("String", String(describing = String::class))
    }

    @Test
    fun aTextBecomesDataInAnEncoding() {
        assertEquals(listOf(0x6f, 0x6c, 0xc3, 0xa1), "olá".data(using = String.Encoding.utf8)?.toList())
        assertEquals(listOf(0x6f, 0x6c, 0xe1), "olá".data(using = String.Encoding.isoLatin1)?.toList())
        assertNull("olá".data(using = String.Encoding.ascii))
        assertEquals(3, "olá".data(using = String.Encoding.ascii, allowLossyConversion = true)?.count)
    }
}
