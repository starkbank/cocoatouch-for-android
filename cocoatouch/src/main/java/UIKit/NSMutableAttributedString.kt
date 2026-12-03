package UIKit

import Foundation.*


open class NSMutableAttributedString : NSAttributedString {

    constructor(string: String, attributes: Map<NSAttributedString.Key, Any?>? = null) : super(string = string, attributes = attributes)

    constructor(attributedString: NSAttributedString) : super(attributedString = attributedString)

    constructor() : super()

    fun addAttribute(name: NSAttributedString.Key, value: Any, range: NSRange) {
        changeAttributes(range) { it + (name to value) }
    }

    fun addAttributes(attrs: Map<NSAttributedString.Key, Any?>, range: NSRange) {
        val added = cleaned(attrs)
        changeAttributes(range) { it + added }
    }

    fun setAttributes(attrs: Map<NSAttributedString.Key, Any?>?, range: NSRange) {
        val replaced = cleaned(attrs)
        changeAttributes(range) { replaced }
    }

    fun removeAttribute(name: NSAttributedString.Key, range: NSRange) {
        changeAttributes(range) { it - name }
    }

    fun append(attrString: NSAttributedString) {
        replace(NSRange(location = length, length = 0), with = attrString)
    }

    fun insert(attrString: NSAttributedString, at: Int) {
        replace(NSRange(location = at, length = 0), with = attrString)
    }

    @JvmName("replaceCharactersWithAttributedString")
    fun replaceCharacters(`in`: NSRange, with: NSAttributedString) {
        replace(`in`, with = with)
    }

    // A plain string takes the attributes of the characters it replaces (of the one before, when
    // nothing is replaced), as Foundation's.
    fun replaceCharacters(`in`: NSRange, with: String) {
        checkRange(`in`)
        val attributes = if (`in`.length > 0) attributesForInsertion(at = `in`.location + 1) else attributesForInsertion(at = `in`.location)
        replace(`in`, with = NSAttributedString(string = with, attributes = attributes))
    }

    fun deleteCharacters(`in`: NSRange) {
        replace(`in`, with = NSAttributedString())
    }

    fun setAttributedString(attrString: NSAttributedString) {
        replace(NSRange(location = 0, length = length), with = attrString)
    }
}
