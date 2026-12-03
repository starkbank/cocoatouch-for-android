package UIKit.nib

import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap


// Key-value coding over Kotlin classes, as Interface Builder's connections and runtime attributes
// need it: a member is found by its Kotlin property name on the class or a superclass, private or
// not. As KVC does, a setter wins over the stored field (a `didSet` runs); a private Kotlin property
// has no setter, and its field is written directly. Pure Java reflection: the validator uses it in
// JVM unit tests.
object NibReflection {

    // A writable member: the type it holds and how to write it.
    class Property(val type: Class<*>, private val setter: Method?, private val field: Field?) {

        fun write(target: Any, value: Any?) {
            if (setter != null) {
                setter.invoke(target, value)
                return
            }
            field!!.set(target, value)
        }

        // The stored value, when the property has a field (a lateinit not yet set reads null).
        fun storedValue(target: Any): Any? {
            return field?.get(target)
        }
    }

    private class Lookup(val value: Any?)

    private val properties = ConcurrentHashMap<Pair<Class<*>, String>, Lookup>()
    private val getters = ConcurrentHashMap<Pair<Class<*>, String>, Lookup>()
    private val actions = ConcurrentHashMap<Pair<Class<*>, String>, Lookup>()

    fun property(type: Class<*>, name: String): Property? {
        return properties.getOrPut(Pair(type, name)) { Lookup(findProperty(type, name)) }.value as Property?
    }

    // The method a selector names on a target class ("dragged:" is `dragged`), with zero or one
    // parameter, the one-parameter form first, as UIKit's Selector resolves it.
    fun action(type: Class<*>, selector: String): Method? {
        val name = selector.substringBefore(':')
        return actions.getOrPut(Pair(type, name)) { Lookup(findAction(type, name)) }.value as Method?
    }

    fun value(target: Any, name: String): Any? {
        val getter = getters.getOrPut(Pair(target.javaClass, name)) { Lookup(findGetter(target.javaClass, name)) }.value
        if (getter is Method) {
            return getter.invoke(target)
        }
        if (getter is Field) {
            return getter.get(target)
        }
        throw NoSuchElementException(name)
    }

    // setValue(_:forKeyPath:): every component but the last is read, the last is written. `adapt`
    // turns a value into the property's type where UIKit would bridge it (a UIColor given to a
    // CGColor property); numbers and booleans are converted here.
    fun setValue(target: Any, keyPath: String, value: Any?, adapt: (Any?, Class<*>) -> Any? = { given, _ -> given }) {
        val components = keyPath.split('.')
        var current: Any = target
        for (component in components.dropLast(1)) {
            current = value(current, component) ?: throw IllegalStateException("${component} is nil in ${keyPath}")
        }
        val name = components.last()
        val property = property(current.javaClass, name) ?: throw NoSuchElementException(name)
        val converted = convert(adapt(value, property.type), property.type)
            ?: throw IllegalArgumentException("${keyPath} takes ${property.type.simpleName}, not ${value?.javaClass?.simpleName}")
        property.write(current, converted.value)
    }

    // A value as `type` takes it, or null when it cannot hold it (the wrapper keeps a null value apart).
    class Converted(val value: Any?)

    fun convert(value: Any?, type: Class<*>): Converted? {
        if (value == null) {
            return if (type.isPrimitive) null else Converted(null)
        }
        if (value is Number) {
            val number = number(value, boxed(type))
            if (number != null) {
                return Converted(number)
            }
        }
        if (boxed(type).isInstance(value)) {
            return Converted(value)
        }
        return null
    }

    private fun number(value: Number, type: Class<*>): Any? {
        return when (type) {
            java.lang.Double::class.java -> value.toDouble()
            java.lang.Float::class.java -> value.toFloat()
            java.lang.Integer::class.java -> value.toInt()
            java.lang.Long::class.java -> value.toLong()
            java.lang.Short::class.java -> value.toShort()
            else -> null
        }
    }

    private fun boxed(type: Class<*>): Class<*> {
        if (!type.isPrimitive) {
            return type
        }
        return when (type) {
            java.lang.Double.TYPE -> java.lang.Double::class.java
            java.lang.Float.TYPE -> java.lang.Float::class.java
            java.lang.Integer.TYPE -> java.lang.Integer::class.java
            java.lang.Long.TYPE -> java.lang.Long::class.java
            java.lang.Short.TYPE -> java.lang.Short::class.java
            java.lang.Boolean.TYPE -> java.lang.Boolean::class.java
            java.lang.Byte.TYPE -> java.lang.Byte::class.java
            else -> java.lang.Character::class.java
        }
    }

    private fun findProperty(type: Class<*>, name: String): Property? {
        val setterNames = accessorNames("set", name)
        val setter = findMethod(type) { method ->
            method.parameterCount == 1 && setterNames.contains(method.name)
        }
        if (setter != null) {
            return Property(setter.parameterTypes[0], setter, null)
        }
        val field = findField(type, name) ?: return null
        if (Modifier.isFinal(field.modifiers)) {
            return null
        }
        return Property(field.type, null, field)
    }

    private fun findGetter(type: Class<*>, name: String): Any? {
        val getterNames = accessorNames("get", name) + accessorNames("is", name) + name
        return findMethod(type) { method ->
            method.parameterCount == 0 && getterNames.contains(method.name)
        } ?: findField(type, name)
    }

    private fun findAction(type: Class<*>, name: String): Method? {
        var current: Class<*>? = type
        while (current != null) {
            val candidates = current.declaredMethods.filter {
                it.name == name && it.parameterCount <= 1 && !it.isSynthetic && !it.isBridge
            }
            val chosen = candidates.maxByOrNull { it.parameterCount }
            if (chosen != null) {
                chosen.isAccessible = true
                return chosen
            }
            current = current.superclass
        }
        return null
    }

    // A Kotlin property `isHidden` has the accessors `isHidden`/`setHidden`; KVC writes "hidden".
    private fun accessorNames(prefix: String, name: String): Set<String> {
        val names = HashSet<String>()
        names.add(prefix + name.replaceFirstChar { it.uppercaseChar() })
        val isPrefixed = name.length > 2 && name.startsWith("is") && name[2].isUpperCase()
        if (isPrefixed && prefix == "set") {
            names.add(prefix + name.substring(2))
        }
        return names
    }

    private fun findMethod(type: Class<*>, matches: (Method) -> Boolean): Method? {
        var current: Class<*>? = type
        while (current != null) {
            for (method in current.declaredMethods) {
                if (method.isSynthetic || method.isBridge || Modifier.isStatic(method.modifiers) || !matches(method)) {
                    continue
                }
                method.isAccessible = true
                return method
            }
            current = current.superclass
        }
        return null
    }

    private fun findField(type: Class<*>, name: String): Field? {
        var current: Class<*>? = type
        while (current != null) {
            for (field in current.declaredFields) {
                if (field.name != name || Modifier.isStatic(field.modifiers)) {
                    continue
                }
                field.isAccessible = true
                return field
            }
            current = current.superclass
        }
        return null
    }
}
