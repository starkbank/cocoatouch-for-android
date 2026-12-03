package Foundation


// The null of a JSON object read by JSONSerialization. Every instance equals every other.
class NSNull {

    override fun equals(other: Any?): Boolean {
        return other is NSNull
    }

    override fun hashCode(): Int {
        return 0
    }

    override fun toString(): String {
        return "<null>"
    }
}
