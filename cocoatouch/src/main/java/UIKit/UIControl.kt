package UIKit

import Foundation.*
import UIKit.android.combinedRawValue


// Target-action and touch tracking. A subclass reacts to its state by overriding isEnabled,
// isSelected or isHighlighted and calling super, as on iOS; it reports value or editing changes
// with sendActions(for: .valueChanged / .editingChanged).
open class UIControl : UIView {

    private class Entry(val target: Any?, val action: Selector, val events: Event)

    private val entries = ArrayList<Entry>()

    constructor(frame: CGRect) : super(frame)

    constructor() : super()

    constructor(coder: NSCoder) : super(coder)

    open var isEnabled: Boolean = true
        set(value) {
            field = value
            // Only a control still highlighted is told: a subclass reacting to isHighlighted (an alpha it sets) is
            // left alone by disabling, as on iOS.
            if (!value && isHighlighted) {
                isHighlighted = false
            }
            widget.accessibilityDidChange()
            widget.invalidate()
        }

    open var isSelected: Boolean = false

    open var isHighlighted: Boolean = false

    open val state: State
        get() {
            var raw = 0
            if (isHighlighted) {
                raw = raw or State.highlighted.rawValue
            }
            if (!isEnabled) {
                raw = raw or State.disabled.rawValue
            }
            if (isSelected) {
                raw = raw or State.selected.rawValue
            }
            return State(raw)
        }

    var isTracking: Boolean = false
        private set

    var isTouchInside: Boolean = false
        private set

    open var contentHorizontalAlignment: ContentHorizontalAlignment = ContentHorizontalAlignment.center

    open var contentVerticalAlignment: ContentVerticalAlignment = ContentVerticalAlignment.center

    //
    // Target-action
    //
    open fun addTarget(target: Any?, action: Selector, `for`: Event) {
        if (entries.any { it.target === target && it.action == action && it.events == `for` }) {
            return
        }
        entries.add(Entry(target, action, `for`))
    }

    open fun removeTarget(target: Any?, action: Selector?, `for`: Event) {
        entries.removeAll {
            (target == null || it.target === target) && (action == null || it.action == action) && it.events.intersection(`for`).rawValue != 0
        }
    }

    open val allTargets: Set<Any>
        get() {
            return entries.mapNotNull { it.target }.toSet()
        }

    open val allControlEvents: Event
        get() {
            return Event(entries.fold(0) { raw, entry -> raw or entry.events.rawValue })
        }

    // The selectors' names, as Swift's [String]?.
    open fun actions(forTarget: Any?, forControlEvent: Event): List<String>? {
        val names = entries
            .filter { it.target === forTarget && it.events.intersection(forControlEvent).rawValue != 0 }
            .map { it.action.name }
        if (names.isEmpty()) {
            return null
        }
        return names
    }

    open fun sendActions(`for`: Event) {
        for (entry in entries.toList()) {
            if (entry.events.intersection(`for`).rawValue == 0) {
                continue
            }
            sendAction(entry.action, to = entry.target, `for` = null)
        }
    }

    // A null target is the first responder in the chain from this control that implements action.
    open fun sendAction(action: Selector, to: Any?, `for`: UIEvent?) {
        val target = to ?: responderImplementing(action) ?: return
        action.send(to = target, argument = this)
    }

    private fun responderImplementing(action: Selector): Any? {
        var responder: UIResponder? = this
        while (responder != null) {
            if (action.isImplemented(by = responder)) {
                return responder
            }
            responder = responder.next
        }
        return null
    }

    //
    // Tracking
    //
    open fun beginTracking(touch: UITouch, with: UIEvent?): Boolean {
        return true
    }

    open fun continueTracking(touch: UITouch, with: UIEvent?): Boolean {
        return true
    }

    open fun endTracking(touch: UITouch?, with: UIEvent?) {}

    open fun cancelTracking(with: UIEvent?) {}

    override fun touchesBegan(touches: Set<UITouch>, with: UIEvent?) {
        val touch = touches.firstOrNull()
        if (!isEnabled || touch == null) {
            return super.touchesBegan(touches, with = with)
        }
        isFollowingTouch = true
        isTouchInside = true
        isTracking = beginTracking(touch, with = with)
        isHighlighted = true
        sendActions(`for` = Event.touchDown)
    }

    override fun touchesMoved(touches: Set<UITouch>, with: UIEvent?) {
        val touch = touches.firstOrNull()
        if (!isEnabled || touch == null || !isHighlightedTracking()) {
            return super.touchesMoved(touches, with = with)
        }
        val inside = isNear(touch)
        val wasInside = isTouchInside
        isTouchInside = inside
        isHighlighted = inside
        if (isTracking) {
            isTracking = continueTracking(touch, with = with)
        }
        if (inside != wasInside) {
            sendActions(`for` = if (inside) Event.touchDragEnter else Event.touchDragExit)
        }
        sendActions(`for` = if (inside) Event.touchDragInside else Event.touchDragOutside)
    }

    override fun touchesEnded(touches: Set<UITouch>, with: UIEvent?) {
        val touch = touches.firstOrNull()
        if (!isEnabled || touch == null || !isHighlightedTracking()) {
            return super.touchesEnded(touches, with = with)
        }
        val inside = isNear(touch)
        stopTracking()
        endTracking(touch, with = with)
        sendActions(`for` = if (inside) Event.touchUpInside else Event.touchUpOutside)
    }

    override fun touchesCancelled(touches: Set<UITouch>, with: UIEvent?) {
        if (!isHighlightedTracking()) {
            return super.touchesCancelled(touches, with = with)
        }
        stopTracking()
        cancelTracking(with = with)
        sendActions(`for` = Event.touchCancel)
    }

    // Whether this control follows the touch that is down (it began on it while enabled).
    private var isFollowingTouch = false

    private fun isHighlightedTracking(): Boolean {
        return isFollowingTouch
    }

    private fun stopTracking() {
        isFollowingTouch = false
        isTracking = false
        isHighlighted = false
        isTouchInside = false
    }

    // UIKit keeps a touch "inside" up to about 70 points outside the bounds.
    private fun isNear(touch: UITouch): Boolean {
        val point = touch.location(`in` = this)
        val bounds = bounds
        return point.x >= bounds.minX - slop && point.x <= bounds.maxX + slop && point.y >= bounds.minY - slop && point.y <= bounds.maxY + slop
    }

    //
    // Nested types
    //
    class State(rawValue: Int) : OptionSet<State>(rawValue) {

        constructor(vararg members: State) : this(combinedRawValue(members))

        override fun make(rawValue: Int): State {
            return State(rawValue)
        }

        companion object {

            val normal: State
                get() = State(0)

            val highlighted: State
                get() = State(1 shl 0)

            val disabled: State
                get() = State(1 shl 1)

            val selected: State
                get() = State(1 shl 2)

            val focused: State
                get() = State(1 shl 3)
        }
    }

    class Event(rawValue: Int) : OptionSet<Event>(rawValue) {

        constructor(vararg members: Event) : this(combinedRawValue(members))

        override fun make(rawValue: Int): Event {
            return Event(rawValue)
        }

        companion object {

            val touchDown: Event
                get() = Event(1 shl 0)

            val touchDownRepeat: Event
                get() = Event(1 shl 1)

            val touchDragInside: Event
                get() = Event(1 shl 2)

            val touchDragOutside: Event
                get() = Event(1 shl 3)

            val touchDragEnter: Event
                get() = Event(1 shl 4)

            val touchDragExit: Event
                get() = Event(1 shl 5)

            val touchUpInside: Event
                get() = Event(1 shl 6)

            val touchUpOutside: Event
                get() = Event(1 shl 7)

            val touchCancel: Event
                get() = Event(1 shl 8)

            val valueChanged: Event
                get() = Event(1 shl 12)

            val primaryActionTriggered: Event
                get() = Event(1 shl 13)

            val editingDidBegin: Event
                get() = Event(1 shl 16)

            val editingChanged: Event
                get() = Event(1 shl 17)

            val editingDidEnd: Event
                get() = Event(1 shl 18)

            val editingDidEndOnExit: Event
                get() = Event(1 shl 19)

            val allTouchEvents: Event
                get() = Event(0x0FFF)

            val allEditingEvents: Event
                get() = Event(0x000F0000)

            val allEvents: Event
                get() = Event(-1)
        }
    }

    enum class ContentHorizontalAlignment(val rawValue: Int) {
        center(0),
        left(1),
        right(2),
        fill(3),
        leading(4),
        trailing(5)
    }

    enum class ContentVerticalAlignment(val rawValue: Int) {
        center(0),
        top(1),
        bottom(2),
        fill(3)
    }

    private companion object {
        const val slop = 70.0
    }
}
