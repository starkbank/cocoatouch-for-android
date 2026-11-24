package UIKit

import Foundation.*


// Every method has UIKit's default, so a delegate implements only what it needs.
// textField(_:shouldChangeCharactersIn:replacementString:) is asked before each edit (a keystroke,
// a deletion, a paste as one replacement, insertText) and a false leaves the text as it was.
interface UITextFieldDelegate {

    fun textFieldShouldBeginEditing(textField: UITextField): Boolean {
        return true
    }

    fun textFieldDidBeginEditing(textField: UITextField) {}

    fun textFieldShouldEndEditing(textField: UITextField): Boolean {
        return true
    }

    fun textFieldDidEndEditing(textField: UITextField) {}

    // What UIKit calls; by default the form without a reason.
    fun textFieldDidEndEditing(textField: UITextField, reason: UITextField.DidEndEditingReason) {
        textFieldDidEndEditing(textField)
    }

    fun textField(textField: UITextField, shouldChangeCharactersIn: NSRange, replacementString: String): Boolean {
        return true
    }

    fun textFieldDidChangeSelection(textField: UITextField) {}

    fun textFieldShouldClear(textField: UITextField): Boolean {
        return true
    }

    fun textFieldShouldReturn(textField: UITextField): Boolean {
        return true
    }
}
