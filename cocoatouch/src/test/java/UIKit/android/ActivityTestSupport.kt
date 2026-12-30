package UIKit.android

import Foundation.AndroidRuntime
import UIKit.UIApplication
import UIKit.UIApplicationDelegate
import UIKit.UIResponder
import UIKit.UIScreen
import UIKit.UIView
import UIKit.UIViewController
import UIKit.UIWindow
import UIKit.UIWindowSceneDelegate
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.window.BackEvent
import android.window.OnBackAnimationCallback
import android.window.OnBackInvokedCallback
import java.util.concurrent.TimeUnit
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowApplication
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers


// What the tests that launch UIActivity share. Robolectric keeps one process for every test class
// of the same SDK, so what UIKit keeps for the process is put back as a new process has it before
// and after each of them (resetProcess).

class PlainDelegate : UIResponder(), UIApplicationDelegate, UIWindowSceneDelegate


// A screen with a plain view, which counts what UIKit tells it.
internal open class CountingController : UIViewController() {

    var willAppear = 0
    var didAppear = 0
    var willDisappear = 0
    var didDisappear = 0

    override fun loadView() {
        view = UIView(frame = UIScreen.main.bounds)
    }

    override fun viewWillAppear(animated: Boolean) {
        super.viewWillAppear(animated)
        willAppear += 1
    }

    override fun viewDidAppear(animated: Boolean) {
        super.viewDidAppear(animated)
        didAppear += 1
    }

    override fun viewWillDisappear(animated: Boolean) {
        super.viewWillDisappear(animated)
        willDisappear += 1
    }

    override fun viewDidDisappear(animated: Boolean) {
        super.viewDidDisappear(animated)
        didDisappear += 1
    }
}


// The process as a new one has it: not launched, no window on show, the keyboard down, text at the
// system's default size.
internal fun resetProcess() {
    AndroidRuntime.context = RuntimeEnvironment.getApplication()
    for (name in listOf("isLaunched", "hasStarted")) {
        val field = UIActivity::class.java.getDeclaredField(name)
        field.isAccessible = true
        field.setBoolean(null, false)
    }
    UIResponder.current?.resignFirstResponder()
    for (window in UIApplication.shared.windowScene.windows) {
        window.isHidden = true
        window.rootViewController = null
        window.windowScene = null
    }
    Keyboard.imeWillMove(to = 0.0, duration = 0.0)
    Keyboard.didMove()
    UIApplication.shared.activityResultHandlers.clear()
    TextRendering.followsFontScale = true
    RuntimeEnvironment.setFontScale(1f)
}

// The one Activity, created as Android creates it: with the Intent that starts it, the application's
// meta-data and, for one Android restores, the state it saved.
internal fun launchActivity(
    intent: Intent? = null,
    savedState: Bundle? = null,
    metaData: Bundle = Bundle(),
    delegate: Class<*> = PlainDelegate::class.java
): ActivityController<UIActivity> {
    val application = RuntimeEnvironment.getApplication()
    metaData.putString("UIApplicationDelegate", delegate.name)
    Shadows.shadowOf(application.packageManager).getInternalMutablePackageInfo(application.packageName).applicationInfo!!.metaData = metaData
    if (Build.VERSION.SDK_INT >= 34) {
        // The manifest's android:enableOnBackInvokedCallback, which Robolectric does not read.
        ShadowApplication.setEnableOnBackInvokedCallback(true)
    }
    val controller = if (intent == null) Robolectric.buildActivity(UIActivity::class.java) else Robolectric.buildActivity(UIActivity::class.java, intent)
    controller.get().setTheme(androidx.appcompat.R.style.Theme_AppCompat_Light_NoActionBar)
    controller.create(savedState)
    return controller
}

// Robolectric's window manager never tells the Activity's window that the app is visible, and a
// window that is not visible holds no accessibility focus.
internal fun makeWindowVisible(activity: Activity) {
    val root = ReflectionHelpers.callInstanceMethod<Any>(activity.window.decorView, "getViewRootImpl")
    ReflectionHelpers.callInstanceMethod<Any?>(root, "handleAppVisibility", ReflectionHelpers.ClassParameter.from(Boolean::class.javaPrimitiveType, true))
    idle()
}

// A window of the scene with root on show, as the app's scene delegate makes it.
internal fun showWindow(root: UIViewController): UIWindow {
    val window = UIWindow(windowScene = UIApplication.shared.windowScene)
    window.rootViewController = root
    window.makeKeyAndVisible()
    idle()
    return window
}

// Lets every transition under way end.
internal fun idle() {
    ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
}

// The callback Android calls for Back on Android 14+: the one on top of the window's dispatcher.
internal fun topBackCallback(activity: Activity): OnBackInvokedCallback? {
    val root = ReflectionHelpers.callInstanceMethod<Any>(activity.window.decorView, "getViewRootImpl")
    val dispatcher = ReflectionHelpers.callInstanceMethod<Any>(root, "getOnBackInvokedDispatcher")
    return ReflectionHelpers.callInstanceMethod<OnBackInvokedCallback?>(dispatcher, "getTopCallback")
}

// Whether Back comes to the app. When it does not, the callback on top is the one every Activity
// has from Android itself, which plays the system's animation and sends the task to the background.
internal fun appTakesBack(activity: UIActivity): Boolean {
    if (Build.VERSION.SDK_INT >= 34) {
        return topBackCallback(activity) !== ReflectionHelpers.getField<OnBackInvokedCallback?>(activity, "mDefaultBackCallback")
    }
    return activity.onBackPressedDispatcher.hasEnabledCallbacks()
}

// The button of three-button navigation, or a swipe with no preview: Back is invoked at once.
internal fun pressBack(activity: UIActivity) {
    if (Build.VERSION.SDK_INT < 34) {
        activity.onBackPressedDispatcher.onBackPressed()
        idle()
        return
    }
    topBackCallback(activity)?.onBackInvoked()
    idle()
}

// A swipe from an edge of the screen (Android 14+): started, dragged, then let go or taken back.
internal fun startBackSwipe(activity: UIActivity, edge: Int): OnBackAnimationCallback {
    val callback = topBackCallback(activity) as OnBackAnimationCallback
    callback.onBackStarted(BackEvent(0f, 200f, 0f, edge))
    callback.onBackProgressed(BackEvent(120f, 200f, 0.4f, edge))
    return callback
}

internal fun swipeBack(activity: UIActivity, edge: Int, commits: Boolean) {
    val callback = startBackSwipe(activity, edge)
    if (!commits) {
        callback.onBackCancelled()
        idle()
        return
    }
    callback.onBackInvoked()
    idle()
}
