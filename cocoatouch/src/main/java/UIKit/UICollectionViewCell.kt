package UIKit

import Foundation.*
import UIKit.android.h
import UIKit.android.makeRect
import UIKit.android.w


// An item of a UICollectionView. Its content goes in contentView, which always fills the cell;
// selectedBackgroundView, when set, shows behind it while the item is highlighted or selected
// (a collection cell has no highlight of its own, as on iOS).
open class UICollectionViewCell : UIView {

    constructor(frame: CGRect) : super(frame)

    constructor() : super()

    // From a xib: the builder passes the reuse identifier in the coder, then decodes the xib's
    // content view into contentView.
    constructor(coder: NSCoder) : super(coder) {
        reuseIdentifier = coder.decodeObject(forKey = "reuseIdentifier") as? String
    }

    // The xib's reuseIdentifier, or the one the collection view dequeued the cell with.
    open var reuseIdentifier: String? = null

    private val contentViewStorage: UIView = makeContentView()

    // A xib's content view element decodes into this one; the cell keeps it filling its bounds.
    open val contentView: UIView
        get() {
            return contentViewStorage
        }

    open var backgroundView: UIView? = null
        set(value) {
            field?.removeFromSuperview()
            field = value
            if (value == null) {
                return
            }
            value.frame = makeRect(0.0, 0.0, bounds.w, bounds.h)
            value.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
            insertSubview(value, at = 0)
        }

    open var selectedBackgroundView: UIView? = null
        set(value) {
            field?.removeFromSuperview()
            field = value
            showSelectionBackground()
        }

    open var isSelected: Boolean = false
        set(value) {
            field = value
            showSelectionBackground()
        }

    open var isHighlighted: Boolean = false
        set(value) {
            field = value
            showSelectionBackground()
        }

    // Called by the collection view when it hands the cell out again, before the data source fills it.
    open fun prepareForReuse() {}

    override fun layoutSubviews() {
        super.layoutSubviews()
        val bounds = bounds
        val frame = makeRect(0.0, 0.0, bounds.w, bounds.h)
        if (contentViewStorage.frame != frame) {
            contentViewStorage.frame = frame
        }
    }

    private fun makeContentView(): UIView {
        val view = UIView(frame = makeRect(0.0, 0.0, bounds.w, bounds.h))
        view.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
        addSubview(view)
        return view
    }

    private fun showSelectionBackground() {
        val background = selectedBackgroundView ?: return
        if (!(isSelected || isHighlighted)) {
            background.removeFromSuperview()
            return
        }
        background.frame = makeRect(0.0, 0.0, bounds.w, bounds.h)
        if (background.superview !== this) {
            insertSubview(background, belowSubview = contentViewStorage)
        }
    }
}
