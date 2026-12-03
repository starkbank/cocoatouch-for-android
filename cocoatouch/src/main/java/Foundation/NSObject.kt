package Foundation


// The root of reference types that need Cocoa's by-name access: `value(forKey:)` and
// `setValue(_:forKey:)` by reflection (private members included), and key-value observing, which a
// setter fires with `willChangeValue(forKey = "x")` before and `didChangeValue(forKey = "x")` after
// the change.
open class NSObject {

    internal val observations = ArrayList<NSKeyValueObservation>()

    // Swift's `deinit`: nothing frees an object here, so a type that needs it is told by whoever releases it.
    open fun deinit() {
    }

    // Nothing that keeps it on screen holds it any more, so it may be garbage (see `weak()`).
    internal open val mayBeReleased: Boolean
        get() {
            return false
        }

    open fun willChangeValue(forKey: String) {
        for (observation in snapshot()) {
            if (observation.key == forKey) {
                observation.captureOld()
            }
        }
    }

    open fun didChangeValue(forKey: String) {
        for (observation in snapshot()) {
            if (observation.key == forKey) {
                observation.fire()
            }
        }
    }

    fun value(forKey: String): Any? {
        return Reflection.read(this, forKey)
    }

    fun setValue(value: Any?, forKey: String) {
        Reflection.write(this, forKey, value)
    }

    // `perform(selector)`: calls the method named by the selector, which may be private.
    fun perform(aSelector: Selector?): Any? {
        return aSelector?.send(to = this)
    }

    private fun snapshot(): List<NSKeyValueObservation> {
        return synchronized(observations) { observations.toList() }
    }
}


class NSKeyValueObservingOptions private constructor(rawValue: Int) : OptionSet<NSKeyValueObservingOptions>(rawValue) {

    constructor(vararg members: NSKeyValueObservingOptions) : this(members.fold(0) { bits, member -> bits or member.rawValue })

    override fun make(rawValue: Int): NSKeyValueObservingOptions {
        return NSKeyValueObservingOptions(rawValue)
    }

    companion object {
        val new = NSKeyValueObservingOptions(1)
        val old = NSKeyValueObservingOptions(2)
        val initial = NSKeyValueObservingOptions(4)
        val prior = NSKeyValueObservingOptions(8)
    }
}


class NSKeyValueObservedChange<V>(val oldValue: V?, val newValue: V?)


// The token of an observation: keep it as long as the observation should live.
class NSKeyValueObservation internal constructor(
    private val owner: NSObject,
    internal val key: String,
    private val read: () -> Any?,
    private val options: NSKeyValueObservingOptions,
    private val notify: (Any?, Any?) -> Unit
) {

    private var old: Any? = null

    internal fun captureOld() {
        old = read()
    }

    internal fun fire() {
        val new = read()
        notify(
            if (options.contains(NSKeyValueObservingOptions.old)) old else null,
            if (options.contains(NSKeyValueObservingOptions.new)) new else null
        )
        old = null
    }

    fun invalidate() {
        synchronized(owner.observations) { owner.observations.remove(this) }
    }
}


// `scrollView.observe(UIScrollView::contentOffset) { scrollView, change -> ... }`
fun <T : NSObject, V> T.observe(
    keyPath: kotlin.reflect.KProperty1<T, V>,
    options: NSKeyValueObservingOptions = NSKeyValueObservingOptions(),
    changeHandler: (T, NSKeyValueObservedChange<V>) -> Unit
): NSKeyValueObservation {
    val target = this
    val observation = NSKeyValueObservation(target, keyPath.name, { keyPath.get(target) }, options) { old, new ->
        @Suppress("UNCHECKED_CAST")
        changeHandler(target, NSKeyValueObservedChange(old as V?, new as V?))
    }
    synchronized(observations) { observations.add(observation) }
    if (options.contains(NSKeyValueObservingOptions.initial)) {
        val initial = if (options.contains(NSKeyValueObservingOptions.new)) keyPath.get(target) else null
        changeHandler(target, NSKeyValueObservedChange(null, initial))
    }
    return observation
}


internal object Reflection {

    fun read(target: Any, name: String): Any? {
        val capital = name.replaceFirstChar { it.uppercase() }
        var type: Class<*>? = target.javaClass
        while (type != null) {
            val getter = type.declaredMethods.firstOrNull {
                (it.name == "get$capital" || it.name == "is$capital" || it.name == name) && it.parameterCount == 0
            }
            if (getter != null) {
                getter.isAccessible = true
                return getter.invoke(target)
            }
            val field = type.declaredFields.firstOrNull { it.name == name || it.name == name + "\$delegate" }
            if (field != null) {
                field.isAccessible = true
                return field.get(target)
            }
            type = type.superclass
        }
        throw NoSuchFieldException("${target.javaClass.name} has no member $name")
    }

    fun write(target: Any, name: String, value: Any?) {
        val capital = name.replaceFirstChar { it.uppercase() }
        var type: Class<*>? = target.javaClass
        while (type != null) {
            val setter = type.declaredMethods.firstOrNull { it.name == "set$capital" && it.parameterCount == 1 }
            if (setter != null) {
                setter.isAccessible = true
                setter.invoke(target, value)
                return
            }
            val field = type.declaredFields.firstOrNull { it.name == name }
            if (field != null) {
                field.isAccessible = true
                field.set(target, value)
                return
            }
            type = type.superclass
        }
        throw NoSuchFieldException("${target.javaClass.name} has no member $name")
    }
}


fun NSSelectorFromString(aSelectorName: String): Selector {
    return Selector(aSelectorName)
}


fun NSStringFromSelector(aSelector: Selector): String {
    return aSelector.name
}


// `#selector(name)` is `Selector("name")`. The method is found by name on the target, with zero
// or one parameter; a private one is reached too.
data class Selector(val name: String) {

    fun send(to: Any, argument: Any? = null): Any? {
        val method = findMethod(to.javaClass, argument != null) ?: throw NoSuchMethodException("${to.javaClass.name} has no method $name")
        method.isAccessible = true
        return if (method.parameterCount == 0) method.invoke(to) else method.invoke(to, argument)
    }

    fun isImplemented(by: Any): Boolean {
        return findMethod(by.javaClass, false) != null
    }

    private fun findMethod(type: Class<*>, hasArgument: Boolean): java.lang.reflect.Method? {
        val methodName = name.substringBefore(':')
        var current: Class<*>? = type
        while (current != null) {
            val candidates = current.declaredMethods.filter { it.name == methodName && it.parameterCount <= 1 }
            val best = candidates.firstOrNull { it.parameterCount == (if (hasArgument) 1 else 0) } ?: candidates.firstOrNull()
            if (best != null) {
                return best
            }
            current = current.superclass
        }
        return null
    }
}


// What a test reads of an object's stored properties, private ones included: its own, then those of
// each superclass. `superclassMirror` is the superclass's view of the same object.
class Mirror private constructor(private val target: Any, private val type: Class<*>) {

    constructor(reflecting: Any) : this(reflecting, reflecting.javaClass)

    class Child(val label: String?, val value: Any?)

    enum class DisplayStyle {
        `class`, struct, enum, optional, collection, dictionary, set, tuple
    }

    // Reference objects are `class`; what Swift has as value types (data classes, numbers, booleans)
    // is `struct`; a closure has none.
    val displayStyle: DisplayStyle?
        get() {
            return when {
                isClosure -> null
                target is Map<*, *> -> DisplayStyle.dictionary
                target is Set<*> -> DisplayStyle.set
                target is Iterable<*> || target is Array<*> -> DisplayStyle.collection
                target is Pair<*, *> || target is Triple<*, *, *> -> DisplayStyle.tuple
                target is Enum<*> -> DisplayStyle.enum
                target is Number || target is Boolean || target is Char -> DisplayStyle.struct
                type.declaredMethods.any { it.name == "copy\$default" } -> DisplayStyle.struct
                else -> DisplayStyle.`class`
            }
        }

    val children: List<Child>
        get() {
            val result = ArrayList<Child>()
            // Swift's Mirror shows a closure with no children: what it captured is not reachable.
            if (isClosure) {
                return result
            }
            // A collection's children are its elements; the JDK's own classes have no stored
            // properties to show (and are closed to reflection).
            if (target is Map<*, *>) {
                target.entries.forEach { result.add(Child(null, Pair(it.key, it.value))) }
                return result
            }
            if (target is Iterable<*>) {
                target.forEach { result.add(Child(null, it)) }
                return result
            }
            if (target is Array<*>) {
                target.forEach { result.add(Child(null, it)) }
                return result
            }
            // The walk up stops there too: an enum's java.lang.Enum (its name, its ordinal) is not
            // the enum's to show, as Swift's Mirror shows a case only by its associated values.
            var current: Class<*>? = type
            while (current != null && !isPlatformClass(current)) {
                for (field in current.declaredFields) {
                    if (java.lang.reflect.Modifier.isStatic(field.modifiers) || field.isSynthetic) {
                        continue
                    }
                    field.isAccessible = true
                    result.add(Child(field.name, field.get(target)))
                }
                current = current.superclass
            }
            return result
        }

    // A Kotlin lambda (or a Java one) is an object whose fields are its captures.
    private val isClosure: Boolean
        get() {
            return target is Function<*> || type.isSynthetic
        }

    val superclassMirror: Mirror?
        get() {
            if (isClosure) {
                return null
            }
            val parent = type.superclass ?: return null
            if (parent == java.lang.Object::class.java) {
                return null
            }
            return Mirror(target, parent)
        }
}


// The JDK's and Android's own classes: no stored properties of the app's to show, and closed to
// reflection by the module system. UIKit's and PDFKit's too: in Swift they are Objective-C classes,
// which a Mirror shows with no children (a UIViewController subclass shows only its own properties).
private fun isPlatformClass(type: Class<*>): Boolean {
    val name = type.name
    return name.startsWith("java.") || name.startsWith("javax.") || name.startsWith("android.") ||
        name.startsWith("UIKit.") || name.startsWith("PDFKit.")
}
