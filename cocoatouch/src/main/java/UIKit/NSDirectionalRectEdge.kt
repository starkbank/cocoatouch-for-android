package UIKit

import Foundation.*


// Leading is left: the app is laid out left to right.
class NSDirectionalRectEdge(rawValue: Int) : OptionSet<NSDirectionalRectEdge>(rawValue) {

    constructor(vararg members: NSDirectionalRectEdge) : this(members.fold(0) { bits, member -> bits or member.rawValue })

    override fun make(rawValue: Int): NSDirectionalRectEdge {
        return NSDirectionalRectEdge(rawValue)
    }

    companion object {

        val top: NSDirectionalRectEdge
            get() = NSDirectionalRectEdge(1 shl 0)

        val leading: NSDirectionalRectEdge
            get() = NSDirectionalRectEdge(1 shl 1)

        val bottom: NSDirectionalRectEdge
            get() = NSDirectionalRectEdge(1 shl 2)

        val trailing: NSDirectionalRectEdge
            get() = NSDirectionalRectEdge(1 shl 3)

        val all: NSDirectionalRectEdge
            get() = NSDirectionalRectEdge(0x0F)
    }
}
