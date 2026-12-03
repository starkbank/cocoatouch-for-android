package UIKit

import UIKit.android.Haptics


open class UISelectionFeedbackGenerator {

    open fun prepare() {}

    open fun selectionChanged() {
        Haptics.play(Haptics.Strength.tick, 1.0)
    }
}
