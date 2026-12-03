package UIKit

import Foundation.*


// `attributes.uiKit.underlineStyle = NSUnderlineStyle.single`: the UIKit attributes of an
// AttributedString, an AttributeContainer or a run, read and written by name. Writing through it
// changes its owner (and what the owner was read from, as Swift's write-through does).
object AttributeScopes {

    class UIKitAttributes internal constructor(
        private val read: (NSAttributedString.Key) -> Any?,
        private val write: (NSAttributedString.Key, Any?) -> Unit
    ) {

        var font: UIFont?
            get() {
                return read(NSAttributedString.Key.font) as? UIFont
            }
            set(value) {
                write(NSAttributedString.Key.font, value)
            }

        var foregroundColor: UIColor?
            get() {
                return read(NSAttributedString.Key.foregroundColor) as? UIColor
            }
            set(value) {
                write(NSAttributedString.Key.foregroundColor, value)
            }

        var backgroundColor: UIColor?
            get() {
                return read(NSAttributedString.Key.backgroundColor) as? UIColor
            }
            set(value) {
                write(NSAttributedString.Key.backgroundColor, value)
            }

        var underlineStyle: NSUnderlineStyle?
            get() {
                return underline(read(NSAttributedString.Key.underlineStyle))
            }
            set(value) {
                write(NSAttributedString.Key.underlineStyle, value)
            }

        var strikethroughStyle: NSUnderlineStyle?
            get() {
                return underline(read(NSAttributedString.Key.strikethroughStyle))
            }
            set(value) {
                write(NSAttributedString.Key.strikethroughStyle, value)
            }

        var kern: CGFloat?
            get() {
                return (read(NSAttributedString.Key.kern) as? Number)?.toDouble()
            }
            set(value) {
                write(NSAttributedString.Key.kern, value)
            }

        var baselineOffset: CGFloat?
            get() {
                return (read(NSAttributedString.Key.baselineOffset) as? Number)?.toDouble()
            }
            set(value) {
                write(NSAttributedString.Key.baselineOffset, value)
            }

        private fun underline(value: Any?): NSUnderlineStyle? {
            if (value is NSUnderlineStyle) {
                return value
            }
            if (value is Number) {
                return NSUnderlineStyle(value.toInt())
            }
            return null
        }
    }
}
