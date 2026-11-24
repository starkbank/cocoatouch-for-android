package UIKit

import Foundation.*
import UIKit.android.UIActivityIndicatorSpinner
import UIKit.android.makeSize


// UIKit's spinner: eight spokes that turn while it animates, 20 points (medium) or 37 (large).
// A stopped spinner that hidesWhenStopped is hidden, as on iOS.
open class UIActivityIndicatorView : UIView {

    private lateinit var spinner: UIActivityIndicatorSpinner

    constructor(style: Style) : super(frame = CGRect(x = 0.0, y = 0.0, width = style.side, height = style.side)) {
        this.style = style
        setUp()
    }

    constructor(frame: CGRect) : super(frame) {
        setUp()
    }

    constructor() : this(style = Style.medium)

    constructor(coder: NSCoder) : super(coder) {
        setUp()
    }

    private fun setUp() {
        isUserInteractionEnabled = false
        spinner = UIActivityIndicatorSpinner(widget.context, this)
        widget.installNativeView(spinner)
        isHidden = hidesWhenStopped
    }

    open var style: Style = Style.medium
        set(value) {
            field = value
            invalidateIntrinsicContentSize()
            if (::spinner.isInitialized) {
                spinner.invalidate()
            }
        }

    // Swift's `UIColor!`: non-null here.
    open var color: UIColor = UIColor(red = 60.0 / 255, green = 60.0 / 255, blue = 67.0 / 255, alpha = 0.6)
        set(value) {
            field = value
            spinner.invalidate()
        }

    open var hidesWhenStopped: Boolean = true
        set(value) {
            field = value
            if (value && !isAnimating) {
                isHidden = true
            }
        }

    open var isAnimating: Boolean = false
        protected set

    open fun startAnimating() {
        if (isAnimating) {
            return
        }
        isAnimating = true
        isHidden = false
        spinner.animationDidChange()
    }

    open fun stopAnimating() {
        if (!isAnimating) {
            return
        }
        isAnimating = false
        if (hidesWhenStopped) {
            isHidden = true
        }
        spinner.animationDidChange()
    }

    override val intrinsicContentSize: CGSize
        get() {
            return makeSize(style.side, style.side)
        }

    override fun sizeThatFits(size: CGSize): CGSize {
        return makeSize(style.side, style.side)
    }

    enum class Style(val rawValue: Int, internal val side: CGFloat) {
        medium(100, 20.0),
        large(101, 37.0),
        whiteLarge(0, 37.0),
        white(1, 20.0),
        gray(2, 20.0);

        companion object {
            operator fun invoke(rawValue: Int): Style? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }
}
