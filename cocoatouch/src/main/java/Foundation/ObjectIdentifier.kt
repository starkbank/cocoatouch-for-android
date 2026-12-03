package Foundation


// Identifies an object by identity, as Swift's `ObjectIdentifier(object)`: two are equal when they
// are the same instance, whatever the object's own equality says. A metatype (`ObjectIdentifier(A.self)`,
// `A::class`) is one per type in Swift; Kotlin may hand out several KClass objects for one class, so a
// KClass is identified by its class.
class ObjectIdentifier(private val reference: Any) {

    override fun equals(other: Any?): Boolean {
        if (other !is ObjectIdentifier) {
            return false
        }
        if (reference is kotlin.reflect.KClass<*>) {
            return other.reference == reference
        }
        return other.reference === reference
    }

    override fun hashCode(): Int {
        if (reference is kotlin.reflect.KClass<*>) {
            return reference.hashCode()
        }
        return System.identityHashCode(reference)
    }
}
