package UIKit

import Foundation.*
import UIKit.android.AssetCatalog
import org.json.JSONObject


// An sRGB colour, compared by its components. A colour from the asset catalog with a dark
// appearance resolves by the trait collection, as a dynamic UIColor does.
open class UIColor private constructor(
    private val red: CGFloat,
    private val green: CGFloat,
    private val blue: CGFloat,
    private val alphaValue: CGFloat,
    private val whiteValue: CGFloat?,
    private val dark: UIColor?
) {

    constructor(red: CGFloat, green: CGFloat, blue: CGFloat, alpha: CGFloat) : this(red, green, blue, alpha, null, null)

    constructor(white: CGFloat, alpha: CGFloat) : this(white, white, white, alpha, white, null)

    constructor(cgColor: CGColor) : this(cgColor.red, cgColor.green, cgColor.blue, cgColor.alpha, null, null)

    // The colour for a style: the dark appearance in dark mode, this one otherwise.
    fun resolvedColor(with: UITraitCollection): UIColor {
        if (with.userInterfaceStyle == UIUserInterfaceStyle.dark && dark != null) {
            return dark
        }
        return UIColor(red, green, blue, alphaValue, whiteValue, null)
    }

    val cgColor: CGColor
        get() {
            val color = resolvedColor(with = UITraitCollection.current)
            return CGColor(color.red, color.green, color.blue, color.alphaValue)
        }

    fun withAlphaComponent(alpha: CGFloat): UIColor {
        return UIColor(red, green, blue, alpha, whiteValue, dark?.withAlphaComponent(alpha))
    }

    //
    // Swift's getRed(_:green:blue:alpha:) and getWhite(_:alpha:) fill inout parameters: Kotlin reads
    // the same numbers as a value (null where Swift returns false).
    //
    data class Components(
        val red: CGFloat,
        val green: CGFloat,
        val blue: CGFloat,
        val alpha: CGFloat
    )

    data class Grayscale(
        val white: CGFloat,
        val alpha: CGFloat
    )

    val rgba: Components?
        get() {
            val color = resolvedColor(with = UITraitCollection.current)
            return Components(red = color.red, green = color.green, blue = color.blue, alpha = color.alphaValue)
        }

    // getWhite(_:alpha:): an RGB colour converts to its luma, as UIKit does.
    val white: Grayscale?
        get() {
            val color = resolvedColor(with = UITraitCollection.current)
            val white = color.whiteValue ?: (0.299 * color.red + 0.587 * color.green + 0.114 * color.blue)
            return Grayscale(white = white, alpha = color.alphaValue)
        }

    // Sets the colour UIBezierPath.fill() and UIGraphicsImageRendererContext.fill(_:) paint with.
    open fun setFill() {
        CGContext.current?.setFillColor(cgColor)
    }

    open fun setStroke() {
        CGContext.current?.setStrokeColor(cgColor)
    }

    open fun set() {
        setFill()
        setStroke()
    }

    override fun equals(other: Any?): Boolean {
        if (other !is UIColor) {
            return false
        }
        return red == other.red && green == other.green && blue == other.blue && alphaValue == other.alphaValue && dark == other.dark
    }

    override fun hashCode(): Int {
        return listOf(red, green, blue, alphaValue).hashCode()
    }

    val description: String
        get() {
            return toString()
        }

    override fun toString(): String {
        return "UIColor(red: ${red}, green: ${green}, blue: ${blue}, alpha: ${alphaValue})"
    }

    companion object {

        private val named = HashMap<String, UIColor?>()

        // UIColor(named:): a colour set of the asset catalog, or null.
        operator fun invoke(named: String): UIColor? {
            synchronized(this.named) {
                if (this.named.containsKey(named)) {
                    return this.named[named]
                }
                val color = loadNamed(named)
                this.named[named] = color
                return color
            }
        }

        val clear: UIColor
            get() = UIColor(white = 0.0, alpha = 0.0)

        val black: UIColor
            get() = UIColor(white = 0.0, alpha = 1.0)

        val white: UIColor
            get() = UIColor(white = 1.0, alpha = 1.0)

        val gray: UIColor
            get() = UIColor(white = 0.5, alpha = 1.0)

        val lightGray: UIColor
            get() = UIColor(white = 2.0 / 3.0, alpha = 1.0)

        val darkGray: UIColor
            get() = UIColor(white = 1.0 / 3.0, alpha = 1.0)

        val red: UIColor
            get() = UIColor(red = 1.0, green = 0.0, blue = 0.0, alpha = 1.0)

        val green: UIColor
            get() = UIColor(red = 0.0, green = 1.0, blue = 0.0, alpha = 1.0)

        val blue: UIColor
            get() = UIColor(red = 0.0, green = 0.0, blue = 1.0, alpha = 1.0)

        val orange: UIColor
            get() = UIColor(red = 1.0, green = 0.5, blue = 0.0, alpha = 1.0)

        val systemBlue: UIColor
            get() = UIColor(0.0, 122.0 / 255, 1.0, 1.0, null, UIColor(red = 10.0 / 255, green = 132.0 / 255, blue = 1.0, alpha = 1.0))

        val systemRed: UIColor
            get() = UIColor(1.0, 59.0 / 255, 48.0 / 255, 1.0, null, UIColor(red = 1.0, green = 69.0 / 255, blue = 58.0 / 255, alpha = 1.0))

        val label: UIColor
            get() = UIColor(0.0, 0.0, 0.0, 1.0, 0.0, UIColor(white = 1.0, alpha = 1.0))

        val secondaryLabel: UIColor
            get() = UIColor(60.0 / 255, 60.0 / 255, 67.0 / 255, 0.6, null, UIColor(red = 235.0 / 255, green = 235.0 / 255, blue = 245.0 / 255, alpha = 0.6))

        val systemBackground: UIColor
            get() = UIColor(1.0, 1.0, 1.0, 1.0, 1.0, UIColor(white = 0.0, alpha = 1.0))

        val separator: UIColor
            get() = UIColor(60.0 / 255, 60.0 / 255, 67.0 / 255, 0.29, null, UIColor(red = 84.0 / 255, green = 84.0 / 255, blue = 88.0 / 255, alpha = 0.6))

        private fun loadNamed(name: String): UIColor? {
            val folder = AssetCatalog.folder(name, "colorset") ?: return null
            val colors = AssetCatalog.contents(folder)?.optJSONArray("colors") ?: return null
            var light: UIColor? = null
            var dark: UIColor? = null
            for (index in 0 until colors.length()) {
                val entry = colors.optJSONObject(index) ?: continue
                val color = parse(entry.optJSONObject("color")) ?: continue
                if (isDark(entry)) {
                    dark = color
                    continue
                }
                if (light == null || !entry.has("appearances")) {
                    light = color
                }
            }
            val base = light ?: return dark
            return UIColor(base.red, base.green, base.blue, base.alphaValue, base.whiteValue, dark)
        }

        private fun isDark(entry: JSONObject): Boolean {
            val appearances = entry.optJSONArray("appearances") ?: return false
            for (index in 0 until appearances.length()) {
                val appearance = appearances.optJSONObject(index) ?: continue
                if (appearance.optString("appearance") == "luminosity" && appearance.optString("value") == "dark") {
                    return true
                }
            }
            return false
        }

        private fun parse(color: JSONObject?): UIColor? {
            val components = color?.optJSONObject("components") ?: return null
            val alpha = component(components.optString("alpha", "1"))
            if (components.has("white")) {
                return UIColor(white = component(components.optString("white")), alpha = alpha)
            }
            return UIColor(
                red = component(components.optString("red")),
                green = component(components.optString("green")),
                blue = component(components.optString("blue")),
                alpha = alpha
            )
        }

        // Xcode writes a component as a float ("0.420"), a hex byte ("0x6B") or a decimal byte ("107").
        private fun component(text: String): Double {
            val value = text.trim()
            if (value.startsWith("0x") || value.startsWith("0X")) {
                return (value.substring(2).toIntOrNull(16) ?: 0) / 255.0
            }
            if (value.contains('.')) {
                return value.toDoubleOrNull() ?: 0.0
            }
            val number = value.toIntOrNull() ?: return 0.0
            return if (number <= 1 && value == "1") 1.0 else number / 255.0
        }
    }
}
