package UIKit

import Foundation.*
import UIKit.android.InputViewPresenter
import UIKit.android.TextInputHost
import UIKit.android.TextRendering
import UIKit.android.UITextInputEditText
import UIKit.autolayout.LayoutContentHooks
import UIKit.android.makeNotificationName
import UIKit.android.makeRect
import UIKit.android.makeSize
import UIKit.android.postNotification
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.InputType
import android.text.method.PasswordTransformationMethod
import android.text.method.SingleLineTransformationMethod
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max


// UIKit's one-line text field over an Android EditText that fills it (inset to the text rect by
// padding). As on iOS:
// - setting `text` in code sends nothing; what the person types (and insertText/deleteBackward)
//   asks the delegate's textField(_:shouldChangeCharactersIn:replacementString:) first, applies
//   only what it allows, then sends editingChanged and textDidChangeNotification;
// - becomeFirstResponder/resignFirstResponder show and hide the keyboard (or the inputView with
//   its inputAccessoryView), with the editing events and the delegate's calls;
// - return asks textFieldShouldReturn, then sends editingDidEndOnExit (resigning when something
//   listens to it) and primaryActionTriggered;
// - tintColor is the cursor's colour.
open class UITextField : UIControl, UITextInputTraits, LayoutContentHooks {

    private lateinit var editText: UITextInputEditText
    private var borderView: UIView? = null
    private var clearButton: UIButton? = null
    private var textUndoManager: UndoManager? = null
    private var textBeforeEdit = ""
    private var isResigning = false

    constructor(frame: CGRect) : super(frame) {
        setUp()
    }

    constructor() : this(frame = CGRect.zero)

    constructor(coder: NSCoder) : super(coder) {
        setUp()
    }

    private fun setUp() {
        editText = UITextInputEditText(widget.context, host)
        widget.installNativeView(editText, isAccessible = true)
        applyFont()
        applyColors()
        applyAlignment()
        applyInputType()
        applyCursor()
        applyBorder()
    }

    //
    // Text
    //
    // "" when empty, as UIKit's.
    open var text: String?
        get() {
            return editText.text?.toString() ?: ""
        }
        set(value) {
            editText.setTextFromCode(value ?: "")
            if ((value ?: "").isEmpty()) {
                textUndoManager?.removeAllActions()
            }
            textDidChange()
        }

    open var attributedText: NSAttributedString?
        get() {
            return NSAttributedString(string = text ?: "", attributes = mapOf(
                NSAttributedString.Key.font to font,
                NSAttributedString.Key.foregroundColor to textColor
            ))
        }
        set(value) {
            editText.applyingCode {
                editText.setText(value?.let { TextRendering.spanned(it) } ?: "")
                editText.setSelection(editText.text?.length ?: 0)
            }
            textDidChange()
        }

    open var placeholder: String?
        get() {
            return attributedPlaceholder?.string
        }
        set(value) {
            attributedPlaceholder = value?.let { NSAttributedString(string = it) }
        }

    open var attributedPlaceholder: NSAttributedString? = null
        set(value) {
            field = value?.let { NSAttributedString(attributedString = it) }
            editText.hint = value?.let { TextRendering.spanned(it) }
            invalidateIntrinsicContentSize()
        }

    open var font: UIFont? = UIFont.systemFont(ofSize = 17.0)
        set(value) {
            field = value ?: UIFont.systemFont(ofSize = 17.0)
            applyFont()
            invalidateIntrinsicContentSize()
            setNeedsLayout()
        }

    open var textColor: UIColor? = UIColor.label
        set(value) {
            field = value
            applyColors()
        }

    open var textAlignment: NSTextAlignment = NSTextAlignment.natural
        set(value) {
            field = value
            applyAlignment()
        }

    open var borderStyle: BorderStyle = BorderStyle.none
        set(value) {
            field = value
            applyBorder()
            invalidateIntrinsicContentSize()
            setNeedsLayout()
        }

    open var adjustsFontSizeToFitWidth: Boolean = false
        set(value) {
            field = value
            applyFont()
        }

    open var minimumFontSize: CGFloat = 0.0
        set(value) {
            field = value
            applyFont()
        }

    open var clearsOnBeginEditing: Boolean = false

    open var delegate: UITextFieldDelegate? = null

    open var isEditing: Boolean = false
        protected set

    open val hasText: Boolean
        get() {
            return (text ?: "").isNotEmpty()
        }

    //
    // Side views
    //
    open var leftView: UIView? = null
        set(value) {
            if (field !== value) {
                field?.removeFromSuperview()
            }
            field = value
            if (value != null) {
                addSubview(value)
            }
            sideViewsDidChange()
        }

    open var rightView: UIView? = null
        set(value) {
            if (field !== value) {
                field?.removeFromSuperview()
            }
            field = value
            if (value != null) {
                addSubview(value)
            }
            sideViewsDidChange()
        }

    open var leftViewMode: ViewMode = ViewMode.never
        set(value) {
            field = value
            sideViewsDidChange()
        }

    open var rightViewMode: ViewMode = ViewMode.never
        set(value) {
            field = value
            sideViewsDidChange()
        }

    open var clearButtonMode: ViewMode = ViewMode.never
        set(value) {
            field = value
            sideViewsDidChange()
        }

    //
    // Input
    //
    override var inputView: UIView? = null
        set(value) {
            field = value
            editText.showSoftInputOnFocus = value == null
        }

    override var inputAccessoryView: UIView? = null

    override var autocapitalizationType: UITextAutocapitalizationType = UITextAutocapitalizationType.sentences
        set(value) {
            field = value
            applyInputType()
        }

    override var autocorrectionType: UITextAutocorrectionType = UITextAutocorrectionType.default
        set(value) {
            field = value
            applyInputType()
        }

    override var spellCheckingType: UITextSpellCheckingType = UITextSpellCheckingType.default
        set(value) {
            field = value
            applyInputType()
        }

    override var smartQuotesType: UITextSmartQuotesType = UITextSmartQuotesType.default

    override var smartDashesType: UITextSmartDashesType = UITextSmartDashesType.default

    override var smartInsertDeleteType: UITextSmartInsertDeleteType = UITextSmartInsertDeleteType.default

    override var keyboardType: UIKeyboardType = UIKeyboardType.default
        set(value) {
            field = value
            applyInputType()
        }

    override var keyboardAppearance: UIKeyboardAppearance = UIKeyboardAppearance.default

    override var returnKeyType: UIReturnKeyType = UIReturnKeyType.default
        set(value) {
            field = value
            applyInputType()
        }

    override var enablesReturnKeyAutomatically: Boolean = false

    override var isSecureTextEntry: Boolean = false
        set(value) {
            if (value == field) {
                return
            }
            field = value
            applyInputType()
        }

    override var textContentType: UITextContentType? = null
        set(value) {
            field = value
            applyInputType()
        }

    override var passwordRules: UITextInputPasswordRules? = null

    //
    // First responder
    //
    override val canBecomeFirstResponder: Boolean
        get() {
            return isEnabled
        }

    override fun becomeFirstResponder(): Boolean {
        if (isFirstResponder) {
            return true
        }
        if (!canBecomeFirstResponder) {
            return false
        }
        if (delegate?.textFieldShouldBeginEditing(this) == false) {
            return false
        }
        if (!super.becomeFirstResponder()) {
            return false
        }
        isEditing = true
        textUndoManager?.removeAllActions()
        if (clearsOnBeginEditing) {
            text = ""
        }
        if (!editText.hasFocus()) {
            editText.requestFocus()
        }
        showInput()
        sideViewsDidChange()
        delegate?.textFieldDidBeginEditing(this)
        sendActions(`for` = UIControl.Event.editingDidBegin)
        postNotification(UITextField.textDidBeginEditingNotification, this)
        return true
    }

    override fun resignFirstResponder(): Boolean {
        if (!isFirstResponder) {
            return true
        }
        if (delegate?.textFieldShouldEndEditing(this) == false) {
            return false
        }
        if (!super.resignFirstResponder()) {
            return false
        }
        isEditing = false
        isResigning = true
        try {
            hideInput()
            if (editText.hasFocus()) {
                editText.clearFocus()
            }
        } finally {
            isResigning = false
        }
        sideViewsDidChange()
        delegate?.textFieldDidEndEditing(this, reason = DidEndEditingReason.committed)
        sendActions(`for` = UIControl.Event.editingDidEnd)
        postNotification(UITextField.textDidEndEditingNotification, this)
        return true
    }

    // The field's own text undo while it is focused; the next responder's otherwise, as UIKit's.
    override val undoManager: UndoManager?
        get() {
            return uiTextFieldUndoManager()
        }

    // UITextField's own implementation of the getter, past a subclass's override (what Swift reaches with
    // `class_getMethodImplementation(UITextField.self, #selector(getter: UIResponder.undoManager))`).
    fun uiTextFieldUndoManager(): UndoManager? {
        if (!isFirstResponder) {
            return super.undoManager
        }
        return ownUndoManager()
    }

    private fun ownUndoManager(): UndoManager {
        val existing = textUndoManager
        if (existing != null) {
            return existing
        }
        val created = UndoManager()
        textUndoManager = created
        return created
    }

    //
    // UIKeyInput: edits as the keyboard makes them
    //
    open fun insertText(text: String) {
        val range = selectedRange()
        if (delegate?.textField(this, shouldChangeCharactersIn = range, replacementString = text) == false) {
            return
        }
        editText.applyingCode {
            val editable = editText.text ?: return@applyingCode
            editable.replace(range.location, range.location + range.length, text)
            editText.setSelection(range.location + text.length)
        }
        textDidChangeByEditing()
    }

    open fun deleteBackward() {
        val selected = selectedRange()
        val range = if (selected.length > 0) selected else NSRange(location = max(0, selected.location - 1), length = if (selected.location > 0) 1 else 0)
        if (range.length == 0) {
            return
        }
        if (delegate?.textField(this, shouldChangeCharactersIn = range, replacementString = "") == false) {
            return
        }
        editText.applyingCode {
            editText.text?.delete(range.location, range.location + range.length)
            editText.setSelection(range.location)
        }
        textDidChangeByEditing()
    }

    //
    // Selection (UITextInput)
    //
    open val beginningOfDocument: UITextPosition
        get() {
            return UITextPosition(0)
        }

    open val endOfDocument: UITextPosition
        get() {
            return UITextPosition((text ?: "").length)
        }

    open var selectedTextRange: UITextRange?
        get() {
            val range = selectedRange()
            return UITextRange(UITextPosition(range.location), UITextPosition(range.location + range.length))
        }
        set(value) {
            val length = (text ?: "").length
            val range = value ?: return
            val start = range.start.offset.coerceIn(0, length)
            val end = range.end.offset.coerceIn(start, length)
            editText.applyingCode {
                editText.setSelection(start, end)
            }
        }

    open fun position(from: UITextPosition, offset: Int): UITextPosition? {
        val target = from.offset + offset
        if (target < 0 || target > (text ?: "").length) {
            return null
        }
        return UITextPosition(target)
    }

    open fun offset(from: UITextPosition, to: UITextPosition): Int {
        return to.offset - from.offset
    }

    open fun textRange(from: UITextPosition, to: UITextPosition): UITextRange? {
        return UITextRange(from, to)
    }

    open fun text(`in`: UITextRange): String? {
        val text = text ?: ""
        if (`in`.start.offset < 0 || `in`.end.offset > text.length || `in`.start.offset > `in`.end.offset) {
            return null
        }
        return text.substring(`in`.start.offset, `in`.end.offset)
    }

    open fun replace(range: UITextRange, withText: String) {
        val length = (text ?: "").length
        val start = range.start.offset.coerceIn(0, length)
        val end = range.end.offset.coerceIn(start, length)
        editText.applyingCode {
            editText.text?.replace(start, end, withText)
            editText.setSelection(start + withText.length)
        }
        textDidChangeByEditing()
    }

    //
    // Edit menu
    //
    override fun canPerformAction(action: Selector, withSender: Any?): Boolean {
        val selected = selectedRange()
        return when (action.name.substringBefore(':')) {
            "copy" -> selected.length > 0 && !isSecureTextEntry
            "cut" -> selected.length > 0 && !isSecureTextEntry && isEnabled
            "paste" -> isEnabled && clipboardHasText()
            "select" -> hasText && selected.length == 0
            "selectAll" -> hasText && selected.length < (text ?: "").length
            "delete" -> selected.length > 0 && isEnabled
            "_share", "_lookup", "_promptForReplace" -> selected.length > 0 && !isSecureTextEntry
            else -> super.canPerformAction(action, withSender = withSender)
        }
    }

    override fun copy(sender: Any?) {
        editText.performNative(android.R.id.copy)
    }

    override fun cut(sender: Any?) {
        editText.performNative(android.R.id.cut)
    }

    override fun paste(sender: Any?) {
        editText.performNative(android.R.id.paste)
    }

    override fun select(sender: Any?) {
        val selected = selectedRange()
        val text = text ?: ""
        var start = selected.location
        var end = selected.location
        while (start > 0 && !text[start - 1].isWhitespace) {
            start -= 1
        }
        while (end < text.length && !text[end].isWhitespace) {
            end += 1
        }
        editText.setSelection(start, end)
    }

    override fun selectAll(sender: Any?) {
        editText.selectAll()
    }

    override fun delete(sender: Any?) {
        val selected = selectedRange()
        if (selected.length == 0) {
            return
        }
        deleteBackward()
    }

    //
    // State
    //
    override var isEnabled: Boolean
        get() {
            return super.isEnabled
        }
        set(value) {
            super.isEnabled = value
            editText.isEnabled = value
            if (!value && isFirstResponder) {
                resignFirstResponder()
            }
        }

    override fun textMetricsDidChange() {
        applyFont()
        super.textMetricsDidChange()
    }

    override fun tintColorDidChange() {
        super.tintColorDidChange()
        applyCursor()
    }

    override fun traitCollectionDidChange(previousTraitCollection: UITraitCollection?) {
        super.traitCollectionDidChange(previousTraitCollection)
        applyColors()
        applyBorder()
    }

    override var contentVerticalAlignment: UIControl.ContentVerticalAlignment
        get() {
            return super.contentVerticalAlignment
        }
        set(value) {
            super.contentVerticalAlignment = value
            applyAlignment()
        }

    //
    // Geometry: the rects UIKit lets a subclass change
    //
    open fun borderRect(forBounds: CGRect): CGRect {
        return forBounds
    }

    open fun textRect(forBounds: CGRect): CGRect {
        var left = forBounds.minX + borderPadding()
        var right = forBounds.maxX - borderPadding()
        if (isShown(leftView, leftViewMode)) {
            left = leftViewRect(forBounds = forBounds).maxX
        }
        if (isShown(rightView, rightViewMode)) {
            right = rightViewRect(forBounds = forBounds).minX
        }
        if (isClearButtonShown()) {
            right = clearButtonRect(forBounds = forBounds).minX
        }
        return makeRect(left, forBounds.minY, max(0.0, right - left), forBounds.height)
    }

    open fun editingRect(forBounds: CGRect): CGRect {
        return textRect(forBounds = forBounds)
    }

    open fun placeholderRect(forBounds: CGRect): CGRect {
        return textRect(forBounds = forBounds)
    }

    open fun leftViewRect(forBounds: CGRect): CGRect {
        val size = sideSize(leftView)
        return makeRect(forBounds.minX, forBounds.minY + (forBounds.height - size.height) / 2, size.width, size.height)
    }

    open fun rightViewRect(forBounds: CGRect): CGRect {
        val size = sideSize(rightView)
        return makeRect(forBounds.maxX - size.width, forBounds.minY + (forBounds.height - size.height) / 2, size.width, size.height)
    }

    open fun clearButtonRect(forBounds: CGRect): CGRect {
        var right = forBounds.maxX - (if (borderStyle == BorderStyle.roundedRect) 5.0 else 0.0)
        if (isShown(rightView, rightViewMode)) {
            right = rightViewRect(forBounds = forBounds).minX
        }
        return makeRect(right - clearSide, forBounds.minY + (forBounds.height - clearSide) / 2, clearSide, clearSide)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        placeContent()
    }

    override val intrinsicContentSize: CGSize
        get() {
            val font = font ?: UIFont.systemFont(ofSize = 17.0)
            val lineHeight = ceil(TextRendering.lineHeight(font))
            val shown = (text ?: "").ifEmpty { placeholder ?: "" }
            var width = NSString(shown).size(withAttributes = mapOf(NSAttributedString.Key.font to font)).width + borderPadding() * 2
            var height = if (borderStyle == BorderStyle.roundedRect) max(lineHeight + 14.0, 30.0) else lineHeight
            if (isShown(leftView, leftViewMode)) {
                val size = sideSize(leftView)
                width += size.width
                height = max(height, size.height)
            }
            if (isShown(rightView, rightViewMode)) {
                val size = sideSize(rightView)
                width += size.width
                height = max(height, size.height)
            }
            if (isClearButtonShown()) {
                width += clearSide
            }
            return makeSize(ceil(width), height)
        }

    override fun sizeThatFits(size: CGSize): CGSize {
        return intrinsicContentSize
    }

    // The baseline of the one line of text, where it is drawn: in the text rect, placed by
    // contentVerticalAlignment (centred by default). UIKit's firstBaselineAnchor of a field is its
    // text's, so a stack aligned on baselines lines a label up with what is typed, not with the
    // field's bottom. Before the field has a height, its intrinsic one is what it will get.
    override fun baselineOffset(): CGFloat? {
        val font = shownFont()
        val height = if (bounds.height > 0) bounds.height else intrinsicContentSize.height
        val rect = textRect(forBounds = makeRect(0.0, 0.0, max(bounds.width, 0.0), height))
        val line = TextRendering.lineHeight(font)
        val ascender = TextRendering.ascender(font)
        return when (contentVerticalAlignment) {
            UIControl.ContentVerticalAlignment.top -> rect.minY + ascender
            UIControl.ContentVerticalAlignment.bottom -> rect.maxY - line + ascender
            else -> rect.minY + (rect.height - line) / 2 + ascender
        }
    }

    //
    // Accessibility: the EditText speaks for the field (TalkBack's editable node); its label names it
    //
    override var accessibilityLabel: String?
        get() {
            return super.accessibilityLabel
        }
        set(value) {
            super.accessibilityLabel = value
            editText.contentDescription = value
        }

    //
    // Privates
    //
    private val host = object : TextInputHost {

        override fun shouldChange(range: NSRange, replacement: String): Boolean {
            return delegate?.textField(this@UITextField, shouldChangeCharactersIn = range, replacementString = replacement) ?: true
        }

        override fun textDidChangeByEditing() {
            this@UITextField.textDidChangeByEditing()
        }

        override fun focusDidChange(hasFocus: Boolean) {
            // clearFocus() while resigning may hand Android's focus straight back (outside touch
            // mode): that is not the person choosing this field.
            if (hasFocus && isResigning) {
                return
            }
            if (hasFocus && !isFirstResponder) {
                if (!becomeFirstResponder()) {
                    editText.clearFocus()
                }
                return
            }
            if (!hasFocus && isFirstResponder && !isResigning) {
                resignFirstResponder()
            }
        }

        override fun returnPressed(): Boolean {
            if (delegate?.textFieldShouldReturn(this@UITextField) == false) {
                return true
            }
            if (allControlEvents.contains(UIControl.Event.editingDidEndOnExit)) {
                sendActions(`for` = UIControl.Event.editingDidEndOnExit)
                resignFirstResponder()
            }
            sendActions(`for` = UIControl.Event.primaryActionTriggered)
            return true
        }

        override fun selectionDidChange() {
            if (!isFirstResponder) {
                return
            }
            delegate?.textFieldDidChangeSelection(this@UITextField)
        }

        // The app writes `#selector(paste(_:))` as Selector("paste") (README), so the menu asks with that
        // form: an override comparing selectors must recognise the menu's actions.
        override fun canPerform(action: String): Boolean {
            return canPerformAction(Selector(action.substringBefore(':')), withSender = null)
        }

        override fun perform(action: String) {
            when (action) {
                "copy:" -> copy(null)
                "cut:" -> cut(null)
                "paste:" -> paste(null)
                "selectAll:" -> selectAll(null)
            }
        }
    }

    // What the person typed can be undone, in the field's own text undo, while it is focused.
    private fun textDidChangeByEditing() {
        val previous = textBeforeEdit
        textDidChange()
        if (isFirstResponder) {
            ownUndoManager().registerUndo(withTarget = this) { field -> (field as UITextField).text = previous }
        }
        sendActions(`for` = UIControl.Event.editingChanged)
        postNotification(UITextField.textDidChangeNotification, this)
    }

    private fun textDidChange() {
        textBeforeEdit = text ?: ""
        applyFont()
        invalidateIntrinsicContentSize()
        sideViewsDidChange()
    }

    private fun selectedRange(): NSRange {
        val length = (text ?: "").length
        val start = editText.selectionStart.takeIf { it >= 0 } ?: length
        val end = editText.selectionEnd.takeIf { it >= 0 } ?: length
        return NSRange(location = minOf(start, end), length = kotlin.math.abs(end - start))
    }

    private fun showInput() {
        val input = inputView
        if (input == null) {
            editText.showKeyboard()
            return
        }
        editText.hideKeyboard()
        InputViewPresenter.show(inputView = input, accessory = inputAccessoryView, `for` = this, from = this)
    }

    private fun hideInput() {
        editText.hideKeyboard()
        InputViewPresenter.hide(`for` = this)
    }

    private fun isShown(view: UIView?, mode: ViewMode): Boolean {
        if (view == null) {
            return false
        }
        return when (mode) {
            ViewMode.never -> false
            ViewMode.always -> true
            ViewMode.whileEditing -> isEditing
            ViewMode.unlessEditing -> !isEditing
        }
    }

    // UIKit shows the clear button only over some text.
    private fun isClearButtonShown(): Boolean {
        if (!hasText) {
            return false
        }
        return when (clearButtonMode) {
            ViewMode.never -> false
            ViewMode.always -> true
            ViewMode.whileEditing -> isEditing
            ViewMode.unlessEditing -> !isEditing
        }
    }

    private fun sideSize(view: UIView?): CGSize {
        val shown = view ?: return makeSize(0.0, 0.0)
        val frame = shown.frame.size
        if (frame.width > 0 || frame.height > 0) {
            return frame
        }
        val intrinsic = shown.intrinsicContentSize
        return makeSize(max(intrinsic.width, 0.0), max(intrinsic.height, 0.0))
    }

    private fun borderPadding(): Double {
        return when (borderStyle) {
            BorderStyle.roundedRect -> 7.0
            BorderStyle.line, BorderStyle.bezel -> 2.0
            BorderStyle.none -> 0.0
        }
    }

    private fun sideViewsDidChange() {
        invalidateIntrinsicContentSize()
        setNeedsLayout()
        placeContent()
    }

    private fun placeContent() {
        if (!::editText.isInitialized) {
            return
        }
        val bounds = bounds
        borderView?.frame = borderRect(forBounds = bounds)
        leftView?.let { view ->
            view.isHidden = !isShown(view, leftViewMode)
            view.frame = leftViewRect(forBounds = bounds)
        }
        rightView?.let { view ->
            view.isHidden = !isShown(view, rightViewMode)
            view.frame = rightViewRect(forBounds = bounds)
        }
        val clearShown = isClearButtonShown()
        if (clearShown || clearButton != null) {
            val button = clearButton ?: makeClearButton()
            button.isHidden = !clearShown
            button.frame = clearButtonRect(forBounds = bounds)
        }
        val rect = if (isEditing) editingRect(forBounds = bounds) else textRect(forBounds = bounds)
        applyFont()
        val left = TextRendering.pixels(rect.minX - bounds.minX)
        val right = TextRendering.pixels(bounds.maxX - rect.maxX)
        val top = TextRendering.pixels(rect.minY - bounds.minY)
        val bottom = TextRendering.pixels(bounds.maxY - rect.maxY)
        if (editText.paddingLeft != left || editText.paddingRight != right || editText.paddingTop != top || editText.paddingBottom != bottom) {
            editText.setPadding(left, top, right, bottom)
        }
    }

    private fun makeClearButton(): UIButton {
        val button = UIButton(type = UIButton.ButtonType.custom)
        button.setImage(UIImage(systemName = "xmark.circle.fill"), `for` = UIControl.State.normal)
        button.tintColor = UIColor(red = 199.0 / 255, green = 199.0 / 255, blue = 204.0 / 255, alpha = 1.0)
        button.accessibilityLabel = "Clear text"
        button.addTarget(this, action = Selector("clearTextTapped"), `for` = UIControl.Event.touchUpInside)
        addSubview(button)
        clearButton = button
        return button
    }

    private fun clearTextTapped() {
        if (delegate?.textFieldShouldClear(this) == false) {
            return
        }
        editText.setTextFromCode("")
        textDidChangeByEditing()
    }

    // Only a change reaches the EditText: a new text size asks Android for a layout, and this runs
    // from layoutSubviews.
    private fun applyFont() {
        if (!::editText.isInitialized) {
            return
        }
        val font = shownFont()
        val typeface = TextRendering.typeface(font)
        if (editText.typeface != typeface) {
            editText.typeface = typeface
        }
        val size = TextRendering.textPixels(font)
        if (editText.textSize != size) {
            editText.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        }
    }

    // What the text is drawn in. With adjustsFontSizeToFitWidth, text wider than the text rect is
    // drawn smaller, as UIKit does, down to minimumFontSize. The EditText's cursor takes a point of
    // the width, so that point is left for it. Not as UIKit (measured on iOS 27.2): UIKit steps in
    // whole points, keeps about 17 points spare, and reports the smaller size through `font`; here
    // the text fits exactly, in half points, and `font` and the intrinsic size keep the app's size.
    private fun shownFont(): UIFont {
        val font = font ?: UIFont.systemFont(ofSize = 17.0)
        val shown = text ?: ""
        if (!adjustsFontSizeToFitWidth || shown.isEmpty() || bounds.width <= 0) {
            return font
        }
        val available = (if (isEditing) editingRect(forBounds = bounds) else textRect(forBounds = bounds)).width - cursorAllowance
        val width = NSString(shown).size(withAttributes = mapOf(NSAttributedString.Key.font to font)).width
        if (width <= available || available <= 0) {
            return font
        }
        val fitted = floor(font.pointSize * available / width * 2) / 2
        return font.shrunk(to = max(fitted, max(minimumFontSize, smallestFontSize)))
    }

    private fun applyColors() {
        if (!::editText.isInitialized) {
            return
        }
        editText.setTextColor(TextRendering.argb(textColor ?: UIColor.label))
        editText.setHintTextColor(TextRendering.argb(placeholderColor))
        attributedPlaceholder?.let { editText.hint = TextRendering.spanned(it) }
    }

    private fun applyAlignment() {
        if (!::editText.isInitialized) {
            return
        }
        val horizontal = when (textAlignment) {
            NSTextAlignment.center -> Gravity.CENTER_HORIZONTAL
            NSTextAlignment.right -> Gravity.END
            else -> Gravity.START
        }
        val vertical = when (contentVerticalAlignment) {
            UIControl.ContentVerticalAlignment.top -> Gravity.TOP
            UIControl.ContentVerticalAlignment.bottom -> Gravity.BOTTOM
            else -> Gravity.CENTER_VERTICAL
        }
        editText.gravity = horizontal or vertical
    }

    private fun applyInputType() {
        if (!::editText.isInitialized) {
            return
        }
        val font = font
        editText.applyingCode {
            editText.inputType = inputTypeFlags()
            editText.setSingleLine(true)
            editText.transformationMethod = if (isSecureTextEntry) PasswordTransformationMethod.getInstance() else SingleLineTransformationMethod.getInstance()
            // A secret, or a password shown in clear by its eye button, is never learnt by the keyboard.
            val learning = if (isSecureTextEntry || isPasswordContent) EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING else 0
            editText.imeOptions = imeAction() or EditorInfo.IME_FLAG_NO_EXTRACT_UI or learning
            applyAutofill()
        }
        // Android's password input type swaps the typeface for a monospaced one.
        this.font = font
    }

    private fun inputTypeFlags(): Int {
        val numeric = keyboardType == UIKeyboardType.numberPad || keyboardType == UIKeyboardType.asciiCapableNumberPad ||
            keyboardType == UIKeyboardType.decimalPad
        if (numeric) {
            var flags = InputType.TYPE_CLASS_NUMBER
            if (keyboardType == UIKeyboardType.decimalPad) {
                flags = flags or InputType.TYPE_NUMBER_FLAG_DECIMAL
            }
            if (isSecureTextEntry) {
                flags = flags or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            }
            return flags
        }
        if (keyboardType == UIKeyboardType.phonePad) {
            return InputType.TYPE_CLASS_PHONE
        }
        var flags = InputType.TYPE_CLASS_TEXT
        flags = flags or when {
            isSecureTextEntry -> InputType.TYPE_TEXT_VARIATION_PASSWORD
            isPasswordContent -> InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            keyboardType == UIKeyboardType.emailAddress -> InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            keyboardType == UIKeyboardType.URL -> InputType.TYPE_TEXT_VARIATION_URI
            keyboardType == UIKeyboardType.webSearch -> InputType.TYPE_TEXT_VARIATION_URI
            else -> InputType.TYPE_TEXT_VARIATION_NORMAL
        }
        if (!isSecureTextEntry) {
            flags = flags or when (autocapitalizationType) {
                UITextAutocapitalizationType.words -> InputType.TYPE_TEXT_FLAG_CAP_WORDS
                UITextAutocapitalizationType.sentences -> InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                UITextAutocapitalizationType.allCharacters -> InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                UITextAutocapitalizationType.none -> 0
            }
        }
        if (autocorrectionType == UITextAutocorrectionType.no || spellCheckingType == UITextSpellCheckingType.no || isSecureTextEntry) {
            flags = flags or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        if (autocorrectionType == UITextAutocorrectionType.yes) {
            flags = flags or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        }
        return flags
    }

    private val isPasswordContent: Boolean
        get() {
            return textContentType == UITextContentType.password || textContentType == UITextContentType.newPassword
        }

    private fun imeAction(): Int {
        return when (returnKeyType) {
            UIReturnKeyType.go, UIReturnKeyType.join, UIReturnKeyType.route, UIReturnKeyType.emergencyCall,
            UIReturnKeyType.`continue` -> EditorInfo.IME_ACTION_GO
            UIReturnKeyType.google, UIReturnKeyType.search, UIReturnKeyType.yahoo -> EditorInfo.IME_ACTION_SEARCH
            UIReturnKeyType.next -> EditorInfo.IME_ACTION_NEXT
            UIReturnKeyType.send -> EditorInfo.IME_ACTION_SEND
            UIReturnKeyType.done, UIReturnKeyType.default -> EditorInfo.IME_ACTION_DONE
        }
    }

    // A secret with no content type is kept from autofill and from being saved.
    private fun applyAutofill() {
        val type = textContentType
        if (type == null) {
            editText.importantForAutofill = if (isSecureTextEntry) View.IMPORTANT_FOR_AUTOFILL_NO else View.IMPORTANT_FOR_AUTOFILL_AUTO
            return
        }
        val hint = when (type) {
            UITextContentType.username -> View.AUTOFILL_HINT_USERNAME
            UITextContentType.password, UITextContentType.newPassword -> View.AUTOFILL_HINT_PASSWORD
            UITextContentType.emailAddress -> View.AUTOFILL_HINT_EMAIL_ADDRESS
            UITextContentType.name -> View.AUTOFILL_HINT_NAME
            UITextContentType.telephoneNumber -> View.AUTOFILL_HINT_PHONE
            UITextContentType.postalCode -> View.AUTOFILL_HINT_POSTAL_CODE
            UITextContentType.creditCardNumber -> View.AUTOFILL_HINT_CREDIT_CARD_NUMBER
            UITextContentType.oneTimeCode -> "smsOTPCode"
            else -> null
        }
        editText.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_AUTO
        if (hint != null) {
            editText.setAutofillHints(hint)
        }
    }

    private fun applyCursor() {
        if (!::editText.isInitialized) {
            return
        }
        val tint = tintColor ?: UIView.defaultTintColor
        val alpha = tint.rgba?.alpha ?: 1.0
        editText.isCursorVisible = alpha > 0.01
        editText.highlightColor = TextRendering.argb(tint.withAlphaComponent(alpha * 0.25))
        if (Build.VERSION.SDK_INT >= 29) {
            val cursor = GradientDrawable()
            cursor.setColor(TextRendering.argb(tint))
            cursor.setSize(TextRendering.pixels(2.0), 1)
            editText.textCursorDrawable = cursor
        }
    }

    // A rounded rect is drawn by a view behind the text: the field's own layer stays the app's.
    private fun applyBorder() {
        if (!::editText.isInitialized) {
            return
        }
        if (borderStyle == BorderStyle.none) {
            borderView?.isHidden = true
            return
        }
        val view = borderView ?: UIView().also {
            it.isUserInteractionEnabled = false
            insertSubview(it, at = 0)
            borderView = it
        }
        view.isHidden = false
        val dark = traitCollection.userInterfaceStyle == UIUserInterfaceStyle.dark
        when (borderStyle) {
            BorderStyle.roundedRect -> {
                view.backgroundColor = if (dark) UIColor(white = 0.11, alpha = 1.0) else UIColor.white
                view.layer.cornerRadius = 5.0
                view.layer.borderWidth = 1.0 / TextRendering.scale
                view.layer.borderColor = UIColor(white = 0.8, alpha = 1.0).cgColor
            }
            BorderStyle.line -> {
                view.backgroundColor = null
                view.layer.cornerRadius = 0.0
                view.layer.borderWidth = 1.0
                view.layer.borderColor = UIColor.black.cgColor
            }
            else -> {
                view.backgroundColor = null
                view.layer.cornerRadius = 0.0
                view.layer.borderWidth = 1.0
                view.layer.borderColor = UIColor(white = 0.6, alpha = 1.0).cgColor
            }
        }
        sideViewsDidChange()
    }

    private fun clipboardHasText(): Boolean {
        val manager = widget.context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager ?: return false
        return manager.hasPrimaryClip()
    }

    //
    // Nested types
    //
    enum class BorderStyle(val rawValue: Int) {
        none(0),
        line(1),
        bezel(2),
        roundedRect(3);

        companion object {
            operator fun invoke(rawValue: Int): BorderStyle? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    enum class ViewMode(val rawValue: Int) {
        never(0),
        whileEditing(1),
        unlessEditing(2),
        always(3);

        companion object {
            operator fun invoke(rawValue: Int): ViewMode? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    enum class DidEndEditingReason(val rawValue: Int) {
        committed(0),
        cancelled(1)
    }

    companion object {

        val textDidBeginEditingNotification = makeNotificationName("UITextFieldTextDidBeginEditingNotification")
        val textDidChangeNotification = makeNotificationName("UITextFieldTextDidChangeNotification")
        val textDidEndEditingNotification = makeNotificationName("UITextFieldTextDidEndEditingNotification")

        // UIKit's placeholder grey.
        private val placeholderColor: UIColor
            get() = UIColor(red = 60.0 / 255, green = 60.0 / 255, blue = 67.0 / 255, alpha = 0.3)

        private const val clearSide = 19.0
        // The point the EditText's cursor takes at the end of the line (shownFont).
        private const val cursorAllowance = 1.0
        // A minimumFontSize of 0 still never draws text under one point.
        private const val smallestFontSize = 1.0
    }
}
