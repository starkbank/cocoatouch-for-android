package Foundation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test


class CollectionShimsTest {

    @Test
    fun countIsEmptyFirstAndLastAreProperties() {
        val items = listOf(3, 1, 2)
        assertEquals(3, items.count)
        assertFalse(items.isEmpty)
        assertEquals(3, items.first)
        assertEquals(2, items.last)
        assertNull(listOf<Int>().first)
        assertNull(listOf<Int>().last)
        assertTrue(mapOf<String, Int>().isEmpty)
        assertEquals(1, mapOf("a" to 1).count)
        assertEquals(1, setOf(1).count)
    }

    @Test
    fun firstWhereIsNullableAlsoAsATrailingClosure() {
        val items = listOf(1, 2, 3, 4)
        assertEquals(2, items.first(where = { it % 2 == 0 }))
        assertEquals(4, items.first { it > 3 })
        assertNull(items.first { it > 9 })
        assertEquals(3, items.last(where = { it % 2 == 1 }))
        assertTrue(items.contains { it == 3 })
        assertFalse(items.contains(where = { it == 9 }))
        assertEquals(1, items.firstIndex(of = 2))
        assertEquals(3, items.firstIndex { it == 4 })
        assertNull(items.firstIndex(of = 9))
        assertTrue(items.allSatisfy { it > 0 })
    }

    @Test
    fun minAndMaxAreNullForAnEmptyCollection() {
        assertEquals(1, listOf(3, 1, 2).min())
        assertEquals(3, listOf(3, 1, 2).max())
        assertNull(listOf<Double>().min())
        assertEquals(0.0, listOf<Double>().max() ?: 0.0, 0.0)
        assertEquals(1, min(3, 1))
        assertEquals(0.5, max(min(0.5, 1.0), 0.0), 0.0)
        assertEquals(2, abs(-2))
    }

    @Test
    fun sortedTakesSwiftsClosure() {
        assertEquals(listOf(3, 2, 1), listOf(1, 3, 2).sorted { a, b -> a > b })
        assertEquals(listOf(1, 2, 3), listOf(3, 1, 2).sorted())
        val mutable = mutableListOf("b", "a")
        mutable.sort { a, b -> a < b }
        assertEquals(listOf("a", "b"), mutable)
        assertEquals(listOf("a", "b"), mapOf("b" to 1, "a" to 2).keys.sorted())
    }

    @Test
    fun enumeratedYieldsOffsetAndElement() {
        val seen = ArrayList<String>()
        for ((index, name) in listOf("a", "b").enumerated()) {
            seen.add("$index$name")
        }
        assertEquals(listOf("0a", "1b"), seen)
        assertEquals(listOf(0, 1), listOf("x", "y").enumerated().map { it.offset })
        assertEquals(listOf("x", "y"), listOf("x", "y").enumerated().map { it.element })
    }

    @Test
    fun reduceCompactMapAndJoined() {
        assertEquals(6, listOf(1, 2, 3).reduce(0) { total, item -> total + item })
        assertEquals(listOf(1, 3), listOf("1", "x", "3").compactMap { Int(it) })
        assertEquals(listOf(1, 2), listOf("1", "2").lazy.compactMap { Int(it) }.toList())
        assertEquals(1, listOf("x", "1").lazy.compactMap { Int(it) }.first)
        assertEquals("a, b", listOf("a", "b").joined(separator = ", "))
        assertEquals("ab", listOf("a", "b").joined())
        assertEquals(listOf(1, 2), listOf(listOf(1), listOf(2)).flatMap { it })
    }

    @Test
    fun prefixSuffixAndDrops() {
        val items = listOf(1, 2, 3, 4)
        assertEquals(listOf(1, 2), items.prefix(2))
        assertEquals(listOf(3, 4), items.suffix(2))
        assertEquals(listOf(2, 3, 4), items.dropFirst())
        assertEquals(listOf(4), items.dropFirst(3))
        assertEquals(listOf(1, 2, 3), items.dropLast())
        assertEquals(listOf(2, 3), items[1 until 3])
        assertEquals(listOf(1, 2, 3, 4), items.dropFirst(0))
        assertEquals(listOf(listOf(1, 2), listOf(3, 4)), stride(from = 0, to = 4, by = 2).map { items[it until min(it + 2, items.count)] })
    }

    @Test
    fun arrayAndSetConstructors() {
        assertEquals(listOf(true, true), Array(repeating = true, count = 2))
        assertEquals(listOf(1, 2, 3), Array(1 until 4))
        assertEquals(listOf('a', 'b'), Array("ab"))
        assertEquals(setOf(1, 2), Set(listOf(1, 2, 2)))
        assertEquals(listOf(0, 4, 8), stride(from = 0, to = 10, by = 4))
        assertEquals(listOf(Pair(1, "a")), zip(listOf(1, 2), listOf("a")))
    }

    @Test
    fun arrayMutationUsesSwiftsNames() {
        val items = mutableListOf(1, 2, 3)
        items.append(4)
        items.append(contentsOf = listOf(5, 6))
        items.insert(0, at = 0)
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6), items)
        assertEquals(2, items.remove(at = 2))
        items.removeAll { it > 4 }
        assertEquals(listOf(0, 1, 3, 4), items)
        items.removeAll(where = { it == 0 })
        assertEquals(4, items.popLast())
        assertEquals(listOf(1, 3), items)
        items.removeAll()
        assertNull(items.popLast())
        assertTrue(items.isEmpty)
    }

    @Test
    fun dictionaryShims() {
        val query = mutableMapOf("a" to "1")
        query["b"] = "2"
        query["a"] = null
        assertEquals(mapOf("b" to "2"), query)
        assertEquals("2", query.removeValue(forKey = "b"))
        assertEquals(mapOf("x" to 2), mapOf("x" to 1).mapValues { it * 2 })
        assertEquals(mapOf("a" to 1), mapOf("a" to 1, "b" to null).compactMapValues { it })
        val json = mutableMapOf<String, Any?>("a" to 1, "b" to 2)
        json.merge(mapOf("b" to 3, "c" to 4)) { _, new -> new }
        assertEquals(mapOf("a" to 1, "b" to 3, "c" to 4), json)
        assertEquals(mapOf("a" to 1, "b" to 9), mapOf("a" to 1, "b" to 2).merging(mapOf("b" to 7)) { old, new -> old + new })
        assertTrue(mapOf("k" to 1).contains { key, value -> key == "k" && value == 1 })
        assertEquals("k", mapOf("k" to 1).first?.key)
    }

    @Test
    fun setShims() {
        val seen = mutableSetOf(1)
        assertTrue(seen.insert(2).inserted)
        assertFalse(seen.insert(2).inserted)
        seen.formUnion(listOf(3))
        assertEquals(setOf(1, 2, 3), seen)
        assertEquals(setOf(1), seen.subtracting(setOf(2, 3)))
        assertEquals(setOf(2), seen.intersection(setOf(2, 9)))
        assertTrue(setOf(1).isSubset(of = seen))
        assertFalse(setOf(9).isSubset(of = seen))
        assertEquals(setOf(1, 2, 3, 4), seen.union(listOf(4)))
    }

    // The closure says whether its first argument is the smaller; the first of equal largest wins.
    @Test
    fun maxByAClosure() {
        val pairs = listOf(1 to "a", 3 to "b", 3 to "c", 2 to "d")
        assertEquals(3 to "b", pairs.max { first, second -> first.first < second.first })
        assertNull(listOf<Int>().max { first, second -> first < second })
    }
}
