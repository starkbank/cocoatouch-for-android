package Foundation

import java.lang.reflect.InvocationTargetException
import kotlin.reflect.KClass
import kotlin.reflect.KMutableProperty1
import kotlin.reflect.full.companionObject
import kotlin.reflect.full.companionObjectInstance
import kotlin.reflect.full.declaredMemberFunctions
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.jvm.isAccessible


// Reads JSON into Decodable classes with Swift's synthesized semantics:
//  - a property of a non-optional type needs its key (keyNotFound) and a value (valueNotFound);
//  - an optional property is null when the key is missing or null;
//  - a `val` with a default is left alone (Swift's `let x = 1` is not decoded); a `var` with a
//    default is decoded and required, as in Swift;
//  - a nested `CodingKeys` enum renames or limits the keys;
//  - a type with a secondary `constructor(from: Decoder)` (Swift's `init(from:)`) is built by it;
//  - enums read their `rawValue` (or their name when they have none).
// Generic metatypes are type tokens: `decode(ListOf(Member::class), from = data)`.
class JSONDecoder {

    fun <T : Any> decode(type: KClass<T>, from: Data): T {
        @Suppress("UNCHECKED_CAST")
        return decodeNode(parse(from), Meta.Class(type), listOf()) as T
    }

    fun <T> decode(type: TypeToken<T>, from: Data): T {
        @Suppress("UNCHECKED_CAST")
        return decodeNode(parse(from), type.meta, listOf()) as T
    }

    private fun parse(data: Data): Any? {
        try {
            return JSONSerialization.jsonObject(with = data, options = JSONSerialization.ReadingOptions(JSONSerialization.ReadingOptions.fragmentsAllowed))
        } catch (error: NSError) {
            throw DecodingError.dataCorrupted(DecodingError.Context(listOf(), "The given data was not valid JSON."))
        }
    }
}


internal class NodeDecoder(private val node: Any?, override val codingPath: List<CodingKey>) : Decoder {

    override fun <K : CodingKey> container(keyedBy: KClass<K>): KeyedDecodingContainer<K> {
        if (node !is Map<*, *>) {
            throw mismatch(Map::class, node, codingPath)
        }
        @Suppress("UNCHECKED_CAST")
        return KeyedDecodingContainer(node as Map<String, Any?>, keyedBy, codingPath)
    }

    override fun singleValueContainer(): SingleValueDecodingContainer {
        return SingleValueDecodingContainer(node, codingPath)
    }

    override fun unkeyedContainer(): UnkeyedDecodingContainer {
        if (node !is List<*>) {
            throw mismatch(List::class, node, codingPath)
        }
        return UnkeyedDecodingContainer(node, codingPath)
    }
}

private fun mismatch(type: KClass<*>, node: Any?, path: List<CodingKey>): DecodingError {
    val found = when (node) {
        is Map<*, *> -> "a dictionary"
        is List<*> -> "an array"
        is String -> "a string"
        is Boolean -> "a boolean"
        is Number -> "a number"
        else -> "null"
    }
    return DecodingError.typeMismatch(type, DecodingError.Context(path, "Expected to decode ${type.simpleName} but found $found instead."))
}

internal fun decodeNode(node: Any?, meta: Meta, path: List<CodingKey>): Any? {
    if (isNull(node)) {
        if (meta.isNullable) {
            return null
        }
        val type = (meta as? Meta.Class)?.kClass ?: Any::class
        throw DecodingError.valueNotFound(type, DecodingError.Context(path, "Expected ${type.simpleName} value but found null instead."))
    }
    return when (meta) {
        is Meta.Collection -> decodeCollection(node, meta, path)
        is Meta.Dictionary -> decodeDictionary(node, meta, path)
        is Meta.Class -> decodeClass(node, meta.kClass, path)
    }
}

private fun decodeCollection(node: Any?, meta: Meta.Collection, path: List<CodingKey>): Any {
    if (node !is List<*>) {
        throw mismatch(List::class, node, path)
    }
    val result: MutableCollection<Any?> = if (meta.isSet) LinkedHashSet() else ArrayList(node.size)
    for ((index, item) in node.withIndex()) {
        result.add(decodeNode(item, meta.element, path + IndexKey(index)))
    }
    return result
}

private fun decodeDictionary(node: Any?, meta: Meta.Dictionary, path: List<CodingKey>): Any {
    if (node !is Map<*, *>) {
        throw mismatch(Map::class, node, path)
    }
    val result = LinkedHashMap<Any?, Any?>()
    for ((key, item) in node) {
        result.put(key, decodeNode(item, meta.value, path + StringKey(key as String)))
    }
    return result
}

private fun decodeClass(node: Any?, kClass: KClass<*>, path: List<CodingKey>): Any? {
    return when (kClass) {
        Any::class -> node
        String::class -> node as? String ?: throw mismatch(kClass, node, path)
        Boolean::class -> node as? Boolean ?: throw mismatch(kClass, node, path)
        Int::class -> node.asInt ?: throw mismatch(kClass, node, path)
        Long::class -> node.asLong ?: throw mismatch(kClass, node, path)
        Double::class -> node.asDouble ?: throw mismatch(kClass, node, path)
        Float::class -> node.asDouble?.toFloat() ?: throw mismatch(kClass, node, path)
        Data::class -> Data(base64Encoded = node as? String ?: throw mismatch(kClass, node, path))
            ?: throw DecodingError.dataCorrupted(DecodingError.Context(path, "Encountered Data is not valid Base64."))
        URL::class -> URL(string = node as? String ?: throw mismatch(kClass, node, path))
            ?: throw DecodingError.dataCorrupted(DecodingError.Context(path, "Invalid URL string."))
        UUID::class -> UUID(uuidString = node as? String ?: throw mismatch(kClass, node, path))
            ?: throw DecodingError.dataCorrupted(DecodingError.Context(path, "Attempted to decode UUID from invalid UUID string."))
        Date::class -> Date(timeIntervalSinceReferenceDate = node.asDouble ?: throw mismatch(kClass, node, path))
        Map::class -> node as? Map<*, *> ?: throw mismatch(kClass, node, path)
        else -> if (kClass.java.isEnum) decodeEnum(node, kClass, path) else decodeObject(node, kClass, path)
    }
}

private fun decodeEnum(node: Any?, kClass: KClass<*>, path: List<CodingKey>): Any {
    val constants = kClass.java.enumConstants
    val rawValue = kClass.memberProperties.firstOrNull { it.name == "rawValue" }
    for (constant in constants) {
        val own = if (rawValue == null) (constant as Enum<*>).name else rawValue.also { it.isAccessible = true }.call(constant)
        if (own == node || (own is Number && node is Number && own.toLong() == node.toLong())) {
            return constant
        }
    }
    throw DecodingError.dataCorrupted(DecodingError.Context(path, "Cannot initialize ${kClass.simpleName} from invalid value $node"))
}

private fun decodeObject(node: Any?, kClass: KClass<*>, path: List<CodingKey>): Any {
    val decoder = NodeDecoder(node, path)
    val custom = kClass.constructors.firstOrNull { it.parameters.size == 1 && it.parameters[0].type.classifier == Decoder::class }
    if (custom != null) {
        custom.isAccessible = true
        return construct { custom.call(decoder) }
    }
    val companion = kClass.companionObjectInstance
    val factory = kClass.companionObject?.declaredMemberFunctions?.firstOrNull {
        it.name == "invoke" && it.parameters.size == 2 && it.parameters[1].type.classifier == Decoder::class
    }
    if (companion != null && factory != null) {
        factory.isAccessible = true
        return construct { factory.call(companion, decoder)!! }
    }
    if (node !is Map<*, *>) {
        throw mismatch(kClass, node, path)
    }
    return decodeSynthesized(node, kClass, path)
}

// What the type's init throws reaches the caller as itself, not as a reflection wrapper.
private fun construct(build: () -> Any): Any {
    try {
        return build()
    } catch (error: InvocationTargetException) {
        throw error.targetException
    }
}

private fun decodeSynthesized(node: Map<*, *>, kClass: KClass<*>, path: List<CodingKey>): Any {
    val constructor = kClass.primaryConstructor
        ?: throw DecodingError.dataCorrupted(DecodingError.Context(path, "${kClass.simpleName} has no primary constructor nor constructor(from: Decoder)."))
    constructor.isAccessible = true
    val keys = codingKeys(kClass)
    val mutable = kClass.memberProperties.filter { it is KMutableProperty1<*, *> }.map { it.name }.toSet()
    val arguments = HashMap<kotlin.reflect.KParameter, Any?>()
    for (parameter in constructor.parameters) {
        val name = parameter.name!!
        val key = if (keys == null) name else keys[name]
        // A `val` with a default is Swift's `let x = 1`: never decoded. A property with no key is not decoded either.
        if (key == null && !parameter.isOptional) {
            throw DecodingError.keyNotFound(StringKey(name), DecodingError.Context(path, "$name is not in CodingKeys."))
        }
        if (key == null || (parameter.isOptional && !mutable.contains(name))) {
            continue
        }
        val meta = Meta.of(parameter.type)
        val here = path + StringKey(key)
        if (!node.containsKey(key)) {
            if (meta.isNullable) {
                arguments.put(parameter, null)
                continue
            }
            throw DecodingError.keyNotFound(StringKey(key), DecodingError.Context(here, "No value associated with key $key."))
        }
        arguments.put(parameter, decodeNode(node[key], meta, here))
    }
    return construct { constructor.callBy(arguments) }
}

// The nested `CodingKeys` enum: property name to key text. Null when the type has none.
private fun codingKeys(kClass: KClass<*>): Map<String, String>? {
    val keysClass = kClass.nestedClasses.firstOrNull { it.simpleName == "CodingKeys" && it.java.isEnum } ?: return null
    val result = HashMap<String, String>()
    for (constant in keysClass.java.enumConstants) {
        result[(constant as Enum<*>).name] = (constant as CodingKey).stringValue
    }
    return result
}
