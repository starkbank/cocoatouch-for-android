package UIKit

import Foundation.*
import UIKit.android.FontRegistry
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build


// A font: a typeface and a size in points (dp; text does not follow the system font scale). For
// the authors of text views: `typeface`, and `pointSize * UIScreen.main.scale` pixels.
open class UIFont internal constructor(
    val fontName: String,
    val familyName: String,
    val pointSize: CGFloat,
    internal val typefaceProvider: () -> Typeface,
    internal val weight: Weight
) {

    val typeface: Typeface by lazy { typefaceProvider() }

    open fun withSize(fontSize: CGFloat): UIFont {
        return UIFont(fontName, familyName, fontSize, typefaceProvider, weight)
    }

    private val metrics: Paint.FontMetrics by lazy {
        val paint = Paint()
        paint.typeface = typeface
        paint.textSize = pointSize.toFloat()
        paint.fontMetrics
    }

    val ascender: CGFloat
        get() {
            return -metrics.ascent.toDouble()
        }

    val descender: CGFloat
        get() {
            return -metrics.descent.toDouble()
        }

    val leading: CGFloat
        get() {
            return metrics.leading.toDouble()
        }

    val lineHeight: CGFloat
        get() {
            return ascender - descender + leading
        }

    val capHeight: CGFloat
        get() {
            return pointSize * 0.7
        }

    val xHeight: CGFloat
        get() {
            return pointSize * 0.5
        }

    override fun equals(other: Any?): Boolean {
        return other is UIFont && other.fontName == fontName && other.pointSize == pointSize
    }

    override fun hashCode(): Int {
        return fontName.hashCode() * 31 + pointSize.hashCode()
    }

    override fun toString(): String {
        return "UIFont(name: ${fontName}, size: ${pointSize})"
    }

    // A struct of Swift with a CGFloat raw value.
    class Weight(val rawValue: CGFloat) {

        // The CSS / Android weight (100...900) closest to this one.
        internal val androidWeight: Int
            get() {
                return when {
                    rawValue <= -0.7 -> 100
                    rawValue <= -0.5 -> 200
                    rawValue <= -0.2 -> 300
                    rawValue < 0.2 -> 400
                    rawValue < 0.28 -> 500
                    rawValue < 0.35 -> 600
                    rawValue < 0.5 -> 700
                    rawValue < 0.6 -> 800
                    else -> 900
                }
            }

        override fun equals(other: Any?): Boolean {
            return other is Weight && other.rawValue == rawValue
        }

        override fun hashCode(): Int {
            return rawValue.hashCode()
        }

        companion object {
            val ultraLight = Weight(-0.8)
            val thin = Weight(-0.6)
            val light = Weight(-0.4)
            val regular = Weight(0.0)
            val medium = Weight(0.23)
            val semibold = Weight(0.3)
            val bold = Weight(0.4)
            val heavy = Weight(0.56)
            val black = Weight(0.62)
        }
    }

    companion object {

        // UIFont(name:size:): a font of the bundle's Fonts/ by PostScript or full name, or null.
        operator fun invoke(name: String, size: CGFloat): UIFont? {
            val entry = FontRegistry.entry(name) ?: return null
            return UIFont(entry.postScriptName, entry.familyName, size, { FontRegistry.typeface(entry) ?: Typeface.DEFAULT }, Weight.regular)
        }

        fun systemFont(ofSize: CGFloat): UIFont {
            return systemFont(ofSize = ofSize, weight = Weight.regular)
        }

        fun systemFont(ofSize: CGFloat, weight: Weight): UIFont {
            return UIFont(systemName(weight), ".AppleSystemUIFont", ofSize, { systemTypeface(weight) }, weight)
        }

        fun boldSystemFont(ofSize: CGFloat): UIFont {
            return systemFont(ofSize = ofSize, weight = Weight.bold)
        }

        fun monospacedDigitSystemFont(ofSize: CGFloat, weight: Weight): UIFont {
            return systemFont(ofSize = ofSize, weight = weight)
        }

        val systemFontSize: CGFloat
            get() {
                return 17.0
            }

        private fun systemName(weight: Weight): String {
            val suffix = when (weight.androidWeight) {
                100, 200 -> "Thin"
                300 -> "Light"
                500 -> "Medium"
                600 -> "Semibold"
                700 -> "Bold"
                800, 900 -> "Heavy"
                else -> "Regular"
            }
            return ".SFUI-${suffix}"
        }

        private fun systemTypeface(weight: Weight): Typeface {
            if (Build.VERSION.SDK_INT >= 28) {
                return Typeface.create(Typeface.DEFAULT, weight.androidWeight, false)
            }
            return Typeface.create(if (weight.androidWeight >= 600) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        }
    }
}
