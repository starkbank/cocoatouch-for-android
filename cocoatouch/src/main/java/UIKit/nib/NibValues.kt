package UIKit.nib

import Foundation.*
import UIKit.*


// Interface Builder's value elements and enumerated attributes as UIKit values. The values each
// `when` decodes are the ones NibVocabulary lists, so a validated xib never reaches an `else`.
internal class NibValues(private val nibName: String, private val document: NibElement) {

    fun fail(element: NibElement, message: String): Nothing {
        throw IllegalStateException("UINib \"${nibName}\": ${element.description}: ${message}")
    }

    fun number(element: NibElement, name: String): Double {
        val text = element[name] ?: fail(element, "attribute ${name} is missing")
        return text.toDoubleOrNull() ?: fail(element, "${name}=\"${text}\" is not a number")
    }

    fun optionalNumber(element: NibElement, name: String): Double? {
        if (element[name] == null) {
            return null
        }
        return number(element, name)
    }

    fun rect(element: NibElement): CGRect {
        return CGRect(
            x = number(element, "x"),
            y = number(element, "y"),
            width = number(element, "width"),
            height = number(element, "height")
        )
    }

    fun size(element: NibElement): CGSize {
        return CGSize(width = number(element, "width"), height = number(element, "height"))
    }

    fun point(element: NibElement): CGPoint {
        return CGPoint(x = number(element, "x"), y = number(element, "y"))
    }

    fun edgeInsets(element: NibElement): UIEdgeInsets {
        return UIEdgeInsets(
            top = number(element, "top"),
            left = number(element, "left"),
            bottom = number(element, "bottom"),
            right = number(element, "right")
        )
    }

    fun directionalEdgeInsets(element: NibElement): NSDirectionalEdgeInsets {
        return NSDirectionalEdgeInsets(
            top = number(element, "top"),
            leading = number(element, "leading"),
            bottom = number(element, "bottom"),
            trailing = number(element, "trailing")
        )
    }

    // A flow layout's sectionInset is written as the four edges of a rectangle.
    fun inset(element: NibElement): UIEdgeInsets {
        return UIEdgeInsets(
            top = number(element, "minY"),
            left = number(element, "minX"),
            bottom = number(element, "maxY"),
            right = number(element, "maxX")
        )
    }

    fun autoresizingMask(element: NibElement): UIView.AutoresizingMask {
        val flags = listOf(
            "flexibleMinX" to UIView.AutoresizingMask.flexibleLeftMargin,
            "widthSizable" to UIView.AutoresizingMask.flexibleWidth,
            "flexibleMaxX" to UIView.AutoresizingMask.flexibleRightMargin,
            "flexibleMinY" to UIView.AutoresizingMask.flexibleTopMargin,
            "heightSizable" to UIView.AutoresizingMask.flexibleHeight,
            "flexibleMaxY" to UIView.AutoresizingMask.flexibleBottomMargin
        )
        val members = flags.filter { NibText.isYes(element[it.first]) }.map { it.second }
        return UIView.AutoresizingMask(*members.toTypedArray())
    }

    // A named colour comes from the asset catalog, as on iOS, and falls back to the value the xib
    // keeps in <resources>. A system colour is read from <resources> too (Interface Builder always
    // writes it there): that is its light appearance, the one the app's xibs are designed in.
    fun color(element: NibElement): UIColor {
        val name = element["name"]
        if (name != null) {
            return UIColor(named = name) ?: resourceColor("namedColor", name) ?: fail(element, "colour \"${name}\" not found")
        }
        val system = element["systemColor"]
        if (system != null) {
            return resourceColor("systemColor", system) ?: fail(element, "system colour \"${system}\" has no value in <resources>")
        }
        val alpha = optionalNumber(element, "alpha") ?: 1.0
        val white = optionalNumber(element, "white")
        if (white != null) {
            return UIColor(white = white, alpha = alpha)
        }
        return UIColor(red = number(element, "red"), green = number(element, "green"), blue = number(element, "blue"), alpha = alpha)
    }

    // A custom font that is not in the bundle falls back to the system font of the same size.
    fun font(element: NibElement): UIFont {
        val size = number(element, "pointSize")
        val name = element["name"]
        if (name != null) {
            return UIFont(name = name, size = size) ?: UIFont.systemFont(ofSize = size)
        }
        if (element["type"] == "boldSystem") {
            return UIFont.boldSystemFont(ofSize = size)
        }
        val weight = element["weight"] ?: return UIFont.systemFont(ofSize = size)
        return UIFont.systemFont(ofSize = size, weight = fontWeight(element, weight))
    }

    // An image the bundle lacks is nil, as UIKit leaves it (it only logs).
    fun image(name: String, catalog: String?): UIImage? {
        if (catalog == "system") {
            return UIImage(systemName = name)
        }
        return UIImage(named = name)
    }

    fun symbolConfiguration(element: NibElement): UIImage.SymbolConfiguration {
        val weight = element["weight"]?.let { UIImage.SymbolConfiguration.Weight.valueOf(it) } ?: UIImage.SymbolConfiguration.Weight.unspecified
        return UIImage.SymbolConfiguration(pointSize = number(element, "pointSize"), weight = weight)
    }

    fun accessibilityTraits(element: NibElement): UIAccessibilityTraits {
        val traits = listOf(
            "button" to UIAccessibilityTraits.button,
            "link" to UIAccessibilityTraits.link,
            "image" to UIAccessibilityTraits.image,
            "selected" to UIAccessibilityTraits.selected,
            "staticText" to UIAccessibilityTraits.staticText,
            "notEnabled" to UIAccessibilityTraits.notEnabled,
            "updatesFrequently" to UIAccessibilityTraits.updatesFrequently,
            "adjustable" to UIAccessibilityTraits.adjustable,
            "header" to UIAccessibilityTraits.header
        )
        val members = traits.filter { NibText.isYes(element[it.first]) }.map { it.second }
        return UIAccessibilityTraits(*members.toTypedArray())
    }

    fun lineBreakMode(element: NibElement, value: String): NSLineBreakMode {
        return when (value) {
            "wordWrap" -> NSLineBreakMode.byWordWrapping
            "charWrap", "characterWrap" -> NSLineBreakMode.byCharWrapping
            "clip" -> NSLineBreakMode.byClipping
            "headTruncation" -> NSLineBreakMode.byTruncatingHead
            "tailTruncation" -> NSLineBreakMode.byTruncatingTail
            "middleTruncation" -> NSLineBreakMode.byTruncatingMiddle
            else -> fail(element, "lineBreakMode \"${value}\" is not supported")
        }
    }

    fun controlState(element: NibElement): UIControl.State {
        return when (element.key) {
            "normal" -> UIControl.State.normal
            "highlighted" -> UIControl.State.highlighted
            "selected" -> UIControl.State.selected
            "disabled" -> UIControl.State.disabled
            else -> fail(element, "state \"${element.key}\" is not supported")
        }
    }

    fun controlEvent(element: NibElement): UIControl.Event {
        return when (element["eventType"]) {
            "touchUpInside" -> UIControl.Event.touchUpInside
            "editingChanged" -> UIControl.Event.editingChanged
            "valueChanged" -> UIControl.Event.valueChanged
            else -> fail(element, "eventType \"${element["eventType"]}\" is not supported")
        }
    }

    fun directionalEdge(element: NibElement, value: String): NSDirectionalRectEdge {
        return when (value) {
            "leading" -> NSDirectionalRectEdge.leading
            "trailing" -> NSDirectionalRectEdge.trailing
            "top" -> NSDirectionalRectEdge.top
            "bottom" -> NSDirectionalRectEdge.bottom
            else -> fail(element, "imagePlacement \"${value}\" is not supported")
        }
    }

    fun keyboardDismissMode(element: NibElement, value: String): UIScrollView.KeyboardDismissMode {
        return when (value) {
            "none" -> UIScrollView.KeyboardDismissMode.none
            "onDrag" -> UIScrollView.KeyboardDismissMode.onDrag
            "interactive" -> UIScrollView.KeyboardDismissMode.interactive
            else -> fail(element, "keyboardDismissMode \"${value}\" is not supported")
        }
    }

    fun separatorStyle(element: NibElement, value: String): UITableViewCell.SeparatorStyle {
        return when (value) {
            "none" -> UITableViewCell.SeparatorStyle.none
            "default" -> UITableViewCell.SeparatorStyle.singleLine
            else -> fail(element, "separatorStyle \"${value}\" is not supported")
        }
    }

    fun selectionStyle(element: NibElement, value: String): UITableViewCell.SelectionStyle {
        return when (value) {
            "none" -> UITableViewCell.SelectionStyle.none
            "default" -> UITableViewCell.SelectionStyle.default
            "blue" -> UITableViewCell.SelectionStyle.blue
            "gray" -> UITableViewCell.SelectionStyle.gray
            else -> fail(element, "selectionStyle \"${value}\" is not supported")
        }
    }

    fun clearButtonMode(element: NibElement, value: String): UITextField.ViewMode {
        return when (value) {
            "never" -> UITextField.ViewMode.never
            "whileEditing" -> UITextField.ViewMode.whileEditing
            "unlessEditing" -> UITextField.ViewMode.unlessEditing
            "always" -> UITextField.ViewMode.always
            else -> fail(element, "clearButtonMode \"${value}\" is not supported")
        }
    }

    fun activityIndicatorStyle(element: NibElement, value: String): UIActivityIndicatorView.Style {
        return when (value) {
            "medium" -> UIActivityIndicatorView.Style.medium
            "large" -> UIActivityIndicatorView.Style.large
            else -> fail(element, "activity indicator style \"${value}\" is not supported")
        }
    }

    fun datePickerMode(element: NibElement, value: String): UIDatePicker.Mode {
        return when (value) {
            "date" -> UIDatePicker.Mode.date
            "time" -> UIDatePicker.Mode.time
            "dateAndTime" -> UIDatePicker.Mode.dateAndTime
            else -> fail(element, "datePickerMode \"${value}\" is not supported")
        }
    }

    fun datePickerStyle(element: NibElement, value: String): UIDatePickerStyle {
        return when (value) {
            "compact" -> UIDatePickerStyle.compact
            "inline" -> UIDatePickerStyle.inline
            else -> fail(element, "date picker style \"${value}\" is not supported")
        }
    }

    fun scrollDirection(element: NibElement, value: String): UICollectionView.ScrollDirection {
        return when (value) {
            "vertical" -> UICollectionView.ScrollDirection.vertical
            "horizontal" -> UICollectionView.ScrollDirection.horizontal
            else -> fail(element, "scrollDirection \"${value}\" is not supported")
        }
    }

    fun barButtonItemStyle(element: NibElement, value: String): UIBarButtonItem.Style {
        return when (value) {
            "plain" -> UIBarButtonItem.Style.plain
            "done" -> UIBarButtonItem.Style.done
            else -> fail(element, "bar button item style \"${value}\" is not supported")
        }
    }

    fun barButtonSystemItem(element: NibElement, value: String): UIBarButtonItem.SystemItem {
        if (value != "flexibleSpace") {
            fail(element, "systemItem \"${value}\" is not supported")
        }
        return UIBarButtonItem.SystemItem.flexibleSpace
    }

    fun autocapitalizationType(element: NibElement, value: String): UITextAutocapitalizationType {
        return when (value) {
            "none" -> UITextAutocapitalizationType.none
            "words" -> UITextAutocapitalizationType.words
            "sentences" -> UITextAutocapitalizationType.sentences
            else -> fail(element, "autocapitalizationType \"${value}\" is not supported")
        }
    }

    fun keyboardType(element: NibElement, value: String): UIKeyboardType {
        return when (value) {
            "URL" -> UIKeyboardType.URL
            "emailAddress" -> UIKeyboardType.emailAddress
            "numberPad" -> UIKeyboardType.numberPad
            "numbersAndPunctuation" -> UIKeyboardType.numbersAndPunctuation
            else -> fail(element, "keyboardType \"${value}\" is not supported")
        }
    }

    fun returnKeyType(element: NibElement, value: String): UIReturnKeyType {
        return when (value) {
            "continue" -> UIReturnKeyType.`continue`
            "done" -> UIReturnKeyType.done
            "next" -> UIReturnKeyType.next
            "search" -> UIReturnKeyType.search
            "send" -> UIReturnKeyType.send
            else -> fail(element, "returnKeyType \"${value}\" is not supported")
        }
    }

    // Interface Builder writes the content type's raw value.
    fun textContentType(element: NibElement, value: String): UITextContentType {
        return when (value) {
            "email" -> UITextContentType.emailAddress
            "new-password" -> UITextContentType.newPassword
            "one-time-code" -> UITextContentType.oneTimeCode
            "password" -> UITextContentType.password
            "username" -> UITextContentType.username
            else -> fail(element, "textContentType \"${value}\" is not supported")
        }
    }

    private fun fontWeight(element: NibElement, value: String): UIFont.Weight {
        return when (value) {
            "ultraLight" -> UIFont.Weight.ultraLight
            "thin" -> UIFont.Weight.thin
            "light" -> UIFont.Weight.light
            "regular" -> UIFont.Weight.regular
            "medium" -> UIFont.Weight.medium
            "semibold" -> UIFont.Weight.semibold
            "bold" -> UIFont.Weight.bold
            "heavy" -> UIFont.Weight.heavy
            "black" -> UIFont.Weight.black
            else -> fail(element, "font weight \"${value}\" is not supported")
        }
    }

    private fun resourceColor(tag: String, name: String): UIColor? {
        val resource = document.child("resources")?.children(tag)?.firstOrNull { it["name"] == name } ?: return null
        val value = resource.child("color") ?: return null
        return color(value)
    }
}
