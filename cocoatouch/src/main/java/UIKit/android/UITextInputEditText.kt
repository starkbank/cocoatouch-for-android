package UIKit.android

import Foundation.*
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.text.Editable
import android.text.InputFilter
import android.text.Spanned
import android.text.TextWatcher
import android.view.ActionMode
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText


// What UITextField and UITextView ask of their Android editor, and what it tells them.
internal interface TextInputHost {

    // Asked before any edit applies (a key, a deletion, a paste, a composition): false refuses it.
    fun shouldChange(range: NSRange, replacement: String): Boolean

    // The person changed the text (not code).
    fun textDidChangeByEditing()

    fun focusDidChange(hasFocus: Boolean)

    // The return key of a single-line editor. True consumes it.
    fun returnPressed(): Boolean

    fun selectionDidChange()

    // Whether the edit menu offers the action UIKit names so ("copy:", "paste:", "_share:"...).
    fun canPerform(action: String): Boolean

    // A menu action chosen: UIKit's copy/cut/paste/selectAll run, which may do nothing.
    fun perform(action: String)
}


// The editor of a UITextField or UITextView. Every edit goes through the host's veto first (an
// InputFilter, so keys, IME commits, deletions and pastes are all asked, a paste as one replacement);
// text set by code bypasses it, as UIKit's `text = ` does. The edit menu offers what the host's
// canPerformAction allows, and its actions go through the host's copy/cut/paste.
@SuppressLint("ViewConstructor", "AppCompatCustomView")
internal class UITextInputEditText(context: Context, host: TextInputHost) : EditText(context) {

    // Null while EditText's own constructor runs (it calls back before this class is set up).
    private var hostReference: TextInputHost? = null

    private var codeEdits = 0

    val isApplyingCode: Boolean
        get() {
            return codeEdits > 0
        }

    init {
        hostReference = host
        background = null
        setPadding(0, 0, 0, 0)
        includeFontPadding = false
        filters = arrayOf<InputFilter>(VetoFilter())
        addTextChangedListener(Watcher())
        setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_NULL && event != null && event.action != KeyEvent.ACTION_DOWN) {
                return@setOnEditorActionListener true
            }
            hostReference?.returnPressed() ?: false
        }
        customSelectionActionModeCallback = MenuFilter()
        customInsertionActionModeCallback = MenuFilter()
    }

    // Android draws the caret while the widget is pressed, focused or not, and with no background
    // nothing redraws it when the press ends: a field whose delegate refused the editing (the tap
    // opens a sheet instead) kept a still caret until something else redrew it.
    override fun dispatchSetPressed(pressed: Boolean) {
        super.dispatchSetPressed(pressed)
        if (!pressed) {
            invalidate()
        }
    }

    // Runs block as code: its edits are neither vetoed nor reported as typing.
    fun applyingCode(block: () -> Unit) {
        codeEdits += 1
        try {
            block()
        } finally {
            codeEdits -= 1
        }
    }

    fun setTextFromCode(text: CharSequence) {
        applyingCode {
            setText(text)
            setSelection(this.text?.length ?: 0)
        }
    }

    fun showKeyboard() {
        val manager = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        if (!isAttachedToWindow) {
            return
        }
        post { manager.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT) }
    }

    fun hideKeyboard() {
        val manager = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        manager.hideSoftInputFromWindow(windowToken, 0)
    }

    // What the menu's actions do natively, for the host's copy/cut/paste to call.
    fun performNative(id: Int): Boolean {
        return super.onTextContextMenuItem(id)
    }

    override fun onTextContextMenuItem(id: Int): Boolean {
        val action = actionName(id) ?: return super.onTextContextMenuItem(id)
        val host = hostReference ?: return super.onTextContextMenuItem(id)
        if (!host.canPerform(action)) {
            return true
        }
        if (action == "_share:" || action == "_promptForReplace:" || action == "_lookup:") {
            return super.onTextContextMenuItem(id)
        }
        host.perform(action)
        return true
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        hostReference?.focusDidChange(focused)
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        hostReference?.selectionDidChange()
    }

    private inner class VetoFilter : InputFilter {

        override fun filter(source: CharSequence, start: Int, end: Int, dest: Spanned, dstart: Int, dend: Int): CharSequence? {
            val host = hostReference ?: return null
            if (isApplyingCode) {
                return null
            }
            val replacement = source.subSequence(start, end).toString()
            val replaced = dest.subSequence(dstart, dend).toString()
            // A composition that only restyles what is there changes nothing UIKit would see.
            if (replacement == replaced) {
                return null
            }
            if (host.shouldChange(NSRange(location = dstart, length = dend - dstart), replacement)) {
                return null
            }
            return dest.subSequence(dstart, dend)
        }
    }

    // A vetoed edit still reaches the Editable (the filter puts back what was there): only a real
    // change is reported, so a refused keystroke sends no editingChanged, as on iOS.
    private inner class Watcher : TextWatcher {

        private var lastText = ""

        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

        override fun afterTextChanged(s: Editable?) {
            val text = s?.toString() ?: ""
            if (text == lastText) {
                return
            }
            lastText = text
            if (isApplyingCode) {
                return
            }
            hostReference?.textDidChangeByEditing()
        }
    }

    private inner class MenuFilter : ActionMode.Callback {

        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            filter(menu)
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            filter(menu)
            return true
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            return false
        }

        override fun onDestroyActionMode(mode: ActionMode) {}

        private fun filter(menu: Menu) {
            val host = hostReference ?: return
            val refused = ArrayList<Int>()
            for (index in 0 until menu.size()) {
                val item = menu.getItem(index)
                if (!host.canPerform(actionName(item.itemId) ?: "_lookup:")) {
                    refused.add(item.itemId)
                }
            }
            refused.forEach { menu.removeItem(it) }
        }
    }

    private fun actionName(id: Int): String? {
        return when (id) {
            android.R.id.copy -> "copy:"
            android.R.id.cut -> "cut:"
            android.R.id.paste, android.R.id.pasteAsPlainText -> "paste:"
            android.R.id.selectAll -> "selectAll:"
            android.R.id.shareText -> "_share:"
            android.R.id.replaceText -> "_promptForReplace:"
            android.R.id.textAssist, android.R.id.autofill -> "_lookup:"
            else -> null
        }
    }
}
