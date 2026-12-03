package UIKit

import Foundation.*


// Every method is optional, as in Apple's protocol: the defaults do what an unimplemented one does.
interface UIScrollViewDelegate {

    fun scrollViewDidScroll(scrollView: UIScrollView) {}

    fun scrollViewWillBeginDragging(scrollView: UIScrollView) {}

    fun scrollViewDidEndDragging(scrollView: UIScrollView, willDecelerate: Boolean) {}

    fun scrollViewWillBeginDecelerating(scrollView: UIScrollView) {}

    fun scrollViewDidEndDecelerating(scrollView: UIScrollView) {}

    fun scrollViewDidEndScrollingAnimation(scrollView: UIScrollView) {}

    fun viewForZooming(`in`: UIScrollView): UIView? {
        return null
    }

    fun scrollViewWillBeginZooming(scrollView: UIScrollView, with: UIView?) {}

    fun scrollViewDidZoom(scrollView: UIScrollView) {}

    fun scrollViewDidEndZooming(scrollView: UIScrollView, with: UIView?, atScale: CGFloat) {}
}
