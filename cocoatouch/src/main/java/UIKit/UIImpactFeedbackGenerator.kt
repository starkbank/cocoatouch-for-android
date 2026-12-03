package UIKit

import Foundation.*
import UIKit.android.Haptics


open class UIImpactFeedbackGenerator(
    private val style: FeedbackStyle = FeedbackStyle.medium
) {

    open fun prepare() {}

    open fun impactOccurred() {
        impactOccurred(intensity = 1.0)
    }

    open fun impactOccurred(intensity: CGFloat) {
        val strength = when (style) {
            FeedbackStyle.light, FeedbackStyle.soft -> Haptics.Strength.light
            FeedbackStyle.heavy, FeedbackStyle.rigid -> Haptics.Strength.heavy
            else -> Haptics.Strength.medium
        }
        Haptics.play(strength, intensity)
    }

    enum class FeedbackStyle {
        light,
        medium,
        heavy,
        soft,
        rigid
    }
}
