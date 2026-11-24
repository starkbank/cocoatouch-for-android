package UIKit

import Foundation.*
import android.content.res.Configuration


class UITraitCollection(
    val userInterfaceStyle: UIUserInterfaceStyle = UIUserInterfaceStyle.unspecified,
    val displayScale: CGFloat = UIScreen.main.scale
) {

    override fun equals(other: Any?): Boolean {
        return other is UITraitCollection && other.userInterfaceStyle == userInterfaceStyle && other.displayScale == displayScale
    }

    override fun hashCode(): Int {
        return userInterfaceStyle.hashCode() * 31 + displayScale.hashCode()
    }

    companion object {

        // The system's: light or dark as Android's night mode says.
        val current: UITraitCollection
            get() {
                return UITraitCollection(userInterfaceStyle = systemStyle())
            }

        private fun systemStyle(): UIUserInterfaceStyle {
            if (!AndroidRuntime.isConfigured) {
                return UIUserInterfaceStyle.light
            }
            val mode = AndroidRuntime.context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            if (mode == Configuration.UI_MODE_NIGHT_YES) {
                return UIUserInterfaceStyle.dark
            }
            return UIUserInterfaceStyle.light
        }
    }
}


enum class UIUserInterfaceStyle(val rawValue: Int) {
    unspecified(0),
    light(1),
    dark(2)
}
