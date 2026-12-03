package UIKit

import Foundation.*


// The part of a text view's layout the app tunes: the padding at each end of a line.
open class NSTextContainer internal constructor(private val changed: () -> Unit) {

    open var lineFragmentPadding: CGFloat = 5.0
        set(value) {
            field = value
            changed()
        }

    open var maximumNumberOfLines: Int = 0
        set(value) {
            field = value
            changed()
        }

    open var lineBreakMode: NSLineBreakMode = NSLineBreakMode.byWordWrapping
        set(value) {
            field = value
            changed()
        }
}
