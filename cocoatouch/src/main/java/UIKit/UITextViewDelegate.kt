package UIKit

import Foundation.*


// Every method has UIKit's default. textView(_:shouldChangeTextIn:replacementText:) is asked before
// each edit the person makes (a return key arrives as "\n") and a false leaves the text as it was.
interface UITextViewDelegate {

    fun textViewShouldBeginEditing(textView: UITextView): Boolean {
        return true
    }

    fun textViewDidBeginEditing(textView: UITextView) {}

    fun textViewShouldEndEditing(textView: UITextView): Boolean {
        return true
    }

    fun textViewDidEndEditing(textView: UITextView) {}

    fun textView(textView: UITextView, shouldChangeTextIn: NSRange, replacementText: String): Boolean {
        return true
    }

    fun textViewDidChange(textView: UITextView) {}

    fun textViewDidChangeSelection(textView: UITextView) {}
}
