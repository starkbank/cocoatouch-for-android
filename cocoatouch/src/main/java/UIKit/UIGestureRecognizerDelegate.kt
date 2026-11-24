package UIKit


interface UIGestureRecognizerDelegate {

    fun gestureRecognizerShouldBegin(gestureRecognizer: UIGestureRecognizer): Boolean {
        return true
    }

    fun gestureRecognizer(gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith: UIGestureRecognizer): Boolean {
        return false
    }

    fun gestureRecognizer(gestureRecognizer: UIGestureRecognizer, shouldReceive: UITouch): Boolean {
        return true
    }
}
