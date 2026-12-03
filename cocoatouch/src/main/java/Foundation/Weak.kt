package Foundation

import java.lang.ref.WeakReference
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty


// Swift's `weak var`, where its becoming nil matters: `var current: NotificationView? by weak()`,
// also for a local (`var released: Page? by weak()`). It reads the object while something holds it
// strongly, and nil once only weak references are left and a collection has run.
fun <T : Any> weak(): ReadWriteProperty<Any?, T?> {
    return WeakProperty()
}

// `weak var key = expression`: `var key by weak(expression)`.
fun <T : Any> weak(value: T?): ReadWriteProperty<Any?, T?> {
    val property = WeakProperty<T>()
    property.reference = if (value == null) null else WeakReference(value)
    return property
}


// ARC frees an object the moment its last strong reference goes; the JVM, at its next collection.
// A read of a `by weak()` that is still set collects first where that is cheap to decide: always
// under a test host (which sets `collectsOnEveryRead`), and in an app only for an object that says
// it may be released (`NSObject.mayBeReleased`: a view out of every superview and window, a controller
// with no parent, presenter or window), at most once per turn of the main loop.
object WeakRelease {

    @Volatile
    var collectsOnEveryRead: Boolean = false

    @Volatile
    private var hasCollectedThisTurn = false

    // Separate from the read so that no frame holds the referent while the collection runs.
    internal fun isDue(reference: WeakReference<*>?): Boolean {
        val referent = reference?.get() ?: return false
        if (collectsOnEveryRead) {
            return true
        }
        if (hasCollectedThisTurn) {
            return false
        }
        return (referent as? NSObject)?.mayBeReleased == true
    }

    internal fun collect() {
        if (!collectsOnEveryRead) {
            hasCollectedThisTurn = true
            DispatchQueue.main.async { hasCollectedThisTurn = false }
        }
        System.gc()
    }
}


private class WeakProperty<T : Any> : ReadWriteProperty<Any?, T?> {

    var reference: WeakReference<T>? = null

    override fun getValue(thisRef: Any?, property: KProperty<*>): T? {
        if (WeakRelease.isDue(reference)) {
            WeakRelease.collect()
        }
        return reference?.get()
    }

    override fun setValue(thisRef: Any?, property: KProperty<*>, value: T?) {
        reference = if (value == null) null else WeakReference(value)
    }
}
