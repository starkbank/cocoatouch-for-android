package UIKit.android

import Foundation.*
import UIKit.UIApplication
import UIKit.UIResponder
import UIKit.UIView
import UIKit.UIWindow
import UIKit.UIWindowScene


// The one keyboard. Two things raise it: the IME (the Activity's insets) and a responder's
// inputView (InputViewPresenter, e.g. a date picker as a text field's keyboard). Both move it here,
// so every shown window's keyboardLayoutGuide follows it (UIWindow.keyboardFrameDidChange, i.e.
// LayoutEngine.setKeyboardFrame) and the keyboard notifications carry one payload: the frames in
// the key window's coordinates, the duration and the curve. What is shown is the taller of the
// two: an input view stands where the IME would be.
internal object Keyboard {

    // In points, above the bottom of the window.
    private var imeHeight: CGFloat = 0.0
    private var inputViewHeight: CGFloat = 0.0
    private var pendingDid: Pair<Notification.Name, Map<Any, Any?>>? = null

    // UIView.AnimationCurve 7, the keyboard's own, as UIKit reports it.
    const val curve = 7

    val height: CGFloat
        get() {
            return maxOf(imeHeight, inputViewHeight)
        }

    // The keyboard's frame in a window: across its bottom, null when down.
    fun frame(window: UIWindow): CGRect? {
        val height = height
        if (height <= 0) {
            return null
        }
        val bounds = window.bounds
        return CGRect(x = 0.0, y = bounds.size.height - height, width = bounds.size.width, height = height)
    }

    fun imeWillMove(to: CGFloat, duration: TimeInterval) {
        move(duration) { imeHeight = to }
    }

    fun inputViewWillMove(to: CGFloat, duration: TimeInterval) {
        move(duration) { inputViewHeight = to }
    }

    // The did-notification of the last move, once its animation ended.
    fun didMove() {
        val (name, userInfo) = pendingDid ?: return
        pendingDid = null
        NotificationCenter.default.post(name = name, `object` = null, userInfo = userInfo)
    }

    // As iOS, the will-notifications are posted inside the keyboard's animation, so what they and the
    // keyboard layout guide change moves with it.
    private fun move(duration: TimeInterval, change: () -> Unit) {
        val wasUp = height > 0
        val window = keyWindow()
        val begin = window?.let { frame(it) }
        change()
        val isUp = height > 0
        if (isUp != wasUp) {
            // Back closes a keyboard that is up, at the root too.
            UIActivity.current?.setNeedsBackUpdate()
        }
        if (window == null) {
            return
        }
        val bounds = window.bounds
        val end = frame(window) ?: CGRect(x = 0.0, y = bounds.size.height, width = bounds.size.width, height = begin?.size?.height ?: 0.0)
        if (begin == end) {
            return
        }
        val userInfo: Map<Any, Any?> = mapOf(
            UIResponder.keyboardFrameBeginUserInfoKey to (begin ?: CGRect(x = 0.0, y = bounds.size.height, width = bounds.size.width, height = 0.0)),
            UIResponder.keyboardFrameEndUserInfoKey to end,
            UIResponder.keyboardAnimationDurationUserInfoKey to duration,
            UIResponder.keyboardAnimationCurveUserInfoKey to curve
        )
        UIView.animate(withDuration = duration, delay = 0.0, options = UIView.AnimationOptions(UIView.AnimationOptions.beginFromCurrentState), animations = {
            for (shown in shownWindows()) {
                shown.keyboardFrameDidChange(frame(shown))
            }
            if (isUp) {
                NotificationCenter.default.post(name = UIResponder.keyboardWillShowNotification, `object` = null, userInfo = userInfo)
            }
            if (!isUp && wasUp) {
                NotificationCenter.default.post(name = UIResponder.keyboardWillHideNotification, `object` = null, userInfo = userInfo)
            }
            NotificationCenter.default.post(name = UIResponder.keyboardWillChangeFrameNotification, `object` = null, userInfo = userInfo)
            for (shown in shownWindows()) {
                shown.layoutIfNeeded()
            }
        })
        val did = if (isUp) UIResponder.keyboardDidShowNotification else if (wasUp) UIResponder.keyboardDidHideNotification else null
        pendingDid = did?.let { Pair(it, userInfo) }
    }

    private fun scene(): UIWindowScene? {
        return UIApplication.shared.connectedScenes.firstOrNull() as? UIWindowScene
    }

    private fun shownWindows(): List<UIWindow> {
        return scene()?.windows?.filter { !it.isHidden } ?: listOf()
    }

    private fun keyWindow(): UIWindow? {
        val key = scene()?.keyWindow
        if (key != null && !key.isHidden) {
            return key
        }
        return shownWindows().lastOrNull()
    }
}
