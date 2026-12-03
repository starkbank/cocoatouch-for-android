package UIKit

import Foundation.*
import UIKit.android.UIViewLayout
import UIKit.autolayout.LayoutEngine
import UIKit.android.UIActivity as AndroidActivity


// A UIView at the top of a hierarchy, hidden until made visible, as on iOS. A visible window of the
// scene is shown by the Activity, which gives it its size, its safe area (system bars, cutout) and
// the keyboard. Its subviews: the root controller's view, then one container per presentation.
open class UIWindow : UIView {

    constructor(frame: CGRect) : super(frame) {
        super.isHidden = true
        // Where Android's focus goes when a text field resigns (clearFocus gives it to the first
        // focusable view outside touch mode), instead of back to that field.
        widget.isFocusable = true
        // Focused out of touch mode (a key typed with no field focused, a hardware keyboard), Android
        // would grey the whole window with its default focus highlight; UIKit has none.
        widget.defaultFocusHighlightEnabled = false
        val style = UIApplication.shared.declaredUserInterfaceStyle
        if (style != UIUserInterfaceStyle.unspecified) {
            overrideUserInterfaceStyle = style
        }
    }

    constructor() : this(frame = CGRect.zero)

    constructor(windowScene: UIWindowScene) : this(frame = windowScene.screen.bounds) {
        this.windowScene = windowScene
    }

    open var windowScene: UIWindowScene? = null
        set(value) {
            if (value === field) {
                return
            }
            field?.remove(this)
            field = value
            value?.add(this)
        }

    open val screen: UIScreen
        get() {
            return windowScene?.screen ?: UIScreen.main
        }

    open val isKeyWindow: Boolean
        get() {
            return UIApplication.shared.keyWindow === this
        }

    // Swapping the root takes the old controller's view off (it disappears and, once nobody holds
    // it, is released) and puts the new one's under any presentation, filling the window.
    open var rootViewController: UIViewController? = null
        set(value) {
            val old = field
            if (old === value) {
                return
            }
            val isShown = !isHidden
            if (isShown) {
                widget.rememberPictureBeforeChange()
            }
            if (old != null) {
                if (isShown) {
                    old.beginDisappearing(animated = false)
                }
                old.viewIfLoaded?.let { if (it.superview === this) it.removeFromSuperview() }
                if (old.appearState == UIViewController.AppearState.disappearing) {
                    old.endAppearanceTransition()
                }
                old.rootOfWindow = null
                old.scheduleDeinitCheck()
            }
            if (value != null) {
                value.rootOfWindow?.let { if (it !== this) it.rootViewController = null }
            }
            field = value
            if (value == null) {
                return
            }
            value.rootOfWindow = this
            val view = value.view
            view.frame = bounds
            view.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
            insertSubview(view, at = 0)
            if (isShown) {
                value.beginAppearing(animated = false)
                value.endAppearanceTransition()
            }
            AndroidActivity.current?.presentationsDidChange()
        }

    open fun makeKey() {
        val application = UIApplication.shared
        if (application.keyWindow === this) {
            return
        }
        application.keyWindow = this
    }

    // A window made with a frame and no scene joins the app's one scene here, so the app's lookups
    // of the key window (through connectedScenes) find it.
    open fun makeKeyAndVisible() {
        if (windowScene == null) {
            windowScene = UIApplication.shared.windowScene
        }
        makeKey()
        isHidden = false
    }

    override var isHidden: Boolean
        get() {
            return super.isHidden
        }
        set(value) {
            if (value == super.isHidden) {
                return
            }
            super.isHidden = value
            visibilityDidChange()
        }

    private val windowUndoManager by lazy { UndoManager() }

    // The window's: what the responders under it register their undo with.
    override val undoManager: UndoManager?
        get() {
            return windowUndoManager
        }

    override val next: UIResponder?
        get() {
            return UIApplication.shared
        }

    override fun layoutSubviews() {
        super.layoutSubviews()
        for (presentation in presentations()) {
            presentation.layoutPresentedView()
        }
    }

    //
    // For the controllers and the Activity
    //
    // The root, then each controller presented over it.
    internal fun shownControllers(): List<UIViewController> {
        val result = ArrayList<UIViewController>()
        var current = rootViewController
        while (current != null) {
            result.add(current)
            current = current.presentedStorage
        }
        return result
    }

    internal fun presentations(): List<UIPresentationController> {
        return shownControllers().drop(1).mapNotNull { it.presentationStorage }
    }

    // Shown: what is on the window appears; hidden: it disappears, and the key goes to another
    // visible window of the scene.
    private fun visibilityDidChange() {
        val isShown = !isHidden
        for (controller in shownControllers()) {
            val view = (if (controller.rootOfWindow === this) controller.viewIfLoaded else controller.presentationStorage?.containerView) ?: continue
            if (view.superview !== this) {
                continue
            }
            if (isShown) {
                controller.beginAppearing(animated = false)
                controller.endAppearanceTransition()
                continue
            }
            controller.beginDisappearing(animated = false)
            controller.endAppearanceTransition()
        }
        if (!isShown && isKeyWindow) {
            UIApplication.shared.keyWindow = windowScene?.windows?.lastOrNull { it !== this && !it.isHidden }
        }
        AndroidActivity.current?.windowVisibilityDidChange(this)
    }

    // From the Activity: the system bars and the cutout.
    internal fun setSafeAreaInsets(insets: UIEdgeInsets) {
        UIViewLayout.setSafeAreaInsets(this, insets)
    }

    // From the Activity, inside the keyboard's animation: its frame in this window, null when down.
    internal fun keyboardFrameDidChange(frame: CGRect?) {
        LayoutEngine.setKeyboardFrame(this, frame)
        val height = if (frame == null) 0.0 else maxOf(bounds.size.height - frame.minY, 0.0)
        for (presentation in presentations()) {
            presentation.keyboardDidChange(height)
        }
        layoutIfNeeded()
    }

    // The controller that says how the status bar looks: the topmost one covering the screen, down
    // through childForStatusBarStyle. Over a sheet that pushed the screen back, the bar is light.
    internal fun statusBarStyle(): UIStatusBarStyle {
        var top = rootViewController ?: return UIStatusBarStyle.default
        while (true) {
            val presented = top.presentedStorage ?: break
            val presentation = presented.presentationStorage ?: break
            if (presentation is UISheetPresentationController) {
                if (presentation.isPushingBackPresenter) {
                    return UIStatusBarStyle.lightContent
                }
                break
            }
            top = presented
        }
        var visited = 0
        while (visited < 32) {
            top = top.childForStatusBarStyle ?: break
            visited += 1
        }
        return top.preferredStatusBarStyle
    }
}
