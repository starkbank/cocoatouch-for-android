package UIKit

import Foundation.*


// On a phone a popover is shown as a sheet; where it points from is kept for the system share
// sheet, which Android places itself.
class UIPopoverPresentationController internal constructor(
    presentedViewController: UIViewController,
    presenting: UIViewController?
) : UIPresentationController(presentedViewController, presenting) {

    var sourceView: UIView? = null

    var sourceRect: CGRect = CGRect.zero
}
