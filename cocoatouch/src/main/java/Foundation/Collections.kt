package Foundation


// Swift's collection API on Kotlin's collections, with Swift's names, labels and shapes.
// Extensions declared here win over kotlin.collections for the files that `import Foundation.*`,
// so `first { }`, `min()`, `max()`, `sorted { }`, `removeAll { }` and `mapValues { }` behave as Swift:
// optional results, and a Dictionary closure that receives the value.

val <T> Collection<T>.count: Int
    get() {
        return size
    }

val Map<*, *>.count: Int
    get() {
        return size
    }

val Collection<*>.isEmpty: Boolean
    get() {
        return isEmpty()
    }

val Map<*, *>.isEmpty: Boolean
    get() {
        return isEmpty()
    }

val <T> Iterable<T>.first: T?
    get() {
        return firstOrNull()
    }

val <T> List<T>.last: T?
    get() {
        return lastOrNull()
    }

val <T> Sequence<T>.first: T?
    get() {
        return firstOrNull()
    }

val <K, V> Map<K, V>.first: Map.Entry<K, V>?
    get() {
        return entries.firstOrNull()
    }

val <T> Iterable<T>.lazy: Sequence<T>
    get() {
        return asSequence()
    }

fun <T> Iterable<T>.first(where: (T) -> Boolean): T? {
    return firstOrNull(where)
}

fun <T> List<T>.last(where: (T) -> Boolean): T? {
    return lastOrNull(where)
}

fun <T> Iterable<T>.contains(where: (T) -> Boolean): Boolean {
    return any(where)
}

fun <K, V> Map<K, V>.contains(where: (K, V) -> Boolean): Boolean {
    return any { (key, value) -> where(key, value) }
}

fun <T> Iterable<T>.allSatisfy(predicate: (T) -> Boolean): Boolean {
    return all(predicate)
}

fun <T> List<T>.firstIndex(of: T): Int? {
    val index = indexOf(of)
    return if (index < 0) null else index
}

fun <T> List<T>.firstIndex(where: (T) -> Boolean): Int? {
    val index = indexOfFirst(where)
    return if (index < 0) null else index
}

fun <T, R : Any> Iterable<T>.compactMap(transform: (T) -> R?): List<R> {
    return mapNotNull(transform)
}

fun <T, R : Any> Sequence<T>.compactMap(transform: (T) -> R?): Sequence<R> {
    return mapNotNull(transform)
}

fun <K, V, R : Any> Map<K, V>.compactMapValues(transform: (V) -> R?): Map<K, R> {
    val result = LinkedHashMap<K, R>()
    for ((key, value) in this) {
        val mapped = transform(value) ?: continue
        result[key] = mapped
    }
    return result
}

// The closure receives the value, as in Swift (Kotlin's own mapValues receives the entry).
fun <K, V, R> Map<K, V>.mapValues(transform: (V) -> R): Map<K, R> {
    val result = LinkedHashMap<K, R>()
    for ((key, value) in this) {
        result.put(key, transform(value))
    }
    return result
}

fun <T, R> Iterable<T>.reduce(initial: R, next: (R, T) -> R): R {
    return fold(initial, next)
}

class EnumeratedElement<T>(val offset: Int, val element: T) {

    operator fun component1(): Int {
        return offset
    }

    operator fun component2(): T {
        return element
    }
}

fun <T> Iterable<T>.enumerated(): List<EnumeratedElement<T>> {
    var offset = 0
    return map { EnumeratedElement(offset++, it) }
}

// `sorted { $0 < $1 }`. The closure says whether its first argument goes first.
fun <T> Iterable<T>.sorted(by: (T, T) -> Boolean): List<T> {
    return sortedWith { first, second ->
        if (by(first, second)) -1 else if (by(second, first)) 1 else 0
    }
}

fun <T> MutableList<T>.sort(by: (T, T) -> Boolean) {
    sortWith { first, second ->
        if (by(first, second)) -1 else if (by(second, first)) 1 else 0
    }
}

// Swift's min() and max() are nil for an empty collection; Kotlin's throw.
fun <T : Comparable<T>> Iterable<T>.min(): T? {
    return minOrNull()
}

fun <T : Comparable<T>> Iterable<T>.max(): T? {
    return maxOrNull()
}

// `max { $0.created < $1.created }`: the closure says whether its first argument is the smaller.
// The first of several equal largest, as Swift's.
fun <T> Iterable<T>.max(by: (T, T) -> Boolean): T? {
    val iterator = iterator()
    if (!iterator.hasNext()) {
        return null
    }
    var result = iterator.next()
    while (iterator.hasNext()) {
        val element = iterator.next()
        if (by(result, element)) {
            result = element
        }
    }
    return result
}

fun <T> List<T>.prefix(maxLength: Int): List<T> {
    return take(maxLength)
}

fun <T> List<T>.suffix(maxLength: Int): List<T> {
    return takeLast(maxLength)
}

fun <T> List<T>.dropFirst(k: Int = 1): List<T> {
    return drop(k)
}

fun <T> List<T>.dropLast(k: Int = 1): List<T> {
    // Not `dropLast(k)`: inside this package that name resolves to this function itself.
    return take((size - k).coerceAtLeast(0))
}

// `array[1..<3]` is `array[1 until 3]`.
operator fun <T> List<T>.get(range: IntRange): List<T> {
    return subList(range.first, range.last + 1)
}

fun Iterable<String>.joined(separator: String = ""): String {
    return joinToString(separator)
}

fun <A, B> zip(first: Iterable<A>, second: Iterable<B>): List<Pair<A, B>> {
    return first.zip(second)
}

fun stride(from: Int, to: Int, by: Int): List<Int> {
    val values = ArrayList<Int>()
    var value = from
    while (if (by > 0) value < to else value > to) {
        values.add(value)
        value += by
    }
    return values
}

fun <T> Array(repeating: T, count: Int): MutableList<T> {
    return MutableList(count) { repeating }
}

fun <T> Array(elements: Iterable<T>): MutableList<T> {
    return elements.toMutableList()
}

fun <T> Array(elements: Sequence<T>): MutableList<T> {
    return elements.toMutableList()
}

fun <T> Set(elements: Iterable<T>): MutableSet<T> {
    return elements.toMutableSet()
}

fun <T> Set(elements: Sequence<T>): MutableSet<T> {
    return elements.toMutableSet()
}

fun <T> MutableList(repeating: T, count: Int): MutableList<T> {
    return ArrayList<T>(count).also { list -> repeat(count) { list.add(repeating) } }
}

fun <K, V> Dictionary(pairs: Iterable<Pair<K, V>>, uniquingKeysWith: (V, V) -> V): MutableMap<K, V> {
    val result = LinkedHashMap<K, V>()
    for ((key, value) in pairs) {
        result.put(key, if (result.containsKey(key)) uniquingKeysWith(result[key] as V, value) else value)
    }
    return result
}

// Swift traps on a repeated key.
fun <K, V> Dictionary(uniqueKeysWithValues: Iterable<Pair<K, V>>): MutableMap<K, V> {
    return Dictionary(uniqueKeysWithValues) { _, _ -> throw IllegalArgumentException("Duplicate values for key") }
}

fun <T, K> Dictionary(grouping: Iterable<T>, by: (T) -> K): MutableMap<K, MutableList<T>> {
    val result = LinkedHashMap<K, MutableList<T>>()
    for (item in grouping) {
        result.getOrPut(by(item)) { ArrayList() }.add(item)
    }
    return result
}

// Mutation

fun <T> MutableList<T>.append(element: T) {
    add(element)
}

fun <T> MutableList<T>.append(contentsOf: Iterable<T>) {
    addAll(contentsOf)
}

fun <T> MutableList<T>.insert(element: T, at: Int) {
    add(at, element)
}

fun <T> MutableList<T>.remove(at: Int): T {
    return removeAt(at)
}

fun <T> MutableList<T>.removeAll() {
    clear()
}

fun <T> MutableList<T>.removeAll(where: (T) -> Boolean) {
    val iterator = iterator()
    while (iterator.hasNext()) {
        if (where(iterator.next())) {
            iterator.remove()
        }
    }
}

fun <T> MutableList<T>.popLast(): T? {
    return if (isEmpty()) null else removeAt(lastIndex)
}

// Dictionary

// Swift removes the key when the value is nil.
operator fun <K, V> MutableMap<K, V>.set(key: K, value: V?) {
    if (value == null) {
        remove(key)
        return
    }
    put(key, value)
}

fun <K, V> MutableMap<K, V>.removeValue(forKey: K): V? {
    return remove(forKey)
}

fun <K, V> MutableMap<K, V>.merge(other: Map<K, V>, uniquingKeysWith: (V, V) -> V) {
    for ((key, value) in other) {
        if (!containsKey(key)) {
            put(key, value)
            continue
        }
        @Suppress("UNCHECKED_CAST")
        put(key, uniquingKeysWith(this[key] as V, value))
    }
}

fun <K, V> Map<K, V>.merging(other: Map<K, V>, uniquingKeysWith: (V, V) -> V): Map<K, V> {
    val result = LinkedHashMap(this)
    result.merge(other, uniquingKeysWith)
    return result
}

// Set

class SetInsertResult<T>(val inserted: Boolean, val memberAfterInsert: T)

fun <T> MutableSet<T>.insert(element: T): SetInsertResult<T> {
    return SetInsertResult(add(element), element)
}

fun <T> MutableSet<T>.formUnion(other: Iterable<T>) {
    addAll(other)
}

fun <T> MutableSet<T>.formIntersection(other: Iterable<T>) {
    retainAll(other.toSet())
}

fun <T> Set<T>.subtracting(other: Iterable<T>): Set<T> {
    return this - other.toSet()
}

fun <T> Set<T>.intersection(other: Iterable<T>): Set<T> {
    return this.intersect(other.toSet())
}

fun <T> Set<T>.isSubset(of: Set<T>): Boolean {
    return of.containsAll(this)
}
