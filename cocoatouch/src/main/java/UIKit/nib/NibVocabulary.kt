package UIKit.nib


// What the nib builder understands, as data: every element, attribute, attribute value and key it
// decodes or knowingly ignores. NibValidator checks a xib against it, so a xib that passes is one
// the builder reads completely; the builder's `when` branches decode exactly these values. Pure
// Kotlin on purpose: the validator runs in JVM unit tests.
//
// Knowingly ignored (Interface Builder bookkeeping, or a value equal to UIKit's default):
// document/device/dependencies, canvasLocation, simulatedDestinationMetrics, customFonts, misplaced,
// ambiguous, fixedFrame, customModule(Provider), userLabel, dataMode, multipleTouchEnabled (Android
// routes every pointer to the gesture that owns it), clearsContextBeforeDrawing (drawing always starts
// clear), a cell's indentationWidth and rowHeight (canvas only), label baselineAdjustment (only the
// default alignBaselines is accepted), button lineBreakMode (the configuration lays its title out, by its
// titleLineBreakMode).
object NibVocabulary {

    // An attribute maps to the set of values the builder decodes, or to null for any value.
    class Element(val attributes: Map<String, Set<String>?>)

    private val yesNo = setOf("YES", "NO")

    private val identity: Map<String, Set<String>?> = mapOf(
        "id" to null,
        "userLabel" to null,
        "customClass" to null,
        "customModule" to null,
        "customModuleProvider" to null
    )

    private val view: Map<String, Set<String>?> = identity + mapOf(
        "key" to null,
        "contentMode" to setOf(
            "scaleToFill", "scaleAspectFit", "scaleAspectFill", "redraw", "center", "top", "bottom",
            "left", "right", "topLeft", "topRight", "bottomLeft", "bottomRight"
        ),
        "opaque" to yesNo,
        "alpha" to null,
        "hidden" to yesNo,
        "clipsSubviews" to yesNo,
        "userInteractionEnabled" to yesNo,
        "multipleTouchEnabled" to yesNo,
        "translatesAutoresizingMaskIntoConstraints" to yesNo,
        "tag" to null,
        "horizontalHuggingPriority" to null,
        "verticalHuggingPriority" to null,
        "horizontalCompressionResistancePriority" to null,
        "verticalCompressionResistancePriority" to null,
        "insetsLayoutMarginsFromSafeArea" to yesNo,
        "preservesSuperviewLayoutMargins" to yesNo,
        "customSpacing" to null,
        "misplaced" to yesNo,
        "ambiguous" to yesNo,
        "fixedFrame" to yesNo,
        "clearsContextBeforeDrawing" to yesNo
    )

    private val control: Map<String, Set<String>?> = view + mapOf(
        "contentHorizontalAlignment" to setOf("center", "left", "right", "fill", "leading", "trailing"),
        "contentVerticalAlignment" to setOf("center", "top", "bottom", "fill")
    )

    val textAlignments = setOf("natural", "left", "center", "right", "justified")

    val lineBreakModes = setOf("wordWrap", "charWrap", "characterWrap", "clip", "headTruncation", "tailTruncation", "middleTruncation")

    private val scroll: Map<String, Set<String>?> = view + mapOf(
        "alwaysBounceVertical" to yesNo,
        "alwaysBounceHorizontal" to yesNo,
        "showsHorizontalScrollIndicator" to yesNo,
        "showsVerticalScrollIndicator" to yesNo,
        "keyboardDismissMode" to setOf("none", "onDrag", "interactive"),
        "minimumZoomScale" to null,
        "maximumZoomScale" to null
    )

    private val gesture: Map<String, Set<String>?> = identity + mapOf(
        "cancelsTouchesInView" to yesNo,
        "delaysTouchesBegan" to yesNo,
        "delaysTouchesEnded" to yesNo
    )

    // Views, by the tag Interface Builder gives them, with the UIKit class each one is by default.
    val viewClasses: Map<String, String> = mapOf(
        "view" to "UIView",
        "label" to "UILabel",
        "button" to "UIButton",
        "imageView" to "UIImageView",
        "stackView" to "UIStackView",
        "scrollView" to "UIScrollView",
        "tableView" to "UITableView",
        "tableViewCell" to "UITableViewCell",
        "tableViewCellContentView" to "UIView",
        "collectionView" to "UICollectionView",
        "collectionViewCell" to "UICollectionViewCell",
        "textField" to "UITextField",
        "textView" to "UITextView",
        "switch" to "UISwitch",
        "activityIndicatorView" to "UIActivityIndicatorView",
        "datePicker" to "UIDatePicker",
        "toolbar" to "UIToolbar"
    )

    // Every object element, views included.
    val objectClasses: Map<String, String> = viewClasses + mapOf(
        "barButtonItem" to "UIBarButtonItem",
        "tapGestureRecognizer" to "UITapGestureRecognizer",
        "panGestureRecognizer" to "UIPanGestureRecognizer",
        "collectionViewFlowLayout" to "UICollectionViewFlowLayout"
    )

    val constraintAttributes = setOf(
        "left", "right", "top", "bottom", "leading", "trailing", "width", "height", "centerX", "centerY",
        "firstBaseline", "lastBaseline", "leftMargin", "rightMargin", "topMargin", "bottomMargin",
        "leadingMargin", "trailingMargin", "centerXWithinMargins", "centerYWithinMargins"
    )

    val accessibilityTraits = setOf(
        "button", "link", "image", "selected", "staticText", "notEnabled", "updatesFrequently", "adjustable", "header"
    )

    val runtimeAttributeTypes = setOf("boolean", "number", "string", "color", "size", "point", "rect", "image", "nil")

    val elements: Map<String, Element> = mapOf(
        // Document structure and Interface Builder bookkeeping.
        "document" to element(
            "type" to null, "version" to null, "toolsVersion" to null, "targetRuntime" to null,
            "propertyAccessControl" to null, "useAutolayout" to null, "useTraitCollections" to null,
            "useSafeAreas" to null, "colorMatched" to null
        ),
        "device" to element("id" to null, "orientation" to null, "appearance" to null),
        "adaptation" to element("id" to null),
        "dependencies" to element(),
        "deployment" to element("identifier" to null),
        "plugIn" to element("identifier" to null, "version" to null),
        "capability" to element("name" to null, "minToolsVersion" to null),
        "customFonts" to element("key" to null),
        "array" to element("key" to null),
        "string" to element("key" to null),
        "objects" to element(),
        "resources" to element(),
        "image" to element("name" to null, "catalog" to setOf("system"), "width" to null, "height" to null),
        "namedColor" to element("name" to null),
        "systemColor" to element("name" to null),
        "placeholder" to Element(identity + mapOf("placeholderIdentifier" to setOf("IBFilesOwner", "IBFirstResponder"))),
        "point" to element("key" to null, "x" to null, "y" to null),
        "freeformSimulatedSizeMetrics" to element("key" to null),

        // Views.
        "view" to Element(view),
        "label" to Element(view + mapOf(
            "text" to null,
            "textAlignment" to textAlignments,
            "lineBreakMode" to lineBreakModes,
            "numberOfLines" to null,
            "baselineAdjustment" to setOf("alignBaselines"),
            "adjustsFontSizeToFit" to yesNo,
            "minimumScaleFactor" to null,
            "minimumFontSize" to null
        )),
        "button" to Element(control + mapOf("lineBreakMode" to null, "buttonType" to setOf("custom", "system"))),
        "imageView" to Element(view + mapOf("image" to null, "catalog" to setOf("system"))),
        "stackView" to Element(view + mapOf(
            "axis" to setOf("horizontal", "vertical"),
            "alignment" to setOf("fill", "leading", "top", "firstBaseline", "center", "trailing", "bottom", "lastBaseline"),
            "distribution" to setOf("fill", "fillEqually", "fillProportionally", "equalSpacing", "equalCentering"),
            "spacing" to null,
            "layoutMarginsRelativeArrangement" to yesNo,
            "isLayoutMarginsRelativeArrangement" to yesNo
        )),
        "scrollView" to Element(scroll),
        "tableView" to Element(scroll + mapOf(
            "style" to setOf("plain"),
            "separatorStyle" to setOf("none", "default"),
            "rowHeight" to null,
            "estimatedRowHeight" to null,
            "sectionHeaderHeight" to null,
            "sectionFooterHeight" to null,
            "dataMode" to null
        )),
        "tableViewCell" to Element(view + mapOf(
            "selectionStyle" to setOf("none", "default", "blue", "gray"),
            "reuseIdentifier" to null,
            "indentationWidth" to null,
            "rowHeight" to null
        )),
        "tableViewCellContentView" to Element(view + mapOf("tableViewCell" to null)),
        "collectionView" to Element(scroll + mapOf("dataMode" to null)),
        "collectionViewCell" to Element(view + mapOf("reuseIdentifier" to null)),
        "collectionViewFlowLayout" to element(
            "id" to null, "key" to null,
            "scrollDirection" to setOf("vertical", "horizontal"),
            "minimumLineSpacing" to null,
            "minimumInteritemSpacing" to null
        ),
        "textField" to Element(control + mapOf(
            "text" to null,
            "placeholder" to null,
            "textAlignment" to textAlignments,
            "clearButtonMode" to setOf("never", "whileEditing", "unlessEditing", "always"),
            "adjustsFontSizeToFit" to yesNo,
            "minimumFontSize" to null
        )),
        "textView" to Element(scroll + mapOf("text" to null, "textAlignment" to textAlignments)),
        "switch" to Element(control + mapOf("on" to yesNo)),
        "activityIndicatorView" to Element(view + mapOf(
            "style" to setOf("medium", "large"),
            "hidesWhenStopped" to yesNo,
            "animating" to yesNo
        )),
        "datePicker" to Element(control + mapOf(
            "datePickerMode" to setOf("date", "time", "dateAndTime"),
            "style" to setOf("compact", "inline")
        )),
        "toolbar" to Element(view),
        "items" to element(),
        "barButtonItem" to Element(identity + mapOf(
            "style" to setOf("plain", "done"),
            "systemItem" to setOf("flexibleSpace"),
            "title" to null
        )),
        "tapGestureRecognizer" to Element(gesture + mapOf("numberOfTapsRequired" to null, "numberOfTouchesRequired" to null)),
        "panGestureRecognizer" to Element(gesture + mapOf("minimumNumberOfTouches" to null, "maximumNumberOfTouches" to null)),
        "subviews" to element(),
        // Xcode's mark on a view that has recognizers; they reach it by its gestureRecognizers outlet collection.
        "gestureRecognizers" to element(),

        // Values decoded into the parent.
        "rect" to element("key" to null, "x" to null, "y" to null, "width" to null, "height" to null),
        "size" to element("key" to null, "width" to null, "height" to null),
        "inset" to element("key" to null, "minX" to null, "maxX" to null, "minY" to null, "maxY" to null),
        "edgeInsets" to element("key" to null, "top" to null, "left" to null, "bottom" to null, "right" to null),
        "directionalEdgeInsets" to element("key" to null, "top" to null, "leading" to null, "bottom" to null, "trailing" to null),
        "autoresizingMask" to element(
            "key" to null, "widthSizable" to yesNo, "heightSizable" to yesNo, "flexibleMinX" to yesNo,
            "flexibleMaxX" to yesNo, "flexibleMinY" to yesNo, "flexibleMaxY" to yesNo
        ),
        "color" to element(
            "key" to null, "red" to null, "green" to null, "blue" to null, "alpha" to null, "white" to null,
            "colorSpace" to setOf("custom"),
            "customColorSpace" to setOf("sRGB", "extendedSRGB", "genericGamma22GrayColorSpace"),
            "name" to null, "systemColor" to null
        ),
        "nil" to element("key" to null),
        "fontDescription" to element(
            "key" to null, "name" to null, "family" to null, "pointSize" to null,
            "type" to setOf("system", "boldSystem"),
            "weight" to setOf("ultraLight", "thin", "light", "regular", "medium", "semibold", "bold", "heavy", "black")
        ),
        "preferredSymbolConfiguration" to element(
            "key" to null, "configurationType" to setOf("pointSize"), "pointSize" to null,
            "weight" to setOf("regular", "medium", "semibold", "bold")
        ),
        "state" to element(
            "key" to setOf("normal", "highlighted", "selected", "disabled"), "title" to null, "image" to null,
            "catalog" to setOf("system")
        ),
        "buttonConfiguration" to element(
            "key" to null, "style" to setOf("plain", "filled"), "title" to null, "image" to null,
            "catalog" to setOf("system"), "imagePlacement" to setOf("leading", "trailing", "top", "bottom"),
            "imagePadding" to null, "cornerStyle" to setOf("capsule"), "titleLineBreakMode" to lineBreakModes
        ),
        "backgroundConfiguration" to element("key" to null, "cornerRadius" to null, "strokeWidth" to null),
        "textInputTraits" to element(
            "key" to null,
            "autocapitalizationType" to setOf("none", "words", "sentences"),
            "autocorrectionType" to setOf("no"),
            "spellCheckingType" to setOf("no"),
            "keyboardType" to setOf("URL", "emailAddress", "numberPad", "numbersAndPunctuation"),
            "returnKeyType" to setOf("continue", "done", "next", "search", "send"),
            "secureTextEntry" to yesNo,
            "smartDashesType" to setOf("no"),
            "smartInsertDeleteType" to setOf("no"),
            "smartQuotesType" to setOf("no"),
            "textContentType" to setOf("email", "new-password", "one-time-code", "password", "username"),
            "enablesReturnKeyAutomatically" to yesNo
        ),
        "accessibility" to element("key" to null, "label" to null, "hint" to null, "identifier" to null),
        "accessibilityTraits" to Element(mapOf("key" to null) + accessibilityTraits.associateWith { yesNo }),
        "bool" to element("key" to null, "value" to yesNo),
        "viewLayoutGuide" to element("key" to null, "id" to null),
        "keyboardLayoutGuide" to element("key" to null, "id" to null),
        "userDefinedRuntimeAttributes" to element(),
        "userDefinedRuntimeAttribute" to element("type" to runtimeAttributeTypes, "keyPath" to null, "value" to null),
        "integer" to element("key" to null, "value" to null),
        "real" to element("key" to null, "value" to null),

        // Constraints and connections.
        "constraints" to element(),
        "constraint" to element(
            "id" to null, "identifier" to null,
            "firstItem" to null, "firstAttribute" to constraintAttributes,
            "secondItem" to null, "secondAttribute" to constraintAttributes,
            "relation" to setOf("equal", "lessThanOrEqual", "greaterThanOrEqual"),
            "multiplier" to null, "constant" to null, "priority" to null,
            "symbolic" to yesNo, "active" to yesNo
        ),
        "connections" to element(),
        "outlet" to element("property" to null, "destination" to null, "id" to null),
        "outletCollection" to element(
            "property" to null, "destination" to null, "id" to null, "appends" to setOf("YES"),
            "collectionClass" to setOf("NSMutableArray")
        ),
        "action" to element(
            "selector" to null, "destination" to null, "id" to null,
            "eventType" to setOf("touchUpInside", "editingChanged", "valueChanged")
        )
    )

    // The keys an element may carry, by the tag of its parent ("" is no key, null any key). An
    // element missing here carries no key.
    val keys: Map<String, Map<String, Set<String>?>> = mapOf(
        "rect" to forViews("frame") + mapOf("userDefinedRuntimeAttribute" to setOf("value")),
        "autoresizingMask" to forViews("autoresizingMask"),
        "point" to forViews("canvasLocation") + mapOf("userDefinedRuntimeAttribute" to setOf("value")),
        "size" to mapOf(
            "collectionViewFlowLayout" to setOf("itemSize", "estimatedItemSize", "headerReferenceSize", "footerReferenceSize"),
            "userDefinedRuntimeAttribute" to setOf("value")
        ),
        "inset" to mapOf("collectionViewFlowLayout" to setOf("sectionInset")),
        "edgeInsets" to forViews("layoutMargins"),
        "directionalEdgeInsets" to forViews("directionalLayoutMargins") + mapOf("buttonConfiguration" to setOf("contentInsets")),
        "freeformSimulatedSizeMetrics" to forViews("simulatedDestinationMetrics"),
        "color" to merge(
            forViews("backgroundColor", "tintColor"),
            mapOf(
                "label" to setOf("textColor"),
                "textField" to setOf("textColor"),
                "textView" to setOf("textColor"),
                "activityIndicatorView" to setOf("color"),
                "switch" to setOf("onTintColor"),
                "state" to setOf("titleColor"),
                "buttonConfiguration" to setOf("baseForegroundColor", "baseBackgroundColor"),
                "backgroundConfiguration" to setOf("backgroundColor", "strokeColor"),
                "userDefinedRuntimeAttribute" to setOf("value"),
                "namedColor" to setOf(""),
                "systemColor" to setOf("")
            )
        ),
        "nil" to mapOf("label" to setOf("textColor", "highlightedColor")),
        "fontDescription" to mapOf(
            "label" to setOf("fontDescription"),
            "textField" to setOf("fontDescription"),
            "textView" to setOf("fontDescription"),
            "buttonConfiguration" to setOf("titleFontDescription")
        ),
        "preferredSymbolConfiguration" to mapOf(
            "imageView" to setOf("preferredSymbolConfiguration"),
            "buttonConfiguration" to setOf("preferredSymbolConfigurationForImage")
        ),
        "state" to mapOf("button" to setOf("normal", "highlighted", "selected", "disabled")),
        "buttonConfiguration" to mapOf("button" to setOf("configuration")),
        "backgroundConfiguration" to mapOf("buttonConfiguration" to setOf("background")),
        "textInputTraits" to mapOf("textField" to setOf("textInputTraits"), "textView" to setOf("textInputTraits")),
        "accessibility" to forViews("accessibilityConfiguration"),
        "accessibilityTraits" to mapOf("accessibility" to setOf("traits")),
        "bool" to mapOf("accessibility" to setOf("isElement")),
        "viewLayoutGuide" to merge(
            forViews("safeArea", "keyboard"),
            mapOf(
                "scrollView" to setOf("contentLayoutGuide", "frameLayoutGuide"),
                "tableView" to setOf("contentLayoutGuide", "frameLayoutGuide"),
                "collectionView" to setOf("contentLayoutGuide", "frameLayoutGuide"),
                "textView" to setOf("contentLayoutGuide", "frameLayoutGuide")
            )
        ),
        "keyboardLayoutGuide" to forViews("keyboard"),
        "integer" to mapOf("userDefinedRuntimeAttribute" to setOf("value")),
        "real" to mapOf("userDefinedRuntimeAttribute" to setOf("value")),
        "tableViewCellContentView" to mapOf("tableViewCell" to setOf("contentView")),
        "view" to mapOf("collectionViewCell" to setOf("contentView"), "subviews" to setOf(""), "objects" to setOf("")),
        "collectionViewFlowLayout" to mapOf("collectionView" to setOf("collectionViewLayout")),
        "customFonts" to mapOf("document" to setOf("customFonts")),
        "array" to mapOf("customFonts" to null)
    )

    // Whether `key` (null for none) is one an element `tag` may carry under `parentTag`.
    fun allowsKey(tag: String, parentTag: String?, key: String?): Boolean {
        val byParent = keys[tag] ?: return key == null
        val parent = parentTag ?: ""
        if (!byParent.containsKey(parent)) {
            return false
        }
        val allowed = byParent[parent] ?: return true
        return allowed.contains(key ?: "")
    }

    private fun element(vararg attributes: Pair<String, Set<String>?>): Element {
        return Element(mapOf(*attributes))
    }

    private fun forViews(vararg keys: String): Map<String, Set<String>?> {
        return viewClasses.keys.associateWith { setOf(*keys) }
    }

    private fun merge(first: Map<String, Set<String>?>, second: Map<String, Set<String>?>): Map<String, Set<String>?> {
        val result = LinkedHashMap(first)
        for ((parent, keys) in second) {
            result[parent] = (result[parent] ?: setOf()) + (keys ?: setOf())
        }
        return result
    }
}
