package Foundation


// Swift's OptionSet: `T(T.a, T.b)` for `[.a, .b]`, `T()` for `[]`, `T.a` for `.a`.
// A subclass declares its members as companion values built from a raw bit.
abstract class OptionSet<Self : OptionSet<Self>>(rawValue: Int) {

    var rawValue: Int = rawValue
        private set

    // Set on the bound copy a property's getter returns (`view.accessibilityTraits.insert(.x)` sets the
    // property again, as Swift's write-through does); copy() leaves it behind.
    internal var onChange: (() -> Unit)? = null

    // Like a Swift var, these change this object: copy it first where the Swift copies.
    fun insert(member: Self) {
        rawValue = rawValue or member.rawValue
        onChange?.invoke()
    }

    fun remove(member: Self) {
        rawValue = rawValue and member.rawValue.inv()
        onChange?.invoke()
    }

    // Swift copies a struct on assignment; Kotlin shares the object.
    fun copy(): Self {
        return make(rawValue)
    }

    // The bound copy a struct-valued property's getter returns (for the authors of UIKit's views).
    fun bound(write: (Self) -> Unit): Self {
        val value = make(rawValue)
        value.onChange = { write(value.copy()) }
        return value
    }

    fun formUnion(other: Self) {
        insert(other)
    }

    protected abstract fun make(rawValue: Int): Self

    fun contains(member: Self): Boolean {
        return rawValue and member.rawValue == member.rawValue
    }

    fun union(other: Self): Self {
        return make(rawValue or other.rawValue)
    }

    fun intersection(other: Self): Self {
        return make(rawValue and other.rawValue)
    }

    fun subtracting(other: Self): Self {
        return make(rawValue and other.rawValue.inv())
    }

    val isEmpty: Boolean
        get() {
            return rawValue == 0
        }

    override fun equals(other: Any?): Boolean {
        return other is OptionSet<*> && other.javaClass == javaClass && other.rawValue == rawValue
    }

    override fun hashCode(): Int {
        return rawValue
    }

    override fun toString(): String {
        return "${javaClass.simpleName}($rawValue)"
    }
}
