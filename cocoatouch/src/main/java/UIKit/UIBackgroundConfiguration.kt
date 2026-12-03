package UIKit

import Foundation.*


// Swift's UIBackgroundConfiguration, a value: what a configured button draws behind its content.
// One read from a property (`button.configuration?.background`) is a copy bound to it: changing it
// writes it back, as Swift's write-through does; `copy()` gives a free one.
class UIBackgroundConfiguration {

    var backgroundColor: UIColor? = null
        set(value) {
            field = value
            changed()
        }

    var cornerRadius: CGFloat = 0.0
        set(value) {
            field = value
            changed()
        }

    var strokeColor: UIColor? = null
        set(value) {
            field = value
            changed()
        }

    var strokeWidth: CGFloat = 0.0
        set(value) {
            field = value
            changed()
        }

    var strokeOutset: CGFloat = 0.0
        set(value) {
            field = value
            changed()
        }

    var image: UIImage? = null
        set(value) {
            field = value
            changed()
        }

    var imageContentMode: UIView.ContentMode = UIView.ContentMode.scaleToFill
        set(value) {
            field = value
            changed()
        }

    var customView: UIView? = null
        set(value) {
            field = value
            changed()
        }

    internal var writeBack: ((UIBackgroundConfiguration) -> Unit)? = null

    // The colour drawn: backgroundColor, else what the owner gives (a button's base colour).
    fun resolvedBackgroundColor(`for`: UIColor): UIColor {
        return backgroundColor ?: `for`
    }

    fun copy(): UIBackgroundConfiguration {
        val result = UIBackgroundConfiguration()
        result.copyFields(from = this)
        return result
    }

    override fun equals(other: Any?): Boolean {
        if (other !is UIBackgroundConfiguration) {
            return false
        }
        return other.backgroundColor == backgroundColor && other.cornerRadius == cornerRadius && other.strokeColor == strokeColor &&
            other.strokeWidth == strokeWidth && other.strokeOutset == strokeOutset && other.image == image &&
            other.imageContentMode == imageContentMode && other.customView === customView
    }

    override fun hashCode(): Int {
        return listOf(backgroundColor, cornerRadius, strokeColor, strokeWidth).hashCode()
    }

    private fun copyFields(from: UIBackgroundConfiguration) {
        val bound = writeBack
        writeBack = null
        backgroundColor = from.backgroundColor
        cornerRadius = from.cornerRadius
        strokeColor = from.strokeColor
        strokeWidth = from.strokeWidth
        strokeOutset = from.strokeOutset
        image = from.image
        imageContentMode = from.imageContentMode
        customView = from.customView
        writeBack = bound
    }

    private fun changed() {
        writeBack?.invoke(this)
    }

    companion object {

        fun clear(): UIBackgroundConfiguration {
            return UIBackgroundConfiguration()
        }

        fun listPlainCell(): UIBackgroundConfiguration {
            return UIBackgroundConfiguration()
        }
    }
}
