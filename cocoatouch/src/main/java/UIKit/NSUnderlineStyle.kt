package UIKit

import Foundation.*


// The value of NSAttributedString.Key.underlineStyle / strikethroughStyle. In an NSAttributedString
// dictionary Swift often passes `NSUnderlineStyle.single.rawValue` (an Int): both forms are read.
class NSUnderlineStyle(rawValue: Int) : OptionSet<NSUnderlineStyle>(rawValue) {

    constructor(vararg members: NSUnderlineStyle) : this(members.fold(0) { bits, member -> bits or member.rawValue })

    override fun make(rawValue: Int): NSUnderlineStyle {
        return NSUnderlineStyle(rawValue)
    }

    companion object {

        val single: NSUnderlineStyle
            get() = NSUnderlineStyle(0x01)

        val thick: NSUnderlineStyle
            get() = NSUnderlineStyle(0x02)

        val double: NSUnderlineStyle
            get() = NSUnderlineStyle(0x09)
    }
}
