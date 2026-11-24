package UIKit

import Foundation.*


// What a Swift protocol constrained to UIViewController (`protocol P: UIViewController`) extends in
// Kotlin: `interface P : UIViewControllerProtocol`. It declares the controller members the app
// calls through such a protocol; `p.viewController` is the controller where the class is needed.
interface UIViewControllerProtocol {

    val viewController: UIViewController

    val view: UIView

    val viewIfLoaded: UIView?

    val isViewLoaded: Boolean

    fun loadViewIfNeeded()

    val parent: UIViewController?

    val children: List<UIViewController>

    val navigationController: UINavigationController?

    val presentedViewController: UIViewController?

    val presentingViewController: UIViewController?

    val isBeingPresented: Boolean

    val isBeingDismissed: Boolean

    val isMovingToParent: Boolean

    val isMovingFromParent: Boolean

    var modalPresentationStyle: UIModalPresentationStyle

    var modalTransitionStyle: UIModalTransitionStyle

    var isModalInPresentation: Boolean

    val presentationController: UIPresentationController?

    val sheetPresentationController: UISheetPresentationController?

    val transitionCoordinator: UIViewControllerTransitionCoordinator?

    val traitCollection: UITraitCollection

    fun present(viewControllerToPresent: UIViewController, animated: Boolean, completion: (() -> Unit)? = null)

    fun dismiss(animated: Boolean, completion: (() -> Unit)? = null)

    fun setNeedsStatusBarAppearanceUpdate()
}
