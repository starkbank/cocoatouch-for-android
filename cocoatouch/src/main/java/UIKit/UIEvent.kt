package UIKit

import Foundation.*


class UIEvent internal constructor(
    touches: Set<UITouch>,
    timestamp: TimeInterval
) {

    var allTouches: Set<UITouch>? = touches
        internal set

    var timestamp: TimeInterval = timestamp
        internal set

    val type: EventType
        get() {
            return EventType.touches
        }

    fun touches(`for`: UIView): Set<UITouch>? {
        return allTouches?.filter { it.view === `for` }?.toSet()
    }

    enum class EventType {
        touches,
        motion,
        remoteControl,
        presses
    }
}
