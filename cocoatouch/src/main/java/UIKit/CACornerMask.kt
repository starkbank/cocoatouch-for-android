package UIKit

import Foundation.*
import UIKit.android.combinedRawValue


// Which corners cornerRadius rounds.
class CACornerMask(rawValue: Int) : OptionSet<CACornerMask>(rawValue) {

    constructor(vararg members: CACornerMask) : this(combinedRawValue(members))

    override fun make(rawValue: Int): CACornerMask {
        return CACornerMask(rawValue)
    }

    companion object {

        val layerMinXMinYCorner: CACornerMask
            get() = CACornerMask(1)

        val layerMaxXMinYCorner: CACornerMask
            get() = CACornerMask(2)

        val layerMinXMaxYCorner: CACornerMask
            get() = CACornerMask(4)

        val layerMaxXMaxYCorner: CACornerMask
            get() = CACornerMask(8)
    }
}
