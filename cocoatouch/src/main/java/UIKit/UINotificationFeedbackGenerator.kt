package UIKit

import Foundation.*
import UIKit.android.Haptics


open class UINotificationFeedbackGenerator {

    open fun prepare() {}

    open fun notificationOccurred(notificationType: FeedbackType) {
        val strength = when (notificationType) {
            FeedbackType.success -> Haptics.Strength.medium
            FeedbackType.warning, FeedbackType.error -> Haptics.Strength.heavy
        }
        Haptics.play(strength, 1.0)
    }

    enum class FeedbackType {
        success,
        warning,
        error
    }
}
