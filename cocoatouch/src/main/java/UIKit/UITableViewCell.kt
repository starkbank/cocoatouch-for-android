package UIKit

import Foundation.*
import UIKit.android.h
import UIKit.android.makeRect
import UIKit.android.w


// A row of a UITableView. Its content goes in contentView, which always fills the cell; behind it
// the selected background shows while the row is highlighted or selected (unless selectionStyle is
// .none), and the table's separator line is drawn over its bottom edge.
open class UITableViewCell : UIView {

    constructor(style: CellStyle, reuseIdentifier: String?) : super() {
        this.style = style
        this.reuseIdentifier = reuseIdentifier
    }

    constructor(frame: CGRect) : super(frame)

    constructor() : super()

    // From a xib: the builder passes the reuse identifier in the coder, then decodes the xib's
    // tableViewCellContentView into contentView.
    constructor(coder: NSCoder) : super(coder) {
        reuseIdentifier = coder.decodeObject(forKey = "reuseIdentifier") as? String
    }

    var style: CellStyle = CellStyle.default
        private set

    // The xib's reuseIdentifier, or the one the table dequeued the cell with.
    open var reuseIdentifier: String? = null

    private val contentViewStorage: UIView = makeContentView()

    // A xib's content view element decodes into this one; the cell keeps it filling its bounds.
    open val contentView: UIView
        get() {
            return contentViewStorage
        }

    open var selectionStyle: SelectionStyle = SelectionStyle.default

    open var indentationWidth: CGFloat = 10.0

    open var indentationLevel: Int = 0

    open var accessoryType: AccessoryType = AccessoryType.none

    open var separatorInset: UIEdgeInsets = UIEdgeInsets(top = 0.0, left = 16.0, bottom = 0.0, right = 0.0)

    open var backgroundView: UIView? = null
        set(value) {
            field?.removeFromSuperview()
            field = value
            if (value == null) {
                return
            }
            value.frame = bounds
            value.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
            insertSubview(value, at = 0)
        }

    // Shown under contentView while highlighted or selected; a light gray one when none is set.
    open var selectedBackgroundView: UIView? = null
        set(value) {
            field?.removeFromSuperview()
            field = value
            showSelectionBackground()
        }

    open var isSelected: Boolean
        get() {
            return selectedStorage
        }
        set(value) {
            setSelected(value, animated = false)
        }

    open var isHighlighted: Boolean
        get() {
            return highlightedStorage
        }
        set(value) {
            setHighlighted(value, animated = false)
        }

    private var selectedStorage = false
    private var highlightedStorage = false

    open fun setSelected(selected: Boolean, animated: Boolean) {
        selectedStorage = selected
        showSelectionBackground()
    }

    open fun setHighlighted(highlighted: Boolean, animated: Boolean) {
        highlightedStorage = highlighted
        showSelectionBackground()
    }

    // Called by the table when it hands the cell out again, before the data source fills it.
    open fun prepareForReuse() {}

    override fun layoutSubviews() {
        super.layoutSubviews()
        val bounds = bounds
        val content = contentViewStorage
        if (content.frame != bounds) {
            content.frame = makeRect(0.0, 0.0, bounds.w, bounds.h)
        }
        placeSeparator()
    }

    //
    // For UITableView
    //
    private var separatorLayer: CALayer? = null
    private var separatorShown = false
    private var separatorColor: UIColor? = null
    private var tableSeparatorInset: UIEdgeInsets = UIEdgeInsets.zero

    internal fun showSeparator(shown: Boolean, color: UIColor?, inset: UIEdgeInsets) {
        separatorShown = shown
        separatorColor = color
        tableSeparatorInset = inset
        placeSeparator()
    }

    //
    // Private
    //
    private var defaultSelectedBackground: UIView? = null

    private fun makeContentView(): UIView {
        val view = UIView(frame = bounds)
        view.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
        addSubview(view)
        return view
    }

    private fun showSelectionBackground() {
        val shows = (selectedStorage || highlightedStorage) && selectionStyle != SelectionStyle.none
        val custom = selectedBackgroundView
        val background = custom ?: if (shows) defaultBackground() else defaultSelectedBackground
        if (custom != null) {
            defaultSelectedBackground?.removeFromSuperview()
        }
        if (background == null) {
            return
        }
        if (!shows) {
            background.removeFromSuperview()
            return
        }
        background.frame = makeRect(0.0, 0.0, bounds.w, bounds.h)
        if (background.superview !== this) {
            insertSubview(background, belowSubview = contentViewStorage)
        }
    }

    private fun defaultBackground(): UIView {
        val existing = defaultSelectedBackground
        if (existing != null) {
            return existing
        }
        val view = UIView()
        view.backgroundColor = UIColor(red = 0.82, green = 0.82, blue = 0.84, alpha = 1.0)
        view.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
        defaultSelectedBackground = view
        return view
    }

    private fun placeSeparator() {
        if (!separatorShown) {
            separatorLayer?.isHidden = true
            return
        }
        val line = separatorLayer ?: CALayer().also { separatorLayer = it }
        if (layer.sublayerList.lastOrNull() !== line) {
            line.removeFromSuperlayer()
            layer.addSublayer(line)
        }
        val thickness = 1.0 / UIScreen.main.scale
        val inset = tableSeparatorInset
        val bounds = bounds
        line.isHidden = false
        line.backgroundColor = (separatorColor ?: UIColor.separator).cgColor
        line.frame = makeRect(inset.left, bounds.h - thickness, bounds.w - inset.left - inset.right, thickness)
    }

    //
    // Nested types
    //
    enum class CellStyle(val rawValue: Int) {
        default(0),
        value1(1),
        value2(2),
        subtitle(3);

        companion object {
            operator fun invoke(rawValue: Int): CellStyle? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    enum class SelectionStyle(val rawValue: Int) {
        none(0),
        blue(1),
        gray(2),
        default(3);

        companion object {
            operator fun invoke(rawValue: Int): SelectionStyle? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    enum class SeparatorStyle(val rawValue: Int) {
        none(0),
        singleLine(1),
        singleLineEtched(2);

        companion object {
            operator fun invoke(rawValue: Int): SeparatorStyle? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    enum class AccessoryType(val rawValue: Int) {
        none(0),
        disclosureIndicator(1),
        detailDisclosureButton(2),
        checkmark(3),
        detailButton(4);

        companion object {
            operator fun invoke(rawValue: Int): AccessoryType? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }
}
