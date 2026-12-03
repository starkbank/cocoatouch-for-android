package UIKit.nib

import java.util.concurrent.ConcurrentHashMap


// A xib's customClass as a JVM class: the app's classes live in the default package (as Swift
// classes live in the module), UIKit's in package UIKit.
object NibClasses {

    private class Lookup(val type: Class<*>?)

    private val classes = ConcurrentHashMap<String, Lookup>()

    fun resolve(name: String): Class<*>? {
        return classes.getOrPut(name) { Lookup(find(name) ?: find("UIKit.${name}")) }.type
    }

    private fun find(name: String): Class<*>? {
        return try {
            Class.forName(name, false, NibClasses::class.java.classLoader)
        } catch (error: ClassNotFoundException) {
            null
        }
    }
}
