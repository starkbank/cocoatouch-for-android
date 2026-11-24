package UIKit

import kotlin.reflect.KClass


// `delegateClass` is instantiated with its no-argument constructor when the scene connects, unless
// it is the app delegate's own class: then the app delegate itself is the scene's delegate.
class UISceneConfiguration(
    val name: String?,
    val sessionRole: UISceneSession.Role
) {

    var delegateClass: KClass<*>? = null

    var sceneClass: KClass<*>? = null
}
