package Foundation

import kotlin.reflect.KClass
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.jvm.isAccessible


// Writes Encodable data classes as JSON as Swift's synthesized encode does: one key per stored
// property in declaration order, an optional that is null left out, enums by `rawValue`
// (or name), a nested `CodingKeys` enum renaming the keys.
class JSONEncoder {

    class OutputFormatting private constructor(rawValue: Int) : OptionSet<OutputFormatting>(rawValue) {

        constructor(vararg members: OutputFormatting) : this(members.fold(0) { bits, member -> bits or member.rawValue })

        override fun make(rawValue: Int): OutputFormatting {
            return OutputFormatting(rawValue)
        }

        companion object {
            val prettyPrinted = OutputFormatting(1)
            val sortedKeys = OutputFormatting(2)
            val withoutEscapingSlashes = OutputFormatting(8)
        }
    }

    var outputFormatting: OutputFormatting = OutputFormatting()

    fun encode(value: Any?): Data {
        val options = JSONSerialization.WritingOptions(
            *listOfNotNull(
                if (outputFormatting.contains(OutputFormatting.prettyPrinted)) JSONSerialization.WritingOptions.prettyPrinted else null,
                if (outputFormatting.contains(OutputFormatting.sortedKeys)) JSONSerialization.WritingOptions.sortedKeys else null,
                if (outputFormatting.contains(OutputFormatting.withoutEscapingSlashes)) JSONSerialization.WritingOptions.withoutEscapingSlashes else null,
                JSONSerialization.WritingOptions.fragmentsAllowed
            ).toTypedArray()
        )
        return JSONSerialization.data(withJSONObject = encodeNode(value), options = options)
    }
}

private fun encodeNode(value: Any?): Any? {
    return when (value) {
        null -> null
        is String, is Boolean, is Number -> value
        is Data -> value.base64EncodedString()
        is URL -> value.absoluteString
        is UUID -> value.uuidString
        is Date -> value.timeIntervalSinceReferenceDate
        is Map<*, *> -> {
            val result = LinkedHashMap<String, Any?>()
            for ((key, item) in value) {
                result.put(key as String, encodeNode(item))
            }
            result
        }
        is Iterable<*> -> value.map { encodeNode(it) }
        is Enum<*> -> enumValue(value)
        else -> encodeObject(value)
    }
}

private fun enumValue(value: Enum<*>): Any? {
    val rawValue = value.javaClass.kotlin.memberProperties.firstOrNull { it.name == "rawValue" } ?: return value.name
    rawValue.isAccessible = true
    return rawValue.call(value)
}

private fun encodeObject(value: Any): Map<String, Any?> {
    val kClass: KClass<*> = value.javaClass.kotlin
    val keys = codingKeysOf(kClass)
    val properties = kClass.memberProperties.associateBy { it.name }
    val names = kClass.primaryConstructor?.parameters?.mapNotNull { it.name } ?: properties.keys.toList()
    val result = LinkedHashMap<String, Any?>()
    for (name in names) {
        val property = properties[name] ?: continue
        // A case Kotlin cannot name after its property (`nameKey("name")`) is found by its key.
        val key = if (keys == null) name else keys[name] ?: if (keys.containsValue(name)) name else continue
        property.isAccessible = true
        val encoded = encodeNode(property.call(value))
        if (encoded != null) {
            result[key] = encoded
        }
    }
    return result
}

private fun codingKeysOf(kClass: KClass<*>): Map<String, String>? {
    val keysClass = kClass.nestedClasses.firstOrNull { it.simpleName == "CodingKeys" && it.java.isEnum } ?: return null
    val result = HashMap<String, String>()
    for (constant in keysClass.java.enumConstants) {
        result[(constant as Enum<*>).name] = (constant as CodingKey).stringValue
    }
    return result
}
