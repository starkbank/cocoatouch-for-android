package UIKit

import Foundation.*
import UIKit.android.makeRect
import UIKit.android.makeSize
import UIKit.autolayout.LayoutContentHooks
import kotlin.math.max
import kotlin.math.min


// UIKit's button. Its content is real subviews, as on iOS: a background view, `imageView` and
// `titleLabel`, placed by the button in layoutSubviews, so constraints and tests can reach them.
//
// A button with a `configuration` draws what the configuration says, resolved for its state as
// iOS does (dimmed when disabled, lighter when highlighted; a foregroundColor in the attributed
// title wins over both). `configuration` is a value: its getter gives a copy bound to the button,
// so `button.configuration?.baseForegroundColor = c` and `button.configuration?.attributedTitle?.
// foregroundColor = c` change the button, as Swift's write-through does; the setter stores a copy.
// The update handler runs when the state, the configuration or the tint changes (setting the
// configuration from inside it does not run it again).
//
// A button without one uses the per-state API (setTitle(_:for:) and the like). The per-state titles
// are ignored while a configuration is set, as a xib's `<state>` title of a configured button is.
open class UIButton : UIControl, LayoutContentHooks {

    val buttonType: ButtonType

    private var configurationStorage: Configuration? = null
    private var isUpdatingConfiguration = false
    private val titles = HashMap<Int, String>()
    private val attributedTitles = HashMap<Int, NSAttributedString>()
    private val titleColors = HashMap<Int, UIColor>()
    private val images = HashMap<Int, UIImage>()
    private var backgroundView: UIView? = null
    private var titleLabelStorage: UILabel? = null
    private var imageViewStorage: UIImageView? = null
    private var spinner: UIActivityIndicatorView? = null
    private var appearance: Appearance? = null
    private var accessibilityElementStorage: Boolean? = null
    private var accessibilityTraitsStorage: UIAccessibilityTraits? = null

    constructor(frame: CGRect) : super(frame) {
        buttonType = ButtonType.custom
        setUp()
    }

    constructor() : this(frame = CGRect.zero)

    constructor(type: ButtonType) : super(frame = CGRect.zero) {
        buttonType = type
        setUp()
    }

    constructor(configuration: Configuration) : super(frame = CGRect.zero) {
        buttonType = ButtonType.plain
        setUp()
        this.configuration = configuration
    }

    // A xib's button is custom unless the builder put its `buttonType` in the coder.
    constructor(coder: NSCoder) : super(coder) {
        buttonType = ButtonType.from(coder.decodeObject(forKey = "buttonType"))
        setUp()
    }

    private fun setUp() {
        widget.accessibilityDidChange()
        render()
    }

    //
    // Configuration
    //
    open var configuration: Configuration?
        get() {
            val stored = configurationStorage ?: return null
            val copy = stored.copy()
            copy.writeBack = { this.configuration = it }
            return copy
        }
        set(value) {
            configurationStorage = value?.copy()
            if (isUpdatingConfiguration) {
                return render()
            }
            setNeedsUpdateConfiguration()
        }

    open var configurationUpdateHandler: ((UIButton) -> Unit)? = null
        set(value) {
            field = value
            setNeedsUpdateConfiguration()
        }

    open var automaticallyUpdatesConfiguration: Boolean = true
        set(value) {
            field = value
            render()
        }

    // UIKit coalesces these to the next layout pass; here the update runs at once, which leaves
    // the same button and keeps what a test reads right after a state change current.
    open fun setNeedsUpdateConfiguration() {
        if (isUpdatingConfiguration) {
            return
        }
        isUpdatingConfiguration = true
        try {
            updateConfiguration()
        } finally {
            isUpdatingConfiguration = false
        }
        render()
    }

    open fun updateConfiguration() {
        configurationUpdateHandler?.invoke(this)
    }

    //
    // Per-state content (a button without a configuration)
    //
    open fun setTitle(title: String?, `for`: UIControl.State) {
        if (title == null) {
            titles.remove(`for`.rawValue)
        } else {
            titles[`for`.rawValue] = title
        }
        render()
    }

    open fun title(`for`: UIControl.State): String? {
        return titles[`for`.rawValue] ?: titles[UIControl.State.normal.rawValue]
    }

    open fun setAttributedTitle(title: NSAttributedString?, `for`: UIControl.State) {
        if (title == null) {
            attributedTitles.remove(`for`.rawValue)
        } else {
            attributedTitles[`for`.rawValue] = NSAttributedString(attributedString = title)
        }
        render()
    }

    open fun attributedTitle(`for`: UIControl.State): NSAttributedString? {
        return attributedTitles[`for`.rawValue] ?: attributedTitles[UIControl.State.normal.rawValue]
    }

    open fun setTitleColor(color: UIColor?, `for`: UIControl.State) {
        if (color == null) {
            titleColors.remove(`for`.rawValue)
        } else {
            titleColors[`for`.rawValue] = color
        }
        render()
    }

    open fun titleColor(`for`: UIControl.State): UIColor? {
        return titleColors[`for`.rawValue] ?: titleColors[UIControl.State.normal.rawValue] ?: defaultTitleColor(`for`)
    }

    open fun setImage(image: UIImage?, `for`: UIControl.State) {
        if (image == null) {
            images.remove(`for`.rawValue)
        } else {
            images[`for`.rawValue] = image
        }
        render()
    }

    open fun image(`for`: UIControl.State): UIImage? {
        return images[`for`.rawValue] ?: images[UIControl.State.normal.rawValue]
    }

    open val currentTitle: String?
        get() {
            val configured = configurationStorage
            if (configured != null) {
                return configured.title
            }
            return attributedTitle(`for` = state)?.string ?: title(`for` = state)
        }

    open val currentImage: UIImage?
        get() {
            val configured = configurationStorage
            if (configured != null) {
                return configured.image
            }
            return image(`for` = state)
        }

    open var contentEdgeInsets: UIEdgeInsets = UIEdgeInsets.zero
        get() {
            return field.bound { this.contentEdgeInsets = it }
        }
        set(value) {
            field = value.copy()
            render()
        }

    // UIKit's pointer effects (iPad) have nothing to do here.
    open var isPointerInteractionEnabled: Boolean = false

    open val titleLabel: UILabel?
        get() {
            return titleLabelStorage ?: makeTitleLabel()
        }

    open val imageView: UIImageView?
        get() {
            return imageViewStorage ?: makeImageView()
        }

    // UIKit makes it only for a configuration with a subtitle. This button draws a configuration's
    // title and image but no subtitle (the app gives none), so there is never a subtitle label: nil, as
    // UIKit's for a button without a subtitle.
    open val subtitleLabel: UILabel?
        get() {
            return null
        }

    //
    // State
    //
    override var isEnabled: Boolean
        get() {
            return super.isEnabled
        }
        set(value) {
            val changed = value != super.isEnabled
            super.isEnabled = value
            if (changed) {
                stateDidChange()
            }
        }

    override var isHighlighted: Boolean
        get() {
            return super.isHighlighted
        }
        set(value) {
            val changed = value != super.isHighlighted
            super.isHighlighted = value
            if (changed) {
                stateDidChange()
            }
        }

    override var isSelected: Boolean
        get() {
            return super.isSelected
        }
        set(value) {
            val changed = value != super.isSelected
            super.isSelected = value
            if (changed) {
                stateDidChange()
            }
        }

    override var contentHorizontalAlignment: UIControl.ContentHorizontalAlignment
        get() {
            return super.contentHorizontalAlignment
        }
        set(value) {
            super.contentHorizontalAlignment = value
            setNeedsLayout()
        }

    override var contentVerticalAlignment: UIControl.ContentVerticalAlignment
        get() {
            return super.contentVerticalAlignment
        }
        set(value) {
            super.contentVerticalAlignment = value
            setNeedsLayout()
        }

    override fun tintColorDidChange() {
        super.tintColorDidChange()
        setNeedsUpdateConfiguration()
    }

    override fun traitCollectionDidChange(previousTraitCollection: UITraitCollection?) {
        super.traitCollectionDidChange(previousTraitCollection)
        render()
    }

    private fun stateDidChange() {
        widget.accessibilityDidChange()
        setNeedsUpdateConfiguration()
    }

    //
    // Size
    //
    override val intrinsicContentSize: CGSize
        get() {
            return contentSize(width = Double.POSITIVE_INFINITY)
        }

    override fun sizeThatFits(size: CGSize): CGSize {
        return contentSize(width = if (size.width <= 0) Double.POSITIVE_INFINITY else size.width)
    }

    // A title that wraps makes the button's height follow its width.
    override fun intrinsicHeight(forWidth: CGFloat): CGFloat? {
        val appearance = appearance ?: return null
        if (appearance.title == null || !appearance.wraps || forWidth <= 0) {
            return null
        }
        return contentSize(width = forWidth).height
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        placeContent()
    }

    //
    // Accessibility: a button speaks its title, as a button
    //
    override var isAccessibilityElement: Boolean
        get() {
            return accessibilityElementStorage ?: true
        }
        set(value) {
            accessibilityElementStorage = value
            super.isAccessibilityElement = value
        }

    override var accessibilityLabel: String?
        get() {
            return super.accessibilityLabel ?: currentTitle?.takeIf { it.isNotEmpty() }
        }
        set(value) {
            super.accessibilityLabel = value
        }

    override var accessibilityTraits: UIAccessibilityTraits
        get() {
            val own = accessibilityTraitsStorage
            if (own != null) {
                return own.bound { accessibilityTraits = it }
            }
            var raw = UIAccessibilityTraits.button.rawValue
            if (!isEnabled) {
                raw = raw or UIAccessibilityTraits.notEnabled.rawValue
            }
            if (isSelected) {
                raw = raw or UIAccessibilityTraits.selected.rawValue
            }
            return UIAccessibilityTraits(raw).bound { accessibilityTraits = it }
        }
        set(value) {
            accessibilityTraitsStorage = value.copy()
            super.accessibilityTraits = value
        }

    //
    // Rendering
    //
    // What the button shows now, resolved for its state.
    private class Appearance(
        val title: NSAttributedString?,
        val titleColor: UIColor,
        val titleFont: UIFont?,
        val wraps: Boolean,
        val lineBreakMode: NSLineBreakMode,
        val titleAlignment: NSTextAlignment,
        val image: UIImage?,
        val symbolConfiguration: UIImage.SymbolConfiguration?,
        val imageTint: UIColor?,
        val showsSpinner: Boolean,
        val backgroundColor: UIColor?,
        val cornerRadius: CGFloat?,
        val strokeColor: UIColor?,
        val strokeWidth: CGFloat,
        val insets: NSDirectionalEdgeInsets,
        val placement: NSDirectionalRectEdge,
        val padding: CGFloat
    )

    private fun render() {
        val configured = configurationStorage
        val resolved = if (configured != null) configuredAppearance(configured) else legacyAppearance()
        appearance = resolved
        applyBackground(resolved)
        applyImage(resolved)
        applyTitle(resolved)
        invalidateIntrinsicContentSize()
        setNeedsLayout()
        placeContent()
        widget.accessibilityDidChange()
    }

    private fun configuredAppearance(configuration: Configuration): Appearance {
        val resolved = if (automaticallyUpdatesConfiguration) configuration.updated(`for` = this) else configuration
        val foreground = resolved.baseForegroundColor ?: tintColor ?: UIView.defaultTintColor
        val title = configuration.attributedTitleStorage?.storage
        val explicitColor = title?.let { wholeColor(it) }
        val font = title?.let { firstFont(it) }
        val lineBreakMode = configuration.titleLineBreakMode
        val wraps = lineBreakMode == NSLineBreakMode.byWordWrapping || lineBreakMode == NSLineBreakMode.byCharWrapping
        val background = resolved.background
        return Appearance(
            title = title?.takeIf { it.length > 0 },
            titleColor = explicitColor ?: foreground,
            titleFont = font,
            wraps = wraps,
            lineBreakMode = lineBreakMode,
            titleAlignment = textAlignment(configuration.titleAlignment),
            image = configuration.image,
            symbolConfiguration = configuration.preferredSymbolConfigurationForImage,
            imageTint = foreground,
            showsSpinner = configuration.showsActivityIndicator,
            backgroundColor = background.backgroundColor,
            cornerRadius = cornerRadius(configuration),
            strokeColor = background.strokeColor,
            strokeWidth = background.strokeWidth,
            insets = configuration.contentInsets,
            placement = configuration.imagePlacement,
            padding = configuration.imagePadding
        )
    }

    private fun legacyAppearance(): Appearance {
        val state = state
        val attributed = attributedTitle(`for` = state)
        val plain = title(`for` = state)
        val title = attributed ?: plain?.let { NSAttributedString(string = it) }
        val color = titleColor(`for` = state) ?: UIColor.white
        val insets = contentEdgeInsets
        return Appearance(
            title = title?.takeIf { it.length > 0 },
            titleColor = (attributed?.let { wholeColor(it) }) ?: color,
            titleFont = null,
            wraps = false,
            lineBreakMode = NSLineBreakMode.byTruncatingMiddle,
            titleAlignment = NSTextAlignment.center,
            image = image(`for` = state),
            symbolConfiguration = null,
            imageTint = if (buttonType == ButtonType.system) color else tintColor,
            showsSpinner = false,
            backgroundColor = null,
            cornerRadius = null,
            strokeColor = null,
            strokeWidth = 0.0,
            insets = NSDirectionalEdgeInsets(top = insets.top, leading = insets.left, bottom = insets.bottom, trailing = insets.right),
            placement = NSDirectionalRectEdge.leading,
            padding = 0.0
        )
    }

    private fun defaultTitleColor(state: UIControl.State): UIColor? {
        if (buttonType == ButtonType.custom) {
            return UIColor.white
        }
        if (state.contains(UIControl.State.disabled)) {
            return disabledForeground
        }
        val tint = tintColor ?: UIView.defaultTintColor
        if (state.contains(UIControl.State.highlighted)) {
            return tint.withAlphaComponent((tint.rgba?.alpha ?: 1.0) * 0.2)
        }
        return tint
    }

    private fun cornerRadius(configuration: Configuration): CGFloat? {
        return when (configuration.cornerStyle) {
            Configuration.CornerStyle.capsule -> null
            Configuration.CornerStyle.fixed -> configuration.background.cornerRadius
            Configuration.CornerStyle.small -> 6.0
            Configuration.CornerStyle.medium -> 8.0
            Configuration.CornerStyle.large -> 12.0
            // Interface Builder's background corner radius holds with the default style.
            Configuration.CornerStyle.dynamic -> configuration.background.cornerRadius.takeIf { it > 0 } ?: 8.0
        }
    }

    private fun textAlignment(alignment: Configuration.TitleAlignment): NSTextAlignment {
        return when (alignment) {
            Configuration.TitleAlignment.leading -> NSTextAlignment.left
            Configuration.TitleAlignment.trailing -> NSTextAlignment.right
            Configuration.TitleAlignment.center -> NSTextAlignment.center
            Configuration.TitleAlignment.automatic -> when (contentHorizontalAlignment) {
                UIControl.ContentHorizontalAlignment.left, UIControl.ContentHorizontalAlignment.leading -> NSTextAlignment.left
                UIControl.ContentHorizontalAlignment.right, UIControl.ContentHorizontalAlignment.trailing -> NSTextAlignment.right
                else -> NSTextAlignment.center
            }
        }
    }

    private fun applyBackground(appearance: Appearance) {
        val hasBackground = appearance.backgroundColor != null || (appearance.strokeColor != null && appearance.strokeWidth > 0)
        val existing = backgroundView
        if (!hasBackground) {
            existing?.isHidden = true
            return
        }
        val view = existing ?: makeBackgroundView()
        view.isHidden = false
        view.backgroundColor = appearance.backgroundColor
        view.layer.borderWidth = if (appearance.strokeColor != null) appearance.strokeWidth else 0.0
        view.layer.borderColor = appearance.strokeColor?.cgColor
    }

    private fun applyImage(appearance: Appearance) {
        if (appearance.showsSpinner) {
            imageViewStorage?.isHidden = true
            val spinner = spinner ?: makeSpinner()
            spinner.color = appearance.imageTint ?: UIView.defaultTintColor
            spinner.isHidden = false
            spinner.startAnimating()
            return
        }
        spinner?.stopAnimating()
        spinner?.isHidden = true
        val image = appearance.image
        if (image == null) {
            imageViewStorage?.isHidden = true
            imageViewStorage?.image = null
            return
        }
        val view = imageViewStorage ?: makeImageView()
        view.preferredSymbolConfiguration = appearance.symbolConfiguration
        view.image = image
        view.tintColor = appearance.imageTint
        view.isHidden = false
    }

    private fun applyTitle(appearance: Appearance) {
        val title = appearance.title
        if (title == null) {
            titleLabelStorage?.isHidden = true
            titleLabelStorage?.text = null
            return
        }
        val label = titleLabelStorage ?: makeTitleLabel()
        val font = appearance.titleFont
        if (font != null) {
            label.font = font
        }
        if (font == null && configurationStorage != null) {
            label.font = UIFont.systemFont(ofSize = 17.0)
        }
        label.textColor = appearance.titleColor
        label.numberOfLines = if (appearance.wraps) 0 else 1
        label.lineBreakMode = appearance.lineBreakMode
        label.textAlignment = appearance.titleAlignment
        label.attributedText = withColor(title, appearance.titleColor)
        label.isHidden = false
    }

    // The title with its own colours kept and the resolved one where it has none.
    private fun withColor(title: NSAttributedString, color: UIColor): NSAttributedString {
        val result = NSMutableAttributedString(attributedString = title)
        result.enumerateAttribute(NSAttributedString.Key.foregroundColor, `in` = NSRange(location = 0, length = result.length)) { value, range, _ ->
            if (value == null) {
                result.addAttribute(NSAttributedString.Key.foregroundColor, value = color, range = range)
            }
        }
        return result
    }

    private fun makeBackgroundView(): UIView {
        val view = UIView()
        view.isUserInteractionEnabled = false
        insertSubview(view, at = 0)
        backgroundView = view
        return view
    }

    private fun makeImageView(): UIImageView {
        val view = UIImageView()
        view.contentMode = UIView.ContentMode.center
        insertSubview(view, at = privateViewCount())
        imageViewStorage = view
        return view
    }

    private fun makeTitleLabel(): UILabel {
        val label = UILabel()
        label.font = UIFont.systemFont(ofSize = if (configurationStorage == null) 15.0 else 17.0)
        label.isAccessibilityElement = false
        insertSubview(label, at = privateViewCount())
        titleLabelStorage = label
        return label
    }

    private fun makeSpinner(): UIActivityIndicatorView {
        val view = UIActivityIndicatorView(style = UIActivityIndicatorView.Style.medium)
        view.isUserInteractionEnabled = false
        view.hidesWhenStopped = true
        insertSubview(view, at = privateViewCount())
        spinner = view
        return view
    }

    private fun privateViewCount(): Int {
        return listOfNotNull(backgroundView, imageViewStorage, titleLabelStorage, spinner).count { it.superview === this }
    }

    //
    // Layout of the content
    //
    private class ContentSizes(val image: CGSize, val title: CGSize, val gap: CGFloat, val isVertical: Boolean) {

        val width: CGFloat
            get() {
                if (isVertical) {
                    return max(image.width, title.width)
                }
                return image.width + gap + title.width
            }

        val height: CGFloat
            get() {
                if (isVertical) {
                    return image.height + gap + title.height
                }
                return max(image.height, title.height)
            }
    }

    private fun contentSize(width: CGFloat): CGSize {
        val appearance = appearance ?: return makeSize(0.0, 0.0)
        val insets = appearance.insets
        val sizes = measure(appearance, availableWidth = width - insets.leading - insets.trailing)
        if (configurationStorage == null && sizes.width == 0.0 && sizes.height == 0.0) {
            // An empty button of the old API, as UIKit sizes it.
            return makeSize(30.0 + insets.leading + insets.trailing, 34.0 + insets.top + insets.bottom)
        }
        return makeSize(sizes.width + insets.leading + insets.trailing, sizes.height + insets.top + insets.bottom)
    }

    private fun measure(appearance: Appearance, availableWidth: CGFloat): ContentSizes {
        val isVertical = appearance.placement.contains(NSDirectionalRectEdge.top) || appearance.placement.contains(NSDirectionalRectEdge.bottom)
        val image = imageSize(appearance)
        val hasImage = image.width > 0 || image.height > 0
        val hasTitle = appearance.title != null
        val gap = if (hasImage && hasTitle) appearance.padding else 0.0
        if (!hasTitle) {
            return ContentSizes(image, makeSize(0.0, 0.0), gap, isVertical)
        }
        val label = titleLabelStorage ?: return ContentSizes(image, makeSize(0.0, 0.0), gap, isVertical)
        var titleWidth = if (isVertical) availableWidth else availableWidth - image.width - gap
        if (!appearance.wraps) {
            titleWidth = Double.POSITIVE_INFINITY
        }
        val fitted = label.sizeThatFits(makeSize(if (titleWidth.isInfinite() || titleWidth <= 0) 0.0 else titleWidth, Double.POSITIVE_INFINITY))
        return ContentSizes(image, fitted, gap, isVertical)
    }

    private fun imageSize(appearance: Appearance): CGSize {
        if (appearance.showsSpinner) {
            return makeSize(20.0, 20.0)
        }
        val view = imageViewStorage
        if (appearance.image == null || view == null) {
            return makeSize(0.0, 0.0)
        }
        val size = view.intrinsicContentSize
        return makeSize(max(size.width, 0.0), max(size.height, 0.0))
    }

    private fun placeContent() {
        val appearance = appearance ?: return
        val bounds = bounds
        backgroundView?.let { view ->
            view.frame = makeRect(0.0, 0.0, bounds.width, bounds.height)
            view.layer.cornerRadius = appearance.cornerRadius ?: (min(bounds.width, bounds.height) / 2)
        }
        val insets = appearance.insets
        val area = makeRect(insets.leading, insets.top, max(0.0, bounds.width - insets.leading - insets.trailing), max(0.0, bounds.height - insets.top - insets.bottom))
        val sizes = measure(appearance, availableWidth = area.width)
        val titleSize = makeSize(min(sizes.title.width, if (sizes.isVertical) area.width else max(0.0, area.width - sizes.image.width - sizes.gap)), sizes.title.height)
        val groupWidth = if (sizes.isVertical) max(sizes.image.width, titleSize.width) else sizes.image.width + sizes.gap + titleSize.width
        val groupHeight = sizes.height
        val x = when (contentHorizontalAlignment) {
            UIControl.ContentHorizontalAlignment.left, UIControl.ContentHorizontalAlignment.leading -> area.minX
            UIControl.ContentHorizontalAlignment.right, UIControl.ContentHorizontalAlignment.trailing -> area.maxX - groupWidth
            UIControl.ContentHorizontalAlignment.fill -> area.minX
            else -> area.minX + (area.width - groupWidth) / 2
        }
        val y = when (contentVerticalAlignment) {
            UIControl.ContentVerticalAlignment.top -> area.minY
            UIControl.ContentVerticalAlignment.bottom -> area.maxY - groupHeight
            UIControl.ContentVerticalAlignment.fill -> area.minY
            else -> area.minY + (area.height - groupHeight) / 2
        }
        val fill = contentHorizontalAlignment == UIControl.ContentHorizontalAlignment.fill
        val imageFrame: CGRect
        val titleFrame: CGRect
        val placement = appearance.placement
        when {
            placement.contains(NSDirectionalRectEdge.top) -> {
                imageFrame = makeRect(x + (groupWidth - sizes.image.width) / 2, y, sizes.image.width, sizes.image.height)
                titleFrame = makeRect(x + (groupWidth - titleSize.width) / 2, y + sizes.image.height + sizes.gap, titleSize.width, titleSize.height)
            }
            placement.contains(NSDirectionalRectEdge.bottom) -> {
                titleFrame = makeRect(x + (groupWidth - titleSize.width) / 2, y, titleSize.width, titleSize.height)
                imageFrame = makeRect(x + (groupWidth - sizes.image.width) / 2, y + titleSize.height + sizes.gap, sizes.image.width, sizes.image.height)
            }
            placement.contains(NSDirectionalRectEdge.trailing) -> {
                val width = if (fill) area.width - sizes.image.width - sizes.gap else titleSize.width
                titleFrame = makeRect(x, y + (groupHeight - titleSize.height) / 2, width, titleSize.height)
                imageFrame = makeRect(x + width + sizes.gap, y + (groupHeight - sizes.image.height) / 2, sizes.image.width, sizes.image.height)
            }
            else -> {
                imageFrame = makeRect(x, y + (groupHeight - sizes.image.height) / 2, sizes.image.width, sizes.image.height)
                val width = if (fill) area.width - sizes.image.width - sizes.gap else titleSize.width
                titleFrame = makeRect(x + sizes.image.width + sizes.gap, y + (groupHeight - titleSize.height) / 2, width, titleSize.height)
            }
        }
        imageViewStorage?.frame = imageFrame
        spinner?.frame = imageFrame
        titleLabelStorage?.frame = titleFrame
    }

    private fun wholeColor(text: NSAttributedString): UIColor? {
        if (text.length == 0) {
            return null
        }
        val first = text.attribute(NSAttributedString.Key.foregroundColor, at = 0, effectiveRange = null) as? UIColor ?: return null
        return if (text.runs.all { it.attributes[NSAttributedString.Key.foregroundColor] == first }) first else null
    }

    private fun firstFont(text: NSAttributedString): UIFont? {
        if (text.length == 0) {
            return null
        }
        return text.attribute(NSAttributedString.Key.font, at = 0, effectiveRange = null) as? UIFont
    }

    //
    // Nested types
    //
    enum class ButtonType(val rawValue: Int) {
        custom(0),
        system(1),
        detailDisclosure(2),
        infoLight(3),
        infoDark(4),
        contactAdd(5),
        plain(6),
        close(7);

        companion object {

            operator fun invoke(rawValue: Int): ButtonType? = entries.firstOrNull { it.rawValue == rawValue }

            internal fun from(coded: Any?): ButtonType {
                if (coded is ButtonType) {
                    return coded
                }
                if (coded is Number) {
                    return invoke(rawValue = coded.toInt()) ?: custom
                }
                if (coded is String) {
                    return entries.firstOrNull { it.name == coded || (coded == "roundedRect" && it == system) } ?: custom
                }
                return custom
            }
        }
    }

    // Swift's UIButton.Configuration, a value (see the class comment for how it binds to a button).
    class Configuration internal constructor(internal val style: Style) {

        internal var attributedTitleStorage: AttributedString? = null
        private var backgroundStorage = UIBackgroundConfiguration()
        internal var writeBack: ((Configuration) -> Unit)? = null

        // Setting it replaces the attributed title, attributes and all, as UIKit's does.
        var title: String?
            get() {
                return attributedTitleStorage?.storage?.string
            }
            set(value) {
                attributedTitleStorage = value?.let { AttributedString(it) }
                changed()
            }

        var attributedTitle: AttributedString?
            get() {
                val copy = attributedTitleStorage?.copy() ?: return null
                copy.writeBack = { this.attributedTitle = it }
                return copy
            }
            set(value) {
                attributedTitleStorage = value?.copy()
                changed()
            }

        var subtitle: String? = null
            set(value) {
                field = value
                changed()
            }

        var image: UIImage? = null
            set(value) {
                field = value
                changed()
            }

        var imagePlacement: NSDirectionalRectEdge = NSDirectionalRectEdge.leading
            set(value) {
                field = value
                changed()
            }

        var imagePadding: CGFloat = 0.0
            set(value) {
                field = value
                changed()
            }

        var titlePadding: CGFloat = 0.0
            set(value) {
                field = value
                changed()
            }

        var contentInsets: NSDirectionalEdgeInsets = NSDirectionalEdgeInsets(top = 7.0, leading = 12.0, bottom = 7.0, trailing = 12.0)
            get() {
                return field.bound { this.contentInsets = it }
            }
            set(value) {
                field = value.copy()
                changed()
            }

        var baseForegroundColor: UIColor? = null
            set(value) {
                field = value
                changed()
            }

        var baseBackgroundColor: UIColor? = null
            set(value) {
                field = value
                changed()
            }

        var background: UIBackgroundConfiguration
            get() {
                val copy = backgroundStorage.copy()
                copy.writeBack = { this.background = it }
                return copy
            }
            set(value) {
                backgroundStorage = value.copy()
                changed()
            }

        var cornerStyle: CornerStyle = CornerStyle.dynamic
            set(value) {
                field = value
                changed()
            }

        var buttonSize: Size = Size.medium
            set(value) {
                field = value
                changed()
            }

        var titleAlignment: TitleAlignment = TitleAlignment.automatic
            set(value) {
                field = value
                changed()
            }

        var titleLineBreakMode: NSLineBreakMode = NSLineBreakMode.byWordWrapping
            set(value) {
                field = value
                changed()
            }

        var preferredSymbolConfigurationForImage: UIImage.SymbolConfiguration? = null
            set(value) {
                field = value
                changed()
            }

        var showsActivityIndicator: Boolean = false
            set(value) {
                field = value
                changed()
            }

        // This configuration as the button shows it in its state: the colours the style and the
        // state give, in baseForegroundColor and background.backgroundColor.
        fun updated(`for`: UIButton): Configuration {
            val result = copy()
            val button = `for`
            val tint = button.tintColor ?: UIView.defaultTintColor
            var foreground = baseForegroundColor ?: if (style.isProminent) UIColor.white else tint
            var background = backgroundStorage.backgroundColor ?: baseBackgroundColor?.let { styledBackground(it) } ?: defaultBackground(tint)
            if (!button.isEnabled) {
                foreground = disabledForeground
                background = background?.let { if (backgroundStorage.backgroundColor == null && style.isProminent) disabledFill else faded(it, 0.35) }
            } else if (button.isHighlighted) {
                foreground = if (style.isProminent) foreground else faded(foreground, 0.5)
                background = background?.let { faded(it, 0.8) }
            }
            result.baseForegroundColor = foreground
            result.backgroundStorage.backgroundColor = background
            return result
        }

        fun copy(): Configuration {
            val result = Configuration(style)
            result.attributedTitleStorage = attributedTitleStorage?.copy()
            result.backgroundStorage = backgroundStorage.copy()
            result.subtitle = subtitle
            result.image = image
            result.imagePlacement = imagePlacement
            result.imagePadding = imagePadding
            result.titlePadding = titlePadding
            result.contentInsets = contentInsets.copy()
            result.baseForegroundColor = baseForegroundColor
            result.baseBackgroundColor = baseBackgroundColor
            result.cornerStyle = cornerStyle
            result.buttonSize = buttonSize
            result.titleAlignment = titleAlignment
            result.titleLineBreakMode = titleLineBreakMode
            result.preferredSymbolConfigurationForImage = preferredSymbolConfigurationForImage
            result.showsActivityIndicator = showsActivityIndicator
            return result
        }

        override fun equals(other: Any?): Boolean {
            if (other !is Configuration) {
                return false
            }
            return other.style == style && other.attributedTitleStorage == attributedTitleStorage && other.backgroundStorage == backgroundStorage &&
                other.subtitle == subtitle && other.image == image && other.imagePlacement == imagePlacement &&
                other.imagePadding == imagePadding && other.titlePadding == titlePadding && other.contentInsets == contentInsets &&
                other.baseForegroundColor == baseForegroundColor && other.baseBackgroundColor == baseBackgroundColor &&
                other.cornerStyle == cornerStyle && other.buttonSize == buttonSize && other.titleAlignment == titleAlignment &&
                other.titleLineBreakMode == titleLineBreakMode && other.preferredSymbolConfigurationForImage == preferredSymbolConfigurationForImage &&
                other.showsActivityIndicator == showsActivityIndicator
        }

        override fun hashCode(): Int {
            return listOf(style, title, image, baseForegroundColor, baseBackgroundColor).hashCode()
        }

        private fun changed() {
            writeBack?.invoke(this)
        }

        private fun styledBackground(base: UIColor): UIColor {
            if (style == Style.tinted || style == Style.borderedTinted) {
                return faded(base, 0.15)
            }
            return base
        }

        private fun defaultBackground(tint: UIColor): UIColor? {
            return when (style) {
                Style.filled, Style.borderedProminent -> tint
                Style.tinted, Style.borderedTinted -> faded(tint, 0.15)
                Style.gray, Style.bordered -> UIColor(red = 120.0 / 255, green = 120.0 / 255, blue = 128.0 / 255, alpha = 0.12)
                Style.plain, Style.borderless -> null
            }
        }

        internal enum class Style(val isProminent: Boolean) {
            plain(false),
            tinted(false),
            gray(false),
            filled(true),
            borderless(false),
            bordered(false),
            borderedTinted(false),
            borderedProminent(true)
        }

        enum class CornerStyle {
            fixed,
            dynamic,
            small,
            medium,
            large,
            capsule
        }

        enum class Size {
            mini,
            small,
            medium,
            large
        }

        enum class TitleAlignment {
            automatic,
            leading,
            center,
            trailing
        }

        companion object {

            fun plain(): Configuration {
                return Configuration(Style.plain)
            }

            fun tinted(): Configuration {
                return Configuration(Style.tinted)
            }

            fun gray(): Configuration {
                return Configuration(Style.gray)
            }

            fun filled(): Configuration {
                return Configuration(Style.filled)
            }

            fun borderless(): Configuration {
                return Configuration(Style.borderless)
            }

            fun bordered(): Configuration {
                return Configuration(Style.bordered)
            }

            fun borderedTinted(): Configuration {
                return Configuration(Style.borderedTinted)
            }

            fun borderedProminent(): Configuration {
                return Configuration(Style.borderedProminent)
            }
        }
    }

    private companion object {

        // UIKit's tertiary label grey, what a disabled button's words take.
        val disabledForeground: UIColor
            get() = UIColor(red = 60.0 / 255, green = 60.0 / 255, blue = 67.0 / 255, alpha = 0.3)

        // The quaternary fill a disabled filled button shows.
        val disabledFill: UIColor
            get() = UIColor(red = 116.0 / 255, green = 116.0 / 255, blue = 128.0 / 255, alpha = 0.18)

        fun faded(color: UIColor, factor: CGFloat): UIColor {
            return color.withAlphaComponent((color.rgba?.alpha ?: 1.0) * factor)
        }
    }
}
