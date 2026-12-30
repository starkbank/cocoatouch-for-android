package UIKit.android

import UIKit.UIViewController


// What Android's Back does while a controller is on show. UIKit has no Back, so by default it does
// what a swipe would on iOS (automatic). A controller that implements UIBackPolicyProvider answers
// for the screen it shows: the innermost one on show that answers anything but automatic decides.
sealed class UIBackPolicy {

    // UIKit's own gestures: the navigation on show pops while its swipe back is enabled and held
    // otherwise, a sheet closes if it may, a full screen presentation is held, and at the root
    // Android sends the app to the background.
    object automatic : UIBackPolicy()

    // The navigation on show pops even with its swipe back disabled (a screen that turns the swipe
    // off for its own gestures and still has a back button); held when it has nothing under its top.
    object pop : UIBackPolicy()

    // Nothing happens: a write under way, a step that may not be left.
    object hold : UIBackPolicy()

    // Android's own: the app goes to the background, as at the root.
    object system : UIBackPolicy()

    // The app's own, run once for each Back: the previous step of a flow, a close that asks first.
    class perform(val action: () -> Unit) : UIBackPolicy()
}


interface UIBackPolicyProvider {

    // Asked when Back starts and again before it is carried out, and whenever what is on show
    // changes: it answers for the state now and changes nothing.
    fun backPolicy(): UIBackPolicy
}


// The answer of backPolicy() changed with no push, pop, presentation or dismissal. Android is told
// whether the app takes Back before the gesture starts, so a policy that starts or stops answering
// `system` says so here.
fun UIViewController.setNeedsBackPolicyUpdate() {
    UIActivity.current?.updateBack()
}
