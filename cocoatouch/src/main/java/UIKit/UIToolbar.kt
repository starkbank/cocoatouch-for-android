package UIKit

import Foundation.*
import UIKit.android.makeRect
import UIKit.android.makeSize
import kotlin.math.max


// UIKit's toolbar: a 44-point bar that lays its items out in a row, a flexible space sharing out
// what is left. Each titled item is a system button in the toolbar's (or the item's) tint.
open class UIToolbar : UIView {

    private val itemViews = ArrayList<Pair<UIBarButtonItem, UIView>>()
    private var separator: UIView? = null

    constructor(frame: CGRect) : super(frame) {
        setUp()
    }

    constructor() : this(frame = CGRect(x = 0.0, y = 0.0, width = 320.0, height = 44.0))

    constructor(coder: NSCoder) : super(coder) {
        setUp()
    }

    private fun setUp() {
        val line = UIView()
        line.isUserInteractionEnabled = false
        line.backgroundColor = UIColor(white = 0.0, alpha = 0.3)
        addSubview(line)
        separator = line
        applyBackground()
    }

    open var items: List<UIBarButtonItem>? = null
        set(value) {
            field?.forEach { if (it.toolbar === this) it.toolbar = null }
            field = value?.toList()
            value?.forEach { it.toolbar = this }
            itemsDidChange()
        }

    open fun setItems(items: List<UIBarButtonItem>?, animated: Boolean) {
        this.items = items
    }

    open var barTintColor: UIColor? = null
        set(value) {
            field = value
            applyBackground()
        }

    open var isTranslucent: Boolean = true
        set(value) {
            field = value
            applyBackground()
        }

    open var barStyle: UIBarStyle = UIBarStyle.default
        set(value) {
            field = value
            applyBackground()
        }

    override val intrinsicContentSize: CGSize
        get() {
            return makeSize(UIView.noIntrinsicMetric, barHeight)
        }

    override fun sizeThatFits(size: CGSize): CGSize {
        return makeSize(if (size.width > 0 && size.width < 1e7) size.width else bounds.width, barHeight)
    }

    override fun tintColorDidChange() {
        super.tintColorDidChange()
        itemsDidChange()
    }

    override fun traitCollectionDidChange(previousTraitCollection: UITraitCollection?) {
        super.traitCollectionDidChange(previousTraitCollection)
        applyBackground()
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        placeItems()
    }

    internal fun itemsDidChange() {
        for ((_, view) in itemViews) {
            view.removeFromSuperview()
        }
        itemViews.clear()
        for (item in items ?: listOf()) {
            if (item.isFlexibleSpace || item.isFixedSpace) {
                continue
            }
            val view = item.customView ?: button(`for` = item)
            addSubview(view)
            itemViews.add(Pair(item, view))
        }
        setNeedsLayout()
        placeItems()
    }

    private fun button(`for`: UIBarButtonItem): UIButton {
        val item = `for`
        val button = UIButton(type = UIButton.ButtonType.system)
        val tint = item.tintColor ?: tintColor ?: UIView.defaultTintColor
        button.tintColor = tint
        button.titleLabel?.font = if (item.style == UIBarButtonItem.Style.done) UIFont.systemFont(ofSize = 17.0, weight = UIFont.Weight.semibold) else UIFont.systemFont(ofSize = 17.0)
        button.setTitle(item.title, `for` = UIControl.State.normal)
        button.setImage(item.image, `for` = UIControl.State.normal)
        button.isEnabled = item.isEnabled
        button.accessibilityLabel = item.accessibilityLabel
        button.addTarget(this, action = Selector("itemTapped"), `for` = UIControl.Event.touchUpInside)
        return button
    }

    private fun itemTapped(sender: UIButton) {
        val item = itemViews.firstOrNull { it.second === sender }?.first ?: return
        item.perform()
    }

    // UIKit's spacing: 16 points at the edges, 8 between items, flexible spaces sharing the rest.
    private fun placeItems() {
        val bounds = bounds
        separator?.frame = makeRect(0.0, 0.0, bounds.width, 1.0 / UIScreen.main.scale)
        val items = items ?: return
        val widths = HashMap<UIBarButtonItem, Double>()
        var used = edge * 2
        var flexibleCount = 0
        var visible = 0
        for (item in items) {
            if (item.isFlexibleSpace) {
                flexibleCount += 1
                continue
            }
            if (item.isFixedSpace) {
                used += item.width
                continue
            }
            val view = itemViews.firstOrNull { it.first === item }?.second ?: continue
            val size = view.intrinsicContentSize
            val width = if (item.width > 0) item.width else max(size.width, 0.0)
            widths[item] = width
            used += width
            visible += 1
        }
        used += gap * max(0, visible - 1)
        val flexible = if (flexibleCount > 0) max(0.0, bounds.width - used) / flexibleCount else 0.0
        var x = edge
        var previousWasItem = false
        for (item in items) {
            if (item.isFlexibleSpace) {
                x += flexible
                continue
            }
            if (item.isFixedSpace) {
                x += item.width
                continue
            }
            val view = itemViews.firstOrNull { it.first === item }?.second ?: continue
            if (previousWasItem) {
                x += gap
            }
            val width = widths[item] ?: 0.0
            val height = max(view.intrinsicContentSize.height, 0.0).takeIf { it > 0 } ?: barHeight
            view.frame = makeRect(x, (bounds.height - height) / 2, width, height)
            x += width
            previousWasItem = true
        }
    }

    private fun applyBackground() {
        val tint = barTintColor
        if (tint != null) {
            backgroundColor = tint
            return
        }
        val dark = barStyle == UIBarStyle.black || traitCollection.userInterfaceStyle == UIUserInterfaceStyle.dark
        val base = if (dark) UIColor(white = 0.11, alpha = 1.0) else UIColor(red = 249.0 / 255, green = 249.0 / 255, blue = 249.0 / 255, alpha = 1.0)
        backgroundColor = if (isTranslucent) base.withAlphaComponent(0.94) else base
    }

    private companion object {
        const val barHeight = 44.0
        const val edge = 16.0
        const val gap = 8.0
    }
}


enum class UIBarStyle(val rawValue: Int) {
    default(0),
    black(1);

    companion object {
        operator fun invoke(rawValue: Int): UIBarStyle? = entries.firstOrNull { it.rawValue == rawValue }
    }
}
