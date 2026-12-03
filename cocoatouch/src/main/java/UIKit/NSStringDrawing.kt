package UIKit

import Foundation.*
import UIKit.android.TextRendering
import UIKit.android.makeRect
import UIKit.android.makeSize


// UIKit's NSString drawing additions: text measured with Android's text layout and the given font
// (the system font of 12 points when none is given, as UIKit's).

// `NSString(text).size(withAttributes = mapOf(NSAttributedString.Key.font to font))`: one line.
fun NSString.size(withAttributes: Map<NSAttributedString.Key, Any?>?): CGSize {
    if (string.isEmpty()) {
        return makeSize(0.0, 0.0)
    }
    // Whole pixels, rounded up: what a label showing the text takes.
    return TextRendering.size(measured(this, withAttributes, width = Double.POSITIVE_INFINITY, maxLines = 0))
}

fun NSString.boundingRect(
    with: CGSize,
    options: NSStringDrawingOptions = NSStringDrawingOptions(),
    attributes: Map<NSAttributedString.Key, Any?>?,
    context: NSStringDrawingContext?
): CGRect {
    if (string.isEmpty()) {
        return makeRect(0.0, 0.0, 0.0, 0.0)
    }
    // Without usesLineFragmentOrigin the text is one line, as UIKit's.
    val multiline = options.contains(NSStringDrawingOptions.usesLineFragmentOrigin)
    val width = if (multiline) with.width else Double.POSITIVE_INFINITY
    val layout = measured(this, attributes, width = if (width <= 0) Double.POSITIVE_INFINITY else width, maxLines = if (multiline) 0 else 1)
    val size = TextRendering.size(layout)
    return makeRect(0.0, 0.0, size.width, if (multiline && with.height > 0) minOf(size.height, with.height) else size.height)
}

// `"text".draw(at: point, withAttributes: attributes)`: one line, in the current context, in points.
fun String.draw(at: CGPoint, withAttributes: Map<NSAttributedString.Key, Any?>?) {
    val context = CGContext.current ?: return
    if (isEmpty()) {
        return
    }
    val layout = measured(NSString(this), withAttributes, width = Double.POSITIVE_INFINITY, maxLines = 1)
    // The layout is in pixels (font points times the screen scale); the context is in points.
    val canvas = context.canvas
    canvas.save()
    canvas.translate(at.x.toFloat(), at.y.toFloat())
    canvas.scale((1.0 / UIScreen.main.scale).toFloat(), (1.0 / UIScreen.main.scale).toFloat())
    layout.draw(canvas)
    canvas.restore()
}

fun NSAttributedString.size(): CGSize {
    if (length == 0) {
        return makeSize(0.0, 0.0)
    }
    return TextRendering.size(TextRendering.layout(
        TextRendering.spanned(this),
        TextRendering.paint(defaultMeasuringFont(), null),
        width = Double.POSITIVE_INFINITY,
        maxLines = 0,
        alignment = NSTextAlignment.left,
        lineBreakMode = NSLineBreakMode.byWordWrapping
    ))
}

fun NSAttributedString.boundingRect(
    with: CGSize,
    options: NSStringDrawingOptions = NSStringDrawingOptions(),
    context: NSStringDrawingContext?
): CGRect {
    if (length == 0) {
        return makeRect(0.0, 0.0, 0.0, 0.0)
    }
    val multiline = options.contains(NSStringDrawingOptions.usesLineFragmentOrigin)
    val width = if (multiline && with.width > 0) with.width else Double.POSITIVE_INFINITY
    val layout = TextRendering.layout(
        TextRendering.spanned(this),
        TextRendering.paint(defaultMeasuringFont(), null),
        width = width,
        maxLines = if (multiline) 0 else 1,
        alignment = NSTextAlignment.left,
        lineBreakMode = NSLineBreakMode.byWordWrapping
    )
    val size = TextRendering.size(layout)
    return makeRect(0.0, 0.0, size.width, size.height)
}


class NSStringDrawingOptions(rawValue: Int) : OptionSet<NSStringDrawingOptions>(rawValue) {

    constructor(vararg members: NSStringDrawingOptions) : this(members.fold(0) { bits, member -> bits or member.rawValue })

    override fun make(rawValue: Int): NSStringDrawingOptions {
        return NSStringDrawingOptions(rawValue)
    }

    companion object {

        val usesLineFragmentOrigin: NSStringDrawingOptions
            get() = NSStringDrawingOptions(1 shl 0)

        val usesFontLeading: NSStringDrawingOptions
            get() = NSStringDrawingOptions(1 shl 1)

        val usesDeviceMetrics: NSStringDrawingOptions
            get() = NSStringDrawingOptions(1 shl 3)

        val truncatesLastVisibleLine: NSStringDrawingOptions
            get() = NSStringDrawingOptions(1 shl 5)
    }
}


open class NSStringDrawingContext {

    var minimumScaleFactor: CGFloat = 0.0

    var actualScaleFactor: CGFloat = 1.0
        internal set
}


private fun defaultMeasuringFont(): UIFont {
    return UIFont.systemFont(ofSize = 12.0)
}

private fun measured(text: NSString, attributes: Map<NSAttributedString.Key, Any?>?, width: Double, maxLines: Int): android.text.StaticLayout {
    val attributed = NSAttributedString(string = text.string, attributes = attributes)
    val font = attributes?.get(NSAttributedString.Key.font) as? UIFont ?: defaultMeasuringFont()
    return TextRendering.layout(
        TextRendering.spanned(attributed),
        TextRendering.paint(font, null),
        width = width,
        maxLines = maxLines,
        alignment = NSTextAlignment.left,
        lineBreakMode = NSLineBreakMode.byWordWrapping
    )
}
