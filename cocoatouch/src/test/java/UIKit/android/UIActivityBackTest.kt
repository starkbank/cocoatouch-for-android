package UIKit.android

import UIKit.UIAdaptivePresentationControllerDelegate
import UIKit.UIModalPresentationStyle
import UIKit.UINavigationController
import UIKit.UIPresentationController
import UIKit.UITextField
import UIKit.UIViewController
import android.os.Build
import android.window.BackEvent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config


// Android's Back over UIKit: the route is what is on show, the permission is the app's, and a route
// that is not allowed is held, never passed on to what is behind it. Android 13 goes through
// AndroidX's dispatcher, Android 14 and 15 through the platform's, with the pop under the finger.
// Back comes as Android delivers it, to the callback registered on the window's dispatcher: a real
// finger on a device is not part of these tests.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 33, 34, 35])
class UIActivityBackTest {

    private class PolicyController : CountingController(), UIBackPolicyProvider {

        var policy: UIBackPolicy = UIBackPolicy.automatic

        override fun backPolicy(): UIBackPolicy {
            return policy
        }
    }

    private class SheetDelegate : UIAdaptivePresentationControllerDelegate {

        var attempts = 0
        var dismissals = 0

        override fun presentationControllerDidAttemptToDismiss(presentationController: UIPresentationController) {
            attempts += 1
        }

        override fun presentationControllerDidDismiss(presentationController: UIPresentationController) {
            dismissals += 1
        }
    }

    private lateinit var controller: ActivityController<UIActivity>
    private val first = CountingController()
    private val second = CountingController()

    private val activity: UIActivity
        get() {
            return controller.get()
        }

    @Before
    fun setUp() {
        resetProcess()
        controller = launchActivity()
        controller.start().resume().visible()
    }

    @After
    fun tearDown() {
        controller.pause().stop().destroy()
        resetProcess()
    }

    private fun pushed(): UINavigationController {
        val navigation = UINavigationController(rootViewController = first)
        showWindow(navigation)
        navigation.pushViewController(second, animated = false)
        idle()
        return navigation
    }

    private fun setSwipeBack(navigation: UINavigationController, isEnabled: Boolean) {
        navigation.interactivePopGestureRecognizer?.isEnabled = isEnabled
        navigation.interactiveContentPopGestureRecognizer?.isEnabled = isEnabled
    }

    // At the root Back is Android's own. Before Android 12 the app takes it there too, and sends
    // the task to the background itself.
    private fun assertLeavesBackToAndroid() {
        if (Build.VERSION.SDK_INT < 31) {
            return
        }
        assertFalse(appTakesBack(activity))
    }

    private fun assertInForeground() {
        assertFalse(Shadows.shadowOf(activity).isTaskMovedToBack)
        assertFalse(activity.isFinishing)
    }

    @Test
    fun atTheRootAndroidTakesBack() {
        showWindow(UINavigationController(rootViewController = first))

        assertLeavesBackToAndroid()
        if (Build.VERSION.SDK_INT >= 31) {
            return
        }
        pressBack(activity)
        assertTrue(Shadows.shadowOf(activity).isTaskMovedToBack)
        assertFalse(activity.isFinishing)
    }

    @Test
    fun aStackChangedUnderTheSameTopIsFound() {
        val navigation = UINavigationController(rootViewController = second)
        showWindow(navigation)
        assertLeavesBackToAndroid()

        navigation.setViewControllers(listOf(first, second), animated = false)
        idle()

        assertTrue(appTakesBack(activity))
        pressBack(activity)
        assertEquals(listOf<UIViewController>(first), navigation.viewControllers)
        assertInForeground()
    }

    @Test
    fun aScreenThatIsHiddenDoesNotAnswer() {
        val tabs = CountingController()
        val shown = PolicyController()
        val hidden = PolicyController()
        showWindow(tabs)
        for (tab in listOf(shown, hidden)) {
            tabs.addChild(tab)
            tabs.view.addSubview(tab.view)
            tab.didMove(toParent = tabs)
        }
        hidden.view.isHidden = true
        hidden.policy = UIBackPolicy.hold
        tabs.setNeedsBackPolicyUpdate()

        assertLeavesBackToAndroid()

        hidden.view.isHidden = false
        tabs.setNeedsBackPolicyUpdate()

        assertTrue(appTakesBack(activity))
        pressBack(activity)
        assertInForeground()
    }

    @Test
    fun anInputViewAtTheRootIsClosedBeforeTheAppIsLeft() {
        showWindow(first)
        val field = UITextField()
        first.view.addSubview(field)
        assertTrue(field.becomeFirstResponder())
        Keyboard.imeWillMove(to = 216.0, duration = 0.0)
        idle()

        assertTrue(appTakesBack(activity))
        pressBack(activity)

        assertFalse(field.isFirstResponder)
        assertInForeground()

        Keyboard.imeWillMove(to = 0.0, duration = 0.0)
        idle()
        assertLeavesBackToAndroid()
    }

    @Test
    fun aSwipeAndroidStartsTwiceIsOnePop() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        val navigation = pushed()

        startBackSwipe(activity, BackEvent.EDGE_LEFT)
        val callback = startBackSwipe(activity, BackEvent.EDGE_RIGHT)
        callback.onBackInvoked()
        idle()

        assertEquals(listOf<UIViewController>(first), navigation.viewControllers)
        assertEquals(1, second.didDisappear)
        assertNull(second.parent)
        assertInForeground()
    }

    @Test
    fun aScreenThatTakesBackUnderTheFingerAnswersIt() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        val home = PolicyController()
        val detail = PolicyController()
        val navigation = UINavigationController(rootViewController = home)
        showWindow(navigation)
        navigation.pushViewController(detail, animated = false)
        idle()
        var steps = 0

        val callback = startBackSwipe(activity, BackEvent.EDGE_LEFT)
        detail.policy = UIBackPolicy.perform { steps += 1 }
        callback.onBackInvoked()
        idle()

        assertEquals(1, steps)
        assertEquals(listOf<UIViewController>(home, detail), navigation.viewControllers)
        assertEquals(0, detail.didDisappear)
        assertEquals(0.0, detail.view.transform.tx, 1e-9)
    }

    @Test
    fun aPushedScreenPopsOnce() {
        val navigation = pushed()
        assertTrue(appTakesBack(activity))

        pressBack(activity)

        assertEquals(listOf<UIViewController>(first), navigation.viewControllers)
        assertEquals(1, second.didDisappear)
        assertEquals(2, first.didAppear)
        assertNull(second.parent)
        assertNotNull(first.view.window)
        assertLeavesBackToAndroid()
        assertInForeground()
    }

    @Test
    fun aSwipeFromEitherEdgePopsUnderTheFinger() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        val navigation = pushed()

        val callback = startBackSwipe(activity, BackEvent.EDGE_LEFT)
        assertEquals(2, first.willAppear)
        assertEquals(1, second.willDisappear)
        assertEquals(2, navigation.viewControllers.size)
        callback.onBackInvoked()
        idle()
        assertEquals(listOf<UIViewController>(first), navigation.viewControllers)
        assertEquals(2, first.didAppear)
        assertEquals(1, second.didDisappear)

        val third = CountingController()
        navigation.pushViewController(third, animated = false)
        idle()
        swipeBack(activity, BackEvent.EDGE_RIGHT, commits = true)

        assertEquals(listOf<UIViewController>(first), navigation.viewControllers)
        assertEquals(1, third.didDisappear)
        assertEquals(3, first.didAppear)
        assertInForeground()
    }

    @Test
    fun aSwipeTakenBackLeavesTheScreenAndTheNextOnePops() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        val navigation = pushed()

        swipeBack(activity, BackEvent.EDGE_LEFT, commits = false)
        swipeBack(activity, BackEvent.EDGE_LEFT, commits = false)

        assertEquals(listOf<UIViewController>(first, second), navigation.viewControllers)
        assertNotNull(second.view.window)
        assertNull(first.view.window)
        assertEquals(0.0, second.view.transform.tx, 1e-9)
        assertEquals(0, second.didDisappear)

        swipeBack(activity, BackEvent.EDGE_LEFT, commits = true)

        assertEquals(listOf<UIViewController>(first), navigation.viewControllers)
        assertEquals(1, second.didDisappear)
        assertNull(second.parent)
        assertInForeground()
    }

    @Test
    fun aScreenThatTurnsItsSwipeOffIsHeldNotLeft() {
        val navigation = pushed()
        setSwipeBack(navigation, isEnabled = false)

        assertTrue(appTakesBack(activity))
        pressBack(activity)
        pressBack(activity)

        assertEquals(listOf<UIViewController>(first, second), navigation.viewControllers)
        assertEquals(0, second.didDisappear)
        assertInForeground()

        setSwipeBack(navigation, isEnabled = true)
        pressBack(activity)

        assertEquals(listOf<UIViewController>(first), navigation.viewControllers)
    }

    @Test
    fun aWriteThatBeginsUnderTheFingerPutsThePreviewBack() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        val navigation = pushed()

        val callback = startBackSwipe(activity, BackEvent.EDGE_LEFT)
        setSwipeBack(navigation, isEnabled = false)
        callback.onBackInvoked()
        idle()

        assertEquals(listOf<UIViewController>(first, second), navigation.viewControllers)
        assertNotNull(second.view.window)
        assertNull(first.view.window)
        assertEquals(0.0, second.view.transform.tx, 1e-9)
        assertEquals(0, second.didDisappear)

        setSwipeBack(navigation, isEnabled = true)
        pressBack(activity)

        assertEquals(listOf<UIViewController>(first), navigation.viewControllers)
    }

    @Test
    fun aPreviewAndroidNeverEndedIsPutBackWhenTheAppStops() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        val navigation = pushed()

        startBackSwipe(activity, BackEvent.EDGE_LEFT)
        controller.pause().stop()
        idle()

        assertEquals(listOf<UIViewController>(first, second), navigation.viewControllers)
        assertNull(first.view.window)
        controller.start().resume()
        pressBack(activity)
        assertEquals(listOf<UIViewController>(first), navigation.viewControllers)
    }

    @Test
    fun aHeldNavigationInASheetKeepsTheSheet() {
        val root = CountingController()
        showWindow(root)
        val navigation = UINavigationController(rootViewController = first)
        navigation.modalPresentationStyle = UIModalPresentationStyle.pageSheet
        root.present(navigation, animated = false)
        navigation.pushViewController(second, animated = false)
        idle()
        setSwipeBack(navigation, isEnabled = false)

        pressBack(activity)

        assertSame(navigation, root.presentedViewController)
        assertEquals(listOf<UIViewController>(first, second), navigation.viewControllers)

        setSwipeBack(navigation, isEnabled = true)
        pressBack(activity)
        assertSame(navigation, root.presentedViewController)
        assertEquals(listOf<UIViewController>(first), navigation.viewControllers)

        pressBack(activity)
        assertNull(root.presentedViewController)
        assertLeavesBackToAndroid()
        assertInForeground()
    }

    @Test
    fun aSheetItsControllerHoldsIsToldAndStays() {
        val root = CountingController()
        showWindow(root)
        val sheet = CountingController()
        val delegate = SheetDelegate()
        sheet.modalPresentationStyle = UIModalPresentationStyle.pageSheet
        sheet.presentationController?.delegate = delegate
        sheet.isModalInPresentation = true
        root.present(sheet, animated = false)
        idle()

        pressBack(activity)

        assertSame(sheet, root.presentedViewController)
        assertEquals(1, delegate.attempts)
        assertEquals(0, delegate.dismissals)

        sheet.isModalInPresentation = false
        pressBack(activity)

        assertNull(root.presentedViewController)
        assertEquals(1, delegate.dismissals)
        assertEquals(1, sheet.didDisappear)
    }

    @Test
    fun aFullScreenFlowGoesByItsPolicy() {
        val root = CountingController()
        showWindow(root)
        val flow = PolicyController()
        var steps = 0
        flow.modalPresentationStyle = UIModalPresentationStyle.fullScreen
        root.present(flow, animated = false)
        idle()

        assertTrue(appTakesBack(activity))
        pressBack(activity)
        assertSame(flow, root.presentedViewController)

        flow.policy = UIBackPolicy.perform { steps += 1 }
        pressBack(activity)
        assertEquals(1, steps)
        assertSame(flow, root.presentedViewController)

        flow.policy = UIBackPolicy.hold
        pressBack(activity)
        assertEquals(1, steps)

        flow.policy = UIBackPolicy.perform { flow.dismiss(animated = false) }
        pressBack(activity)
        assertNull(root.presentedViewController)
        assertEquals(1, flow.didDisappear)
        assertInForeground()
    }

    @Test
    fun aPolicyPopsWithTheSwipeOffAndLeavesTheRootToAndroid() {
        val home = PolicyController()
        val detail = PolicyController()
        val navigation = UINavigationController(rootViewController = home)
        showWindow(navigation)
        navigation.pushViewController(detail, animated = false)
        idle()
        setSwipeBack(navigation, isEnabled = false)
        detail.policy = UIBackPolicy.pop

        pressBack(activity)
        assertEquals(listOf<UIViewController>(home), navigation.viewControllers)
        assertLeavesBackToAndroid()

        home.policy = UIBackPolicy.hold
        home.setNeedsBackPolicyUpdate()
        assertTrue(appTakesBack(activity))
        pressBack(activity)
        assertInForeground()

        home.policy = UIBackPolicy.system
        home.setNeedsBackPolicyUpdate()
        assertLeavesBackToAndroid()
    }

    @Test
    fun aNavigationAContainerShowsLaterIsFound() {
        val menu = CountingController()
        showWindow(menu)
        assertLeavesBackToAndroid()

        val navigation = UINavigationController(rootViewController = first)
        navigation.pushViewController(second, animated = false)
        menu.addChild(navigation)
        menu.view.addSubview(navigation.view)
        navigation.didMove(toParent = menu)
        idle()

        assertTrue(appTakesBack(activity))
        pressBack(activity)
        assertEquals(listOf<UIViewController>(first), navigation.viewControllers)
        assertLeavesBackToAndroid()
    }

    @Test
    fun theKeyboardGoesFirst() {
        val navigation = pushed()
        val field = UITextField()
        second.view.addSubview(field)
        assertTrue(field.becomeFirstResponder())
        Keyboard.imeWillMove(to = 300.0, duration = 0.0)

        pressBack(activity)

        assertFalse(field.isFirstResponder)
        assertEquals(listOf<UIViewController>(first, second), navigation.viewControllers)

        Keyboard.imeWillMove(to = 0.0, duration = 0.0)
        pressBack(activity)

        assertEquals(listOf<UIViewController>(first), navigation.viewControllers)
    }
}
