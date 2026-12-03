package UIKit

import Foundation.*
import UIKit.android.makeNotificationName
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AppCompatActivity


// The app's one UIApplication. UIKit.android.UIActivity builds the launch around it (the delegate,
// the scene, the lifecycle); without an Activity (a test) it still has its Context and its scene,
// and is active.
open class UIApplication : UIResponder() {

    // The application Context: every widget is created from it. Set when the process starts
    // (CocoaTouchInitializer); a test process that skipped that gets the Application Android made.
    val context: Context
        get() {
            if (!AndroidRuntime.isConfigured) {
                currentApplication()?.let { AndroidRuntime.context = it }
            }
            return AndroidRuntime.context
        }

    var delegate: UIApplicationDelegate? = null

    // The Activity on screen, when there is one: the app's Utils start system screens from it
    // (biometrics, pickers, the share sheet). Null in a test and while the app has no Activity.
    var activity: AppCompatActivity? = null
        internal set

    // A screen another SDK opens through the Activity with a request code of its own (Google
    // Wallet's) answers in the Activity's onActivityResult: handler gets the next answer for
    // requestCode, once.
    fun awaitActivityResult(requestCode: Int, handler: (resultCode: Int, data: Intent?) -> Unit) {
        activityResultHandlers[requestCode] = handler
    }

    internal val activityResultHandlers: MutableMap<Int, (Int, Intent?) -> Unit> = mutableMapOf()

    var applicationState: State = State.active
        internal set

    val connectedScenes: Set<UIScene>
        get() {
            return setOf(windowScene)
        }

    // The one scene. It exists from the first time anything asks, so windows made before the
    // Activity connects it (or with no Activity at all) join it too.
    internal val windowScene: UIWindowScene by lazy {
        val session = UISceneSession(role = UISceneSession.Role.windowApplication, persistentIdentifier = "main")
        val scene = UIWindowScene(session)
        session.scene = scene
        scene.activationState = UIScene.ActivationState.foregroundActive
        scene
    }

    // UIKit keeps one key window for the app.
    internal var keyWindow: UIWindow? = null

    override val next: UIResponder?
        get() {
            val responder = delegate as? UIResponder ?: return null
            if (responder is UIView || responder is UIViewController) {
                return null
            }
            return responder
        }

    open fun canOpenURL(url: URL): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url.absoluteString))
        return intent.resolveActivity(context.packageManager) != null
    }

    // Opens url in the app that handles it (the browser, another app). The completion says whether
    // one did, on the main queue.
    open fun open(
        url: URL,
        options: Map<OpenExternalURLOptionsKey, Any> = mapOf(),
        completionHandler: ((Boolean) -> Unit)? = null
    ) {
        val starter: Context = activity ?: context
        val intent = if (url.absoluteString == openSettingsURLString)
            Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", starter.packageName, null))
        else
            Intent(Intent.ACTION_VIEW, Uri.parse(url.absoluteString))
        if (starter !is android.app.Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = try {
            starter.startActivity(intent)
            true
        } catch (error: ActivityNotFoundException) {
            false
        }
        val completion = completionHandler ?: return
        UIKit.android.AnimationClock.post { completion(opened) }
    }

    // Info.plist's UIUserInterfaceStyle (`Light` or `Dark`), read from the main bundle's info or from
    // the application's meta-data of that name: every window takes it as its override, so the app
    // looks the same whatever the system's dark mode.
    internal val declaredUserInterfaceStyle: UIUserInterfaceStyle by lazy {
        val declared = Bundle.main.`object`(forInfoDictionaryKey = "UIUserInterfaceStyle") as? String ?: metaData("UIUserInterfaceStyle")
        when (declared?.lowercase()) {
            "light" -> UIUserInterfaceStyle.light
            "dark" -> UIUserInterfaceStyle.dark
            else -> UIUserInterfaceStyle.unspecified
        }
    }

    private fun metaData(key: String): String? {
        return try {
            val manager = context.packageManager
            manager.getApplicationInfo(context.packageName, android.content.pm.PackageManager.GET_META_DATA).metaData?.getString(key)
        } catch (error: Exception) {
            null
        }
    }

    private fun currentApplication(): Application? {
        return try {
            Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as? Application
        } catch (error: ReflectiveOperationException) {
            null
        }
    }

    enum class State(val rawValue: Int) {
        active(0),
        inactive(1),
        background(2)
    }

    class LaunchOptionsKey(val rawValue: String) {

        override fun equals(other: Any?): Boolean {
            return other is LaunchOptionsKey && other.rawValue == rawValue
        }

        override fun hashCode(): Int {
            return rawValue.hashCode()
        }

        companion object {
            val url = LaunchOptionsKey("UIApplicationLaunchOptionsURLKey")
        }
    }

    class OpenExternalURLOptionsKey(val rawValue: String) {

        override fun equals(other: Any?): Boolean {
            return other is OpenExternalURLOptionsKey && other.rawValue == rawValue
        }

        override fun hashCode(): Int {
            return rawValue.hashCode()
        }

        companion object {
            val universalLinksOnly = OpenExternalURLOptionsKey("UIApplicationOpenURLOptionUniversalLinksOnly")
        }
    }

    companion object {

        // UIApplicationMain's object: the Activity uses it as it is, with its delegate set.
        var shared: UIApplication = UIApplication()
            internal set

        val didBecomeActiveNotification = makeNotificationName("UIApplicationDidBecomeActiveNotification")
        val willResignActiveNotification = makeNotificationName("UIApplicationWillResignActiveNotification")
        val didEnterBackgroundNotification = makeNotificationName("UIApplicationDidEnterBackgroundNotification")
        val willEnterForegroundNotification = makeNotificationName("UIApplicationWillEnterForegroundNotification")
        val didFinishLaunchingNotification = makeNotificationName("UIApplicationDidFinishLaunchingNotification")

        // open(URL(string: openSettingsURLString)) shows this app's page in the phone's Settings.
        const val openSettingsURLString = "app-settings:"
    }
}
