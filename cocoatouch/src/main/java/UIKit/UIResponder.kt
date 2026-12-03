package UIKit

import Foundation.*
import UIKit.android.makeNotificationName


open class UIResponder : NSObject() {

    open val next: UIResponder?
        get() {
            return null
        }

    //
    // First responder
    //
    open val canBecomeFirstResponder: Boolean
        get() {
            return false
        }

    open val canResignFirstResponder: Boolean
        get() {
            return true
        }

    open val isFirstResponder: Boolean
        get() {
            return current === this
        }

    // One first responder for the app: UIKit keeps one per window, and the app shows one window.
    open fun becomeFirstResponder(): Boolean {
        if (current === this) {
            return true
        }
        if (!canBecomeFirstResponder) {
            return false
        }
        val previous = current
        if (previous != null && !previous.resignFirstResponder()) {
            return false
        }
        current = this
        return true
    }

    open fun resignFirstResponder(): Boolean {
        if (current !== this) {
            return true
        }
        if (!canResignFirstResponder) {
            return false
        }
        current = null
        return true
    }

    open val inputView: UIView?
        get() {
            return null
        }

    open val inputAccessoryView: UIView?
        get() {
            return null
        }

    open val undoManager: UndoManager?
        get() {
            return next?.undoManager
        }

    //
    // Touches: what a responder does not handle goes up the chain, as on iOS
    //
    open fun touchesBegan(touches: Set<UITouch>, with: UIEvent?) {
        next?.touchesBegan(touches, with = with)
    }

    open fun touchesMoved(touches: Set<UITouch>, with: UIEvent?) {
        next?.touchesMoved(touches, with = with)
    }

    open fun touchesEnded(touches: Set<UITouch>, with: UIEvent?) {
        next?.touchesEnded(touches, with = with)
    }

    open fun touchesCancelled(touches: Set<UITouch>, with: UIEvent?) {
        next?.touchesCancelled(touches, with = with)
    }

    //
    // Edit actions (UIResponderStandardEditActions)
    //
    // A responder can perform an action when its own class (below UIResponder) implements the method,
    // or when a responder further up the chain can.
    open fun canPerformAction(action: Selector, withSender: Any?): Boolean {
        if (implementsBelowResponder(action)) {
            return true
        }
        return next?.canPerformAction(action, withSender = withSender) ?: false
    }

    open fun copy(sender: Any?) {}

    open fun cut(sender: Any?) {}

    open fun paste(sender: Any?) {}

    open fun select(sender: Any?) {}

    open fun selectAll(sender: Any?) {}

    open fun delete(sender: Any?) {}

    // Whether a subclass (not UIResponder's own no-op) declares the action's method.
    private fun implementsBelowResponder(action: Selector): Boolean {
        val name = action.name.substringBefore(':')
        var type: Class<*>? = javaClass
        while (type != null && type != UIResponder::class.java) {
            if (type.declaredMethods.any { it.name == name && it.parameterCount <= 1 }) {
                return true
            }
            type = type.superclass
        }
        return false
    }

    companion object {

        // The keyboard notifications are posted by the Activity when the IME shows or hides.
        val keyboardWillShowNotification = makeNotificationName("UIKeyboardWillShowNotification")
        val keyboardDidShowNotification = makeNotificationName("UIKeyboardDidShowNotification")
        val keyboardWillHideNotification = makeNotificationName("UIKeyboardWillHideNotification")
        val keyboardDidHideNotification = makeNotificationName("UIKeyboardDidHideNotification")
        val keyboardWillChangeFrameNotification = makeNotificationName("UIKeyboardWillChangeFrameNotification")
        const val keyboardFrameBeginUserInfoKey = "UIKeyboardFrameBeginUserInfoKey"
        const val keyboardFrameEndUserInfoKey = "UIKeyboardFrameEndUserInfoKey"
        const val keyboardAnimationDurationUserInfoKey = "UIKeyboardAnimationDurationUserInfoKey"
        const val keyboardAnimationCurveUserInfoKey = "UIKeyboardAnimationCurveUserInfoKey"

        internal var current: UIResponder? = null
    }
}
