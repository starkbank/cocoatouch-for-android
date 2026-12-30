package UIKit

import Foundation.*
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager


object UIAccessibility {

    class Notification(val rawValue: Int) {

        override fun equals(other: Any?): Boolean {
            return other is Notification && other.rawValue == rawValue
        }

        override fun hashCode(): Int {
            return rawValue
        }

        companion object {
            val screenChanged = Notification(1000)
            val layoutChanged = Notification(1001)
            val announcement = Notification(1008)
        }
    }

    val isVoiceOverRunning: Boolean
        get() {
            return manager()?.isTouchExplorationEnabled == true
        }

    // Android's Reduce Motion is "Remove animations" (Accessibility), which sets the animator duration scale to 0.
    val isReduceMotionEnabled: Boolean
        get() {
            if (!AndroidRuntime.isConfigured) {
                return false
            }
            val resolver = AndroidRuntime.context.contentResolver
            return Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }

    // An announcement is spoken by TalkBack; a screen or layout change moves its focus to argument
    // (a view) when one is given: to the view when it is an element, or to the first element in it.
    fun post(notification: Notification, argument: Any?) {
        val manager = manager() ?: return
        if (!manager.isEnabled) {
            return
        }
        if (notification == Notification.announcement) {
            val text = argument as? String ?: argument?.toString() ?: return
            @Suppress("DEPRECATION")
            val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_ANNOUNCEMENT)
            event.text.add(text)
            manager.sendAccessibilityEvent(event)
            return
        }
        val view = argument as? UIView ?: return
        firstElement(view)?.widget?.takeAccessibilityFocus()
    }

    // The first element TalkBack can focus in view, itself included.
    internal fun firstElement(view: UIView): UIView? {
        if (view.isHidden || view.accessibilityElementsHidden || view.isCoveredByPresentation) {
            return null
        }
        if (view.isAccessibilityElement || view.widget.isNativeViewAccessible) {
            return view
        }
        return view.subviewList.firstNotNullOfOrNull { firstElement(it) }
    }

    // The element TalkBack's focus is on in view, itself included.
    internal fun focusedElement(view: UIView): UIView? {
        if (view.widget.hasAccessibilityFocus) {
            return view
        }
        return view.subviewList.firstNotNullOfOrNull { focusedElement(it) }
    }

    private fun manager(): AccessibilityManager? {
        if (!AndroidRuntime.isConfigured) {
            return null
        }
        return AndroidRuntime.context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    }
}

