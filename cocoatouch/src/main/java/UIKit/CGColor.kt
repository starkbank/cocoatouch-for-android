package UIKit

import Foundation.*


// A colour as Core Graphics holds it: sRGB components and alpha, compared by value.
class CGColor(red: CGFloat, green: CGFloat, blue: CGFloat, alpha: CGFloat) {

    internal val red = red
    internal val green = green
    internal val blue = blue

    val alpha: CGFloat = alpha

    val components: List<CGFloat>?
        get() {
            return listOf(red, green, blue, alpha)
        }

    val numberOfComponents: Int
        get() {
            return 4
        }

    fun copy(alpha: CGFloat): CGColor? {
        return CGColor(red, green, blue, alpha)
    }

    internal fun vector(): DoubleArray {
        return doubleArrayOf(red, green, blue, alpha)
    }

    internal fun argb(): Int {
        return UIKit.android.LayerRenderer.argb(vector())
    }

    override fun equals(other: Any?): Boolean {
        if (other !is CGColor) {
            return false
        }
        return red == other.red && green == other.green && blue == other.blue && alpha == other.alpha
    }

    override fun hashCode(): Int {
        return listOf(red, green, blue, alpha).hashCode()
    }

    override fun toString(): String {
        return "CGColor(red: ${red}, green: ${green}, blue: ${blue}, alpha: ${alpha})"
    }
}
