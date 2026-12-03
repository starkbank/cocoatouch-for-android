package Foundation


// Only what a test needs from NSDictionary: deep equality where numbers compare by value.
class NSDictionary(dictionary: Map<*, *>) {

    private val storage: Map<*, *> = dictionary

    fun isEqual(to: Any?): Boolean {
        val other = if (to is NSDictionary) to.storage else to
        return deepEquals(storage, other)
    }

    private fun deepEquals(first: Any?, second: Any?): Boolean {
        if (first is Map<*, *> && second is Map<*, *>) {
            return first.size == second.size && first.all { (key, value) -> second.containsKey(key) && deepEquals(value, second[key]) }
        }
        if (first is Iterable<*> && second is Iterable<*>) {
            val left = first.toList()
            val right = second.toList()
            return left.size == right.size && left.indices.all { deepEquals(left[it], right[it]) }
        }
        if (first is Number && second is Number) {
            return first.toDouble() == second.toDouble()
        }
        return first == second
    }
}
