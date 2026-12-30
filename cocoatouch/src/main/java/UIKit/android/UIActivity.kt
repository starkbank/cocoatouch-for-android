package UIKit.android

import Foundation.*
import UIKit.UIApplication
import UIKit.UIApplicationDelegate
import UIKit.UIEdgeInsets
import UIKit.UINavigationController
import UIKit.UIOpenURLContext
import UIKit.UIPasteboard
import UIKit.UIResponder
import UIKit.UIScene
import UIKit.UISceneDelegate
import UIKit.UIScreen
import UIKit.UIStatusBarStyle
import UIKit.UIView
import UIKit.UIViewController
import UIKit.UIWindow
import UIKit.UIWindowScene
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.window.BackEvent
import android.window.OnBackAnimationCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.util.function.Consumer


// The app's one Activity (ARCHITECTURE.md, contract 8): UIApplicationMain. It makes the app
// delegate named in the manifest (meta-data `UIApplicationDelegate`, default `AppDelegate`) once
// per process and runs UIKit's launch; then it shows the scene's visible windows, edge to edge, and
// turns Android's lifecycle, insets, keyboard, back and screen recording into UIKit's.
//
// Lifecycle: started is the scene in the foreground (sceneWillEnterForeground,
// willEnterForegroundNotification); resumed with the window focused is active (sceneDidBecomeActive,
// didBecomeActiveNotification); losing either (a system dialog, the notification shade, leaving) is
// resigning active, as iOS does for Control Center or Face ID; stopped is the background.
//
// It is never recreated (it handles every configuration change). A process Android killed starts
// again from the app delegate, as an iOS relaunch does. A link is handed over once, as on iOS: not
// again by the Intent a restored Activity still has.
//
// Text follows the system's font size (TextRendering.textPixels) unless the application meta-data
// `UIFontScaleAllowed` is false; a change of it, or of the display size, measures every text again.
//
// The window is secure: no screenshot, recording, cast or Recents thumbnail shows it, accessibility
// services that are not tools for the person cannot read it, and touches that come through another
// app's window are dropped. Only the application meta-data `UIScreenCaptureAllowed` (debug builds)
// lifts the first two.
open class UIActivity : AppCompatActivity() {

    private lateinit var host: FrameLayout
    private var safeArea = UIEdgeInsets.zero
    private var keyboardHeight = 0
    private var isKeyboardAnimating = false
    private var isResumedNow = false
    private var hasFocus = false
    private var isRecorded = false
    private var recordingCallback: Any? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private var backCallback: OnBackPressedCallback? = null
    private var animationCallback: Any? = null
    private var isAnimationCallbackRegistered = false
    private var interactivePop: UINavigationController? = null
    private var isBackUpdatePending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // Nothing of a previous Activity is restored: UIKit's state lives in the process.
        super.onCreate(null)
        current = this
        AndroidRuntime.context = applicationContext
        UIApplication.shared.activity = this
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            // The app paints its own colours for each style (its xibs, catalog and traits, with
            // UIUserInterfaceStyle when it declares one): the system must never darken them.
            window.decorView.isForceDarkAllowed = false
        }
        protectScreen()
        TextRendering.followsFontScale = metaData()?.getBoolean(fontScaleAllowedKey, true) ?: true
        noteTextMetrics(resources.configuration)
        host = FrameLayout(this)
        host.clipChildren = false
        // A tapjacking overlay (another app's window over this one) never reaches a control.
        host.filterTouchesWhenObscured = true
        setContentView(host)
        observeInsets()
        observeBack()
        observeCapture()
        val link = newLink(savedInstanceState)
        val isFirstLaunch = !isLaunched
        if (isFirstLaunch) {
            isLaunched = true
            launch(link)
        }
        hostVisibleWindows()
        statusBarAppearanceDidChange()
        val launched = keyWindow
        if (isFirstLaunch && launched != null) {
            didLaunch(launched)
        }
        if (!isFirstLaunch) {
            openLinks(link)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openLinks(intent)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val handler = UIApplication.shared.activityResultHandlers.remove(requestCode) ?: return
        handler(resultCode, data)
    }

    // Called once per process, after UIKit's launch sequence, with the key window. Nothing here: a
    // subclass (a debug build's own Activity) may put something in the window.
    protected open fun didLaunch(window: UIWindow) {
    }

    override fun onDestroy() {
        stopObservingCapture()
        // An Activity that is finished gets no answer any more: what waited for one is let go,
        // unless another Activity has taken its place and waits for its own.
        if (isFinishing && current === this) {
            UIApplication.shared.activityResultHandlers.clear()
        }
        for (index in host.childCount - 1 downTo 0) {
            host.removeViewAt(index)
        }
        if (current === this) {
            current = null
            UIApplication.shared.activity = null
        }
        super.onDestroy()
    }

    //
    // Launch
    //
    private fun launch(intent: Intent?) {
        val application = UIApplication.shared
        val delegate = makeDelegate()
        application.delegate = delegate
        delegate?.application(application, didFinishLaunchingWithOptions = null)
        NotificationCenter.default.post(name = UIApplication.didFinishLaunchingNotification, `object` = application)
        val scene = application.connectedScenes.first() as UIWindowScene
        val session = scene.session
        val options = UIScene.ConnectionOptions(urlContexts = urlContexts(intent), userActivities = userActivities(intent))
        val configuration = delegate?.application(application, configurationForConnecting = session, options = options)
        if (configuration != null) {
            session.configuration = configuration
        }
        scene.delegate = sceneDelegate(configuration?.delegateClass, delegate)
        scene.activationState = UIScene.ActivationState.foregroundInactive
        scene.delegate?.scene(scene, willConnectTo = session, options = options)
    }

    //
    // Links
    //
    // The Intent this Activity starts with, when it is a new one. Android gives the same Intent
    // again to an Activity it restores (with its saved state: recreated in a running process, or
    // started again after the process died) and to a task opened from Recents; that link was
    // already handed over, and iOS hands it over once.
    private fun newLink(savedInstanceState: Bundle?): Intent? {
        val intent = intent ?: return null
        if (savedInstanceState != null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) {
            return null
        }
        return intent
    }

    // An Intent that reaches an Activity already launched (a new Activity of a running process, or
    // onNewIntent) is scene(_:openURLContexts:), or scene(_:continue:) when it is a web link; the one
    // that launched the process is in the connection options.
    private fun openLinks(intent: Intent?) {
        val scene = UIApplication.shared.connectedScenes.first()
        for (activity in userActivities(intent)) {
            scene.delegate?.scene(scene, `continue` = activity)
        }
        val contexts = urlContexts(intent)
        if (contexts.isEmpty()) {
            return
        }
        scene.delegate?.scene(scene, openURLContexts = contexts)
    }

    private fun userActivities(intent: Intent?): Set<NSUserActivity> {
        val url = webLink(intent) ?: return setOf()
        val activity = NSUserActivity(activityType = NSUserActivityTypeBrowsingWeb)
        activity.webpageURL = url
        return setOf(activity)
    }

    private fun webLink(intent: Intent?): URL? {
        if (intent?.action != Intent.ACTION_VIEW) {
            return null
        }
        val url = URL(string = intent.dataString ?: return null) ?: return null
        val scheme = url.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") {
            return null
        }
        return url
    }

    // The Intent as the link UIKit hands the scene: its data when it has one, otherwise
    // `intent:?action=<action>&<extra>=<text>...` with its action and its text extras, in the order
    // of their names. The launcher's Intent is no link, and a web link is a user activity.
    // sourceApplication is the package that waits for this Activity's result, the only caller
    // Android vouches for.
    private fun urlContexts(intent: Intent?): Set<UIOpenURLContext> {
        val action = intent?.action ?: return setOf()
        if (action == Intent.ACTION_MAIN || webLink(intent) != null) {
            return setOf()
        }
        val url = URL(string = intent.dataString ?: actionLink(intent, action)) ?: return setOf()
        return setOf(UIOpenURLContext(url = url, options = UIScene.OpenURLOptions(sourceApplication = callingPackage)))
    }

    private fun actionLink(intent: Intent, action: String): String {
        val extras = intent.extras
        val items = mutableListOf("action=" + percentEncoded(action))
        for (name in extras?.keySet()?.sorted() ?: listOf()) {
            @Suppress("DEPRECATION")
            val text = extras?.get(name) as? String ?: continue
            items.add(percentEncoded(name) + "=" + percentEncoded(text))
        }
        return "intent:?" + items.joinToString("&")
    }

    private fun percentEncoded(text: String): String {
        return text.addingPercentEncoding(withAllowedCharacters = CharacterSet.alphanumerics) ?: ""
    }

    private fun makeDelegate(): UIApplicationDelegate? {
        val name = delegateClassName()
        return try {
            Class.forName(name).getDeclaredConstructor().newInstance() as? UIApplicationDelegate
        } catch (error: ReflectiveOperationException) {
            Log.e(logTag, "No app delegate class $name", error)
            null
        }
    }

    private fun delegateClassName(): String {
        return metaData()?.getString(delegateKey) ?: defaultDelegate
    }

    private fun metaData(): Bundle? {
        return try {
            packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA).metaData
        } catch (error: PackageManager.NameNotFoundException) {
            null
        }
    }

    // The configuration's class, or the app delegate itself when that is its class.
    private fun sceneDelegate(type: kotlin.reflect.KClass<*>?, delegate: UIApplicationDelegate?): UISceneDelegate? {
        if (type == null) {
            return delegate as? UISceneDelegate
        }
        if (delegate != null && type.java == delegate.javaClass) {
            return delegate as? UISceneDelegate
        }
        return try {
            type.java.getDeclaredConstructor().newInstance() as? UISceneDelegate
        } catch (error: ReflectiveOperationException) {
            Log.e(logTag, "Cannot make the scene delegate ${type.java.name}", error)
            null
        }
    }

    //
    // Lifecycle
    //
    override fun onStart() {
        super.onStart()
        // A copy whose time ran out while the app was away leaves the clipboard now.
        UIPasteboard.general.clearIfExpired()
        val application = UIApplication.shared
        val scene = application.connectedScenes.first()
        val isRelaunch = hasStarted
        hasStarted = true
        scene.activationState = UIScene.ActivationState.foregroundInactive
        if (application.applicationState == UIApplication.State.background || !isRelaunch) {
            application.applicationState = UIApplication.State.inactive
            scene.delegate?.sceneWillEnterForeground(scene)
            if (isRelaunch) {
                application.delegate?.applicationWillEnterForeground(application)
                NotificationCenter.default.post(name = UIApplication.willEnterForegroundNotification, `object` = application)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isResumedNow = true
        updateActive()
    }

    override fun onPause() {
        isResumedNow = false
        updateActive()
        super.onPause()
    }

    override fun onStop() {
        cancelBackPreview()
        val application = UIApplication.shared
        val scene = application.connectedScenes.first()
        if (application.applicationState != UIApplication.State.background) {
            application.applicationState = UIApplication.State.background
            scene.activationState = UIScene.ActivationState.background
            scene.delegate?.sceneDidEnterBackground(scene)
            application.delegate?.applicationDidEnterBackground(application)
            NotificationCenter.default.post(name = UIApplication.didEnterBackgroundNotification, `object` = application)
            UIViewAnimation.removeRepeating()
        }
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        this.hasFocus = hasFocus
        updateActive()
    }

    private fun updateActive() {
        val application = UIApplication.shared
        val scene = application.connectedScenes.first()
        val shouldBeActive = isResumedNow && hasFocus
        val isActive = application.applicationState == UIApplication.State.active && scene.activationState == UIScene.ActivationState.foregroundActive
        if (shouldBeActive == isActive) {
            return
        }
        if (shouldBeActive) {
            application.applicationState = UIApplication.State.active
            scene.activationState = UIScene.ActivationState.foregroundActive
            scene.delegate?.sceneDidBecomeActive(scene)
            application.delegate?.applicationDidBecomeActive(application)
            NotificationCenter.default.post(name = UIApplication.didBecomeActiveNotification, `object` = application)
            return
        }
        if (application.applicationState == UIApplication.State.active) {
            application.applicationState = UIApplication.State.inactive
        }
        scene.activationState = UIScene.ActivationState.foregroundInactive
        scene.delegate?.sceneWillResignActive(scene)
        application.delegate?.applicationWillResignActive(application)
        NotificationCenter.default.post(name = UIApplication.willResignActiveNotification, `object` = application)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        noteTextMetrics(newConfig)
        host.requestLayout()
    }

    // The font size and the display size text was last measured at are the process's: its views
    // outlive an Activity, so one created after a change measures them again, as one that hears it.
    private fun noteTextMetrics(configuration: Configuration) {
        if (configuration.fontScale == measuredFontScale && configuration.densityDpi == measuredDensityDpi) {
            return
        }
        measuredFontScale = configuration.fontScale
        measuredDensityDpi = configuration.densityDpi
        TextRendering.generation += 1
        if (isLaunched) {
            textMetricsDidChange()
        }
    }

    // Every window of the scene, and the views its controllers keep off it (under the top of a
    // navigation, under a full screen presentation). A view in no window is told when it enters one.
    private fun textMetricsDidChange() {
        val scene = UIApplication.shared.connectedScenes.first() as UIWindowScene
        for (window in scene.windows) {
            window.textMetricsDidChange()
            for (controller in window.shownControllers()) {
                controller.textMetricsDidChange()
            }
        }
    }

    //
    // Windows
    //
    // The scene's visible windows, in the order they joined it, fill the Activity.
    private fun hostVisibleWindows() {
        val scene = UIApplication.shared.connectedScenes.first() as UIWindowScene
        for (window in scene.windows) {
            windowVisibilityDidChange(window)
        }
    }

    internal fun windowVisibilityDidChange(window: UIWindow) {
        val widget = window.widget
        val isShown = !window.isHidden && window.windowScene != null
        if (!isShown) {
            if (widget.parent === host) {
                host.removeView(widget)
            }
            statusBarAppearanceDidChange()
            return
        }
        if (widget.parent !== host) {
            (widget.parent as? ViewGroup)?.removeView(widget)
            host.addView(widget, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        window.setSafeAreaInsets(safeArea)
        window.keyboardFrameDidChange(keyboardFrame(window))
        statusBarAppearanceDidChange()
        updateBack()
    }

    // The window the person sees: the key window when it is shown, or the last one shown.
    private val keyWindow: UIWindow?
        get() {
            val scene = UIApplication.shared.connectedScenes.first() as UIWindowScene
            val key = scene.keyWindow
            if (key != null && !key.isHidden) {
                return key
            }
            return scene.windows.lastOrNull { !it.isHidden }
        }

    // A presentation, a dismissal, a push or a pop ended, or a root changed.
    internal fun presentationsDidChange() {
        statusBarAppearanceDidChange()
        updateBack()
    }

    //
    // Status bar
    //
    internal fun statusBarAppearanceDidChange() {
        if (!::host.isInitialized) {
            return
        }
        val style = keyWindow?.statusBarStyle() ?: UIStatusBarStyle.default
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        val isDarkText = style != UIStatusBarStyle.lightContent
        controller.isAppearanceLightStatusBars = isDarkText
        controller.isAppearanceLightNavigationBars = isDarkText
    }

    //
    // Insets: the safe area and the keyboard
    //
    private fun observeInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(host) { _, insets ->
            applySafeArea(insets)
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            if (!isKeyboardAnimating && ime != keyboardHeight) {
                keyboardWillMove(to = ime, duration = 0.25)
                keyboardDidMove()
            }
            insets
        }
        ViewCompat.setWindowInsetsAnimationCallback(host, object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_STOP) {

            // The end insets reach the listener before onStart: the animation owns them from here.
            override fun onPrepare(animation: WindowInsetsAnimationCompat) {
                if (animation.typeMask and WindowInsetsCompat.Type.ime() != 0) {
                    isKeyboardAnimating = true
                }
            }

            override fun onStart(
                animation: WindowInsetsAnimationCompat,
                bounds: WindowInsetsAnimationCompat.BoundsCompat
            ): WindowInsetsAnimationCompat.BoundsCompat {
                if (animation.typeMask and WindowInsetsCompat.Type.ime() == 0) {
                    return bounds
                }
                isKeyboardAnimating = true
                val end = ViewCompat.getRootWindowInsets(host)?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
                val duration = if (animation.durationMillis > 0) animation.durationMillis / 1000.0 else 0.25
                if (end != keyboardHeight) {
                    keyboardWillMove(to = end, duration = duration)
                }
                return bounds
            }

            override fun onProgress(insets: WindowInsetsCompat, runningAnimations: MutableList<WindowInsetsAnimationCompat>): WindowInsetsCompat {
                return insets
            }

            override fun onEnd(animation: WindowInsetsAnimationCompat) {
                if (animation.typeMask and WindowInsetsCompat.Type.ime() == 0) {
                    return
                }
                isKeyboardAnimating = false
                keyboardDidMove()
            }
        })
    }

    private fun applySafeArea(insets: WindowInsetsCompat) {
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val scale = UIScreen.main.scale
        val area = UIEdgeInsets(top = bars.top / scale, left = bars.left / scale, bottom = bars.bottom / scale, right = bars.right / scale)
        if (area == safeArea) {
            return
        }
        safeArea = area
        val scene = UIApplication.shared.connectedScenes.first() as UIWindowScene
        for (window in scene.windows) {
            if (!window.isHidden) {
                window.setSafeAreaInsets(area)
            }
        }
    }

    // The keyboard's frame in a window (Keyboard owns it: the IME or an input view).
    private fun keyboardFrame(window: UIWindow): CGRect? {
        return Keyboard.frame(window)
    }

    // The IME moved: Keyboard moves every window's keyboard layout guide and posts the
    // notifications, as it does for an input view.
    private fun keyboardWillMove(to: Int, duration: TimeInterval) {
        keyboardHeight = to
        Keyboard.imeWillMove(to = to / UIScreen.main.scale, duration = duration)
    }

    private fun keyboardDidMove() {
        Keyboard.didMove()
    }

    //
    // Back: Android's gesture and button, which UIKit does not have
    //
    // BackRoute says what Back acts on and whether the app allows it. The animation is apart: a pop
    // is previewed under the finger (Android 14+) only when it is allowed as the gesture starts, and
    // the route is read again before the pop is carried out, so a write that began or a screen that
    // changed while the finger was down puts the preview back.
    private fun handleBack() {
        if (dismissKeyboard()) {
            return
        }
        when (val route = BackRoute.resolve(keyWindow)) {
            is BackRoute.Pop -> route.navigation.popViewController(animated = true)
            is BackRoute.Dismiss -> route.presentation.dismissByPerson()
            is BackRoute.Perform -> route.action()
            is BackRoute.Hold -> {}
            is BackRoute.ToSystem -> moveTaskToBack(true)
        }
    }

    // The keyboard goes first, as on Android: the IME, or an input view standing where it would be.
    private val isKeyboardUp: Boolean
        get() {
            return Keyboard.height > 0 && UIResponder.current != null
        }

    private fun dismissKeyboard(): Boolean {
        if (!isKeyboardUp) {
            return false
        }
        return keyWindow?.endEditing(true) ?: false
    }

    private fun cancelBackPreview() {
        val navigation = interactivePop ?: return
        interactivePop = null
        navigation.endInteractivePop(completes = false)
    }

    private fun observeBack() {
        if (Build.VERSION.SDK_INT >= 34) {
            val callback = object : OnBackAnimationCallback {

                override fun onBackStarted(backEvent: BackEvent) {
                    // A preview Android never ended (the gesture was interrupted) goes back first.
                    val route = if (isKeyboardUp) null else BackRoute.resolve(keyWindow) as? BackRoute.Pop
                    // A preview Android never ended is kept when this Back shows the same, and put
                    // back when it does not.
                    if (route != null && route.navigation === interactivePop) {
                        return
                    }
                    cancelBackPreview()
                    route ?: return
                    if (route.navigation.beginInteractivePop(isForced = route.isForced)) {
                        interactivePop = route.navigation
                    }
                }

                override fun onBackProgressed(backEvent: BackEvent) {
                    interactivePop?.updateInteractivePop(backEvent.progress.toDouble())
                }

                override fun onBackInvoked() {
                    val navigation = interactivePop
                    if (navigation == null) {
                        handleBack()
                        return
                    }
                    interactivePop = null
                    val route = BackRoute.resolve(keyWindow)
                    navigation.endInteractivePop(completes = (route as? BackRoute.Pop)?.navigation === navigation)
                    // The screen took Back for itself under the finger: the pop is put back and
                    // the Back that was made is still its to answer.
                    if (route is BackRoute.Perform) {
                        route.action()
                    }
                }

                override fun onBackCancelled() {
                    cancelBackPreview()
                }
            }
            animationCallback = callback
            updateBack()
            return
        }
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBack()
            }
        }
        backCallback = callback
        onBackPressedDispatcher.addCallback(this, callback)
        updateBack()
    }

    // What is on show changed with no transition of this module (a container swapped its children):
    // read once, after the changes of this turn of the main queue.
    internal fun setNeedsBackUpdate() {
        if (isBackUpdatePending) {
            return
        }
        isBackUpdatePending = true
        AnimationClock.post {
            isBackUpdatePending = false
            updateBack()
        }
    }

    // The app takes Back while it has a route of its own, held ones included, or a keyboard to
    // close, so only at the root does Android play its own animation and send the app to the background (Android 12+; before,
    // the app does it).
    internal fun updateBack() {
        if (!::host.isInitialized || isDestroyed) {
            return
        }
        val handles = BackRoute.resolve(keyWindow) !is BackRoute.ToSystem || isKeyboardUp || Build.VERSION.SDK_INT < 31
        backCallback?.isEnabled = handles
        if (Build.VERSION.SDK_INT < 34) {
            return
        }
        val callback = animationCallback as? OnBackAnimationCallback ?: return
        if (handles == isAnimationCallbackRegistered || interactivePop != null) {
            return
        }
        if (handles) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
        } else {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback)
        }
        isAnimationCallbackRegistered = handles
    }

    //
    // Screen protection
    //
    // Android 8-14 cannot tell a recording, so the window is secure by default: card numbers and the
    // payment password are never in a screenshot, a recording, a cast or the Recents thumbnail, and
    // an accessibility service that is not a tool for the person (Android 14+) cannot read them.
    private fun protectScreen() {
        if (isScreenCaptureAllowed()) {
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) {
            setRecentsScreenshotEnabled(false)
        }
        if (Build.VERSION.SDK_INT >= 34) {
            window.decorView.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_YES)
        }
    }

    // The application meta-data UIScreenCaptureAllowed, true only in a debug build's manifest.
    private fun isScreenCaptureAllowed(): Boolean {
        return metaData()?.getBoolean(captureAllowedKey, false) ?: false
    }

    //
    // Screen capture: UIScreen.isCaptured
    //
    // Recorded (Android 15's screen recording callback: a recording or a cast that shows this app)
    // or mirrored (a presentation display connected). Older Android cannot tell a recording.
    private fun observeCapture() {
        if (Build.VERSION.SDK_INT >= 35) {
            val callback = Consumer<Int> { state ->
                isRecorded = state == android.view.WindowManager.SCREEN_RECORDING_STATE_VISIBLE
                updateCaptured()
            }
            try {
                val state = windowManager.addScreenRecordingCallback(mainExecutor, callback)
                isRecorded = state == android.view.WindowManager.SCREEN_RECORDING_STATE_VISIBLE
                recordingCallback = callback
            } catch (error: SecurityException) {
                Log.w(logTag, "DETECT_SCREEN_RECORDING is not granted", error)
            }
        }
        val displays = getSystemService(DisplayManager::class.java)
        if (displays != null) {
            val listener = object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) = updateCaptured()
                override fun onDisplayRemoved(displayId: Int) = updateCaptured()
                override fun onDisplayChanged(displayId: Int) = updateCaptured()
            }
            displays.registerDisplayListener(listener, null)
            displayListener = listener
        }
        updateCaptured()
    }

    private fun stopObservingCapture() {
        if (Build.VERSION.SDK_INT >= 35) {
            @Suppress("UNCHECKED_CAST")
            val callback = recordingCallback as? Consumer<Int>
            if (callback != null) {
                windowManager.removeScreenRecordingCallback(callback)
            }
        }
        recordingCallback = null
        displayListener?.let { getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(it) }
        displayListener = null
    }

    private fun updateCaptured() {
        val displays = getSystemService(DisplayManager::class.java)
        val isMirrored = (displays?.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)?.isNotEmpty()) ?: false
        UIScreen.main.isCaptured = isRecorded || isMirrored
    }

    companion object {

        private const val logTag = "UIKit"
        private const val delegateKey = "UIApplicationDelegate"
        private const val defaultDelegate = "AppDelegate"
        private const val captureAllowedKey = "UIScreenCaptureAllowed"
        private const val fontScaleAllowedKey = "UIFontScaleAllowed"

        private var measuredFontScale = 1f
        private var measuredDensityDpi = 0

        // The process launched the app delegate once; a new Activity shows the same windows.
        private var isLaunched = false
        private var hasStarted = false

        internal var current: UIActivity? = null
            private set
    }
}
