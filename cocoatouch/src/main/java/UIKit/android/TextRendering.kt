package UIKit.android

import Foundation.*
import UIKit.NSAttributedString
import UIKit.NSLineBreakMode
import UIKit.NSTextAlignment
import UIKit.NSUnderlineStyle
import UIKit.UIColor
import UIKit.UIFont
import UIKit.UIScreen
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.MetricAffectingSpan
import android.text.style.StrikethroughSpan
import android.text.style.UnderlineSpan
import android.util.TypedValue
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt


// Text as UIKit draws it, with Android's text layout: one place that turns a UIFont and a UIColor
// into a paint, an NSAttributedString into spans, and lays text out and measures it in points.
// Metrics are the font's own: no font padding, each line as tall as the font's ascent to descent.
//
// A font's size is in sp, everything else in dp: text follows the system's font size, measured,
// drawn and typed at the same size (textPixels), and takes more points than its point size says.
internal object TextRendering {

    val scale: Double
        get() {
            return UIScreen.main.scale
        }

    // The application meta-data UIFontScaleAllowed (the Activity reads it): false keeps text in dp.
    var followsFontScale = true

    // Only when the person changed the system's font size: at the default one, text is its point
    // size in dp, to the last bit what it was before text followed the font size.
    private val isTextScaled: Boolean
        get() {
            return followsFontScale && AndroidRuntime.isConfigured && AndroidRuntime.context.resources.configuration.fontScale != 1f
        }

    // A font size in points as pixels, by Android's own sp conversion: the system's font size, on
    // its non-linear curve from Android 14 (large text grows less than small text).
    fun textPixels(pointSize: Double): Float {
        if (!isTextScaled) {
            return (pointSize * scale).toFloat()
        }
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, pointSize.toFloat(), AndroidRuntime.context.resources.displayMetrics)
    }

    // A font's size in pixels. One shrunk to fit is as many times smaller as its points say.
    fun textPixels(font: UIFont): Float {
        if (font.scaleSize == font.pointSize) {
            return textPixels(font.pointSize)
        }
        return (font.pointSize * scale * textScale(font.scaleSize)).toFloat()
    }

    // Counts the changes of what text is measured with (the system's font size, the display size):
    // a measurement kept from an earlier count is stale.
    var generation = 0

    // Runs block with text in dp whatever the system's font size: a page of a document is the same
    // on every phone. What is measured inside is not kept outside, nor the other way.
    fun <T> withoutFontScale(block: () -> T): T {
        if (!isTextScaled) {
            return block()
        }
        followsFontScale = false
        generation += 1
        try {
            return block()
        } finally {
            followsFontScale = true
            generation += 1
        }
    }

    // How many times its point size a font is drawn at: 1 at the system's default font size.
    fun textScale(pointSize: Double): Double {
        if (pointSize <= 0 || !isTextScaled) {
            return 1.0
        }
        return textPixels(pointSize) / (pointSize * scale)
    }

    fun typeface(font: UIFont): Typeface {
        return font.typeface
    }

    fun argb(color: UIColor?): Int {
        return color?.cgColor?.argb() ?: 0
    }

    fun paint(font: UIFont, color: UIColor?): TextPaint {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        apply(font, paint)
        paint.color = argb(color)
        return paint
    }

    fun apply(font: UIFont, paint: Paint) {
        paint.typeface = typeface(font)
        paint.textSize = textPixels(font)
    }

    // The text with its attributes as spans; what an attribute does not say comes from the paint.
    fun spanned(text: NSAttributedString): CharSequence {
        val result = SpannableString(text.string)
        var start = 0
        for (run in text.runs) {
            val end = start + run.length
            for ((key, value) in run.attributes) {
                val span = span(key, value) ?: continue
                result.setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            start = end
        }
        return result
    }

    private fun span(key: NSAttributedString.Key, value: Any): Any? {
        return when (key) {
            NSAttributedString.Key.font -> (value as? UIFont)?.let { FontSpan(it) }
            NSAttributedString.Key.foregroundColor -> (value as? UIColor)?.let { ForegroundColorSpan(argb(it)) }
            NSAttributedString.Key.backgroundColor -> (value as? UIColor)?.let { BackgroundColorSpan(argb(it)) }
            NSAttributedString.Key.underlineStyle -> if (lineStyle(value) != 0) UnderlineSpan() else null
            NSAttributedString.Key.strikethroughStyle -> if (lineStyle(value) != 0) StrikethroughSpan() else null
            NSAttributedString.Key.kern -> (value as? Number)?.let { KernSpan(it.toDouble()) }
            NSAttributedString.Key.baselineOffset -> (value as? Number)?.let { BaselineSpan(it.toDouble()) }
            else -> null
        }
    }

    private fun lineStyle(value: Any): Int {
        if (value is NSUnderlineStyle) {
            return value.rawValue
        }
        return (value as? Number)?.toInt() ?: 0
    }

    // A text laid out at most width points wide (unconstrained when width is infinite or huge).
    // maxLines 0 is no limit. Truncation and clipping are UIKit's line break modes.
    fun layout(
        text: CharSequence,
        paint: TextPaint,
        width: Double,
        maxLines: Int,
        alignment: NSTextAlignment,
        lineBreakMode: NSLineBreakMode
    ): StaticLayout {
        val natural = ceil(Layout.getDesiredWidth(text, paint).toDouble()).toInt()
        // Rounded, not truncated: a label at its own size is ceil(px) / scale points wide, which
        // times scale is a hair under the pixel count, and truncating would ellipsize its last letters.
        // Within a pixel of the text's own width counts as room for it: a frame snapped to the pixel
        // grid (a centred label's edges each rounded) may lose that pixel, and UIKit does not truncate
        // a label for it.
        val rounded = if (width.isInfinite() || width >= 1e7) natural else max(0, (width * scale).roundToInt())
        val limit = if (rounded >= natural - 1) max(rounded, natural) else rounded
        // A clipped line never wraps, but is still aligned in the room it has (a centred initial).
        val layoutWidth = max(1, if (lineBreakMode == NSLineBreakMode.byClipping && maxLines == 1) max(natural, limit) else limit)
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, layoutWidth)
            .setIncludePad(false)
            .setAlignment(alignmentOf(alignment))
            .setLineSpacing(0f, 1f)
            .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
        if (maxLines > 0) {
            builder.setMaxLines(maxLines)
            val ellipsis = ellipsisOf(lineBreakMode)
            if (ellipsis != null) {
                builder.setEllipsize(ellipsis)
                builder.setEllipsizedWidth(layoutWidth)
            }
        }
        return builder.build()
    }

    fun alignmentOf(alignment: NSTextAlignment): Layout.Alignment {
        return when (alignment) {
            NSTextAlignment.center -> Layout.Alignment.ALIGN_CENTER
            NSTextAlignment.right -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_NORMAL
        }
    }

    // Android ellipsizes the last line only: head and middle truncation hold for one line, as they
    // mostly do in UIKit too.
    private fun ellipsisOf(mode: NSLineBreakMode): TextUtils.TruncateAt? {
        return when (mode) {
            NSLineBreakMode.byTruncatingTail -> TextUtils.TruncateAt.END
            NSLineBreakMode.byTruncatingHead -> TextUtils.TruncateAt.START
            NSLineBreakMode.byTruncatingMiddle -> TextUtils.TruncateAt.MIDDLE
            else -> null
        }
    }

    // The size the laid out text takes, in points, rounded up as UIKit rounds text sizes.
    fun size(of: StaticLayout): CGSize {
        var width = 0f
        for (line in 0 until of.lineCount) {
            width = max(width, of.getLineWidth(line))
        }
        return makeSize(ceilPoints(width.toDouble()), ceilPoints(of.height.toDouble()))
    }

    // One line's height for font, in points: ascent to descent, no padding.
    fun lineHeight(font: UIFont): Double {
        val metrics = paint(font, null).fontMetrics
        return (metrics.descent - metrics.ascent) / scale
    }

    fun ascender(font: UIFont): Double {
        return -paint(font, null).fontMetrics.ascent / scale
    }

    // Pixels to points, up to the next pixel boundary: what UIKit's ceil of a text size gives.
    fun ceilPoints(pixels: Double): Double {
        return ceil(pixels) / scale
    }

    fun pixels(points: Double): Int {
        return (points * scale).roundToInt()
    }

    //
    // Spans
    //
    private class FontSpan(private val font: UIFont) : MetricAffectingSpan() {

        override fun updateDrawState(paint: TextPaint) {
            apply(font, paint)
        }

        override fun updateMeasureState(paint: TextPaint) {
            apply(font, paint)
        }
    }

    // Kern is in points; Android's letter spacing is in ems.
    private class KernSpan(private val kern: Double) : MetricAffectingSpan() {

        override fun updateDrawState(paint: TextPaint) {
            update(paint)
        }

        override fun updateMeasureState(paint: TextPaint) {
            update(paint)
        }

        private fun update(paint: TextPaint) {
            if (paint.textSize <= 0f) {
                return
            }
            paint.letterSpacing = (kern * scale / paint.textSize).toFloat()
        }
    }

    // A positive offset raises the text, as UIKit's.
    private class BaselineSpan(private val offset: Double) : MetricAffectingSpan() {

        override fun updateDrawState(paint: TextPaint) {
            paint.baselineShift -= (offset * scale).roundToInt()
        }

        override fun updateMeasureState(paint: TextPaint) {
            paint.baselineShift -= (offset * scale).roundToInt()
        }
    }
}
