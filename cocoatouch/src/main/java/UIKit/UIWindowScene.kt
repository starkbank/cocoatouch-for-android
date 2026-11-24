package UIKit

import Foundation.*
import java.lang.ref.WeakReference


class UIWindowScene internal constructor(session: UISceneSession) : UIScene(session) {

    // Held weakly, as UIKit does: a window nobody keeps leaves the scene.
    private val windowReferences = ArrayList<WeakReference<UIWindow>>()

    val screen: UIScreen
        get() {
            return UIScreen.main
        }

    // In the order they joined the scene.
    val windows: List<UIWindow>
        get() {
            windowReferences.removeAll { it.get() == null }
            return windowReferences.mapNotNull { it.get() }
        }

    val keyWindow: UIWindow?
        get() {
            return windows.firstOrNull { it.isKeyWindow }
        }

    internal fun add(window: UIWindow) {
        if (windows.any { it === window }) {
            return
        }
        windowReferences.add(WeakReference(window))
    }

    internal fun remove(window: UIWindow) {
        windowReferences.removeAll { it.get() === window || it.get() == null }
    }
}
