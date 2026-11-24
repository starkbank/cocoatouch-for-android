package UIKit

import Foundation.*
import UIKit.android.combinedRawValue


// What an element is to VoiceOver; the widget maps it to TalkBack's role and states.
class UIAccessibilityTraits(rawValue: Int) : OptionSet<UIAccessibilityTraits>(rawValue) {

    constructor(vararg members: UIAccessibilityTraits) : this(combinedRawValue(members))

    override fun make(rawValue: Int): UIAccessibilityTraits {
        return UIAccessibilityTraits(rawValue)
    }

    companion object {

        val none: UIAccessibilityTraits
            get() = UIAccessibilityTraits(0)

        val button: UIAccessibilityTraits
            get() = UIAccessibilityTraits(1 shl 0)

        val link: UIAccessibilityTraits
            get() = UIAccessibilityTraits(1 shl 1)

        val image: UIAccessibilityTraits
            get() = UIAccessibilityTraits(1 shl 2)

        val selected: UIAccessibilityTraits
            get() = UIAccessibilityTraits(1 shl 3)

        val staticText: UIAccessibilityTraits
            get() = UIAccessibilityTraits(1 shl 6)

        val notEnabled: UIAccessibilityTraits
            get() = UIAccessibilityTraits(1 shl 8)

        val updatesFrequently: UIAccessibilityTraits
            get() = UIAccessibilityTraits(1 shl 10)

        val adjustable: UIAccessibilityTraits
            get() = UIAccessibilityTraits(1 shl 12)

        val header: UIAccessibilityTraits
            get() = UIAccessibilityTraits(1 shl 16)
    }
}
