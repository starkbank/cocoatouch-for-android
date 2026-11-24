package UIKit

import Foundation.*
import android.graphics.Matrix
import android.graphics.Path


// A path in points (Core Graphics' CGPath), over an Android Path.
open class CGPath internal constructor(internal val path: Path) {

    val boundingBox: CGRect
        get() {
            val bounds = android.graphics.RectF()
            @Suppress("DEPRECATION")
            path.computeBounds(bounds, true)
            return UIKit.android.makeRect(bounds.left.toDouble(), bounds.top.toDouble(), bounds.width().toDouble(), bounds.height().toDouble())
        }

    val isEmpty: Boolean
        get() {
            return path.isEmpty
        }

    // The path in pixels.
    internal fun scaled(scale: Double): Path {
        val scaled = Path(path)
        val matrix = Matrix()
        matrix.setScale(scale.toFloat(), scale.toFloat())
        scaled.transform(matrix)
        return scaled
    }

    override fun equals(other: Any?): Boolean {
        if (other !is CGPath) {
            return false
        }
        return other.path.approximate(0.5f).contentEquals(path.approximate(0.5f))
    }

    override fun hashCode(): Int {
        return boundingBox.hashCode()
    }
}
