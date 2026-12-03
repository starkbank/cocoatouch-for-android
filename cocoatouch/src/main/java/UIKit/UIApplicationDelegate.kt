package UIKit


// The app delegate named in the manifest (meta-data `UIApplicationDelegate`), made once per process
// with its no-argument constructor. Every method is optional, as in Swift.
interface UIApplicationDelegate {

    fun application(
        application: UIApplication,
        didFinishLaunchingWithOptions: Map<UIApplication.LaunchOptionsKey, Any>?
    ): Boolean {
        return true
    }

    fun application(
        application: UIApplication,
        configurationForConnecting: UISceneSession,
        options: UIScene.ConnectionOptions
    ): UISceneConfiguration {
        return UISceneConfiguration(name = null, sessionRole = configurationForConnecting.role)
    }

    fun applicationDidBecomeActive(application: UIApplication) {}

    fun applicationWillResignActive(application: UIApplication) {}

    fun applicationDidEnterBackground(application: UIApplication) {}

    fun applicationWillEnterForeground(application: UIApplication) {}
}
