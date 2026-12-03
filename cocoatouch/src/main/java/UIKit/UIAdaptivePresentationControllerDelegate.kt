package UIKit


// Told about a sheet the person tries to close with a swipe down, a tap outside it or the system
// back: asked first, then told it went or that it was held (isModalInPresentation).
interface UIAdaptivePresentationControllerDelegate {

    fun presentationControllerShouldDismiss(presentationController: UIPresentationController): Boolean {
        return true
    }

    fun presentationControllerWillDismiss(presentationController: UIPresentationController) {}

    fun presentationControllerDidDismiss(presentationController: UIPresentationController) {}

    fun presentationControllerDidAttemptToDismiss(presentationController: UIPresentationController) {}
}
