package UIKit.nib


// How Interface Builder writes scalars in attributes.
object NibText {

    fun isYes(value: String?): Boolean {
        return value == "YES"
    }

    fun number(value: String?): Double? {
        return value?.toDoubleOrNull()
    }

    // "0.5", or a ratio "18:11" (written by Interface Builder for an aspect ratio).
    fun multiplier(value: String): Double? {
        val parts = value.split(':')
        if (parts.size == 1) {
            return parts[0].toDoubleOrNull()
        }
        if (parts.size != 2) {
            return null
        }
        val numerator = parts[0].toDoubleOrNull() ?: return null
        val denominator = parts[1].toDoubleOrNull() ?: return null
        if (denominator == 0.0) {
            return null
        }
        return numerator / denominator
    }
}
