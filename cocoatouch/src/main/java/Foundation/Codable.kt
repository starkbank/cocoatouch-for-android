package Foundation

import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.typeOf


// A key of a keyed container. A CodingKeys enum is `private enum class CodingKeys : CodingKey { id, name }`
// (Swift's `: String` raw type is dropped: the case name is the key). Custom raw values override stringValue.
// A case Kotlin cannot name (`name` and `ordinal` clash with Enum's own members) is written with another
// name and a `String` rawValue constructor property, `nameKey("name")`; stringValue then answers the rawValue.
interface CodingKey {

    val stringValue: String
        get() {
            val constant = this as Enum<*>
            val getter = constant.javaClass.declaredMethods.firstOrNull { it.name == "getRawValue" && it.parameterCount == 0 }
            if (getter == null) {
                return constant.name
            }
            getter.isAccessible = true
            return getter.invoke(constant) as? String ?: constant.name
        }

    val intValue: Int?
        get() {
            return null
        }
}

internal class StringKey(override val stringValue: String) : CodingKey

internal class IndexKey(val index: Int) : CodingKey {

    override val stringValue: String
        get() {
            return "Index $index"
        }

    override val intValue: Int?
        get() {
            return index
        }
}


// A type token for what Kotlin cannot write as T::class: `ListOf(String::class)` is `[String].self`,
// `MapOf(String::class, X::class)` is `[String: X].self`; they nest: `ListOf(ListOf(X::class))`.
open class TypeToken<T> internal constructor(internal val meta: Meta)

class ListOf<E : Any> private constructor(meta: Meta) : TypeToken<List<E>>(meta) {

    constructor(element: KClass<E>) : this(Meta.Collection(Meta.Class(element), false))

    constructor(element: TypeToken<E>) : this(Meta.Collection(element.meta, false))
}

class SetOf<E : Any> private constructor(meta: Meta) : TypeToken<Set<E>>(meta) {

    constructor(element: KClass<E>) : this(Meta.Collection(Meta.Class(element), true))

    constructor(element: TypeToken<E>) : this(Meta.Collection(element.meta, true))
}

class MapOf<K : Any, V : Any> private constructor(meta: Meta) : TypeToken<Map<K, V>>(meta) {

    constructor(key: KClass<K>, value: KClass<V>) : this(Meta.Dictionary(Meta.Class(key), Meta.Class(value)))

    constructor(key: KClass<K>, value: TypeToken<V>) : this(Meta.Dictionary(Meta.Class(key), value.meta))
}

// What a value is decoded to.
internal sealed class Meta {
    class Class(val kClass: KClass<*>, val isOptional: Boolean = false) : Meta()
    class Collection(val element: Meta, val isSet: Boolean, val isOptional: Boolean = false) : Meta()
    class Dictionary(val key: Meta, val value: Meta, val isOptional: Boolean = false) : Meta()

    val isNullable: Boolean
        get() {
            return when (this) {
                is Class -> isOptional
                is Collection -> isOptional
                is Dictionary -> isOptional
            }
        }

    companion object {

        fun of(type: KType): Meta {
            val classifier = type.classifier as? KClass<*> ?: return Class(Any::class, type.isMarkedNullable)
            val arguments = type.arguments.map { it.type }
            return when (classifier) {
                List::class, MutableList::class, kotlin.collections.Collection::class, MutableCollection::class, Iterable::class ->
                    Collection(of(arguments[0]!!), false, type.isMarkedNullable)
                Set::class, MutableSet::class -> Collection(of(arguments[0]!!), true, type.isMarkedNullable)
                Map::class, MutableMap::class -> Dictionary(of(arguments[0]!!), of(arguments[1]!!), type.isMarkedNullable)
                else -> Class(classifier, type.isMarkedNullable)
            }
        }
    }
}


sealed class DecodingError(message: String) : Exception(message) {

    class Context(val codingPath: List<CodingKey>, val debugDescription: String)

    class typeMismatch(val type: KClass<*>, val context: Context) : DecodingError(context.debugDescription)

    class valueNotFound(val type: KClass<*>, val context: Context) : DecodingError(context.debugDescription)

    class keyNotFound(val key: CodingKey, val context: Context) : DecodingError(context.debugDescription)

    class dataCorrupted(val context: Context) : DecodingError(context.debugDescription)
}


interface Decoder {

    val codingPath: List<CodingKey>

    fun <K : CodingKey> container(keyedBy: KClass<K>): KeyedDecodingContainer<K>

    fun singleValueContainer(): SingleValueDecodingContainer

    fun unkeyedContainer(): UnkeyedDecodingContainer
}


class KeyedDecodingContainer<K : CodingKey> internal constructor(
    private val values: Map<String, Any?>,
    private val keyClass: KClass<K>,
    val codingPath: List<CodingKey>
) {

    // The keys present in the object that the CodingKeys enum names.
    val allKeys: List<K>
        get() {
            val constants = keyClass.java.enumConstants?.toList() ?: return listOf()
            return constants.filter { values.containsKey(it.stringValue) }
        }

    fun contains(key: K): Boolean {
        return values.containsKey(key.stringValue)
    }

    fun decodeNil(forKey: K): Boolean {
        return values.containsKey(key(forKey)) && isNull(values[key(forKey)])
    }

    fun <T : Any> decode(type: KClass<T>, forKey: K): T {
        return required(Meta.Class(type), forKey)
    }

    fun <T> decode(type: TypeToken<T>, forKey: K): T {
        return required(type.meta, forKey)
    }

    fun <T : Any> decodeIfPresent(type: KClass<T>, forKey: K): T? {
        return optional(Meta.Class(type, true), forKey)
    }

    fun <T> decodeIfPresent(type: TypeToken<T>, forKey: K): T? {
        return optional(optionalOf(type.meta), forKey)
    }

    fun <NestedKey : CodingKey> nestedContainer(keyedBy: KClass<NestedKey>, forKey: K): KeyedDecodingContainer<NestedKey> {
        val nested: Map<String, Any?> = required(Meta.of(typeOf<Map<String, Any?>>()), forKey)
        return KeyedDecodingContainer(nested, keyedBy, codingPath + forKey)
    }

    private fun key(key: K): String {
        return key.stringValue
    }

    private fun <T> required(meta: Meta, forKey: K): T {
        val path = codingPath + forKey
        if (!values.containsKey(key(forKey))) {
            throw DecodingError.keyNotFound(forKey, DecodingError.Context(path, "No value associated with key ${forKey.stringValue}."))
        }
        @Suppress("UNCHECKED_CAST")
        return decodeNode(values[key(forKey)], meta, path) as T
    }

    private fun <T> optional(meta: Meta, forKey: K): T? {
        val node = values[key(forKey)]
        if (isNull(node)) {
            return null
        }
        @Suppress("UNCHECKED_CAST")
        return decodeNode(node, meta, codingPath + forKey) as T?
    }
}


class SingleValueDecodingContainer internal constructor(private val node: Any?, val codingPath: List<CodingKey>) {

    fun decodeNil(): Boolean {
        return isNull(node)
    }

    fun <T : Any> decode(type: KClass<T>): T {
        @Suppress("UNCHECKED_CAST")
        return decodeNode(node, Meta.Class(type), codingPath) as T
    }

    fun <T> decode(type: TypeToken<T>): T {
        @Suppress("UNCHECKED_CAST")
        return decodeNode(node, type.meta, codingPath) as T
    }
}


class UnkeyedDecodingContainer internal constructor(private val items: List<Any?>, val codingPath: List<CodingKey>) {

    var currentIndex: Int = 0
        private set

    val count: Int
        get() {
            return items.size
        }

    val isAtEnd: Boolean
        get() {
            return currentIndex >= items.size
        }

    fun decodeNil(): Boolean {
        if (!isNull(items.getOrNull(currentIndex))) {
            return false
        }
        currentIndex += 1
        return true
    }

    fun <T : Any> decode(type: KClass<T>): T {
        @Suppress("UNCHECKED_CAST")
        return next(Meta.Class(type)) as T
    }

    fun <T> decode(type: TypeToken<T>): T {
        @Suppress("UNCHECKED_CAST")
        return next(type.meta) as T
    }

    private fun next(meta: Meta): Any? {
        val path = codingPath + IndexKey(currentIndex)
        if (isAtEnd) {
            throw DecodingError.valueNotFound(Any::class, DecodingError.Context(path, "Unkeyed container is at end."))
        }
        val node = items[currentIndex]
        currentIndex += 1
        return decodeNode(node, meta, path)
    }
}


internal fun isNull(node: Any?): Boolean {
    return node == null || node is NSNull
}

internal fun optionalOf(meta: Meta): Meta {
    return when (meta) {
        is Meta.Class -> Meta.Class(meta.kClass, true)
        is Meta.Collection -> Meta.Collection(meta.element, meta.isSet, true)
        is Meta.Dictionary -> Meta.Dictionary(meta.key, meta.value, true)
    }
}
