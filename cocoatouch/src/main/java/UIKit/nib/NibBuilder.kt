package UIKit.nib

import Foundation.*
import UIKit.*
import Foundation.NSCoder
import java.lang.reflect.InvocationTargetException
import java.util.IdentityHashMap


// Builds one instantiation of a parsed xib, in UIKit's order: every object is created (through its
// `constructor(coder: NSCoder)` when it has one, so a component placed in another xib loads its own
// content) and given the xib's properties and subviews; then the constraints are installed, the
// outlets and actions connected, the runtime attributes set, and `awakeFromNib()` sent. Everything
// is set through the classes' public UIKit API, so they know nothing of xibs.
//
// One difference from iOS: init(coder:) decodes the properties before a subclass's initialiser body
// runs; here they are set after the whole constructor (Kotlin would call the subclass's overrides
// before its fields exist), so a xib value wins over one a subclass sets in its coder constructor.
internal class NibBuilder(
    private val nibName: String,
    document: NibElement,
    private val owner: Any?
) {

    // An object with the element it came from, kept to name it in errors.
    private class Source(val element: NibElement, val target: Any)

    private val document = document
    private val values = NibValues(nibName, document)
    private val objects = HashMap<String, Any>()
    private val nilIds = HashSet<String>()
    private val created = ArrayList<Any>()
    private val constraintHolders = ArrayList<Source>()
    private val connectionSources = ArrayList<Source>()
    private val runtimeAttributeTargets = ArrayList<Source>()

    // The top-level objects in document order, placeholders excluded.
    fun build(): List<Any> {
        val root = document.child("objects") ?: values.fail(document, "has no <objects>")
        val topLevel = ArrayList<Any>()
        for (element in root.children) {
            if (element.tag == "placeholder") {
                addPlaceholder(element)
                continue
            }
            topLevel.add(make(element))
        }
        for (holder in constraintHolders) {
            installConstraints(holder.element, holder.target as UIView)
        }
        connect()
        for (source in runtimeAttributeTargets) {
            applyRuntimeAttributes(source)
        }
        for (item in created) {
            awake(item)
        }
        return topLevel
    }

    //
    // Objects
    //
    // File's Owner is the owner given to instantiate; with none, its connections are dropped, as a
    // nil owner drops them on iOS. First Responder is a nil target (the responder chain).
    private fun addPlaceholder(element: NibElement) {
        val id = element.id ?: values.fail(element, "placeholder without id")
        when (element["placeholderIdentifier"]) {
            "IBFilesOwner" -> addOwner(id, element)
            "IBFirstResponder" -> nilIds.add(id)
            else -> values.fail(element, "placeholder \"${element["placeholderIdentifier"]}\" is not supported")
        }
    }

    private fun addOwner(id: String, element: NibElement) {
        val owner = owner
        if (owner == null) {
            nilIds.add(id)
            return
        }
        objects[id] = owner
        if (element.child("connections") != null) {
            connectionSources.add(Source(element, owner))
        }
    }

    private fun make(element: NibElement): Any {
        return when (element.tag) {
            "barButtonItem" -> makeBarButtonItem(element)
            "tapGestureRecognizer", "panGestureRecognizer" -> makeGestureRecognizer(element)
            else -> makeView(element)
        }
    }

    private fun makeView(element: NibElement): UIView {
        val base = viewClass(element)
        val view = construct(element, objectClass(element, base)) as UIView
        decodeView(element, view)
        return view
    }

    private fun viewClass(element: NibElement): Class<out UIView> {
        return when (element.tag) {
            "view" -> UIView::class.java
            "label" -> UILabel::class.java
            "button" -> UIButton::class.java
            "imageView" -> UIImageView::class.java
            "stackView" -> UIStackView::class.java
            "scrollView" -> UIScrollView::class.java
            "tableView" -> UITableView::class.java
            "tableViewCell" -> UITableViewCell::class.java
            "collectionView" -> UICollectionView::class.java
            "collectionViewCell" -> UICollectionViewCell::class.java
            "textField" -> UITextField::class.java
            "textView" -> UITextView::class.java
            "switch" -> UISwitch::class.java
            "activityIndicatorView" -> UIActivityIndicatorView::class.java
            "datePicker" -> UIDatePicker::class.java
            "toolbar" -> UIToolbar::class.java
            else -> values.fail(element, "element <${element.tag}> is not supported")
        }
    }

    // The element's customClass (in the app's default package, then UIKit), else its UIKit class.
    private fun objectClass(element: NibElement, base: Class<*>): Class<*> {
        val name = element["customClass"] ?: return base
        val type = NibClasses.resolve(name) ?: values.fail(element, "class \"${name}\" not found")
        if (!base.isAssignableFrom(type)) {
            values.fail(element, "class \"${name}\" is not a ${base.simpleName}")
        }
        return type
    }

    // init(coder:) when the class declares it, else init(). The coder carries what a constructor may
    // need before the properties are set: the frame, a cell's reuse identifier, a button's type and a
    // bar button item's system item and style (both read only by their initialisers on UIKit).
    private fun construct(element: NibElement, type: Class<*>): Any {
        val coder = NSCoder()
        val frame = element.keyed("frame")
        if (frame != null) {
            coder.encode(value = values.rect(frame), forKey = "frame")
        }
        val reuseIdentifier = element["reuseIdentifier"]
        if (reuseIdentifier != null) {
            coder.encode(value = reuseIdentifier, forKey = "reuseIdentifier")
        }
        for (key in coderKeys[element.tag].orEmpty()) {
            element[key]?.let { coder.encode(value = it, forKey = key) }
        }
        val constructors = type.declaredConstructors
        val withCoder = constructors.firstOrNull { it.parameterCount == 1 && it.parameterTypes[0].isAssignableFrom(coder.javaClass) }
        val plain = constructors.firstOrNull { it.parameterCount == 0 }
        val chosen = withCoder ?: plain ?: values.fail(element, "class \"${type.name}\" has neither constructor(coder: NSCoder) nor constructor()")
        chosen.isAccessible = true
        val made = try {
            if (chosen === withCoder) chosen.newInstance(coder) else chosen.newInstance()
        } catch (error: InvocationTargetException) {
            throw error.targetException
        }
        register(element, made)
        created.add(made)
        return made
    }

    private fun register(element: NibElement, item: Any) {
        val id = element.id ?: return
        objects[id] = item
    }

    //
    // Views
    //
    // A cell's content view already exists: its element decodes into it, and its geometry stays
    // the cell's to manage.
    private fun decodeView(element: NibElement, view: UIView) {
        if (element.key != "contentView") {
            element.keyed("frame")?.let { view.frame = values.rect(it) }
            element.keyed("autoresizingMask")?.let { view.autoresizingMask = values.autoresizingMask(it) }
        }
        applyViewAttributes(element, view)
        applyClassAttributes(element, view)
        for (child in element.children) {
            decodeChild(child, element, view)
        }
        finishView(element, view)
    }

    private fun decodeChild(child: NibElement, element: NibElement, view: UIView) {
        when (child.tag) {
            "rect", "autoresizingMask", "point", "freeformSimulatedSizeMetrics", "nil", "gestureRecognizers" -> return
            "subviews" -> addSubviews(child, view)
            "constraints" -> constraintHolders.add(Source(child, view))
            "connections" -> connectionSources.add(Source(element, view))
            "userDefinedRuntimeAttributes" -> runtimeAttributeTargets.add(Source(child, view))
            // Xcode writes the keyboard guide as its own element: the view's keyboardLayoutGuide all the same.
            "viewLayoutGuide", "keyboardLayoutGuide" -> register(child, layoutGuide(child, view))
            "color" -> applyColor(child, view)
            "fontDescription" -> applyFont(child, view)
            "accessibility" -> applyAccessibility(child, view)
            "edgeInsets" -> view.layoutMargins = values.edgeInsets(child)
            "directionalEdgeInsets" -> view.directionalLayoutMargins = values.directionalEdgeInsets(child)
            "state" -> applyState(child, element, cast(child, view))
            "buttonConfiguration" -> cast<UIButton>(child, view).configuration = buttonConfiguration(child)
            "textInputTraits" -> applyTextInputTraits(child, cast(child, view))
            "preferredSymbolConfiguration" -> cast<UIImageView>(child, view).preferredSymbolConfiguration = values.symbolConfiguration(child)
            "tableViewCellContentView" -> decodeContentView(child, cast<UITableViewCell>(child, view).contentView)
            "view" -> decodeContentView(child, cast<UICollectionViewCell>(child, view).contentView)
            "collectionViewFlowLayout" -> cast<UICollectionView>(child, view).collectionViewLayout = makeFlowLayout(child)
            "items" -> cast<UIToolbar>(child, view).items = child.children.map { make(it) as? UIBarButtonItem ?: values.fail(it, "is not a bar button item") }
            else -> values.fail(child, "element <${child.tag}> is not supported in <${element.tag}>")
        }
    }

    private fun decodeContentView(element: NibElement, contentView: UIView) {
        register(element, contentView)
        created.add(contentView)
        decodeView(element, contentView)
    }

    // A stack view's subviews in a xib are its arranged subviews; a custom spacing after one is
    // written on the arranged view.
    private fun addSubviews(element: NibElement, parent: UIView) {
        val stack = parent as? UIStackView
        for (child in element.children) {
            val view = make(child) as? UIView ?: values.fail(child, "is not a view")
            if (stack == null) {
                parent.addSubview(view)
                continue
            }
            stack.addArrangedSubview(view)
            val spacing = values.optionalNumber(child, "customSpacing") ?: continue
            stack.setCustomSpacing(spacing, after = view)
        }
    }

    private fun layoutGuide(element: NibElement, view: UIView): UILayoutGuide {
        return when (element.key) {
            "safeArea" -> view.safeAreaLayoutGuide
            "keyboard" -> view.keyboardLayoutGuide
            "contentLayoutGuide" -> cast<UIScrollView>(element, view).contentLayoutGuide
            "frameLayoutGuide" -> cast<UIScrollView>(element, view).frameLayoutGuide
            else -> values.fail(element, "layout guide \"${element.key}\" is not supported")
        }
    }

    private fun applyViewAttributes(element: NibElement, view: UIView) {
        element["contentMode"]?.let { view.contentMode = UIView.ContentMode.valueOf(it) }
        element["opaque"]?.let { view.isOpaque = NibText.isYes(it) }
        values.optionalNumber(element, "alpha")?.let { view.alpha = it }
        element["hidden"]?.let { view.isHidden = NibText.isYes(it) }
        element["clipsSubviews"]?.let { view.clipsToBounds = NibText.isYes(it) }
        element["userInteractionEnabled"]?.let { view.isUserInteractionEnabled = NibText.isYes(it) }
        element["translatesAutoresizingMaskIntoConstraints"]?.let { view.translatesAutoresizingMaskIntoConstraints = NibText.isYes(it) }
        values.optionalNumber(element, "tag")?.let { view.tag = it.toInt() }
        element["insetsLayoutMarginsFromSafeArea"]?.let { view.insetsLayoutMarginsFromSafeArea = NibText.isYes(it) }
        element["preservesSuperviewLayoutMargins"]?.let { view.preservesSuperviewLayoutMargins = NibText.isYes(it) }
        values.optionalNumber(element, "horizontalHuggingPriority")?.let {
            view.setContentHuggingPriority(UILayoutPriority(it), `for` = NSLayoutConstraint.Axis.horizontal)
        }
        values.optionalNumber(element, "verticalHuggingPriority")?.let {
            view.setContentHuggingPriority(UILayoutPriority(it), `for` = NSLayoutConstraint.Axis.vertical)
        }
        values.optionalNumber(element, "horizontalCompressionResistancePriority")?.let {
            view.setContentCompressionResistancePriority(UILayoutPriority(it), `for` = NSLayoutConstraint.Axis.horizontal)
        }
        values.optionalNumber(element, "verticalCompressionResistancePriority")?.let {
            view.setContentCompressionResistancePriority(UILayoutPriority(it), `for` = NSLayoutConstraint.Axis.vertical)
        }
        if (view is UIControl) {
            element["contentHorizontalAlignment"]?.let { view.contentHorizontalAlignment = UIControl.ContentHorizontalAlignment.valueOf(it) }
            element["contentVerticalAlignment"]?.let { view.contentVerticalAlignment = UIControl.ContentVerticalAlignment.valueOf(it) }
        }
        if (view is UIScrollView) {
            applyScrollAttributes(element, view)
        }
    }

    private fun applyClassAttributes(element: NibElement, view: UIView) {
        when (element.tag) {
            "label" -> applyLabelAttributes(element, cast(element, view))
            "imageView" -> applyImageViewAttributes(element, cast(element, view))
            "stackView" -> applyStackAttributes(element, cast(element, view))
            "tableView" -> applyTableAttributes(element, cast(element, view))
            "tableViewCell" -> element["selectionStyle"]?.let { cast<UITableViewCell>(element, view).selectionStyle = values.selectionStyle(element, it) }
            "textField" -> applyTextFieldAttributes(element, cast(element, view))
            "textView" -> applyTextViewAttributes(element, cast(element, view))
            "switch" -> element["on"]?.let { cast<UISwitch>(element, view).isOn = NibText.isYes(it) }
            "activityIndicatorView" -> applyActivityIndicatorAttributes(element, cast(element, view))
            "datePicker" -> applyDatePickerAttributes(element, cast(element, view))
        }
    }

    // What depends on children decoded after the attributes.
    private fun finishView(element: NibElement, view: UIView) {
        if (element.tag == "label") {
            finishLabel(element, cast(element, view))
            return
        }
        if (element.tag == "activityIndicatorView" && NibText.isYes(element["animating"])) {
            cast<UIActivityIndicatorView>(element, view).startAnimating()
        }
    }

    private fun applyLabelAttributes(element: NibElement, label: UILabel) {
        element["text"]?.let { label.text = it }
        element["textAlignment"]?.let { label.textAlignment = NSTextAlignment.valueOf(it) }
        element["lineBreakMode"]?.let { label.lineBreakMode = values.lineBreakMode(element, it) }
        values.optionalNumber(element, "numberOfLines")?.let { label.numberOfLines = it.toInt() }
        element["adjustsFontSizeToFit"]?.let { label.adjustsFontSizeToFitWidth = NibText.isYes(it) }
        values.optionalNumber(element, "minimumScaleFactor")?.let { label.minimumScaleFactor = it }
    }

    // The deprecated minimumFontSize, written alone, is the scale factor of the label's font size.
    private fun finishLabel(element: NibElement, label: UILabel) {
        if (element["minimumScaleFactor"] != null || label.font.pointSize <= 0) {
            return
        }
        val minimumFontSize = values.optionalNumber(element, "minimumFontSize") ?: return
        label.minimumScaleFactor = minimumFontSize / label.font.pointSize
    }

    private fun applyImageViewAttributes(element: NibElement, imageView: UIImageView) {
        val name = element["image"] ?: return
        imageView.image = values.image(name, element["catalog"])
    }

    // Interface Builder has written the arrangement flag with and without the "is" of the Swift name.
    private fun applyStackAttributes(element: NibElement, stack: UIStackView) {
        element["axis"]?.let { stack.axis = NSLayoutConstraint.Axis.valueOf(it) }
        element["alignment"]?.let { stack.alignment = UIStackView.Alignment.valueOf(it) }
        element["distribution"]?.let { stack.distribution = UIStackView.Distribution.valueOf(it) }
        values.optionalNumber(element, "spacing")?.let { stack.spacing = it }
        val relative = element["layoutMarginsRelativeArrangement"] ?: element["isLayoutMarginsRelativeArrangement"] ?: return
        stack.isLayoutMarginsRelativeArrangement = NibText.isYes(relative)
    }

    private fun applyScrollAttributes(element: NibElement, scrollView: UIScrollView) {
        element["alwaysBounceVertical"]?.let { scrollView.alwaysBounceVertical = NibText.isYes(it) }
        element["alwaysBounceHorizontal"]?.let { scrollView.alwaysBounceHorizontal = NibText.isYes(it) }
        element["showsHorizontalScrollIndicator"]?.let { scrollView.showsHorizontalScrollIndicator = NibText.isYes(it) }
        element["showsVerticalScrollIndicator"]?.let { scrollView.showsVerticalScrollIndicator = NibText.isYes(it) }
        element["keyboardDismissMode"]?.let { scrollView.keyboardDismissMode = values.keyboardDismissMode(element, it) }
        values.optionalNumber(element, "minimumZoomScale")?.let { scrollView.minimumZoomScale = it }
        values.optionalNumber(element, "maximumZoomScale")?.let { scrollView.maximumZoomScale = it }
    }

    // A row height of -1 is Interface Builder's "automatic".
    private fun applyTableAttributes(element: NibElement, tableView: UITableView) {
        values.optionalNumber(element, "rowHeight")?.let { tableView.rowHeight = if (it < 0) UITableView.automaticDimension else it }
        values.optionalNumber(element, "estimatedRowHeight")?.let { tableView.estimatedRowHeight = it }
        values.optionalNumber(element, "sectionHeaderHeight")?.let { tableView.sectionHeaderHeight = it }
        values.optionalNumber(element, "sectionFooterHeight")?.let { tableView.sectionFooterHeight = it }
        element["separatorStyle"]?.let { tableView.separatorStyle = values.separatorStyle(element, it) }
    }

    private fun applyTextFieldAttributes(element: NibElement, textField: UITextField) {
        element["text"]?.let { textField.text = it }
        element["placeholder"]?.let { textField.placeholder = it }
        element["textAlignment"]?.let { textField.textAlignment = NSTextAlignment.valueOf(it) }
        element["clearButtonMode"]?.let { textField.clearButtonMode = values.clearButtonMode(element, it) }
        element["adjustsFontSizeToFit"]?.let { textField.adjustsFontSizeToFitWidth = NibText.isYes(it) }
        values.optionalNumber(element, "minimumFontSize")?.let { textField.minimumFontSize = it }
    }

    private fun applyTextViewAttributes(element: NibElement, textView: UITextView) {
        element["text"]?.let { textView.text = it }
        element["textAlignment"]?.let { textView.textAlignment = NSTextAlignment.valueOf(it) }
    }

    private fun applyActivityIndicatorAttributes(element: NibElement, indicator: UIActivityIndicatorView) {
        element["style"]?.let { indicator.style = values.activityIndicatorStyle(element, it) }
        element["hidesWhenStopped"]?.let { indicator.hidesWhenStopped = NibText.isYes(it) }
    }

    private fun applyDatePickerAttributes(element: NibElement, picker: UIDatePicker) {
        element["datePickerMode"]?.let { picker.datePickerMode = values.datePickerMode(element, it) }
        element["style"]?.let { picker.preferredDatePickerStyle = values.datePickerStyle(element, it) }
    }

    private fun applyColor(element: NibElement, view: UIView) {
        val color = values.color(element)
        when (element.key) {
            "backgroundColor" -> view.backgroundColor = color
            "tintColor" -> view.tintColor = color
            "textColor" -> applyTextColor(element, view, color)
            "color" -> cast<UIActivityIndicatorView>(element, view).color = color
            "onTintColor" -> cast<UISwitch>(element, view).onTintColor = color
            else -> values.fail(element, "colour \"${element.key}\" is not supported")
        }
    }

    private fun applyTextColor(element: NibElement, view: UIView, color: UIColor) {
        when (view) {
            is UILabel -> view.textColor = color
            is UITextField -> view.textColor = color
            is UITextView -> view.textColor = color
            else -> values.fail(element, "a ${view.javaClass.simpleName} has no textColor")
        }
    }

    private fun applyFont(element: NibElement, view: UIView) {
        val font = values.font(element)
        when (view) {
            is UILabel -> view.font = font
            is UITextField -> view.font = font
            is UITextView -> view.font = font
            else -> values.fail(element, "a ${view.javaClass.simpleName} has no font")
        }
    }

    private fun applyAccessibility(element: NibElement, view: UIView) {
        element["label"]?.let { view.accessibilityLabel = it }
        element["hint"]?.let { view.accessibilityHint = it }
        element["identifier"]?.let { view.accessibilityIdentifier = it }
        element.keyed("isElement")?.let { view.isAccessibilityElement = NibText.isYes(it["value"]) }
        element.keyed("traits")?.let { view.accessibilityTraits = values.accessibilityTraits(it) }
    }

    private fun applyTextInputTraits(element: NibElement, traits: UITextInputTraits) {
        element["autocapitalizationType"]?.let { traits.autocapitalizationType = values.autocapitalizationType(element, it) }
        element["autocorrectionType"]?.let { traits.autocorrectionType = UITextAutocorrectionType.no }
        element["spellCheckingType"]?.let { traits.spellCheckingType = UITextSpellCheckingType.no }
        element["smartDashesType"]?.let { traits.smartDashesType = UITextSmartDashesType.no }
        element["smartInsertDeleteType"]?.let { traits.smartInsertDeleteType = UITextSmartInsertDeleteType.no }
        element["smartQuotesType"]?.let { traits.smartQuotesType = UITextSmartQuotesType.no }
        element["keyboardType"]?.let { traits.keyboardType = values.keyboardType(element, it) }
        element["returnKeyType"]?.let { traits.returnKeyType = values.returnKeyType(element, it) }
        element["secureTextEntry"]?.let { traits.isSecureTextEntry = NibText.isYes(it) }
        element["textContentType"]?.let { traits.textContentType = values.textContentType(element, it) }
        element["enablesReturnKeyAutomatically"]?.let { traits.enablesReturnKeyAutomatically = NibText.isYes(it) }
    }

    //
    // Buttons
    //
    // Interface Builder keeps a legacy "normal" title next to a configuration; the configuration is
    // what UIKit shows, so the states only apply to a button without one.
    private fun applyState(element: NibElement, buttonElement: NibElement, button: UIButton) {
        if (buttonElement.child("buttonConfiguration") != null) {
            return
        }
        val state = values.controlState(element)
        element["title"]?.let { button.setTitle(it, `for` = state) }
        element["image"]?.let { button.setImage(values.image(it, element["catalog"]), `for` = state) }
        element.keyed("titleColor")?.let { button.setTitleColor(values.color(it), `for` = state) }
    }

    // A title font is kept inside the attributed title, as the xib's font reaches the app on iOS
    // (UIButton.setTitleKeepingStyle reads it back from there).
    private fun buttonConfiguration(element: NibElement): UIButton.Configuration {
        val configuration = if (element["style"] == "filled") UIButton.Configuration.filled() else UIButton.Configuration.plain()
        val title = element["title"]
        if (title != null) {
            configuration.title = title
        }
        element["image"]?.let { configuration.image = values.image(it, element["catalog"]) }
        element["imagePlacement"]?.let { configuration.imagePlacement = values.directionalEdge(element, it) }
        values.optionalNumber(element, "imagePadding")?.let { configuration.imagePadding = it }
        element["titleLineBreakMode"]?.let { configuration.titleLineBreakMode = values.lineBreakMode(element, it) }
        if (element["cornerStyle"] == "capsule") {
            configuration.cornerStyle = UIButton.Configuration.CornerStyle.capsule
        }
        for (child in element.children) {
            when (child.tag) {
                "backgroundConfiguration" -> applyBackground(child, configuration)
                "fontDescription" -> configuration.attributedTitle = AttributedString(title ?: "", attributes = fontAttributes(child))
                "directionalEdgeInsets" -> configuration.contentInsets = values.directionalEdgeInsets(child)
                "preferredSymbolConfiguration" -> configuration.preferredSymbolConfigurationForImage = values.symbolConfiguration(child)
                "color" -> applyConfigurationColor(child, configuration)
                else -> values.fail(child, "element <${child.tag}> is not supported in a button configuration")
            }
        }
        return configuration
    }

    private fun fontAttributes(element: NibElement): AttributeContainer {
        val attributes = AttributeContainer()
        attributes.font = values.font(element)
        return attributes
    }

    private fun applyConfigurationColor(element: NibElement, configuration: UIButton.Configuration) {
        val color = values.color(element)
        when (element.key) {
            "baseForegroundColor" -> configuration.baseForegroundColor = color
            "baseBackgroundColor" -> configuration.baseBackgroundColor = color
            else -> values.fail(element, "colour \"${element.key}\" is not supported in a button configuration")
        }
    }

    // Written through `configuration.background` each time: it is a value type in Swift.
    private fun applyBackground(element: NibElement, configuration: UIButton.Configuration) {
        values.optionalNumber(element, "cornerRadius")?.let { configuration.background.cornerRadius = it }
        values.optionalNumber(element, "strokeWidth")?.let { configuration.background.strokeWidth = it }
        for (child in element.children("color")) {
            val color = values.color(child)
            when (child.key) {
                "backgroundColor" -> configuration.background.backgroundColor = color
                "strokeColor" -> configuration.background.strokeColor = color
                else -> values.fail(child, "colour \"${child.key}\" is not supported in a background configuration")
            }
        }
    }

    //
    // Other objects
    //
    private fun makeFlowLayout(element: NibElement): UICollectionViewFlowLayout {
        val layout = construct(element, objectClass(element, UICollectionViewFlowLayout::class.java)) as UICollectionViewFlowLayout
        element["scrollDirection"]?.let { layout.scrollDirection = values.scrollDirection(element, it) }
        values.optionalNumber(element, "minimumLineSpacing")?.let { layout.minimumLineSpacing = it }
        values.optionalNumber(element, "minimumInteritemSpacing")?.let { layout.minimumInteritemSpacing = it }
        element.keyed("itemSize")?.let { layout.itemSize = values.size(it) }
        element.keyed("estimatedItemSize")?.let { layout.estimatedItemSize = values.size(it) }
        element.keyed("headerReferenceSize")?.let { layout.headerReferenceSize = values.size(it) }
        element.keyed("footerReferenceSize")?.let { layout.footerReferenceSize = values.size(it) }
        element.keyed("sectionInset")?.let { layout.sectionInset = values.inset(it) }
        return layout
    }

    // A system item exists only through its initialiser: its coder carries it (see construct).
    private fun makeBarButtonItem(element: NibElement): UIBarButtonItem {
        val systemItem = element["systemItem"]
        if (systemItem != null) {
            values.barButtonSystemItem(element, systemItem)
        }
        val item = construct(element, objectClass(element, UIBarButtonItem::class.java)) as UIBarButtonItem
        element["style"]?.let { item.style = values.barButtonItemStyle(element, it) }
        element["title"]?.let { item.title = it }
        if (element.child("connections") != null) {
            connectionSources.add(Source(element, item))
        }
        return item
    }

    private fun makeGestureRecognizer(element: NibElement): UIGestureRecognizer {
        val base = if (element.tag == "tapGestureRecognizer") UITapGestureRecognizer::class.java else UIPanGestureRecognizer::class.java
        val recognizer = construct(element, objectClass(element, base)) as UIGestureRecognizer
        element["cancelsTouchesInView"]?.let { recognizer.cancelsTouchesInView = NibText.isYes(it) }
        element["delaysTouchesBegan"]?.let { recognizer.delaysTouchesBegan = NibText.isYes(it) }
        element["delaysTouchesEnded"]?.let { recognizer.delaysTouchesEnded = NibText.isYes(it) }
        if (recognizer is UITapGestureRecognizer) {
            values.optionalNumber(element, "numberOfTapsRequired")?.let { recognizer.numberOfTapsRequired = it.toInt() }
            values.optionalNumber(element, "numberOfTouchesRequired")?.let { recognizer.numberOfTouchesRequired = it.toInt() }
        }
        if (recognizer is UIPanGestureRecognizer) {
            values.optionalNumber(element, "minimumNumberOfTouches")?.let { recognizer.minimumNumberOfTouches = it.toInt() }
            values.optionalNumber(element, "maximumNumberOfTouches")?.let { recognizer.maximumNumberOfTouches = it.toInt() }
        }
        if (element.child("connections") != null) {
            connectionSources.add(Source(element, recognizer))
        }
        return recognizer
    }

    //
    // Constraints
    //
    // Each one belongs to the view whose <constraints> holds it; one marked not installed is built
    // (an outlet may hold it) but left inactive.
    private fun installConstraints(element: NibElement, holder: UIView) {
        for (child in element.children) {
            val constraint = makeConstraint(child, holder)
            register(child, constraint)
            if (child["active"] == "NO") {
                continue
            }
            holder.addConstraint(constraint)
        }
    }

    private fun makeConstraint(element: NibElement, holder: UIView): NSLayoutConstraint {
        val first = element["firstItem"]?.let { constraintItem(element, it) } ?: holder
        val second = element["secondItem"]?.let { constraintItem(element, it) }
        val firstAttribute = NSLayoutConstraint.Attribute.valueOf(element["firstAttribute"] ?: values.fail(element, "firstAttribute is missing"))
        val secondAttribute = element["secondAttribute"]?.let { NSLayoutConstraint.Attribute.valueOf(it) } ?: NSLayoutConstraint.Attribute.notAnAttribute
        val relation = element["relation"]?.let { NSLayoutConstraint.Relation.valueOf(it) } ?: NSLayoutConstraint.Relation.equal
        val multiplier = element["multiplier"]?.let { NibText.multiplier(it) ?: values.fail(element, "multiplier \"${it}\" is not a number") } ?: 1.0
        val constant = if (NibText.isYes(element["symbolic"])) standardSpacing(first, second) else values.optionalNumber(element, "constant") ?: 0.0
        val constraint = NSLayoutConstraint(
            item = first,
            attribute = firstAttribute,
            relatedBy = relation,
            toItem = second,
            toAttribute = secondAttribute,
            multiplier = multiplier,
            constant = constant
        )
        values.optionalNumber(element, "priority")?.let { constraint.priority = UILayoutPriority(it) }
        element["identifier"]?.let { constraint.identifier = it }
        return constraint
    }

    private fun constraintItem(element: NibElement, id: String): Any {
        val item = objects[id] ?: values.fail(element, "item \"${id}\" not found")
        if (item !is UIView && item !is UILayoutGuide) {
            values.fail(element, "item \"${id}\" is neither a view nor a layout guide")
        }
        return item
    }

    // Interface Builder's "Standard": 20 points between a view and its container, 8 between siblings.
    private fun standardSpacing(first: Any, second: Any?): CGFloat {
        val firstView = first as? UIView ?: (first as? UILayoutGuide)?.owningView
        val secondView = second as? UIView ?: (second as? UILayoutGuide)?.owningView
        if (firstView == null || secondView == null) {
            return 8.0
        }
        if (firstView.superview === secondView || secondView.superview === firstView || firstView === secondView) {
            return 20.0
        }
        return 8.0
    }

    //
    // Connections
    //
    private fun connect() {
        val collections = IdentityHashMap<Any, LinkedHashMap<String, MutableList<Any>>>()
        for (source in connectionSources) {
            val connections = source.element.child("connections") ?: continue
            for (connection in connections.children) {
                when (connection.tag) {
                    "outlet" -> connectOutlet(connection, source)
                    "outletCollection" -> collectOutlet(connection, source, collections)
                    "action" -> connectAction(connection, source)
                    else -> values.fail(connection, "connection <${connection.tag}> is not supported")
                }
            }
        }
        for ((target, properties) in collections) {
            for ((name, items) in properties) {
                assignCollection(target, name, items)
            }
        }
    }

    // The object a connection points at; null for a nil File's Owner or First Responder.
    private fun destination(connection: NibElement): Any? {
        val id = connection["destination"] ?: values.fail(connection, "destination is missing")
        val found = objects[id]
        if (found != null) {
            return found
        }
        if (nilIds.contains(id)) {
            return null
        }
        return values.fail(connection, "destination \"${id}\" not found")
    }

    private fun connectOutlet(connection: NibElement, source: Source) {
        val name = connection["property"] ?: values.fail(connection, "property is missing")
        val value = destination(connection) ?: return
        val property = NibReflection.property(source.target.javaClass, name)
            ?: values.fail(source.element, "outlet \"${name}\" not found on ${source.target.javaClass.name}")
        val converted = NibReflection.convert(value, property.type)
            ?: values.fail(source.element, "outlet \"${name}\" is a ${property.type.simpleName}, not a ${value.javaClass.simpleName}")
        property.write(source.target, converted.value)
    }

    private fun collectOutlet(connection: NibElement, source: Source, collections: IdentityHashMap<Any, LinkedHashMap<String, MutableList<Any>>>) {
        val name = connection["property"] ?: values.fail(connection, "property is missing")
        val value = destination(connection) ?: return
        val target = source.target
        if (name == "gestureRecognizers" && target is UIView) {
            target.addGestureRecognizer(value as? UIGestureRecognizer ?: values.fail(connection, "is not a gesture recognizer"))
            return
        }
        val properties = collections.getOrPut(target) { LinkedHashMap() }
        properties.getOrPut(name) { ArrayList() }.add(value)
    }

    // Interface Builder appends to the collection, in document order.
    private fun assignCollection(target: Any, name: String, items: List<Any>) {
        val element = connectionSources.firstOrNull { it.target === target }?.element ?: document
        val property = NibReflection.property(target.javaClass, name)
            ?: values.fail(element, "outlet collection \"${name}\" not found on ${target.javaClass.name}")
        val existing = property.storedValue(target) as? List<*> ?: listOf<Any>()
        val list = ArrayList<Any?>(existing)
        list.addAll(items)
        if (!property.type.isAssignableFrom(ArrayList::class.java)) {
            values.fail(element, "outlet collection \"${name}\" is a ${property.type.simpleName}, not a list")
        }
        property.write(target, list)
    }

    private fun connectAction(connection: NibElement, source: Source) {
        val selector = Selector(connection["selector"] ?: values.fail(connection, "selector is missing"))
        val target = destination(connection)
        if (target != null && !selector.isImplemented(by = target)) {
            values.fail(source.element, "action \"${selector.name.substringBefore(':')}\" not found on ${target.javaClass.name}")
        }
        when (val sender = source.target) {
            is UIControl -> sender.addTarget(target, action = selector, `for` = values.controlEvent(connection))
            is UIGestureRecognizer -> target?.let { sender.addTarget(it, action = selector) }
            is UIBarButtonItem -> {
                sender.target = target
                sender.action = selector
            }
            else -> values.fail(source.element, "a ${sender.javaClass.simpleName} sends no action")
        }
    }

    //
    // Runtime attributes and awakeFromNib
    //
    private fun applyRuntimeAttributes(source: Source) {
        val view = source.target
        for (attribute in source.element.children) {
            val keyPath = attribute["keyPath"] ?: values.fail(attribute, "keyPath is missing")
            val value = runtimeValue(attribute)
            try {
                NibReflection.setValue(view, keyPath, value, adapt = ::bridge)
            } catch (error: NoSuchElementException) {
                values.fail(attribute, "key path \"${keyPath}\" not found on ${view.javaClass.name}")
            } catch (error: IllegalArgumentException) {
                values.fail(attribute, "key path \"${keyPath}\": ${error.message}")
            }
        }
    }

    private fun runtimeValue(attribute: NibElement): Any? {
        return when (attribute["type"]) {
            "boolean" -> NibText.isYes(attribute["value"])
            "number" -> runtimeNumber(attribute)
            "string" -> attribute["value"]
            "color" -> values.color(attribute.child("color") ?: values.fail(attribute, "colour is missing"))
            "size" -> values.size(attribute.child("size") ?: values.fail(attribute, "size is missing"))
            "point" -> values.point(attribute.child("point") ?: values.fail(attribute, "point is missing"))
            "rect" -> values.rect(attribute.child("rect") ?: values.fail(attribute, "rect is missing"))
            "image" -> values.image(attribute["value"] ?: values.fail(attribute, "image name is missing"), null)
            "nil" -> null
            else -> values.fail(attribute, "runtime attribute type \"${attribute["type"]}\" is not supported")
        }
    }

    private fun runtimeNumber(attribute: NibElement): Number {
        val integer = attribute.child("integer")
        if (integer != null) {
            return values.number(integer, "value").toLong()
        }
        val real = attribute.child("real") ?: values.fail(attribute, "number is missing")
        return values.number(real, "value")
    }

    // UIKit bridges a colour given to a CGColor property (layer.borderColor) to its CGColor.
    private fun bridge(value: Any?, type: Class<*>): Any? {
        if (value is UIColor && type == CGColor::class.java) {
            return value.cgColor
        }
        return value
    }

    // Every object the nib made gets awakeFromNib(); File's Owner does not.
    private fun awake(item: Any) {
        if (item is UIView) {
            item.awakeFromNib()
            return
        }
        val method = NibReflection.action(item.javaClass, "awakeFromNib") ?: return
        if (method.parameterCount != 0) {
            return
        }
        try {
            method.invoke(item)
        } catch (error: InvocationTargetException) {
            throw error.targetException
        }
    }

    private companion object {

        // The attributes a class's init(coder:) reads itself, by element.
        val coderKeys = mapOf(
            "button" to listOf("buttonType"),
            "barButtonItem" to listOf("systemItem", "style")
        )
    }

    private inline fun <reified T> cast(element: NibElement, item: Any): T {
        return item as? T ?: values.fail(element, "needs a ${T::class.java.simpleName}, not a ${item.javaClass.simpleName}")
    }
}
