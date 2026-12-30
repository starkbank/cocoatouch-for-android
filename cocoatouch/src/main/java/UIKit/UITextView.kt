package UIKit

import Foundation.*
import UIKit.android.InputViewPresenter
import UIKit.android.TextInputHost
import UIKit.android.TextRendering
import UIKit.android.UITextInputEditText
import UIKit.android.makeNotificationName
import UIKit.android.makeSize
import UIKit.android.postNotification
import UIKit.autolayout.LayoutContentHooks
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.InputType
import android.text.method.KeyListener
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import kotlin.math.ceil
import kotlin.math.max


// UIKit's multi-line text view over an Android EditText that scrolls its own text. Edits the person
// makes ask the delegate's textView(_:shouldChangeTextIn:replacementText:) first and then call
// textViewDidChange; setting `text` in code calls neither, as on iOS. It is a UIView here, not a
// UIScrollView: the EditText scrolls itself. With isScrollEnabled false it sizes to its text.
open class UITextView : UIView, UITextInputTraits, LayoutContentHooks {

    private lateinit var editText: UITextInputEditText
    private var editableKeyListener: KeyListener? = null
    private var isResigning = false

    constructor(frame: CGRect) : super(frame) {
        setUp()
    }

    constructor() : this(frame = CGRect.zero)

    constructor(coder: NSCoder) : super(coder) {
        setUp()
    }

    private fun setUp() {
        backgroundColor = UIColor.white
        editText = UITextInputEditText(widget.context, host)
        editableKeyListener = editText.keyListener
        widget.installNativeView(editText, isAccessible = true)
        applyFont()
        applyColor()
        applyAlignment()
        applyInputType()
        applyCursor()
        applyPadding()
    }

    //
    // Text
    //
    // Swift's `String!`: never null here.
    open var text: String
        get() {
            return editText.text?.toString() ?: ""
        }
        set(value) {
            editText.setTextFromCode(value)
            invalidateIntrinsicContentSize()
        }

    open var attributedText: NSAttributedString
        get() {
            return NSAttributedString(string = text, attributes = mapOf(
                NSAttributedString.Key.font to font,
                NSAttributedString.Key.foregroundColor to textColor
            ))
        }
        set(value) {
            editText.applyingCode {
                editText.setText(TextRendering.spanned(value))
                editText.setSelection(editText.text?.length ?: 0)
            }
            invalidateIntrinsicContentSize()
        }

    open var font: UIFont? = UIFont.systemFont(ofSize = 12.0)
        set(value) {
            field = value ?: UIFont.systemFont(ofSize = 12.0)
            applyFont()
            invalidateIntrinsicContentSize()
        }

    open var textColor: UIColor? = UIColor.label
        set(value) {
            field = value
            applyColor()
        }

    open var textAlignment: NSTextAlignment = NSTextAlignment.natural
        set(value) {
            field = value
            applyAlignment()
        }

    open var isEditable: Boolean = true
        set(value) {
            field = value
            editText.keyListener = if (value) editableKeyListener else null
            editText.showSoftInputOnFocus = value && inputView == null
            if (!value && isFirstResponder) {
                resignFirstResponder()
            }
        }

    open var isSelectable: Boolean = true
        set(value) {
            field = value
            editText.setTextIsSelectable(value)
            if (isEditable) {
                editText.keyListener = editableKeyListener
            }
        }

    open var isScrollEnabled: Boolean = true
        set(value) {
            field = value
            editText.isVerticalScrollBarEnabled = value
            invalidateIntrinsicContentSize()
        }

    open var textContainerInset: UIEdgeInsets = UIEdgeInsets(top = 8.0, left = 0.0, bottom = 8.0, right = 0.0)
        get() {
            return field.bound { this.textContainerInset = it }
        }
        set(value) {
            field = value.copy()
            applyPadding()
            invalidateIntrinsicContentSize()
        }

    val textContainer: NSTextContainer = NSTextContainer {
        applyPadding()
        invalidateIntrinsicContentSize()
    }

    open var delegate: UITextViewDelegate? = null

    open val hasText: Boolean
        get() {
            return text.isNotEmpty()
        }

    open var selectedRange: NSRange
        get() {
            val length = text.length
            val start = editText.selectionStart.takeIf { it >= 0 } ?: length
            val end = editText.selectionEnd.takeIf { it >= 0 } ?: length
            return NSRange(location = minOf(start, end), length = kotlin.math.abs(end - start))
        }
        set(value) {
            val length = text.length
            val start = value.location.coerceIn(0, length)
            editText.applyingCode {
                editText.setSelection(start, (start + value.length).coerceIn(start, length))
            }
        }

    //
    // Input
    //
    override var inputView: UIView? = null
        set(value) {
            field = value
            editText.showSoftInputOnFocus = value == null && isEditable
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

    override var enablesReturnKeyAutomatically: Boolean = false

    override var isSecureTextEntry: Boolean = false

    override var textContentType: UITextContentType? = null

    override var passwordRules: UITextInputPasswordRules? = null

    //
    // First responder
    //
    override val canBecomeFirstResponder: Boolean
        get() {
            return isEditable || isSelectable
        }

    override fun becomeFirstResponder(): Boolean {
        if (isFirstResponder) {
            return true
        }
        if (!canBecomeFirstResponder) {
            return false
        }
        if (delegate?.textViewShouldBeginEditing(this) == false) {
            return false
        }
        if (!super.becomeFirstResponder()) {
            return false
        }
        if (!editText.hasFocus()) {
            editText.requestFocus()
        }
        val input = inputView
        if (input != null) {
            editText.hideKeyboard()
            InputViewPresenter.show(inputView = input, accessory = inputAccessoryView, `for` = this, from = this)
        }
        if (input == null && isEditable) {
            editText.showKeyboard()
        }
        delegate?.textViewDidBeginEditing(this)
        postNotification(UITextView.textDidBeginEditingNotification, this)
        return true
    }

    override fun resignFirstResponder(): Boolean {
        if (!isFirstResponder) {
            return true
        }
        if (delegate?.textViewShouldEndEditing(this) == false) {
            return false
        }
        if (!super.resignFirstResponder()) {
            return false
        }
        isResigning = true
        try {
            editText.hideKeyboard()
            InputViewPresenter.hide(`for` = this)
            if (editText.hasFocus()) {
                editText.clearFocus()
            }
        } finally {
            isResigning = false
        }
        delegate?.textViewDidEndEditing(this)
        postNotification(UITextView.textDidEndEditingNotification, this)
        return true
    }

    open fun insertText(text: String) {
        val range = selectedRange
        if (delegate?.textView(this, shouldChangeTextIn = range, replacementText = text) == false) {
            return
        }
        editText.applyingCode {
            editText.text?.replace(range.location, range.location + range.length, text)
            editText.setSelection(range.location + text.length)
        }
        textDidChangeByEditing()
    }

    open fun deleteBackward() {
        val selected = selectedRange
        val range = if (selected.length > 0) selected else NSRange(location = max(0, selected.location - 1), length = if (selected.location > 0) 1 else 0)
        if (range.length == 0) {
            return
        }
        if (delegate?.textView(this, shouldChangeTextIn = range, replacementText = "") == false) {
            return
        }
        editText.applyingCode {
            editText.text?.delete(range.location, range.location + range.length)
            editText.setSelection(range.location)
        }
        textDidChangeByEditing()
    }

    //
    // Size
    //
    override fun sizeThatFits(size: CGSize): CGSize {
        val width = if (size.width <= 0) Double.POSITIVE_INFINITY else size.width
        return makeSize(if (width.isInfinite()) textSize(width).width else width, textSize(width).height)
    }

    override val intrinsicContentSize: CGSize
        get() {
            if (isScrollEnabled) {
                return makeSize(UIView.noIntrinsicMetric, UIView.noIntrinsicMetric)
            }
            return textSize(if (bounds.width > 0) bounds.width else Double.POSITIVE_INFINITY)
        }

    override fun intrinsicHeight(forWidth: CGFloat): CGFloat? {
        if (isScrollEnabled || forWidth <= 0) {
            return null
        }
        return textSize(forWidth).height
    }

    override fun tintColorDidChange() {
        super.tintColorDidChange()
        applyCursor()
    }

    override fun traitCollectionDidChange(previousTraitCollection: UITraitCollection?) {
        super.traitCollectionDidChange(previousTraitCollection)
        applyColor()
    }

    override fun textMetricsDidChange() {
        applyFont()
        super.textMetricsDidChange()
    }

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
            return delegate?.textView(this@UITextView, shouldChangeTextIn = range, replacementText = replacement) ?: true
        }

        override fun textDidChangeByEditing() {
            this@UITextView.textDidChangeByEditing()
        }

        override fun focusDidChange(hasFocus: Boolean) {
            // clearFocus() while resigning may hand Android's focus straight back (outside touch mode).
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

        // Return is a new line, asked of the delegate as "\n" through the edit veto.
        override fun returnPressed(): Boolean {
            return false
        }

        override fun selectionDidChange() {
            if (!isFirstResponder) {
                return
            }
            delegate?.textViewDidChangeSelection(this@UITextView)
        }

        // As UITextField's: the menu asks with the app's form of the selector, Selector("paste").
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

    override fun canPerformAction(action: Selector, withSender: Any?): Boolean {
        val selected = selectedRange
        return when (action.name.substringBefore(':')) {
            "copy", "_share", "_lookup" -> selected.length > 0
            "cut", "delete" -> selected.length > 0 && isEditable
            "paste" -> isEditable
            "select" -> hasText && selected.length == 0
            "selectAll" -> hasText && selected.length < text.length
            "_promptForReplace" -> selected.length > 0 && isEditable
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

    override fun selectAll(sender: Any?) {
        editText.selectAll()
    }

    private fun textDidChangeByEditing() {
        invalidateIntrinsicContentSize()
        delegate?.textViewDidChange(this)
        postNotification(UITextView.textDidChangeNotification, this)
    }

    private fun textSize(width: Double): CGSize {
        val font = font ?: UIFont.systemFont(ofSize = 12.0)
        val inset = textContainerInset
        val padding = textContainer.lineFragmentPadding
        val textWidth = if (width.isInfinite()) width else max(1.0, width - inset.left - inset.right - padding * 2)
        val shown = text.ifEmpty { " " }
        val layout = TextRendering.layout(shown, TextRendering.paint(font, textColor), textWidth, 0, textAlignment, NSLineBreakMode.byWordWrapping)
        val size = TextRendering.size(layout)
        return makeSize(ceil(size.width + inset.left + inset.right + padding * 2), ceil(size.height + inset.top + inset.bottom))
    }

    private fun applyPadding() {
        if (!::editText.isInitialized) {
            return
        }
        val inset = textContainerInset
        val padding = textContainer.lineFragmentPadding
        editText.setPadding(
            TextRendering.pixels(inset.left + padding),
            TextRendering.pixels(inset.top),
            TextRendering.pixels(inset.right + padding),
            TextRendering.pixels(inset.bottom)
        )
    }

    private fun applyFont() {
        if (!::editText.isInitialized) {
            return
        }
        val font = font ?: UIFont.systemFont(ofSize = 12.0)
        editText.typeface = TextRendering.typeface(font)
        editText.setTextSize(TypedValue.COMPLEX_UNIT_PX, TextRendering.textPixels(font))
    }

    private fun applyColor() {
        if (!::editText.isInitialized) {
            return
        }
        editText.setTextColor(TextRendering.argb(textColor ?: UIColor.label))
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
        editText.gravity = horizontal or Gravity.TOP
    }

    private fun applyInputType() {
        if (!::editText.isInitialized) {
            return
        }
        var flags = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        flags = flags or when (autocapitalizationType) {
            UITextAutocapitalizationType.words -> InputType.TYPE_TEXT_FLAG_CAP_WORDS
            UITextAutocapitalizationType.sentences -> InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            UITextAutocapitalizationType.allCharacters -> InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            UITextAutocapitalizationType.none -> 0
        }
        if (autocorrectionType == UITextAutocorrectionType.no || spellCheckingType == UITextSpellCheckingType.no) {
            flags = flags or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        if (keyboardType == UIKeyboardType.emailAddress) {
            flags = flags or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }
        val font = font
        editText.applyingCode {
            editText.inputType = flags
            editText.setHorizontallyScrolling(false)
            editText.maxLines = Int.MAX_VALUE
            editText.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
        }
        editableKeyListener = editText.keyListener
        if (!isEditable) {
            editText.keyListener = null
        }
        this.font = font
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

    companion object {
        val textDidBeginEditingNotification = makeNotificationName("UITextViewTextDidBeginEditingNotification")
        val textDidChangeNotification = makeNotificationName("UITextViewTextDidChangeNotification")
        val textDidEndEditingNotification = makeNotificationName("UITextViewTextDidEndEditingNotification")
    }
}
