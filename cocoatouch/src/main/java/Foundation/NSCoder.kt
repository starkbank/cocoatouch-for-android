package Foundation


// What init(coder:) reads from. The nib builder fills one per object with the values the xib
// gives it ("frame" holds the view's frame as a CGRect); anything else reads nothing.
open class NSCoder {

    private val values = LinkedHashMap<String, Any?>()

    open fun encode(value: Any?, forKey: String) {
        values[forKey] = value
    }

    open fun containsValue(forKey: String): Boolean {
        return values.containsKey(forKey)
    }

    open fun decodeObject(forKey: String): Any? {
        return values[forKey]
    }

    open fun decodeBool(forKey: String): Boolean {
        return values[forKey] as? Boolean ?: false
    }

    open fun decodeInteger(forKey: String): Int {
        return (values[forKey] as? Number)?.toInt() ?: 0
    }

    open fun decodeDouble(forKey: String): Double {
        return (values[forKey] as? Number)?.toDouble() ?: 0.0
    }
}
