package Foundation

import kotlin.reflect.KClassifier
import kotlin.reflect.KType
import kotlin.reflect.typeOf


// Swift's conditional cast to a collection type: `x as? [[String: Any]]` checks every element and
// is nil when one does not match. Kotlin's `as? List<Map<...>>` checks only `List`. This checks deeply:
//   json["rules"].cast<List<Map<String, Any?>>>()
// Numbers follow the JSON rule: any integral number casts to Int or Long (when it fits), any number
// casts to Double, and Boolean is never a number. A nullable type accepts null and NSNull.
inline fun <reified T> Any?.cast(): T? {
    val result = castValue(this, typeOf<T>())
    if (result === CastFailure) {
        return null
    }
    @Suppress("UNCHECKED_CAST")
    return result as T?
}

@PublishedApi
internal object CastFailure

@PublishedApi
internal fun castValue(value: Any?, type: KType): Any? {
    if (value == null) {
        return if (type.isMarkedNullable) null else CastFailure
    }
    if (value is NSNull) {
        if (type.isMarkedNullable) {
            return null
        }
        return if (type.classifier == Any::class) value else CastFailure
    }
    val classifier: KClassifier = type.classifier ?: return value
    val arguments = type.arguments
    return when (classifier) {
        Any::class -> value
        String::class -> if (value is String) value else CastFailure
        Boolean::class -> if (value is Boolean) value else CastFailure
        Int::class -> value.asInt ?: CastFailure
        Long::class -> value.asLong ?: CastFailure
        Double::class -> value.asDouble ?: CastFailure
        Float::class -> value.asDouble?.toFloat() ?: CastFailure
        List::class, MutableList::class, Collection::class, MutableCollection::class, Iterable::class ->
            if (value is List<*>) castElements(value, arguments.firstOrNull()?.type, ArrayList()) else CastFailure
        Set::class, MutableSet::class ->
            if (value is Set<*>) castElements(value, arguments.firstOrNull()?.type, LinkedHashSet()) else CastFailure
        Map::class, MutableMap::class -> if (value is Map<*, *>) castEntries(value, arguments) else CastFailure
        else -> if ((classifier as? kotlin.reflect.KClass<*>)?.isInstance(value) == true) value else CastFailure
    }
}

private val anyType: KType = typeOf<Any?>()

private fun castElements(source: Iterable<*>, elementType: KType?, target: MutableCollection<Any?>): Any? {
    for (item in source) {
        val converted = castValue(item, elementType ?: anyType)
        if (converted === CastFailure) {
            return CastFailure
        }
        target.add(converted)
    }
    return target
}

private fun castEntries(source: Map<*, *>, arguments: List<kotlin.reflect.KTypeProjection>): Any? {
    val keyType = arguments.getOrNull(0)?.type ?: anyType
    val valueType = arguments.getOrNull(1)?.type ?: anyType
    val result = LinkedHashMap<Any?, Any?>()
    for ((key, item) in source) {
        val convertedKey = castValue(key, keyType)
        val convertedValue = castValue(item, valueType)
        if (convertedKey === CastFailure || convertedValue === CastFailure) {
            return CastFailure
        }
        result.put(convertedKey, convertedValue)
    }
    return result
}
