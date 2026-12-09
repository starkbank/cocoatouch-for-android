package UIKit

import Foundation.*


// The app has one scene, made when UIApplication is first asked for it: the Activity connects it
// (scene(_:willConnectTo:options:)) and drives its activation state; without an Activity (a test)
// it exists, unconnected and in the foreground, so windows can still join it.
open class UIScene internal constructor(
    val session: UISceneSession
) : UIResponder() {

    var delegate: UISceneDelegate? = null

    var activationState: ActivationState = ActivationState.unattached
        internal set

    var title: String? = null

    class ConnectionOptions internal constructor(
        val urlContexts: Set<UIOpenURLContext> = setOf(),
        val userActivities: Set<NSUserActivity> = setOf()
    ) {

        val shortcutItem: Any? = null
    }

    // Who asked for a link to be opened: the package that started the Activity for a result, when
    // Android tells it.
    class OpenURLOptions internal constructor(
        val sourceApplication: String?
    )

    enum class ActivationState(val rawValue: Int) {
        unattached(-1),
        foregroundActive(0),
        foregroundInactive(1),
        background(2)
    }

    override val next: UIResponder?
        get() {
            return UIApplication.shared
        }
}
