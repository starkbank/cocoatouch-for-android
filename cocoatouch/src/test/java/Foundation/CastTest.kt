package Foundation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test


class CastTest {

    @Test
    fun aListOfMapsIsCheckedElementByElement() {
        val rules: Any? = listOf(mapOf("code" to "BR"), mapOf("code" to "US"))
        assertEquals(listOf(mapOf("code" to "BR"), mapOf("code" to "US")), rules.cast<List<Map<String, Any?>>>())
        val bad: Any? = listOf(mapOf("code" to "BR"), "x")
        assertNull(bad.cast<List<Map<String, Any?>>>())
        assertNull((listOf("a", 1) as Any?).cast<List<String>>())
        assertEquals(listOf("a", "b"), (listOf("a", "b") as Any?).cast<List<String>>())
    }

    @Test
    fun mapsCheckKeysAndValues() {
        assertEquals(mapOf("a" to "1"), (mapOf("a" to "1") as Any?).cast<Map<String, String>>())
        assertNull((mapOf("a" to 1) as Any?).cast<Map<String, String>>())
        assertNull((mapOf("a" to NSNull()) as Any?).cast<Map<String, String>>())
        assertEquals(mapOf("a" to null), (mapOf("a" to NSNull()) as Any?).cast<Map<String, String?>>())
        assertNull((mapOf(1 to "a") as Any?).cast<Map<String, String>>())
    }

    @Test
    fun numbersFollowTheJsonRule() {
        val integral: Any? = 3L
        assertEquals(3, integral.cast<Int>())
        assertEquals(3L, integral.cast<Long>())
        assertEquals(3.0, integral.cast<Double>())
        assertNull((2.5 as Any?).cast<Int>())
        assertEquals(2.5, (2.5 as Any?).cast<Double>())
        assertNull((true as Any?).cast<Int>())
        assertNull(("3" as Any?).cast<Int>())
        assertEquals(listOf(1, 2), (listOf(1L, 2L) as Any?).cast<List<Int>>())
        assertNull((listOf(1L, 2.5) as Any?).cast<List<Int>>())
        assertNull((10000000000L as Any?).cast<Int>())
    }

    @Test
    fun nullabilityAndAnyAreRespected() {
        assertNull((null as Any?).cast<String>())
        assertEquals(listOf("a", null), (listOf("a", null) as Any?).cast<List<String?>>())
        assertNull((listOf("a", null) as Any?).cast<List<String>>())
        assertEquals(listOf(1, "x", null), (listOf(1, "x", null) as Any?).cast<List<Any?>>())
        assertEquals("x", ("x" as Any?).cast<Any>())
    }

    @Test
    fun nestedCollectionsSetsAndClasses() {
        assertEquals(listOf(listOf(1, 2)), (listOf(listOf(1L, 2L)) as Any?).cast<List<List<Int>>>())
        assertEquals(setOf("a"), (setOf("a") as Any?).cast<Set<String>>())
        assertNull((listOf("a") as Any?).cast<Set<String>>())
        assertEquals(CGPoint(1.0, 2.0), (CGPoint(1.0, 2.0) as Any?).cast<CGPoint>())
        assertNull(("x" as Any?).cast<CGPoint>())
        assertEquals(listOf(CGPoint(1.0, 2.0)), (listOf(CGPoint(1.0, 2.0)) as Any?).cast<List<CGPoint>>())
    }
}
