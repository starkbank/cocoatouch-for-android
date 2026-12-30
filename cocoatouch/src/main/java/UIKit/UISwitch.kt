package UIKit

import Foundation.*
import UIKit.android.UISwitchTrack
import UIKit.android.makeSize


// UIKit's switch, 51 x 31 points whatever its frame says, as on iOS. A tap toggles it and sends
// valueChanged; setting isOn or calling setOn(_:animated:) sends nothing.
open class UISwitch : UIControl {

    private var accessibilityElementStorage: Boolean? = null
    private lateinit var track: UISwitchTrack

    constructor(frame: CGRect) : super(frame) {
        setUp()
    }

    constructor() : this(frame = CGRect.zero)

    constructor(coder: NSCoder) : super(coder) {
        setUp()
    }

    private fun setUp() {
        track = UISwitchTrack(widget.context, this)
        widget.installNativeView(track)
        widget.forwardsTouchesToNativeView = false
        widget.accessibilityDidChange()
    }

    private var isOnStorage = false

    open var isOn: Boolean
        get() {
            return isOnStorage
        }
        set(value) {
            setOn(value, animated = false)
        }

    open fun setOn(on: Boolean, animated: Boolean) {
        if (on == isOnStorage) {
            return
        }
        isOnStorage = on
        track.moveThumb(animated = animated)
        widget.accessibilityDidChange()
    }

    // The track's colour while on; UIKit's green when null.
    open var onTintColor: UIColor? = null
        set(value) {
            field = value
            track.invalidate()
        }

    open var thumbTintColor: UIColor? = null
        set(value) {
            field = value
            track.invalidate()
        }

    override var isEnabled: Boolean
        get() {
            return super.isEnabled
        }
        set(value) {
            super.isEnabled = value
            track.invalidate()
        }

    override var isHighlighted: Boolean
        get() {
            return super.isHighlighted
        }
        set(value) {
            super.isHighlighted = value
            track.invalidate()
        }

    override val intrinsicContentSize: CGSize
        get() {
            return makeSize(width, height)
        }

    override fun sizeThatFits(size: CGSize): CGSize {
        return makeSize(width, height)
    }

    // A touch that ends on the switch toggles it.
    override fun endTracking(touch: UITouch?, with: UIEvent?) {
        super.endTracking(touch, with = with)
        val point = touch?.location(`in` = this) ?: return
        if (!point(inside = point, with = with)) {
            return
        }
        toggleBySender()
    }

    override fun traitCollectionDidChange(previousTraitCollection: UITraitCollection?) {
        super.traitCollectionDidChange(previousTraitCollection)
        track.invalidate()
    }

    //
    // Accessibility: a switch speaks its state and toggles on a double tap. accessibilityValue is
    // UIKit's "1" or "0"; TalkBack hears a switch that is checked or not.
    //
    override var isAccessibilityElement: Boolean
        get() {
            return accessibilityElementStorage ?: true
        }
        set(value) {
            accessibilityElementStorage = value
            super.isAccessibilityElement = value
        }

    override var accessibilityValue: String?
        get() {
            return super.accessibilityValue ?: if (isOn) "1" else "0"
        }
        set(value) {
            super.accessibilityValue = value
        }

    override fun accessibilityActivate(): Boolean {
        if (!isEnabled) {
            return false
        }
        toggleBySender()
        return true
    }

    override val accessibilityToggleState: Boolean?
        get() {
            return isOn
        }

    private fun toggleBySender() {
        setOn(!isOn, animated = true)
        sendActions(`for` = UIControl.Event.valueChanged)
    }

    companion object {
        private const val width = 51.0
        private const val height = 31.0
    }
}
