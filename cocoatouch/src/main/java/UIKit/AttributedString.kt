package UIKit

import Foundation.*


// Swift's AttributedString, a value. In Kotlin:
// - `AttributedString(text, attributes = container)`; `String(x.characters)` is the text.
// - `x.foregroundColor = c`, `x.font = f`, `x.uiKit.foregroundColor = null` set (or remove) the
//   attribute over the whole string; reading one gives its value when the whole string has the same
//   one, null otherwise.
// - One read from a property of a value (`button.configuration?.attributedTitle`) is a copy bound to
//   it: changing the copy writes it back (`button.configuration?.attributedTitle?.foregroundColor = c`
//   changes the button), as Swift's write-through does. `copy()` gives a free one.
class AttributedString {

    internal val storage: NSMutableAttributedString

    internal var writeBack: ((AttributedString) -> Unit)? = null

    constructor() {
        storage = NSMutableAttributedString()
    }

    constructor(string: String, attributes: AttributeContainer = AttributeContainer()) {
        storage = NSMutableAttributedString(string = string, attributes = attributes.values)
    }

    // Swift's `AttributedString(nsAttributedString)`, keeping every attribute.
    constructor(nsAttributedString: NSAttributedString) {
        storage = NSMutableAttributedString(attributedString = nsAttributedString)
    }

    val characters: CharacterView
        get() {
            return CharacterView(storage.string)
        }

    val runs: List<Run>
        get() {
            val result = ArrayList<Run>()
            var start = 0
            for (run in storage.runs) {
                result.add(Run(start until start + run.length, run.attributes))
                start += run.length
            }
            return result
        }

    val uiKit: AttributeScopes.UIKitAttributes
        get() {
            return AttributeScopes.UIKitAttributes(read = { wholeValue(it) }, write = { key, value -> setWhole(key, value) })
        }

    var font: UIFont?
        get() {
            return uiKit.font
        }
        set(value) {
            uiKit.font = value
        }

    var foregroundColor: UIColor?
        get() {
            return uiKit.foregroundColor
        }
        set(value) {
            uiKit.foregroundColor = value
        }

    var backgroundColor: UIColor?
        get() {
            return uiKit.backgroundColor
        }
        set(value) {
            uiKit.backgroundColor = value
        }

    var underlineStyle: NSUnderlineStyle?
        get() {
            return uiKit.underlineStyle
        }
        set(value) {
            uiKit.underlineStyle = value
        }

    // Swift's `setAttributes(_:)`: the whole string takes exactly these.
    fun setAttributes(attributes: AttributeContainer) {
        if (storage.length > 0) {
            storage.setAttributes(attributes.values, range = NSRange(location = 0, length = storage.length))
        }
        writeBack?.invoke(this)
    }

    // Swift's `mergeAttributes(_:)`: these are added over the whole string.
    fun mergeAttributes(attributes: AttributeContainer) {
        if (storage.length > 0) {
            storage.addAttributes(attributes.values, range = NSRange(location = 0, length = storage.length))
        }
        writeBack?.invoke(this)
    }

    fun append(other: AttributedString) {
        storage.append(other.storage)
        writeBack?.invoke(this)
    }

    operator fun plus(other: AttributedString): AttributedString {
        val result = copy()
        result.storage.append(other.storage)
        return result
    }

    fun copy(): AttributedString {
        return AttributedString(nsAttributedString = storage)
    }

    override fun equals(other: Any?): Boolean {
        return other is AttributedString && other.storage == storage
    }

    override fun hashCode(): Int {
        return storage.hashCode()
    }

    override fun toString(): String {
        return storage.string
    }

    private fun wholeValue(key: NSAttributedString.Key): Any? {
        val runs = storage.runs
        if (runs.isEmpty()) {
            return null
        }
        val value = runs[0].attributes[key] ?: return null
        if (runs.any { it.attributes[key] != value }) {
            return null
        }
        return value
    }

    private fun setWhole(key: NSAttributedString.Key, value: Any?) {
        val range = NSRange(location = 0, length = storage.length)
        if (value == null) {
            storage.removeAttribute(key, range = range)
        } else {
            storage.addAttribute(key, value = value, range = range)
        }
        writeBack?.invoke(this)
    }

    //
    // Nested types
    //
    // The text as Swift's `characters` view; `String(x.characters)` reads it.
    class CharacterView internal constructor(private val text: String) : Iterable<Char> {

        val count: Int
            get() {
                return text.length
            }

        val isEmpty: Boolean
            get() {
                return text.isEmpty()
            }

        override fun iterator(): Iterator<Char> {
            return text.iterator()
        }

        override fun equals(other: Any?): Boolean {
            return other is CharacterView && other.text == text
        }

        override fun hashCode(): Int {
            return text.hashCode()
        }

        override fun toString(): String {
            return text
        }
    }

    // One stretch of the string with the same attributes. Its attributes are a copy: Swift's runs
    // cannot be changed through.
    class Run internal constructor(val range: IntRange, private val values: Map<NSAttributedString.Key, Any>) {

        val attributes: AttributeContainer
            get() {
                return AttributeContainer(values, Unit)
            }

        val uiKit: AttributeScopes.UIKitAttributes
            get() {
                return AttributeScopes.UIKitAttributes(read = { values[it] }, write = { _, _ -> })
            }

        val font: UIFont?
            get() {
                return uiKit.font
            }

        val foregroundColor: UIColor?
            get() {
                return uiKit.foregroundColor
            }
    }
}


// Swift's `NSAttributedString(attributedString)`.
fun NSAttributedString(attributedString: AttributedString): NSAttributedString {
    return NSAttributedString(attributedString = attributedString.storage)
}
