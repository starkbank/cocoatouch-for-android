package UIKit

import Foundation.*
import UIKit.android.TextRendering
import UIKit.android.UILabelTextView
import UIKit.android.makeSize
import UIKit.autolayout.LayoutContentHooks
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min


// UIKit's label over an Android view that draws one StaticLayout. As on iOS the text is centred
// vertically in the bounds, truncated to the lines that fit, and its natural size is
// intrinsicContentSize; a label of several lines tells Auto Layout its height for the width the
// engine solved (LayoutContentHooks), as preferredMaxLayoutWidth does on iOS.
//
// `font` and `textColor` are Swift's `UIFont!` / `UIColor!`: non-null here; assigning an optional
// (`UIFont(name:size:)`) is written with `!!`.
open class UILabel : UIView, LayoutContentHooks {

    private var plainText: String? = null
    private var attributedStorage: NSAttributedString? = null
    private var cachedLayout: StaticLayout? = null
    private var cachedWidth = -1
    private var cachedHeight = -1
    // Sizes already measured, by width and line limit: Auto Layout asks the same ones repeatedly.
    private val measured = HashMap<Pair<Double, Int>, CGSize>()
    private var measuredGeneration = TextRendering.generation

    // What was measured before the system's font size changed is dropped, in a window or not.
    private fun dropStaleMeasurements() {
        if (measuredGeneration == TextRendering.generation) {
            return
        }
        measuredGeneration = TextRendering.generation
        cachedLayout = null
        measured.clear()
    }
    private var accessibilityElementStorage: Boolean? = null
    private var accessibilityTraitsStorage: UIAccessibilityTraits? = null
    private lateinit var textView: UILabelTextView

    constructor(frame: CGRect) : super(frame) {
        setUp()
    }

    constructor() : this(frame = CGRect.zero)

    constructor(coder: NSCoder) : super(coder) {
        setUp()
    }

    private fun setUp() {
        isUserInteractionEnabled = false
        textView = UILabelTextView(widget.context, this)
        widget.installNativeView(textView)
        widget.forwardsTouchesToNativeView = false
        widget.accessibilityDidChange()
    }

    //
    // Content
    //
    open var text: String?
        get() {
            return attributedStorage?.string ?: plainText
        }
        set(value) {
            plainText = value
            attributedStorage = null
            contentDidChange()
        }

    // What was set, with the label's font and colour wherever it says none, as UIKit returns it.
    open var attributedText: NSAttributedString?
        get() {
            val stored = attributedStorage
            if (stored != null) {
                return filled(stored)
            }
            val plain = plainText ?: return null
            return NSAttributedString(string = plain, attributes = mapOf(
                NSAttributedString.Key.font to font,
                NSAttributedString.Key.foregroundColor to textColor
            ))
        }
        set(value) {
            attributedStorage = value?.let { NSAttributedString(attributedString = it) }
            plainText = value?.string
            contentDidChange()
        }

    open var font: UIFont = UIFont.systemFont(ofSize = 17.0)
        set(value) {
            field = value
            contentDidChange()
        }

    open var textColor: UIColor = UIColor.label
        set(value) {
            field = value
            appearanceDidChange()
        }

    open var highlightedTextColor: UIColor? = null
        set(value) {
            field = value
            appearanceDidChange()
        }

    open var textAlignment: NSTextAlignment = NSTextAlignment.natural
        set(value) {
            field = value
            appearanceDidChange()
        }

    open var numberOfLines: Int = 1
        set(value) {
            field = value
            contentDidChange()
        }

    open var lineBreakMode: NSLineBreakMode = NSLineBreakMode.byTruncatingTail
        set(value) {
            field = value
            contentDidChange()
        }

    open var adjustsFontSizeToFitWidth: Boolean = false
        set(value) {
            field = value
            appearanceDidChange()
        }

    open var minimumScaleFactor: CGFloat = 0.0
        set(value) {
            field = value
            appearanceDidChange()
        }

    open var baselineAdjustment: UIBaselineAdjustment = UIBaselineAdjustment.alignBaselines

    open var allowsDefaultTighteningForTruncation: Boolean = false

    // The width a label of several lines wraps at when nothing constrains it.
    open var preferredMaxLayoutWidth: CGFloat = 0.0
        set(value) {
            field = value
            invalidateIntrinsicContentSize()
        }

    open var isEnabled: Boolean = true
        set(value) {
            field = value
            appearanceDidChange()
        }

    open var isHighlighted: Boolean = false
        set(value) {
            field = value
            appearanceDidChange()
        }

    //
    // Size
    //
    override val intrinsicContentSize: CGSize
        get() {
            if (isTextEmpty()) {
                return makeSize(0.0, 0.0)
            }
            val width = if (numberOfLines != 1 && preferredMaxLayoutWidth > 0) preferredMaxLayoutWidth else Double.POSITIVE_INFINITY
            return measure(width, maxLines = numberOfLines)
        }

    override fun sizeThatFits(size: CGSize): CGSize {
        if (isTextEmpty()) {
            return makeSize(0.0, 0.0)
        }
        val width = if (size.width <= 0) Double.POSITIVE_INFINITY else size.width
        return measure(width, maxLines = numberOfLines)
    }

    // The engine's two-pass hook: a label of one line keeps its intrinsic height.
    override fun intrinsicHeight(forWidth: CGFloat): CGFloat? {
        if (numberOfLines == 1 || isTextEmpty() || forWidth <= 0) {
            return null
        }
        return measure(forWidth, maxLines = numberOfLines).height
    }

    override fun baselineOffset(): CGFloat? {
        if (isTextEmpty()) {
            return TextRendering.ascender(font)
        }
        val textHeight = measure(if (bounds.width > 0) bounds.width else Double.POSITIVE_INFINITY, maxLines = numberOfLines).height
        val top = max(0.0, (bounds.height - textHeight) / 2)
        return top + TextRendering.ascender(font)
    }

    //
    // Accessibility: a label speaks its text, as a static text, unless told otherwise
    //
    override var isAccessibilityElement: Boolean
        get() {
            return accessibilityElementStorage ?: true
        }
        set(value) {
            accessibilityElementStorage = value
            super.isAccessibilityElement = value
        }

    override var accessibilityLabel: String?
        get() {
            return super.accessibilityLabel ?: text
        }
        set(value) {
            super.accessibilityLabel = value
        }

    override var accessibilityTraits: UIAccessibilityTraits
        get() {
            return (accessibilityTraitsStorage ?: defaultAccessibilityTraits()).bound { accessibilityTraits = it }
        }
        set(value) {
            accessibilityTraitsStorage = value.copy()
            super.accessibilityTraits = value
        }

    private fun defaultAccessibilityTraits(): UIAccessibilityTraits {
        if (!isEnabled) {
            return UIAccessibilityTraits(UIAccessibilityTraits.staticText, UIAccessibilityTraits.notEnabled)
        }
        return UIAccessibilityTraits.staticText
    }

    override fun traitCollectionDidChange(previousTraitCollection: UITraitCollection?) {
        super.traitCollectionDidChange(previousTraitCollection)
        appearanceDidChange()
    }

    override fun textMetricsDidChange() {
        appearanceDidChange()
        super.textMetricsDidChange()
    }

    //
    // Drawing, called by the native view
    //
    internal fun drawingLayout(widthPixels: Int, heightPixels: Int): StaticLayout? {
        if (isTextEmpty() || widthPixels <= 0) {
            return null
        }
        dropStaleMeasurements()
        val cached = cachedLayout
        if (cached != null && cachedWidth == widthPixels && cachedHeight == heightPixels) {
            return cached
        }
        val scale = TextRendering.scale
        val width = widthPixels / scale
        val height = heightPixels / scale
        var layout = fittedLayout(font, width, height)
        if (adjustsFontSizeToFitWidth && overflows(layout, width, height)) {
            layout = shrunkLayout(width, height)
        }
        cachedLayout = layout
        cachedWidth = widthPixels
        cachedHeight = heightPixels
        return layout
    }

    // The text's colour now: the highlighted colour while highlighted, faded while disabled.
    internal fun drawingColor(): UIColor {
        val highlighted = highlightedTextColor
        if (isHighlighted && highlighted != null) {
            return highlighted
        }
        if (!isEnabled) {
            return textColor.withAlphaComponent((textColor.rgba?.alpha ?: 1.0) * 0.44)
        }
        return textColor
    }

    //
    // Privates
    //
    private fun isTextEmpty(): Boolean {
        return (text ?: "").isEmpty()
    }

    private fun contentDidChange() {
        cachedLayout = null
        measured.clear()
        invalidateIntrinsicContentSize()
        textView.invalidate()
        widget.accessibilityDidChange()
    }

    private fun appearanceDidChange() {
        cachedLayout = null
        measured.clear()
        textView.invalidate()
    }

    private fun filled(stored: NSAttributedString): NSAttributedString {
        val result = NSMutableAttributedString(attributedString = stored)
        val whole = NSRange(location = 0, length = result.length)
        result.enumerateAttribute(NSAttributedString.Key.font, `in` = whole) { value, range, _ ->
            if (value == null) {
                result.addAttribute(NSAttributedString.Key.font, value = font, range = range)
            }
        }
        result.enumerateAttribute(NSAttributedString.Key.foregroundColor, `in` = whole) { value, range, _ ->
            if (value == null) {
                result.addAttribute(NSAttributedString.Key.foregroundColor, value = textColor, range = range)
            }
        }
        return result
    }

    private fun content(): CharSequence {
        val stored = attributedStorage ?: return plainText ?: ""
        return TextRendering.spanned(stored)
    }

    private fun paint(font: UIFont): TextPaint {
        return TextRendering.paint(font, drawingColor())
    }

    private fun layout(font: UIFont, width: Double, maxLines: Int): StaticLayout {
        return TextRendering.layout(content(), paint(font), width, maxLines, textAlignment, lineBreakMode)
    }

    private fun measure(width: Double, maxLines: Int): CGSize {
        dropStaleMeasurements()
        val key = Pair(width, maxLines)
        val size = measured.getOrPut(key) { TextRendering.size(layout(font, width, maxLines)) }
        return size.copy()
    }

    // Laid out in width with as many lines as fit in height (at least one), the last truncated.
    private fun fittedLayout(font: UIFont, width: Double, height: Double): StaticLayout {
        val full = layout(font, width, numberOfLines)
        if (full.height <= ceil(height * TextRendering.scale) + 1 || full.lineCount <= 1) {
            return full
        }
        var lines = 0
        while (lines < full.lineCount && full.getLineBottom(lines) <= ceil(height * TextRendering.scale) + 1) {
            lines += 1
        }
        return layout(font, width, max(1, lines))
    }

    private fun overflows(layout: StaticLayout, width: Double, height: Double): Boolean {
        val scale = TextRendering.scale
        if (layout.lineCount > 0 && layout.getEllipsisCount(layout.lineCount - 1) > 0) {
            return true
        }
        var widest = 0f
        for (line in 0 until layout.lineCount) {
            widest = max(widest, layout.getLineWidth(line))
        }
        return widest > width * scale + 1 || layout.height > height * scale + 1
    }

    // The font made smaller, down to minimumScaleFactor, until the text fits as UIKit shrinks it.
    private fun shrunkLayout(width: Double, height: Double): StaticLayout {
        val smallest = if (minimumScaleFactor > 0) minimumScaleFactor else 0.5
        if (numberOfLines == 1) {
            val natural = layout(font, Double.POSITIVE_INFINITY, 1)
            val naturalWidth = TextRendering.size(natural).width
            var factor = max(smallest, min(1.0, width / max(naturalWidth, 0.001)))
            var result = layout(font.shrunk(to = font.pointSize * factor), width, 1)
            // Glyphs are whole pixels wide, so a text is not exactly as many times narrower as its font.
            while (factor > smallest && overflows(result, width, Double.POSITIVE_INFINITY)) {
                factor = max(smallest, factor - 0.02)
                result = layout(font.shrunk(to = font.pointSize * factor), width, 1)
            }
            return result
        }
        var factor = 1.0
        var result = fittedLayout(font, width, height)
        while (factor > smallest && overflows(result, width, height)) {
            factor = max(smallest, factor - 0.05)
            result = fittedLayout(font.shrunk(to = font.pointSize * factor), width, height)
        }
        return result
    }
}


enum class UIBaselineAdjustment(val rawValue: Int) {
    alignBaselines(0),
    alignCenters(1),
    none(2)
}
