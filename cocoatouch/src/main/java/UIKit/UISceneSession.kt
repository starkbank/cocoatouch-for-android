package UIKit


class UISceneSession internal constructor(
    val role: Role,
    val persistentIdentifier: String
) {

    var configuration: UISceneConfiguration = UISceneConfiguration(name = null, sessionRole = role)
        internal set

    var scene: UIScene? = null
        internal set

    data class Role(val rawValue: String) {

        companion object {
            val windowApplication = Role("UIWindowSceneSessionRoleApplication")
        }
    }
}
