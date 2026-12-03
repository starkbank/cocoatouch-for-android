package Foundation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test


class JSONSerializationTest {

    private fun text(value: Any?, vararg options: JSONSerialization.WritingOptions): String {
        val data = JSONSerialization.data(withJSONObject = value, options = JSONSerialization.WritingOptions(*options))
        return String(decoding = data, `as` = UTF8::class)
    }

    @Test
    fun sortedKeysWriteByteForByteWhatTheApiSigns() {
        val body = mapOf("workspace" to "stark", "amount" to 1500L, "tags" to listOf("a", "b"), "isActive" to true, "note" to NSNull())
        assertEquals(
            """{"amount":1500,"isActive":true,"note":null,"tags":["a","b"],"workspace":"stark"}""",
            text(body, JSONSerialization.WritingOptions.sortedKeys)
        )
    }

    @Test
    fun slashIsEscapedAndUnicodeIsNot() {
        assertEquals("""{"url":"https:\/\/x.com\/a","name":"José ☕ 日本"}""", text(mapOf("url" to "https://x.com/a", "name" to "José ☕ 日本")))
        assertEquals("""{"url":"https://x.com"}""", text(mapOf("url" to "https://x.com"), JSONSerialization.WritingOptions.withoutEscapingSlashes))
    }

    @Test
    fun controlCharactersAndQuotesAreEscaped() {
        assertEquals("""["a\"b\\c\nd\te\u0001"]""", text(listOf("a\"b\\c\nd\te\u0001")))
    }

    @Test
    fun numbersAreWrittenAsSwiftWritesThem() {
        assertEquals("[1,-2,3000000000,1.5,0.1,100,1e+20,1e-05,true,false]", text(listOf(1, -2, 3000000000L, 1.5, 0.1, 100.0, 1e20, 1e-5, true, false)))
    }

    // Apple sorts with NSString's compare (case insensitive, numeric, forced ordering), not by code unit.
    @Test
    fun sortedKeysUseApplesCompareOrder() {
        assertEquals("""{"a":2,"B":1,"é":3}""", text(mapOf("é" to 3, "a" to 2, "B" to 1), JSONSerialization.WritingOptions.sortedKeys))
        assertEquals("""{"cardholder":1,"cardId":2}""", text(mapOf("cardId" to 2, "cardholder" to 1), JSONSerialization.WritingOptions.sortedKeys))
        assertEquals("""{"item2":1,"item10":2}""", text(mapOf("item10" to 2, "item2" to 1), JSONSerialization.WritingOptions.sortedKeys))
        assertEquals("""{"A":1,"a":2}""", text(mapOf("a" to 2, "A" to 1), JSONSerialization.WritingOptions.sortedKeys))
        assertEquals("""{"tag":1,"tags":2,"taxId":3}""", text(mapOf("taxId" to 3, "tags" to 2, "tag" to 1), JSONSerialization.WritingOptions.sortedKeys))
    }

    @Test
    fun controlCharactersUseLowercaseHex() {
        assertEquals("""["\u001f\u000b\u0000"]""", text(listOf("\u001f\u000b\u0000")))
    }

    @Test
    fun aSignedBodyIsByteExact() {
        val body = mapOf(
            "amount" to 1050L,
            "description" to "Pagamento ção/1\n",
            "rate" to 0.25,
            "whole" to 2.0,
            "nested" to mapOf("zeta" to listOf(1, 2), "Alpha" to "x"),
            "tiny" to 0.0001,
            "huge" to 1e21
        )
        assertEquals(
            """{"amount":1050,"description":"Pagamento ção\/1\n","huge":1e+21,"nested":{"Alpha":"x","zeta":[1,2]},"rate":0.25,"tiny":0.0001,"whole":2}""",
            text(body, JSONSerialization.WritingOptions.sortedKeys)
        )
    }

    @Test
    fun withoutSortedKeysTheInsertionOrderIsKept() {
        assertEquals("""{"z":1,"a":2}""", text(linkedMapOf("z" to 1, "a" to 2)))
    }

    @Test
    fun prettyPrintedUsesApplesLayout() {
        assertEquals(
            "{\n  \"a\" : 1,\n  \"b\" : [\n    1,\n    2\n  ],\n  \"c\" : {},\n  \"d\" : []\n}",
            text(mapOf("a" to 1, "b" to listOf(1, 2), "c" to mapOf<String, Any>(), "d" to listOf<Any>()), JSONSerialization.WritingOptions.prettyPrinted, JSONSerialization.WritingOptions.sortedKeys)
        )
    }

    @Test
    fun aFragmentNeedsTheOption() {
        assertThrows(NSError::class.java) { text("x") }
        assertEquals("\"x\"", text("x", JSONSerialization.WritingOptions.fragmentsAllowed))
    }

    @Test
    fun nanAndNonStringKeysAreRefused() {
        assertThrows(NSError::class.java) { text(listOf(Double.NaN)) }
        assertThrows(NSError::class.java) { text(mapOf(1 to "a")) }
    }

    @Test
    fun readingGivesLongsDoublesAndNsNull() {
        val read = JSONSerialization.jsonObject(with = Data("""{"a":1,"b":2.5,"c":[true,null,"x"],"d":{"e":-3},"f":1e2,"g":9223372036854775808}""".utf8)) as Map<*, *>
        assertEquals(1L, read["a"])
        assertEquals(2.5, read["b"])
        assertEquals(listOf(true, NSNull(), "x"), read["c"])
        assertEquals(mapOf("e" to -3L), read["d"])
        assertEquals(100.0, read["f"])
        assertEquals(9.223372036854775808E18, read["g"])
    }

    @Test
    fun theNumberCastsSeeIntegralNumbers() {
        val value: Any? = 3L
        assertEquals(3, value.asInt)
        assertEquals(3L, value.asLong)
        assertEquals(3.0, value.asDouble)
        assertNull((2.5 as Any?).asInt)
        assertNull((true as Any?).asDouble)
        assertNull(("3" as Any?).asInt)
    }

    @Test
    fun readingRefusesWhatSwiftRefuses() {
        for (bad in listOf("", "{", "[1,]", "{\"a\":1,}", "[01]", "{'a':1}", "[1] x", "nul", "[\"\\x\"]", "2")) {
            assertThrows(bad, NSError::class.java) { JSONSerialization.jsonObject(with = Data(bad.utf8)) }
        }
    }

    @Test
    fun aFragmentCanBeReadWithTheOption() {
        val options = JSONSerialization.ReadingOptions(JSONSerialization.ReadingOptions.fragmentsAllowed)
        assertEquals(2L, JSONSerialization.jsonObject(with = Data("2".utf8), options = options))
    }

    @Test
    fun aRoundTripKeepsTheValue() {
        val original = mapOf("a" to listOf(1L, 2.5, "é/\n"), "b" to mapOf("c" to NSNull(), "d" to false))
        val back = JSONSerialization.jsonObject(with = JSONSerialization.data(withJSONObject = original))
        assertEquals(original, back)
    }

    @Test
    fun surrogatePairsSurvive() {
        val read = JSONSerialization.jsonObject(with = Data("[\"\\ud83d\\ude00\"]".utf8)) as List<*>
        assertEquals("😀", read[0])
        assertTrue(text(read).contains("😀"))
    }
}
