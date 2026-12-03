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
    // (a view) when one is given.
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
        view.widget.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED)
    }

    private fun manager(): AccessibilityManager? {
        if (!AndroidRuntime.isConfigured) {
            return null
        }
        return AndroidRuntime.context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    }
}

